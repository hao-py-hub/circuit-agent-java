# RC 低通 Docker 沙盒仿真探针

环境：2026-12-28，本地 Docker Engine 29.3.1；`docker/ngspice/Dockerfile` 构建的 `circuit-ngspice:local`，容器内 ngspice-39。旧 Python 项目 `../pythonProject8` 使用 `NGSPICE_EXECUTABLE` 指向 Windows `ngspice_con.exe`，以批处理模式在临时目录运行。Java 版选择 Docker 隔离执行，不沿用 Python 的 mock 回退。

操作：运行 `docker build -t circuit-ngspice:local -f docker/ngspice/Dockerfile .`，启动本项目依赖和应用，调用 `POST /api/v1/circuits/simulations/rc-ac`：

```json
{"netlist":"* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 20 10 100k\n.end"}
```

实测响应：`verification=SIMULATION_VERIFIED`，81 个 AC 采样点，`simulatedCutoffHz=1001.10953699828`。`target/simulation-runs/<runId>/` 保存生成的网表、ngspice 日志和 AC 数据，响应返回各文件 SHA-256。将电阻改为 `-10` 时接口返回 422，未创建运行中的容器。该结果验证了一个固定 RC 电路的真实执行与错误输入拦截；尚未测量大批量吞吐、超时率或异步调度收益。

异步任务探针：同一网表提交 `POST /api/v1/simulation-tasks`，轮询 `GET /api/v1/simulation-tasks/{id}` 得到 `COMPLETED`、81 个采样点及 `cutoffHz=1001.10953699828`。同一 `Idempotency-Key` 与相同输入返回同一 ID；同键不同输入返回 409。此探针同时使用 MySQL、Flyway V3、RabbitMQ 和 Docker；尚未覆盖 worker 崩溃恢复。
