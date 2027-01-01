# 参数扫描失败汇总探针

2027-01-01，使用现有 MySQL、RabbitMQ 和 ngspice 镜像，启动新 jar 于 8093，设置 `--app.simulation.timeout-seconds=1 --app.simulation.work-root=target/scan-failure-probe`。提交一个 2 组电阻值、并发上限 1 的受限 RC AC 批次；AC 配置 `.ac dec 1000 1 100meg` 用于触发测试时限。轮询 `GET /api/v1/experiments/{id}` 至批次结束。

观察到批次 `status=COMPLETED` 表示**调度已结束**，不是全部仿真成功：`total=2`、`completed=0`、`failed=2`、`active=0`。两条子项均为 `FAILED/TIMEOUT`，`runId`、`cutoffHz` 和 `errorPercent` 均为空，`best=null`。测试应用已停止。

单元测试另覆盖一个成功、一个失败的混合批次：仅成功子项参与目标误差排序。1 秒时限可能包含 Docker 启动；本实验不证明 ngspice 已开始计算后超时，也不能推广为正常配置下的失败率。
