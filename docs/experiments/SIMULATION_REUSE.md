# RC AC 仿真指纹复用探针

2026-12-30 使用本地 MySQL 8.4、RabbitMQ、Docker Engine 29.3.1 和 `circuit-ngspice:local` 运行真实 API。

输入为 RC 低通网表：`V1 IN 0 AC 1`、`R1 IN OUT 10k`、`C1 OUT 0 15.9n`、`.ac dec 20 10 100k`、`.end`。三个不同 `Idempotency-Key` 请求得到同一任务 ID；首个请求完成后为 `COMPLETED`，81 个 AC 采样点，截止频率约 1001.1095 Hz。把电阻改为 20 kΩ 后得到不同任务 ID。

MySQL 核对该共享任务：`simulation_request` 有 3 条关联，`simulation_outbox` 有 1 条记录，说明这三个请求只发布一次物理执行任务。

证据失效探针：暂时移走原任务工件目录中的 `gain.dat`，以新键提交相同网表，得到新的任务 ID；随后恢复原文件。这验证完成结果复用会核对工件，不把缺失 AC 数据的旧结果返回给新请求。

该固定样本中，同一输入的三个请求对应一次实际执行；这是请求/执行计数，不是普遍的性能收益。尚未做多实例共享、随机分析、模型版本和大规模并发基准。

可重复运行 `scripts/measure_simulation_reuse.ps1 -BaseUrl http://localhost:8080 -RepeatCount 10`。脚本随机选一个此前未执行的电阻值，使用不同幂等键提交 10 次相同网表，等待共享任务完成，再提交电阻变化的网表；输出请求数、独立任务数、运行 ID 和参数变化是否创建新任务。若随机电路已有历史结果，脚本拒绝本次测量，需重新运行。运行前需启动 MySQL、RabbitMQ、应用及 ngspice 镜像。

本地一次运行得到 `identicalRequests=10`、`identicalTaskCount=1`、`identicalNgspiceRunCount=1`；变更电阻后创建新任务。固定样本中，相比“每个请求各运行一次”的对照定义，9 个重复请求没有再次触发物理仿真。这个计数不能推断真实用户流量下的去重率。
