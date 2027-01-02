# Docker 沙盒内存配额故障注入

2027-01-02，在本地 MySQL、RabbitMQ 和 `circuit-ngspice:local` 镜像上，以临时应用端口 8100 运行，参数为 `--app.simulation.memory-mb=16 --app.simulation.work-root=target/oom-probe`。默认值仍为 128 MB。Flyway 启动验证 8 个迁移通过；应用已停止。

输入为合法 RC 低通网表：V1=AC 1、R1=10 kΩ、C1=15.9 nF。先用 `.ac dec 1000 10 1meg` 测试，返回 HTTP 200、`SIMULATION_VERIFIED` 和 5001 个采样点。随后把 AC 频率范围设为 `1e-80` 至 `1e80`、每十倍频 1000 点；同步入口返回 HTTP 507。该状态只在 Docker inspect 显示该容器 `State.OOMKilled=true` 时由代码返回。

同一高负载网表走异步任务，任务 `2379b4a2-7a31-4e5f-ad4e-ab5b2b4a8ce3` 最终状态为 `FAILED`、`failureCode=RESOURCE_LIMIT`，`runId` 和截止频率均为空。之后提交普通 `.ac dec 100 10 100000` 网表，得到 `SIMULATION_VERIFIED` 和 401 个采样点。最后检查 `docker ps -a --filter name=circuit-sim-` 无残留容器。

本实验是一次 16 MB 内存故障注入，支持“Docker OOM 可分类、失败任务没有仿真结论、后续普通任务仍可执行”。它不测默认 128 MB 下的故障概率，也不代表 CPU、进程数、文件大小限制或多租户隔离均已验证。
