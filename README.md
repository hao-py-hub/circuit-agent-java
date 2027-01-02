# 模拟电路 Agent · Java 后端

本项目采用 [MIT License](LICENSE) 开源。产品需求见 [docs/PRD.md](docs/PRD.md)，技术设计见 [docs/TECHNICAL_DESIGN.md](docs/TECHNICAL_DESIGN.md)，开发约定见 [AGENTS.md](AGENTS.md)。

这是一个无前端的模块化 Spring Boot 后端，当前用 **RC 低通电路**打通输入、解析、仿真、知识证据和参数探索。可导入受限 SPICE 网表，或用包含电阻和目标截止频率的描述生成电路；两种入口都转换为 Circuit IR。解析结果中的截止频率是公式计算值，标记为 `CALCULATED_NOT_SIMULATED`。

真实 AC 仿真由 Docker 中的 ngspice 执行。异步任务使用 MySQL、事务 outbox 和 RabbitMQ；只有产生有效 ngspice 数据才标记 `COMPLETED` 和 `SIMULATION_VERIFIED`。相同规范化输入可关联运行中任务，或在本地工件摘要校验通过后复用已完成结果。RC 参数扫描支持单电阻候选值，或受限 R × C 两参数组合；每批总数 2～12、最多 2 个并发子任务，提供状态、取消未派发项和目标误差排序。批次查询会复核已完成子任务的工件，缺失工件不参与最优结果排序。

知识部分保存来源、引用和 Wiki 页面版本；人工整理的 RC 结论按 R/C 条件识别重复与冲突，新条件仅生成待发布草稿。分析接口只在已发布结论的条件与真实仿真数据匹配时附上来源证据。LangChain4j 目前只配置客户端，尚无通用 Agent 问答；Redis 尚无业务读写。旧的 `/validation-tasks` 仅做 `.end` 基础预检，其 `COMPLETED` 不代表仿真完成。

## 环境

- JDK 21 或更高版本
- Maven 3.9+
- Docker Compose

项目规范和验证约定见 [AGENTS.md](AGENTS.md)。

## 启动

```bash
docker compose up -d
mvn spring-boot:run
```

使用沙盒仿真接口前先构建本地镜像：

```bash
docker build -t circuit-ngspice:local -f docker/ngspice/Dockerfile .
```

沙盒容器禁用网络、只读根文件系统和 Linux capabilities，并限制 CPU、内存、进程数、输出文件大小及 20 秒运行时间；内存默认 128 MB，可用 `app.simulation.memory-mb` 调整。Docker 确认 OOM 时任务失败码为 `RESOURCE_LIMIT`。应用内同时最多运行两个。每次运行的网表、日志和 AC 数据保存在 `target/simulation-runs/<runId>/`；异步任务在数据库保存状态和摘要，工件目前没有自动清理策略。

默认本地数据库账户为 `root/localdev`，仅供本地开发。生产部署需配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 等环境变量。配置 `LLM_API_KEY` 后可构建 LangChain4j 模型客户端；`LLM_BASE_URL` 和 `LLM_MODEL` 可覆盖默认值。

## 接口

```bash
curl -X POST http://localhost:8080/api/v1/validation-tasks -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-1' -d '{"netlist":"Example circuit\n.end"}'
curl http://localhost:8080/api/v1/validation-tasks/<task-id>
```

同一 `Idempotency-Key` 和相同请求体返回同一任务；相同键对应不同请求体返回 `409`。查询状态为 `QUEUED`、`COMPLETED` 或 `FAILED`。消息至少投递一次，Worker 按任务状态避免重复执行；消费连续失败三次后进入 `circuit.validation.dead`，等待排查和重放。

Circuit IR 入口（当前返回计算结果，不执行仿真）：

```text
POST /api/v1/circuits/imports/netlist       {"netlist":"* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 100 10 100k\n.end"}
POST /api/v1/circuits/imports/file          multipart/form-data，字段 file，扩展名 .cir/.sp/.net
POST /api/v1/circuits/designs/rc-low-pass   {"resistanceOhm":10000,"targetCutoffHz":1000}
POST /api/v1/circuits/designs/from-description {"description":"设计 RC 低通滤波器，电阻为 10kΩ，截止频率为 1kHz"}
POST /api/v1/circuits/simulations/rc-ac    {"netlist":"* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 20 10 100k\n.end"}
POST /api/v1/simulation-tasks              同上 JSON，并提供 Idempotency-Key 请求头；返回 202 和任务 ID
GET  /api/v1/simulation-tasks/{id}         查询 QUEUED/RUNNING/COMPLETED/FAILED；失败时返回 failureCode，成功时返回结果证据
GET  /api/v1/simulation-tasks/{id}/analysis?targetCutoffHz=1000  查看 RC 截止频率对照及已发布 Wiki 引用
GET  /api/v1/simulation-tasks/{id}/evidence  校验工件 SHA-256 后读取实际执行网表和 AC 采样点
POST /api/v1/rc-analysis                    受控 RC 分析：网表或设计描述二选一、截止频率问题和 targetCutoffHz，携带 Idempotency-Key；返回 202
GET  /api/v1/rc-analysis/{id}?targetCutoffHz=1000  查询任务；完成后返回 ngspice 指标与 Wiki 证据，未完成时 analysis 为 null
POST /api/v1/experiments                   {"netlist":"...","resistorName":"R1","resistanceValuesOhm":[9000,9500,10000,10500],"targetCutoffHz":1000,"maxConcurrent":2}
POST /api/v1/experiments                   两参数时另加 "capacitorName":"C1","capacitanceValuesFarad":[1.5e-8,2e-8]；R×C 总组合数不超过 12
GET  /api/v1/experiments/{id}              查看批次、子任务和目标误差排序
POST /api/v1/experiments/{id}/cancel       停止派发剩余组合
```

受控分析入口仅接受 RC 低通截止频率问题。例如提交 `{"netlist":"...","question":"截止频率是否满足目标？","targetCutoffHz":1000}` 并携带 `Idempotency-Key`，获得任务 ID 后查询 `/api/v1/rc-analysis/{id}?targetCutoffHz=1000`。任务完成后可通过 `/api/v1/simulation-tasks/{id}/evidence` 读取实际执行网表和波形采样点。尚无通用 Agent 对话或图片识别。

批次子项若显示 `EVIDENCE_UNAVAILABLE`，表示数据库曾记录完成，但本地工件当前无法通过摘要校验；此时该项不提供截止频率和目标误差，也不会成为 `best`。

预校验固定样本及结果见 [docs/experiments/CIRCUIT_PREFLIGHT.md](docs/experiments/CIRCUIT_PREFLIGHT.md)。
真实沙盒仿真探针见 [docs/experiments/NGSPICE_SANDBOX.md](docs/experiments/NGSPICE_SANDBOX.md)。
分析接口优先查找已发布且 R/C 条件匹配的治理结论，返回 `MATCHED_RC_VALUES`；条件不足时标记 `PAGE_TOPIC_ONLY`。数值判断来自 ngspice 证据，不由 Wiki 页面推断。

## LLM Wiki（基础知识底座）

当前支持文本来源登记、引用校验、页面草稿版本、发布和已发布版本查询。创建草稿时引用摘录必须能在来源原文及页面正文中找到；发布至少需要一条引用。当前草稿由调用方提交，尚未接入 LLM 自动归纳和检索问答。

```text
POST /api/v1/wiki/sources
POST /api/v1/wiki/pages
POST /api/v1/wiki/pages/{slug}/drafts
POST /api/v1/wiki/pages/{slug}/publish
GET  /api/v1/wiki/pages/{slug}
GET  /api/v1/wiki/pages/{slug}/versions
POST /api/v1/wiki/rc-claims
GET  /api/v1/wiki/rc-claims
```

RC 结论摘录目前只接受明确的 SI 格式，如 `R=10000 ohm; C=1.59e-8 F; cutoff=1001 Hz`。该治理入口不运行 LLM 自动抽取。

## 验证记录

可复现脚本位于 [`scripts/`](scripts/)。实验方法、结果和适用范围见 [知识证据](docs/experiments/WIKI_EVIDENCE_VERIFICATION.md)、[沙盒超时](docs/experiments/SANDBOX_TIMEOUT.md)、[沙盒内存限额](docs/experiments/SANDBOX_MEMORY_LIMIT.md)、[参数扫描对照](docs/experiments/SCAN_COMPARISON.md)、[R × C 扫描](docs/experiments/RC_CARTESIAN_SCAN.md)和[扫描工件校验](docs/experiments/SCAN_EVIDENCE_GUARD.md)。这些结果来自受限 RC 样本，不代表通用电路支持或线上负载表现。
