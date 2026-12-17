# V2EX Native

V2EX 的 Android 原生客户端（Kotlin + Jetpack Compose），是 V2Fun（React Native 版 V2EX 第三方客户端）功能集的 Android 原生重实现。

> V2EX 没有公开的内容 API，本应用与 V2Fun 一样：**抓取 V2EX 页面 HTML 并用 jsoup 解析**，登录态靠 Cookie 会话维护。

## 技术栈

与 `ghs-mobile-android` 的约定保持一致：

| 项 | 值 |
|---|---|
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose（BOM 2024.09.03）+ Material3 |
| 网络 | OkHttp 4.12 + jsoup 1.17.2 |
| 图片 | Coil 2.7 |
| 导航 | Navigation Compose 2.8 |
| 构建 | AGP 8.5.2 / Gradle 8.9，compileSdk 34，minSdk 26，JVM 17 |
| 测试 | JUnit 5 |

## 模块结构

```
.
├── core/model    纯 JVM：数据模型（Topic / Reply / Member / Profile / Search…）
├── core/data     Android 库：V2EX 抓取与解析层
│   ├── net       V2exClient（OkHttp + 持久化 CookieJar）、ProfileStore
│   ├── parse     TopicParser / ReplyParser / MemberParser / ContentParser
│   └── repo      Auth / Topic / Search(SOV2EX) / Node / Member 仓储
└── app           Compose UI 壳层
    └── ui        home / topic / search / node / profile / login
```

## 已迁移的功能（首轮）

| 功能 | 说明 |
|---|---|
| 首页信息流 | 「最近」分页加载 + 最热/技术/创意/好玩/Apple/酷工作/交易/城市/问与答/全部/R2/刚更新 Tab，下拉刷新 |
| 帖子详情 | 正文渲染（含 base64 文本还原、图片链接规范化）、编辑记录（supplement）、回复分页 |
| 回复 | 回复帖子、感谢回复、收藏/感谢/顶踩帖子（once 令牌自动维护）、@提及引用解析、OP/MOD/PRO 徽章 |
| 登录 | 表单登录（验证码图片经 Cookie 会话拉取）、两步验证（2FA）、退出登录 |
| 搜索 | SOV2EX 引擎（按热度/按时间排序、分页） |
| 节点 | 节点帖子列表（`/go/{name}`，分页） |
| 我的 | 登录态信息、余额、每日签到、主题切换（跟随系统/浅色/深色）、退出登录 |
| 正文链接 | 站内 `/t/`、`/go/` 链接应用内导航；其余（如 `/member/`）交浏览器 |

## 尚未迁移（后续迭代）

- 用户主页（MemberDetail）与关注/拉黑操作
- 消息通知列表
- 发帖/编辑/追加内容
- 排行榜、历史最热（V2HOT 数据源）
- VXNA、关注流等首页 Tab
- 帖子屏蔽/黑名单关键词
- 自定义域名（baseUrl 目前固定为 `https://www.v2ex.com`）
- URL Scheme 深链
- 帖内图片的原生 HTML 渲染器（当前用 `Html.fromHtml`，后续可替换为完整渲染）

## 本地构建

需要 JDK 17+ 与 Android SDK（含 platform 34）。`local.properties` 指向本机 SDK：

```properties
sdk.dir=<Android SDK 路径>
```

```sh
# 构建 Debug APK
./gradlew :app:assembleDebug

# 运行解析器单元测试
./gradlew :core:data:testDebugUnitTest
```

解析器测试使用合成样本；若 `tmp/` 下存在真实页面样本（`tmp/` 已 gitignore，不入库），会额外用真实结构做验证。

## 说明

- 应用仅抓取公开页面，不存储用户密码；登录态仅以 Cookie 形式持久化在本机。
- 站点结构变化时，解析器（`core/data/parse`）是唯一需要修改的地方，UI 层不感知。