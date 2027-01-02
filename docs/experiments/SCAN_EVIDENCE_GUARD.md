# 参数扫描结果工件校验

2027-01-02，本地 MySQL、RabbitMQ、Docker ngspice 与临时应用端口 8101。使用 RC 低通网表，R1 候选为 9131 Ω、10731 Ω，C1=15.9 nF，`.ac dec 37 11 110000`，目标 1 kHz，并发上限 2。创建批次 `10a72dfe-d9a7-4bf5-b69d-bda42d9edbc4` 后，两个子项均完成，批次返回 `completed=2`、`failed=0`，最优项序号为 1。

临时将最优项的 `gain.dat` 移到同目录备用名，再查询同一批次：`completed=1`、`failed=1`，原最优项显示 `EVIDENCE_UNAVAILABLE`、`cutoffHz=null`，最优项改为序号 0。将文件恢复后再次查询，恢复为 `completed=2`、`failed=0`、最优项序号 1。临时应用已停止。

完整 `mvn test` 通过，包含工件缺失时不展示测量值、不参与排序的服务测试。此验证检查了单机工件丢失场景；没有测试跨实例共享或长期保留策略。
