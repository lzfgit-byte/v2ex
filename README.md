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
| 搜索 | SOV2EX 引擎（按热度/按时间排序、分页）；**入口在首页标题栏**（非独立 Tab），支持深链带词搜索 |
| 节点 | 节点帖子列表（`/go/{name}`，分页） |
| 我的 | 登录态信息、余额、每日签到、主题切换（跟随系统/浅色/深色）、退出登录 |
| 正文链接 | 站内 `/t/`、`/go/` 链接应用内导航；其余（如 `/member/`）交浏览器 |

## 已迁移的功能（第二轮）

| 功能 | 说明 |
|---|---|
| 搜索入口调整 | 搜索从底部 Tab 移入首页标题栏；底部导航仅保留「首页 / 我的」 |
| 用户主页 | `/member/{username}`：头像/格言/会员号/加入时间/活跃度/公司职位/个人简介/挂件/余额；主题与回复两个分页 Tab；登录后可关注/取消关注、拉黑/取消拉黑；列表页用户名、详情页头部与回复、搜索结果均可点入 |
| 消息通知 | `/notifications` 分页列表、下拉刷新、逐条删除（已读）；「我的」页入口带未读数 |
| 社区排行 | 财富排行（`/top/rich`）与消费排行（`/top/player`）；条目可跳用户主页/个人网站 |
| 屏蔽规则 | 标题关键词 + 节点黑名单（仅存本机）；首页/节点列表渲染前过滤，被屏蔽帖子可展开查看命中原因；「我的」页管理入口 |
| 发帖 | `/write` 发布（Markdown 语法）、草稿本机自动保存、成功后跳新帖详情；首页标题栏入口（登录后可见） |
| 深链 | `v2exnative://topic/{id}`、`member/{name}`、`node/{name}`、`search?q={词}`（也支持 `/t/`、`/go/` 路径形式） |
| 楼中楼 | 子回复按引用楼层/@提及推断父楼层（与 V2Fun 的 buildReplyThreads 一致），紧跟父楼层缩进显示 + 底色分组；嵌套时去掉正文开头重复的 @提及；回复翻页滚动到底自动续载 |

## 已迁移的功能（第三轮）

| 功能 | 说明 |
|---|---|
| 图片上传 | 发帖页与回复框「上传图片」：系统照片选择器 → Imgur 匿名通道（脚本 Client-ID 池随机取用、失败重试）→ 成功后以 Markdown 图片语法 `![img](url)` 插入正文/回复（网页端与本应用均渲染为图）；失败提示原因（如区域限制需换代理节点） |
| 渲染修正 | 正文/回复剥离尾部换行，消除卡片内空行 |

> 自定义域名入口按需求移除（底层 DomainStore 保留但无 UI 入口）。

## 已迁移的功能（第四轮）

| 功能 | 说明 |
|---|---|
| 网络代理入口 | 代理设置从「我的」内嵌卡片移入二级菜单（我的 → 网络代理）；启用开关/地址/端口保存后对新连接立即生效 |
| 登录修复 | GET `/signin` 会 302 到边缘节点（edge.v2ex.com），表单字段 hash、once 与验证码都绑定该边缘会话；改为带 baseUri 解析文档、验证码按 `abs:src` 从同会话拉取、登录与 2FA 提交发往文档所在主机并保留表单体；登录失败在界面展示服务器 problem 原因（如"输入的验证码不正确"），不再静默刷新清除 |

## 已迁移的功能（第五轮）

| 功能 | 说明 |
|---|---|
| Cookie 持久化修复 | Cookie 值本身含 `\|` 分隔符（如 `2\|1:0\|…`），旧序列化重启读回字段错位损坏；改为值 Base64 编码 + 版本前缀（旧格式整体丢弃、要求重新登录一次）；CookieJar 按主机/父域匹配返回 cookie，域级 cookie（`.v2ex.com` 的 A2/A2O）此前根本不会随请求发送 |
| 登录会话持久与恢复 | 2FA 路径曾以空 baseUri 解析文档、把非法主机（`null://null`）写进会话主机，重启后所有请求发往非法地址、首页与我的全部报错；现启动时清除非法历史值、POST 文档解析带最终 URL 作 baseUri；冷启动自动恢复登录态：实测登录重定向链会在 www 下发会话 cookie，故优先直接试 www 首页，www 匿名时才退回「/signin 302 边缘节点」探测；登录成功后同样先确认会话主机再决定是否固定 |

## 尚未迁移（后续迭代）

- 编辑/追加已发帖子（发帖已迁移，edit/append 未做）
- VXNA、关注流等首页 Tab
- 服务器端帖子忽略（ignore topics）同步与拉黑成员列表管理（本地屏蔽规则已做）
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
