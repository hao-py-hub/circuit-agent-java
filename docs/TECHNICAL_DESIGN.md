# 技术设计：异步验证任务与可靠消息

版本：0.1  
状态：与当前实现对应（含 LLM Wiki 基础 API）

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
