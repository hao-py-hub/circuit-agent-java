# Circuit IR 预校验固定样本实验

目标：确认受限解析器会拒绝明确不支持或格式错误的网表，避免其进入后续执行流程。该实验没有调用 ngspice，也没有测量资源节省。

样本见 `src/test/java/com/analog/circuit/circuit/CircuitPreflightExperiment.java`：3 个合法 RC 网表，10 个非法或超出支持范围的变体。非法样本覆盖缺少 `.end`、缺少 AC 指令、负值、短接元件、错误电压源类型、频率倒置、重复元件名、`.include`、`.end` 后续内容和零幅值。

运行命令（JDK 21+，在仓库根目录）：

```powershell
New-Item -ItemType Directory -Force target/ir-experiment | Out-Null
javac -d target/ir-experiment src/main/java/com/analog/circuit/circuit/CircuitIr.java src/main/java/com/analog/circuit/circuit/CircuitInputException.java src/main/java/com/analog/circuit/circuit/CircuitParser.java src/test/java/com/analog/circuit/circuit/CircuitPreflightExperiment.java
java -cp target/ir-experiment com.analog.circuit.circuit.CircuitPreflightExperiment
```

2026-12-28 在本地 JDK 25 执行输出：`validAccepted=3/3 invalidBlocked=10/10`。这只是固定样本的预校验结果；没有与旧实现的仿真耗时对照，也不能据此推断通用准确率。

同日使用工作区临时 Maven 3.9.9 运行完整 `mvn test`：6 项测试通过，0 项失败。此项验证覆盖 Java 编译及现有任务服务测试；尚未运行 MySQL、RabbitMQ 或 ngspice 集成测试。
