# 模拟电路 Agent Java 后端 PRD

版本：0.2（基础设施、异步任务与 Wiki 知识底座）  
日期：2026-12-26  
状态：MVP 开发中

## 1. 背景与目标

旧版 Python 项目提供模拟电路教学问答、RAG、电路设计与 ngspice 验证。Java 版本以 Spring Boot 重建后端主链路，并将知识产品方向调整为 LLM Wiki：由来源文档持续整理出带引用、可追溯、可版本化的主题 Wiki 页面，再通过检索为回答提供上下文。重点展示可维护 API、事务边界、异步任务、幂等、消息可靠性和 AI 工具治理。

本阶段交付可启动的模块化单体和可靠任务骨架。LangChain4j 是后续模型/Agent 接入层；MyBatis-Plus 是持久层；RabbitMQ 承担异步分发；Redis 只在明确的限流或协调需求落地后启用。

## 2. 用户与场景

- 学习者提交结构化电路网表，得到任务 ID，并查询校验进度和结果。
- 后端可靠保存请求并异步处理；客户端重试不能重复创建任务。
- 运维/开发人员能从任务状态、消息确认和死信中定位失败。

## 3. 本阶段范围

### 包含
- `POST /api/v1/validation-tasks` 接收网表和 `Idempotency-Key`。
- `GET /api/v1/validation-tasks/{id}` 返回状态、结果和时间戳。
- 同 key 同请求返回既有任务；同 key 不同请求返回 409。
- MyBatis-Plus 持久化，Flyway 管理 schema。
- 任务与 outbox 事件同事务提交；发布器等待 RabbitMQ publisher confirm 后标记事件。
- RabbitMQ 消费失败有限重试并进入死信队列；重复消息不重复推进已完成任务。
- 当前 worker 仅做网表 `.end` 基础预检。
- `POST /api/v1/wiki/sources` 登记带类型、定位信息、原文和 SHA-256 的文本来源。
- `POST /api/v1/wiki/pages` 创建主题页第一版草稿；`POST /pages/{slug}/drafts` 创建后续版本。
- Wiki 页发布前至少需要一条有效引用；引用摘录必须同时出现在页面正文和登记来源原文中。
- `POST /pages/{slug}/publish` 发布最新草稿；`GET /pages/{slug}` 只返回已发布版本；`GET /pages/{slug}/versions` 返回版本历史。
- 新版本发布不覆盖历史内容；已发布版本继续可读，直至新版本发布。

### 不包含
- 真实 ngspice 执行、波形解析和电路正确性证明。
- 当前不做自动 LLM 归纳/生成、来源变更增量更新、检索问答；也不做登录、租户/RBAC、文件上传、前端和 Agent 工具执行。
- Redis 缓存或限流业务、分布式微服务拆分、死信管理 UI。

## 4. 业务规则

1. `Idempotency-Key` 必填，长度 1–128；网表不能为空且最多 100,000 字符。
2. 以请求体 SHA-256 判定幂等请求是否相同；数据库唯一索引负责并发竞争的最终裁决。
3. 新任务和 outbox 记录必须原子提交。发布失败保留 outbox 待重试。
4. 消息至少投递一次；业务消费者按持久化任务状态防止重复处理。
5. 状态仅按 `QUEUED → RUNNING → COMPLETED/FAILED` 前进。
6. `COMPLETED` 当前仅表示基础预检通过，不能表述为仿真成功或电路验证通过。
7. 消费连续失败最多重试 3 次，再进入 `circuit.validation.dead`。

## 5. API 契约

### 创建任务
`POST /api/v1/validation-tasks`，请求头 `Idempotency-Key`，JSON `{ "netlist": "..." }`。新任务返回 202；重复同请求返回同一任务；复用 key 但请求体不同返回 409；字段非法返回 400。

### 查询任务
`GET /api/v1/validation-tasks/{uuid}`。存在时返回任务 DTO；不存在返回 404。

响应字段：`id`、`status`、`result`、`createdAt`、`updatedAt`。

### LLM Wiki API
- `POST /api/v1/wiki/sources`：登记文本来源，最多 1,000,000 字符；返回来源 ID 和内容 hash。
- `POST /api/v1/wiki/pages`：创建 slug、标题、正文和引用的 v1 草稿。
- `POST /api/v1/wiki/pages/{slug}/drafts`：为主题页新增一个不可变草稿版本。
- `POST /api/v1/wiki/pages/{slug}/publish`：校验引用后发布最新草稿。
- `GET /api/v1/wiki/pages/{slug}`：读取当前已发布版本及其引用；未发布页面返回 404。
- `GET /api/v1/wiki/pages/{slug}/versions`：读取版本历史及状态。

引用由 `sourceId` 和 `quote` 构成。发布校验要求 quote 非空且为来源原文与页面正文中的精确子串；每版本最多 20 条引用，每条摘录最多 4,000 字符。

## 6. 验收标准

- `mvn test` 通过，覆盖幂等重放、key 冲突和重复消费。
- Compose 中 MySQL、RabbitMQ、Redis 健康；应用启动时 Flyway 成功迁移。
- 通过真实 API 验证新建、相同 key 重放、冲突、异步成功和异步失败。
- RabbitMQ 管理界面可观察正常队列及死信队列。
- 日志、README 和 API 响应不把基础预检说成真实 SPICE 结果。
- Wiki API 能创建来源和两个页面版本，发布后查询到正确版本和引用；伪造来源摘录返回 422。

## 7. 后续迭代

1. ngspice 隔离 Worker：资源/时限限制、输入安全、运行证据和错误分类。
2. 死信检查与受控重放接口、任务审计和指标。
3. Redis 分布式限流及租户配额。
4. LangChain4j 受控工具注册、工具参数验证、推理步数预算与审计。
5. 为 Wiki 草稿接入 LangChain4j 生成器，并记录模型与提示词版本；来源变更触发增量更新、冲突检查与检索评测。
