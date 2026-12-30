# 四项 MVP 量化实验

2026-12-30，在本地已有 MySQL、RabbitMQ、Docker ngspice 和应用 HTTP API（8089）上运行 `scripts/measure_resume_metrics.ps1 -BaseUrl http://localhost:8089 -Seed 481237`；另用 `CircuitParserMetricExperiment` 的固定样本直接运行解析器。这里的数字是受限 RC 低通样本结果，不是生产流量或通用电路能力。

| 模块 | 样本与口径 | 本次结果 |
| --- | --- | --- |
| 知识治理 | 先导入 5 条不同 R/C 条件的基准结论，再对每条分别导入同条件同值、同条件异值的来源摘录。按人工预设标签比较 `DUPLICATE`/`CONFLICT`，准确率=正确分类数/10。 | 10/10 分类正确，其中 5 条标记冲突。 |
| 电路解析 | 20 条合法 RC 网表变化、20 条格式错误或不支持的网表变化；合法解析率和非法拦截率分别计数。 | 合法 20/20，非法 20/20。 |
| 仿真沙盒 | 10 条含不支持指令或表达式的网表调用真实仿真 HTTP 入口；拦截率=返回 422 数/10。 | 10/10 在进入 ngspice 前被拦截。 |
| 参数扫描 | API 上限每批 12 组，因此把 50 个不同电阻值分成 5 批，每批 10 组、并发上限 2；五批串行提交、轮询完成。命中指 ngspice 截止频率距 1 kHz 不超过 5%。 | 50/50 完成，20/50 命中（40%）；从首批提交到末批完成 69.28 秒。 |

解析器独立运行命令：

```powershell
New-Item -ItemType Directory -Force target/ir-metric | Out-Null
javac -d target/ir-metric src/main/java/com/analog/circuit/circuit/CircuitIr.java src/main/java/com/analog/circuit/circuit/CircuitInputException.java src/main/java/com/analog/circuit/circuit/CircuitParser.java src/test/java/com/analog/circuit/circuit/CircuitParserMetricExperiment.java
java -cp target/ir-metric com.analog.circuit.circuit.CircuitParserMetricExperiment
```

本次 `mvn test` 通过。知识实验只比较已结构化、具有明确 R/C 条件和 SI 单位的摘录，不衡量 LLM 抽取或跨型号冲突判断。沙盒数字测的是入口预校验，**不代表**容器已通过资源超限或超时攻击测试。50 组扫描耗时包含 API、排队、轮询和可能的指纹复用；没有同样负载的逐次提交对照，不能推导加速比例。命中率由刻意选在约 8.5～11.5 kΩ 的候选值分布决定，不代表参数推荐算法性能。知识治理页当前最多保留 20 条引用，重复运行整套脚本前需使用干净的实验数据库或独立实验环境。

后续补充了独立对照：[Wiki 证据与条件过滤](WIKI_EVIDENCE_VERIFICATION.md)、[20 轮缩短时限的沙盒终止](SANDBOX_TIMEOUT.md)、[50 组逐次与批量提交](SCAN_COMPARISON.md)。这些实验的样本和口径各不相同，不应把本页 69.28 秒样本直接与逐次提交的 110.06 秒拼成对照。
