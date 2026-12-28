# 模拟电路 Agent · Java 后端

本项目采用 [MIT License](LICENSE) 开源。产品需求见 [docs/PRD.md](docs/PRD.md)，技术设计见 [docs/TECHNICAL_DESIGN.md](docs/TECHNICAL_DESIGN.md)，开发约定见 [AGENTS.md](AGENTS.md)。

Spring Boot 后端骨架，基于旧版 Python 项目的业务场景逐步迁移。知识产品方向为 LLM Wiki：从有来源的电路知识生成可追溯、可版本化主题页面，并在问答时检索这些页面。持久层使用 MyBatis-Plus 与 Flyway，异步任务采用数据库幂等键和事务 outbox。

原有异步验证 Worker 只检查网表是否包含 `.end`，其 `COMPLETED` **仍仅代表基础预检通过**。另有受限 RC 低通 AC 同步仿真接口，可在 Docker 沙盒中运行真实 ngspice。LangChain4j 只配置模型客户端，尚未开放 Agent 接口。Redis 依赖已加入，尚无缓存业务。
受限 RC AC 仿真另有持久化异步任务接口，通过 outbox 和 RabbitMQ 调用同一沙盒。`COMPLETED` 仅在 ngspice 产生有效 AC 数据后写入；任务行保存运行版本、指标及工件摘要。

已增加受限 Circuit IR 入口：可粘贴或导入 UTF-8 SPICE 网表，也可用带明确电阻、截止频率的描述生成 RC 低通。当前只解析 R、C、AC 电压源与 `.ac dec`；这些入口返回的截止频率由公式计算，`verification` 为 `CALCULATED_NOT_SIMULATED`。仿真接口在真实 ngspice 成功且有 AC 数据时才返回 `SIMULATION_VERIFIED`。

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

沙盒容器禁用网络、只读根文件系统和 Linux capabilities，并限制 CPU、内存、进程数、输出文件大小及 20 秒运行时间；应用内同时最多运行两个。每次运行的网表、日志和 AC 数据保存在 `target/simulation-runs/<runId>/`，目前没有持久化数据库记录或自动清理策略。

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
GET  /api/v1/simulation-tasks/{id}         查询 QUEUED/RUNNING/COMPLETED/FAILED 及结果证据
GET  /api/v1/simulation-tasks/{id}/analysis?targetCutoffHz=1000  查看 RC 截止频率对照及已发布 Wiki 引用
```

预校验固定样本及结果见 [docs/experiments/CIRCUIT_PREFLIGHT.md](docs/experiments/CIRCUIT_PREFLIGHT.md)。
真实沙盒仿真探针见 [docs/experiments/NGSPICE_SANDBOX.md](docs/experiments/NGSPICE_SANDBOX.md)。
当前分析接口只按 RC 页面主题关联知识，未检查结论适用条件；响应会明确标记 `PAGE_TOPIC_ONLY`。数值判断来自 ngspice 证据，不由 Wiki 页面推断。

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

下一阶段：处理异步 worker 崩溃后的运行中任务恢复，补充死信重放、Redis 限流和 Agent 工具注册。
