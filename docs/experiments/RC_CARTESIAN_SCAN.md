# 受限 R × C 参数扫描验证

2027-01-02，使用已有本地 MySQL、RabbitMQ、Docker ngspice 镜像，启动新 jar 于 8096。Flyway 日志显示 V8 `experiment capacitor scan` 成功迁移；未重建依赖容器或 ngspice 镜像。

向 `POST /api/v1/experiments` 提交固定 RC 网表，R1 候选值 `[9812,10073]` Ω、C1 候选值 `[1.47e-8,1.64e-8]` F、目标截止频率 1 kHz、批次并发上限 2。服务按 R 外层、C 内层创建 4 个子项：`(9812,14.7 nF)`、`(9812,16.4 nF)`、`(10073,14.7 nF)`、`(10073,16.4 nF)`。轮询结果为 4/4 `COMPLETED`、0 失败、4 个不同的真实 ngspice `runId`；观测活跃峰值为 2。最佳组合 R=9812 Ω、C=16.4 nF，测得截止频率约 989.40 Hz，距 1 kHz 目标约 1.06%。

请求体中的基准网表及字段：

```json
{"netlist":"* RC\nV1 IN 0 AC 1\nR1 IN OUT 10k\nC1 OUT 0 15.9n\n.ac dec 20 10 100k\n.end","resistorName":"R1","resistanceValuesOhm":[9812,10073],"capacitorName":"C1","capacitanceValuesFarad":[1.47e-8,1.64e-8],"targetCutoffHz":1000,"maxConcurrent":2}
```

另提交 4 个 R 候选值 × 4 个 C 候选值（16 组），接口返回 HTTP 422；未提供电容字段的旧单电阻请求仍返回 2 个子项，子项的 `capacitanceFarad` 为空。单元测试覆盖组合顺序、独立网表、重复候选值和总数上限。

该实验验证 2×2 功能与边界，不是两参数扫描的性能对照；此前 50 组逐次/批量耗时来自单电阻扫描，不能用于声称本功能的加速收益。重复提交固定参数可能按仿真指纹复用旧运行 ID。
