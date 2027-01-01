# 异步仿真失败分类探针

2027-01-01，在已有本地 MySQL、RabbitMQ 和 `circuit-ngspice:local` 镜像上，先运行 `mvn package`，再用新 jar 分别启动两个临时应用实例。未重建 Compose 容器或 ngspice 镜像。

1. 端口 8091 使用 `--app.simulation.timeout-seconds=1 --app.simulation.work-root=target/failure-code-probe`。启动日志确认 Flyway 从 V6 迁移到 V7。提交合法 RC 网表，AC 配置为 `.ac dec 1000 1 100meg`；异步任务最终返回 `FAILED`、`failureCode=TIMEOUT`、无 `runId`。相同幂等键与请求重放返回同一任务 ID；同键不同网表返回 HTTP 409。
2. 停止 8091 后，端口 8092 使用默认超时配置和独立工件目录。提交普通 `.ac dec 20 10 100k` RC 网表；任务返回 `COMPLETED`、`failureCode=null`、ngspice 截止频率约 1001.11 Hz、运行 ID 与输入摘要。随后停止 8092。

这验证了迁移、失败分类、幂等冲突和正常结果不会混淆。1 秒超时仍可能包含 Docker 启动时间；不能单凭本探针声称 ngspice 计算已开始后被终止，也未验证内存超限或业务失败自动重试。分类规则另由 `SimulationFailureCodeTest` 验证。

2027-01-01 补充观察：新版本在端口 8095 以同样 1 秒测试时限运行。对先前曾失败的相同规范化输入使用新幂等键，返回新建 `QUEUED` 任务，最终 `FAILED/TIMEOUT_ENGINE_COMPLETED`；日志包含 ngspice 完成标记。再次用另一新键提交得到不同的新任务 ID，说明失败任务没有作为指纹命中结果。测试应用已停止。`TIMEOUT_ENGINE_COMPLETED` 表示 Docker 命令在超时时尚未结束，但不能说 ngspice 计算本身被中断。
