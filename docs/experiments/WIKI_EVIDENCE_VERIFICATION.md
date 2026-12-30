# Wiki 来源、增量页面和条件使用验证

2026-12-30，在本地 MySQL 与 HTTP API 上运行 `scripts/verify_wiki_evidence.ps1 -BaseUrl http://localhost:8089 -NewResistanceOhm 22453`。实验环境已有发布的 `rc-low-pass-governed` 第 3 版，其中含 R=10321 Ω、C=15.9 nF 的来源结论。脚本依赖该预置版本；在新数据库复现时需先注册并发布对应来源与页面。

对新 R/C 条件依次导入基准、同值、异值三个带原文摘录的来源，接口分别返回 `ACCEPTED`、`DUPLICATE`、`CONFLICT`，页面版本数只增加 1。脚本随后对 R=10321 Ω 和 R=10322 Ω 分别提交真实 ngspice 任务并读取分析：前者返回 `MATCHED_RC_VALUES` 和已发布页面版本 3、来源 SHA-256；后者返回 `PAGE_TOPIC_ONLY`，不会把相邻电阻条件当成同一结论。

这验证的是受限 RC 结构化结论的来源关联、页面增量版本和条件过滤。未验证 LLM 自动抽取、通用实体关联、完整 Wiki 编译或自然语言 Agent 回答。当前单主题页有 20 条引用上限；固定数据库反复导入新条件会到达上限。
