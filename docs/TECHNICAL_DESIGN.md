# 技术设计：异步验证任务与可靠消息

版本：1.0
状态：当前实现与后续设计分节标注

## 1. 设计目标

将 HTTP 接入与潜在长耗时电路验证解耦，并覆盖客户端重试、数据库提交后进程崩溃、消息重复投递和消费者异常。首阶段采用模块化单体，不提前拆微服务。

## 2. 组件

- Spring Boot：REST API、事务服务、定时 outbox publisher、Rabbit listener。
- MyBatis-Plus：业务 Mapper；Flyway：唯一 schema 变更入口。
- MySQL：任务、幂等键、outbox 事件持久化。
- RabbitMQ：任务工作队列、publisher confirm、消费 retry、dead-letter exchange/queue。
- Redis：当前仅启动依赖并保留接入配置，尚无业务读写。
- LangChain4j：配置 OpenAI-compatible 客户端接入点，尚未参与任务主链路。

## 2.1 知识产品方向：LLM Wiki

LLM Wiki 是知识内容层，RAG/检索仍是回答时的取用方式。目标链路：来源文档登记与解析 → 主题/实体识别 → 带来源证据的 Wiki 页面草稿 → 冲突与引用校验 → 发布版本 → 查询时检索页面和证据片段 → 回答附来源。禁止让模型生成的无引用事实直接成为已发布知识。

当前实现 `wiki-source`（文本来源）、`wiki-page`（主题页）及 `wiki-page-version`、`wiki-citation`。MySQL 保存原文、页面版本和引用；来源登记时记录内容 SHA-256。API 创建草稿时校验每个引用摘录精确包含于来源和页面正文；发布要求至少一条引用。新版本追加写入，发布指针只前移，读取接口仅返回已发布版本。当前是人工提交草稿，`model_name=manual`、`prompt_version=none`；尚未运行 LLM 生成或问答检索。

后续加入 `wiki-job` 异步整理/更新，接入 LangChain4j 生成草稿，并保留模型/提示词版本。原始文件后续放对象存储；搜索索引从已发布页面异步构建。只有达到规模或语义检索需求后再选向量存储。每条引用应扩展页码/片段定位并绑定来源 hash，避免来源更新后旧证据被误认为仍有效。

更新策略采用 source hash 变化检测、affected-topic 识别和增量重建；冲突证据并存并标注，页面新版本发布前校验引用存在、来源权限和内容差异。删除来源需使引用页面失效或进入待更新状态。具体 schema、审阅角色和自动发布策略在 Wiki 首个迭代 PRD 中再定。

## 3. 提交与发布时序

```text
HTTP POST
  -> 校验 header/body
  -> 查询 idempotency_key
  -> (不存在) BEGIN
       INSERT validation_task
       INSERT outbox_event
     COMMIT
  -> 202 + task id

定时发布器
  -> 读取未发布 outbox 批次
  -> RabbitMQ mandatory publish
  -> 等待 correlated publisher confirm
  -> ACK 且无 return 时写 published_at
```

发布成功后、标记 outbox 前进程崩溃会造成重复发布，这是预期的至少一次语义；消费者必须幂等。多个发布器实例的 `LIMIT` 批次目前没有 claim/skip-locked，部署多副本前需增加原子认领或分布式锁。

## 4. 消费与状态

Rabbit listener 收到任务 ID 后，在事务中 `SELECT ... FOR UPDATE` 锁行。只有 `QUEUED` 可进入 `RUNNING` 并执行预检，最终写 `COMPLETED` 或 `FAILED`；已终态消息直接忽略。Spring listener retry 最多三次，耗尽后拒绝消息并由 broker DLX 路由到死信队列。

当前预检只检查是否存在独立 `.end` 行，不解析 SPICE 语法。未来加入 ngspice 后，`COMPLETED` 语义需拆成更清晰的验证状态/证据对象，不能沿用这一弱检查冒充成功。

## 5. 数据模型

### validation_task
- `id CHAR(36)`：任务 UUID 主键。
- `netlist TEXT`：请求内容。
- `idempotency_key VARCHAR(128) UNIQUE`：客户端幂等键。
- `request_hash CHAR(64)`：规范化前当前原始请求体 SHA-256。
- `status`：QUEUED/RUNNING/COMPLETED/FAILED。
- `result`：短结果文本；大体积仿真工件后续改用对象存储引用。
- `created_at`, `updated_at`：UTC 时间戳语义。

### outbox_event
- `id`：事件 UUID。
- `task_id`：对应任务 ID。
- `created_at`, `published_at`：发布时间为空代表待发布。
- `(published_at, created_at)` 索引支持有序轮询。

### wiki_source / wiki_page / wiki_page_version / wiki_citation
- `wiki_source` 保存来源元数据、全文和 SHA-256。
- `wiki_page` 以唯一 slug 标识主题，保存最新版本号和已发布版本号。
- `wiki_page_version` 追加保存正文、版本号、DRAFT/PUBLISHED 状态、模型/提示词标识及时间。
- `wiki_citation` 将页面版本关联到来源 ID 和精确摘录；外键保证引用实体存在。
- 页面版本号由 `SELECT ... FOR UPDATE` 锁定页面行后递增，防止并发创建相同版本号。

## 6. 一致性与故障处理

- API 数据库提交原子包含任务和 outbox，避免双写丢消息。
- publisher confirm 确认 broker 接管后才更新 outbox。
- ACK 与数据库标记并非同一原子事务，允许重复，不允许静默丢弃。
- 唯一幂等键处理并发首次请求；相同请求重放原任务，不同请求返回 409。
- listener 失败有限重试后进入死信；当前未提供重放 API，重放需运维操作并保留审计。
- outbox 暂无清理策略；后续需按保留周期归档/删除已发布事件。

## 7. 安全与运行

- 所有凭据由环境变量注入，示例密码只用于本地 Compose。
- API 网表长度受限；ngspice 接入必须使用隔离工作目录、参数化进程启动、执行超时及 CPU/内存限制，禁止拼接 shell 命令。
- 本地 MySQL 默认映射到宿主机 3307（可用 `MYSQL_HOST_PORT` 覆盖），避免与本机已有 MySQL/系统保留端口冲突；容器内仍使用 3306。
- Actuator 只暴露 health/info。
- 数据库迁移 forward-only；不启用 ORM schema 自动更新。

## 8. 验证

- 单元测试：幂等重放、key 内容冲突、终态重复消费。
- 集成测试：真实 MySQL/Flyway、RabbitMQ outbox 发布和消费、API 状态轮询。
- 故障注入：broker 中断时 outbox 保留；消费者失败进入重试和 DLQ。

## 9. Circuit IR 当前实现与后续领域能力设计

本节包含已实现的受限 Circuit IR、RC 沙盒仿真、持久化异步任务、指纹复用、批量扫描和结构化 RC 知识治理，以及后续演进设计。维持模块化单体；通用 Agent 工具选择、完整 Wiki 编译与图片识别仍是后续能力。新增表和字段均通过前向 Flyway 迁移引入，业务读写使用 MyBatis-Plus Mapper；跨表状态更新放在 Spring 事务内，任务发布继续走 outbox。

### 9.0 多入口分析与 Circuit IR

当前已实现单请求内的受限 IR 转换：粘贴网表、UTF-8 文件和固定 RC 低通描述共用 `CircuitParser` 与 `CircuitService`，返回不可变 Java record 表示的元件、两端节点、SI 数值及 AC 分析配置。`CircuitIrValidator` 在解析后、生成网表前验证 schema v1、唯一元件和节点、元件类型对应 SI 单位、正数值、接地、AC 参数和 RC 拓扑，防止直接构造或修改 IR 后绕过解析器规则；它是当前受限 Java record 的显式 schema 校验，并非通用 JSON Schema 框架。生成器从已校验 IR 输出规范化网表。文件入口按大小与扩展名初筛，再按 UTF-8 和 SPICE 子集解析；扩展名不是有效性证明。自然语言入口采用确定性模板匹配和 RC 公式计算，不调用 LLM。非法输入以 422 返回；`calculatedCutoffHz` 是公式计算值，不能当作测得的仿真指标。

当前 IR 接口为 `POST /api/v1/circuits/imports/netlist`、`POST /api/v1/circuits/imports/file`、`POST /api/v1/circuits/designs/rc-low-pass` 和 `POST /api/v1/circuits/designs/from-description`。返回同一 `CircuitView`，其中 `verification=CALCULATED_NOT_SIMULATED`。另有同步 `POST /api/v1/circuits/simulations/rc-ac`，只接受受限 RC 低通网表。固定预校验样本与实测结果见 `docs/experiments/CIRCUIT_PREFLIGHT.md`。

同步沙盒执行器重新生成待运行网表，不将用户原始文本或任意 `.control` 指令直接交给 ngspice。Docker 镜像由 `docker/ngspice/Dockerfile` 构建；每次调用使用独立 UUID 目录和独立容器，关闭网络，启用只读根文件系统、无 capabilities、`no-new-privileges`，默认限制 128 MB 内存与交换空间、1 CPU、64 进程、10 MB 单文件和 20 秒运行时间。内存上限可通过 `app.simulation.memory-mb` 在 16～512 MB 范围内配置，并纳入任务指纹。应用内用两个许可位限制同时执行数，超出返回 429；超时强制删除容器。正常退出和非零退出时先保留容器状态以读取 Docker `State.OOMKilled`，再删除容器；只有 Docker 确认 OOM 时才归为 `RESOURCE_LIMIT`。只有容器成功退出且日志与至少三个有效 AC 数据点存在，才标记 `SIMULATION_VERIFIED`。响应包含 ngspice 版本、测得截止频率、采样点及网表/日志/数据 SHA-256；工件暂存在本地 `target/simulation-runs/<runId>`，尚无数据库索引、自动清理或跨实例共享。同步接口不等同于 9.2 节规划的异步任务系统。

异步 RC AC 任务使用 Flyway V3 的 `simulation_task` 与 `simulation_outbox`。提交服务先解析和规范化网表，再按 `Idempotency-Key` 与请求 hash 判重；创建任务及 outbox 在一个事务。定时发布器等待 publisher confirm 后标记事件。独立 RabbitMQ 队列与死信队列承载仿真任务；消费者用 `SELECT ... FOR UPDATE` 仅在认领时锁定任务并写 `RUNNING`，释放锁后调用同步沙盒，最后在另一事务写 `COMPLETED` 或 `FAILED`。重复消息遇到非 `QUEUED` 状态直接忽略。工件 hash、ngspice 版本、采样数及测得截止频率写入任务行；完整 AC 数据仍保存在本地工件目录。当前消费者捕获执行异常后记录 `FAILED` 和稳定的 `failureCode`（Flyway V7）。沙盒 504 按保留日志区分 `TIMEOUT_ENGINE_COMPLETED`、`TIMEOUT_ENGINE_STARTED` 和 `TIMEOUT_NO_ENGINE_EVIDENCE`；其他 504 仍为 `TIMEOUT`。429 归为 `CAPACITY_LIMIT`、503 归为 `ENVIRONMENT_UNAVAILABLE`、Docker 确认 OOM 的 507 归为 `RESOURCE_LIMIT`、502 归为 `EXECUTION_FAILED`，其他异常单独分类；没有自动重试业务失败。消息处理自身连续失败按现有 RabbitMQ 三次重试后进入 `circuit.simulation.dead`。定时恢复器将运行超过两分钟仍为 `RUNNING` 的任务标记 `FAILED/WORKER_RECOVERY_EXPIRED`，避免永久悬挂；它不自动重跑，也不代替容器退出后的工件清理。多实例发布器仍需 outbox 原子认领。

`GET /api/v1/simulation-tasks/{id}/analysis` 是当前受限分析入口。只有 `COMPLETED` 且保存了 ngspice 截止频率的任务可分析；目标频率必须为正。服务从任务快照重新解析 RC 结构，计算理论值、仿真值与目标相对误差，并返回任务的执行版本和工件摘要。若已发布 `rc-low-pass-governed` 页面包含有来源的已接受结论，且 R/C 与电路一致、知识截止频率与 ngspice 相差不超过 5%，返回 `MATCHED_RC_VALUES`；否则只按旧 `rc-low-pass` 页面主题返回 `PAGE_TOPIC_ONLY` 或说明证据缺口。该接口是固定指标分析，不是通用 LLM Agent 回答；条件维度目前仅覆盖 RC 值，未覆盖温度、器件型号等。

`SimulationEvidenceService` 统一校验已完成任务的本地工件。`GET /api/v1/simulation-tasks/{id}/evidence` 返回实际执行的网表和 AC 频率/增益采样点；读取前检查网表、ngspice 日志、波形文件 SHA-256 与数据库记录一致，且解析出的采样点数等于任务记录。缺失、篡改或不完整工件返回 409。固定指标分析也经过同一校验，因此数据库 `COMPLETED` 状态本身不足以继续声称仿真已验证。工件仍为单机目录，跨实例共享和长期归档尚未实现。

实验批次查询也调用 `SimulationEvidenceService` 校验每个已完成子任务。若本地工件缺失或摘要不一致，子项显示 `EVIDENCE_UNAVAILABLE`，计入批次失败数，测量值和目标误差置空，最优组合排序排除该项。数据库中的仿真任务状态仍保留原始 `COMPLETED` 记录，便于排查工件丢失；批次结果表示当前可验证的结果，不会自动重跑共享任务。

`POST /api/v1/rc-analysis` 把受支持的问题、RC 网表或设计描述和目标频率编排为一次异步分析。控制器先做输入二选一及有限意图校验，调用 `CircuitService` 转换为规范网表，再通过 `SimulationTaskService.create` 复用指纹、幂等请求和事务 Outbox。返回 202 与任务 ID。`GET /api/v1/rc-analysis/{id}?targetCutoffHz=...` 在任务完成后调用上述固定指标分析；未完成时 `analysis=null`，失败时只返回失败码。目标频率没有持久化在仿真任务中，由查询请求提供；同一仿真证据可按不同目标复核，`Idempotency-Key` 只对网表输入判重。这里没有模型调用或开放式工具选择。

目标 API 分别接收自然语言设计需求、粘贴/上传的 SPICE 文本，以及后续的电路图片。三种适配器仅负责提取候选电路和转换记录，统一交给 Circuit IR 服务。分析请求引用已确认的 IR 快照并附自然语言问题，返回请求 ID；查询接口返回阶段状态、结构校验结果、可用证据与最终回答。追问引用同一快照和先前请求；参数扫描引用同一快照并显式覆盖参数，避免对话上下文悄悄修改电路。具体路径、字段与状态码在实施阶段定稿；现有 `/validation-tasks` 仍仅表示基础预检。

Circuit IR 使用有版本的结构化 Schema，区分元件实例 ID、类型与引脚、节点 ID、连接、参数数值与单位、电源、模型引用、分析配置及输入来源。拓扑使用“元件引脚 → 节点”表示，不能只记录元件列表；参数保留原始表达和归一化数值，模型文件保留可校验的内容版本。IR 快照不可变，修正连接或参数创建新版本。解析器支持明确列出的 SPICE 子集和分析指令；未支持的语法、外部模型或歧义连接返回诊断，不静默丢弃。`.cir`、`.sp`、`.net` 只作为文本导入入口，内容仍须解析；软件专有 `.sch`/`.sche` 不按 SPICE 处理。

自然语言入口只从受支持模板中选择电路，提取目标和约束，用确定性计算补充可推导参数，再生成候选 IR；LLM 的结构化输出必须经过 Schema 与电路规则校验，欠定输入等待用户补充。图片入口在 V3 将元件与标注识别、导线/节点恢复分开处理，保存每个不确定项及置信信息；用户确认或修正拓扑后才生成已确认 IR。任何入口都由同一网表生成器从已确认 IR 产生 SPICE，并再次校验和保存生成器版本。V1 不建立前端，文件导入与确认通过 API 完成。

下一阶段服务层将补充完整的引脚、节点、电源/地、参数范围和模型依赖检查；当前解析器仅检查支持的器件/指令、数值、重复名称、地节点与 AC 源，尚不能可靠识别悬空节点。静态结构规则不能替代 ngspice 语法或运行检查。Agent 根据问题提出受控工具调用，契约层按 IR 和分析目标校验参数与权限；工具选择与参数写入审计。仿真请求进入 9.2 节的执行/复用流程，worker 运行 ngspice 并保存网表、环境版本、日志、关键数值和波形工件摘要。回答服务从已发布 Wiki 页面检索证据，按 IR 中的电路条件筛选结论，再结合对应仿真证据生成解释；引用、结论状态、工具调用与执行 ID 可追溯。模型回答不负责决定仿真是否成功，只有执行证据可将其标为已验证。

当前 MVP 演示使用可复现的 RC 电路，覆盖 SPICE 导入、有限自然语言生成、IR/网表校验、AC 仿真、人工整理的来源结论、相同输入复用与单电阻少量候选值扫描。已有 API 脚本核对预检、仿真执行次数、批次结果和知识条件匹配；通用 Agent 问答及图片输入尚未实现。

### 9.1 Wiki 增量治理与证据链

当前有限实现使用 Flyway V6 的 `wiki_rc_claim`，接入已有 Wiki 来源、引用和不可变页面版本。调用方提交结构化 RC 结论，来源摘录必须精确包含 `R=<数值> ohm; C=<数值> F; cutoff=<数值> Hz` 并与请求数值一致。同 R/C 条件且同截止频率标记 `DUPLICATE`，同条件异值标记 `CONFLICT`，不同条件标记 `ACCEPTED`；重复和冲突保留来源及关联结论，不更新页面。新接受结论只为 `rc-low-pass-governed` 追加草稿和引用，不自动发布。发布指针仍由原 Wiki API 控制。分析时除检查已发布正文与引用，还核对结论引入的页面版本属于同一主题页且版本号不晚于当前发布版本；未发布的草稿结论不能用于肯定回答。分类目前只处理人工整理好的 RC 数值结论；不运行 LLM 抽取、全量知识编译、反向引用更新或 Token 对照。固定样本和边界见 `docs/experiments/WIKI_RC_GOVERNANCE.md`。

引入来源不可变版本、结论、条件、结论到来源片段的证据关联、页面关系及更新作业。来源版本记录内容 hash、文档定位与导入批次；结论记录规范化主体、属性、值与单位、条件维度、状态（待核验/已确认/冲突）和证据。页面版本仍不可变；新版本只替换发布指针，旧证据可回溯。模型抽取结果先作为候选，人工核验或明确规则通过后才能成为可信结论。

导入流程为：解析来源版本 → 抽取领域实体与候选结论 → 用实体别名、属性、单位归一化和条件维度关联已有结论 → 检测重复、补充与真正冲突 → 生成人工核验项 → 计算受影响页面集合 → 重建页面、正反向引用及检索索引。比较数值结论前必须统一单位并检查电路拓扑、器件型号、工作点、温度、分析类型等条件；条件缺失记为未知，不自动判一致或冲突。受影响集合由实体页面、引用该结论的页面及反向引用闭包确定；更新作业可重试且按来源版本和目标页面版本幂等。页面发布与关系写入同一数据库事务；索引更新使用 outbox 异步执行，并记录索引版本/滞后状态。

回答服务检索已发布页面与结论证据，执行条件匹配，输出结论状态、来源版本及定位。条件不匹配的结论不得用于肯定回答；条件未知时明确说明。仿真证据单独关联 ngspice 执行 ID、输入指纹、分析类型和工件摘要；只有实际 ngspice 运行成功且证据对应当前电路，才可标记 `SIMULATION_VERIFIED`。人工资料、模型推断和预检结果使用不同证据类型。

### 9.2 仿真执行与指纹

当前 RC AC 任务已实现有限指纹复用：Flyway V4 给 `simulation_task.fingerprint` 加唯一索引，并以 `simulation_request` 保存每次请求键、规范化请求 hash 与共享任务 ID。指纹由规范化网表、固定算法标识、Docker 镜像内容 ID 和沙盒资源/超时配置做 SHA-256；当前不支持外部模型文件或随机分析。提交事务中若找到同指纹 `QUEUED/RUNNING` 任务，只写请求关联；若找到 `COMPLETED` 任务，先核对本地网表、日志和 AC 数据 SHA-256，再关联。证据缺失或历史失败任务残留指纹时释放旧指纹并新建执行；失败或超时恢复时也清空指纹。唯一索引裁决并发首次创建，竞争失败后重新读取共享任务，不返回 `FAILED` 作为复用结果。相同键重放仍按请求 hash 判定，和跨键共享分开处理。共享任务当前返回同一个任务 ID；请求关联表保留各次提交。复用限于同一实例可读的本地工件，不保证跨实例可用。

后续若扩展到外部模型或随机分析，指纹还需包含模型文件内容 hash、随机种子及相关运行配置。不同入口只有在生成的实际仿真输入及环境满足同一规范化规则时才可复用；不能凭自然语言、图片相似度或格式相近的网表判同。规范化算法变更时提升版本，避免跨版本误命中。

持久化层区分 `simulation_execution`（一次物理执行，指纹和环境快照）、`simulation_request`（一次用户/Agent 请求到执行的关联）及结果证据。对可复用指纹设置数据库唯一的活动执行约束，事务内竞争创建或关联，只有首次创建者写 outbox；已完成执行须校验证据状态与版本后复用。失败/取消不作为命中结果，按明确重试策略新建执行轮次。消费者按执行 ID 幂等认领；长耗时运行不能持有数据库行锁，认领与最终写回分开事务，使用租约/心跳和终态条件更新处理重复投递与 worker 崩溃。大工件存对象存储引用，数据库保留摘要及元数据。

### 9.3 工具契约

`tool_definition` 保存工具标识、不可变契约版本、输入 JSON Schema 或等价的受控字段规则、执行器标识、输出结构及启用状态；`tool_execution` 保存契约版本、验证后的输入快照、执行器版本、状态和证据关联。控制器只处理 HTTP 映射，服务层按契约做类型/单位/范围校验与分发。执行器由 Spring 管理的实现注册表按标识选择，未知执行器或不兼容版本直接拒绝；不允许运行注册数据中的脚本或任意类名。契约发布前检查执行器存在且输出满足结构，版本一经使用不可原地修改。

工具输入引用已确认的 IR 版本，并声明可执行的分析类型及所需电路条件。SPICE 导入、自然语言生成和图片转换不各自实现工具校验；统一执行服务从 IR 生成执行输入，预校验失败不创建仿真任务。工具输出保留 IR 版本、网表/执行器版本与证据类型，供追问和报告核对。

### 9.4 参数扫描

当前有限实现使用 Flyway V5 的 `experiment_batch`、`experiment_item` 和 V8 新增的可空电容字段。原有单电阻候选值请求继续可用；同时提供电容元件名与 SI 候选值时，按电阻外层、电容内层生成 R × C 笛卡尔积。先校验候选值为不同正数、总组合数 2～12、并发上限 1～2，再从同一 RC IR 逐组派生不可变网表快照与子项。未指定电容扫描的旧子项保留 `capacitanceFarad=null`。调度器以 `SELECT ... FOR UPDATE` 锁批次行，在可用槽位内调用已有仿真任务服务；该锁仅用于同批次调度与取消互斥，RabbitMQ 发布仍由 outbox 在事务外完成。查询时从子任务的真实 ngspice 结果计算目标误差并排序；取消只停止后续派发，已派发任务继续运行。完成批次记录完成时间并退出轮询。单参数固定实验见 `docs/experiments/PARAMETER_SCAN.md`。

后续扩展可加入范围/步长生成、超过 R/C 的通用参数组合、持久化汇总计数和公平调度策略。当前取消不会中断已派发执行，避免影响共享任务；查询按子项状态汇总，失败项透传仿真任务的 `failureCode`，不产生目标误差或最优推荐。跨实例调度和批次配额尚未验证。

扫描基于一个已确认的 IR 版本，对指定元件参数逐组创建派生快照，不修改原版；每组再由同一网表生成器生成执行输入和指纹。目标筛选只比较同一分析配置下的有效指标。

### 9.5 可重复实验

固定资料集、人工标注知识对和问答集，分别运行全量/增量编译及普通/条件约束检索；记录页面更新准确率、Precision/Recall、耗时和模型 Token。固定仿真输入及多轮 Agent 对话，比较无去重/指纹去重的物理执行次数、错误复用数、计算耗时。固定新工具与参数组合，记录接入改动/耗时和逐次/批量提交的人工操作次数、总耗时。保存数据集、环境版本、运行脚本和原始记录；简历及文档只使用实测数字。

增加同一 RC 电路的模板生成与 SPICE 导入对照，核对 IR 拓扑、参数、生成网表和仿真指标；使用错误引脚、悬空节点、非法数值和未支持 SPICE 指令检验诊断。图片阶段使用人工标注元件/连接的数据集，分别衡量识别准确率、确认前后可仿真转换率和人工录入耗时，不能用元件识别率替代拓扑正确率。
