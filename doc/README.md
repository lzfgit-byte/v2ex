# doc 目录索引

本目录是 V2EX Native 的工程文档；面向用户的功能清单与机制说明在主 [README](../README.md)。

| 文档 | 内容 |
|---|---|
| [design.md](design.md) | 架构分层、数据流、关键技术决策（抓取解析、会话与 Cookie、代理、渲染、测试） |
| [ui.md](ui.md) | UI 设计文档：设计令牌（颜色/字号/尺寸）与各页面规格（首页、板块、详情、发帖） |
| [changelog.md](changelog.md) | 每次修改的日志（新在上）：提交哈希、日期、主题、变更要点 |
| [rules.md](rules.md) | 提交、代码、真机调试与文档约定 |

维护约定（详见 [rules.md](rules.md)）：

- 每完成一个功能或修复：独立提交 + 主 README 功能表更新 + 本 changelog 记一条。
- 架构或关键决策变化时更新 design.md；约定变化时更新 rules.md。