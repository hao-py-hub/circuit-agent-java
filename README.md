# 模拟电路 Agent · Java 后端

本项目采用 [MIT License](LICENSE) 开源。产品需求见 [docs/PRD.md](docs/PRD.md)，技术设计见 [docs/TECHNICAL_DESIGN.md](docs/TECHNICAL_DESIGN.md)，开发约定见 [AGENTS.md](AGENTS.md)。

Spring Boot 后端骨架，基于旧版 Python 项目的业务场景逐步迁移。知识产品方向为 LLM Wiki：从有来源的电路知识生成可追溯、可版本化主题页面，并在问答时检索这些页面。持久层使用 MyBatis-Plus 与 Flyway，异步任务采用数据库幂等键和事务 outbox。

当前 Worker 只检查网表是否包含 `.end`，**尚未接入 ngspice，`COMPLETED` 仅代表基础预检通过**。LangChain4j 只配置模型客户端，尚未开放 Agent 接口。Redis 依赖已加入，尚无缓存业务。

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

默认本地数据库账户为 `root/localdev`，仅供本地开发。生产部署需配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 等环境变量。配置 `LLM_API_KEY` 后可构建 LangChain4j 模型客户端；`LLM_BASE_URL` 和 `LLM_MODEL` 可覆盖默认值。

## 接口

```bash
curl -X POST http://localhost:8080/api/v1/validation-tasks -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-1' -d '{"netlist":"Example circuit\n.end"}'
curl http://localhost:8080/api/v1/validation-tasks/<task-id>
```

同一 `Idempotency-Key` 和相同请求体返回同一任务；相同键对应不同请求体返回 `409`。查询状态为 `QUEUED`、`COMPLETED` 或 `FAILED`。消息至少投递一次，Worker 按任务状态避免重复执行；消费连续失败三次后进入 `circuit.validation.dead`，等待排查和重放。

## LLM Wiki（基础知识底座）

当前支持文本来源登记、引用校验、页面草稿版本、发布和已发布版本查询。创建草稿时引用摘录必须能在来源原文及页面正文中找到；发布至少需要一条引用。当前草稿由调用方提交，尚未接入 LLM 自动归纳和检索问答。

```text
POST /api/v1/wiki/sources
POST /api/v1/wiki/pages
POST /api/v1/wiki/pages/{slug}/drafts
POST /api/v1/wiki/pages/{slug}/publish
GET  /api/v1/wiki/pages/{slug}
GET  /api/v1/wiki/pages/{slug}/versions
```

下一阶段：接入受限 ngspice Worker、死信重放操作、Redis 限流和 Agent 工具注册。
