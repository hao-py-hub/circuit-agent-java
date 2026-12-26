# 模拟电路 Agent · Java 后端

本项目采用 [MIT License](LICENSE) 开源。

Spring Boot 初始骨架，基于旧版 Python 项目的业务场景逐步迁移。目前提供异步任务接口与 RabbitMQ 消费流程；**尚未接入 ngspice，任务完成不代表电路验证通过**。LangChain4j 模型客户端仅配置接入点，尚未开放 Agent 接口。Redis 依赖已加入，尚无缓存业务。

## 环境

- JDK 21 或更高版本
- Maven 3.9+
- Docker Compose

## 启动

```bash
docker compose up -d
mvn spring-boot:run
```

默认本地数据库账户为 `root/localdev`，仅供本地开发。生产部署需配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 等环境变量。配置 `LLM_API_KEY` 后可构建 LangChain4j 模型客户端；`LLM_BASE_URL` 和 `LLM_MODEL` 可覆盖默认值。

## 接口

```bash
curl -X POST http://localhost:8080/api/v1/validation-tasks -H 'Content-Type: application/json' -d '{"netlist":"example"}'
curl http://localhost:8080/api/v1/validation-tasks/<task-id>
```

下一阶段：接入受限 ngspice Worker、持久化任务状态机与失败处理、Redis 限流和 Agent 工具注册。
