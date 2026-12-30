# Docker 沙盒超时终止验证

2026-12-30，另启应用实例于 8090，配置 `--app.simulation.timeout-seconds=1 --app.simulation.work-root=target/timeout-probe`，使用同一 `circuit-ngspice:local` 镜像。运行 `scripts/verify_sandbox_timeout.ps1 -TimeoutUrl http://localhost:8090 -NormalUrl http://localhost:8089`。请求为合法 RC 网表，AC 扫描设为每十倍频 1000 点、1 Hz 到 100 MHz；此配置用于稳定触发缩短后的运行时限。

20 轮请求均返回 HTTP 504；每轮请求结束后 `docker ps` 未发现遗留的 `circuit-sim-` 容器。随后用常规配置的 8089 实例执行正常 RC 仿真，得到 `SIMULATION_VERIFIED` 和 ngspice 工件。这支持“测试配置下 20/20 超时请求结束且未阻断下一次正常仿真”。测试实例结束后已停止。

此处的 1 秒时限可能覆盖 Docker 启动及 ngspice 执行全过程，不能单独证明 20 次都在 ngspice 已开始计算后超时，也不能证明内存超限、逃逸攻击或多租户隔离。原简历若使用“20 轮异常任务 100% 终止”，应同时限定测试配置和判定口径。
