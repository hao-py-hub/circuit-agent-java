# Docker 沙盒超时终止验证

2026-12-30，另启应用实例于 8090，配置 `--app.simulation.timeout-seconds=1 --app.simulation.work-root=target/timeout-probe`，使用同一 `circuit-ngspice:local` 镜像。运行 `scripts/verify_sandbox_timeout.ps1 -TimeoutUrl http://localhost:8090 -NormalUrl http://localhost:8089`。请求为合法 RC 网表，AC 扫描设为每十倍频 1000 点、1 Hz 到 100 MHz；此配置用于稳定触发缩短后的运行时限。

20 轮请求均返回 HTTP 504；每轮请求结束后 `docker ps` 未发现遗留的 `circuit-sim-` 容器。随后用常规配置的 8089 实例执行正常 RC 仿真，得到 `SIMULATION_VERIFIED` 和 ngspice 工件。这支持“测试配置下 20/20 超时请求结束且未阻断下一次正常仿真”。测试实例结束后已停止。

2027-01-01 复查该实验的 `target/timeout-probe` 工件：共有 21 个运行目录，其中 **20 份日志已经包含 `ngspice-39 done`**，另 1 份有开始分析的日志但未见完成标记。目录数量包含此前的单次探针，不能把 21 个目录直接对应为原脚本的 20 次请求。这个发现说明 504 可在 ngspice 已完成后、Docker 命令尚未收尾时出现；原 20 轮结果不能作为“20 次正在计算的任务被终止”的证据。

现已在新的超时异常中记录 `ENGINE_COMPLETED`、`ENGINE_STARTED` 或 `NO_ENGINE_EVIDENCE`，通过保留的 ngspice 日志判定。`ENGINE_STARTED` 只证明出现开始分析标记，不证明停止瞬间仍在计算；无日志时明确记为未知。内存超限、逃逸攻击或多租户隔离仍未验证。简历若使用“20 轮异常任务 100% 终止”，必须限定为 HTTP 超时返回且无残留容器，不能称 ngspice 计算 100% 被终止。
