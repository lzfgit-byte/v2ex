# V2EX Native

V2EX 的 Android 原生客户端（Kotlin + Jetpack Compose），是 V2Fun（React Native 版 V2EX 第三方客户端）功能集的 Android 原生重实现。

> V2EX 没有公开的内容 API，本应用与 V2Fun 一样：**抓取 V2EX 页面 HTML 并用 jsoup 解析**，登录态靠 Cookie 会话维护。

## 文档

- [doc/design.md](doc/design.md)：架构分层、数据流与关键技术决策
- [doc/changelog.md](doc/changelog.md)：每次修改的日志（新在上）
- [doc/rules.md](doc/rules.md)：提交、代码、真机调试与文档约定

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
│   └── repo      Auth / Topic / Search(SOV2EX) / Node / Member / My 仓储
└── app           Compose UI 壳层
    ├── ui        home / topic / write / search / node / member / notification
    │             / rank / block / proxy / login / profile
    │             / mynodes / mytopics / myfollowing / hotest / recent / navnodes
    ├── settings  主题模式等本地设置
    └── theme     浅色/深色主题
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

## 登录与会话机制

V2EX 登录完全靠 Cookie 会话（无 token API），本应用逐层复刻：

| 环节 | 行为 |
|---|---|
| 登录表单 | `GET /signin` 会 302 到边缘节点（如 `edge.v2ex.com`）；表单字段名（hash）、`once` 令牌与验证码都绑定在该边缘会话上。因此登录页文档以最终 URL 作 baseUri 解析、验证码按 `abs:src` 从同会话拉取、表单提交发往文档所在主机 |
| 两步验证 | 开启 2FA 的账号提交后进入 `/2fa` 页（`#otp_code` 表单）；2FA 提交同样发往下发会话的主机 |
| 会话主机确认 | 登录成功后先探测默认主机 `www.v2ex.com` 首页：实测登录重定向链会在 www 下发会话 cookie，www 已登录即用默认主机；仅当 www 匿名时才退回「/signin 302 边缘节点」探测并固定会话主机（持久化于 `session` prefs，启动时清除非法历史值） |
| 冷启动恢复 | 应用启动即 `resumeSession()` 按上述方式恢复登录态；代理链路瞬断重试一次，失败保持匿名、不阻塞主流程 |
| 登录态刷新 | 每个 HTML 响应都尝试从右侧栏刷新登录态（余额、通知等）；页面出现登录链接（匿名页）时清空登录态，与 V2Fun 的响应拦截器一致 |
| 退出登录 | 清空 cookie、会话主机与本机登录态 |

Cookie 持久化在 `v2ex_cookies` prefs：版本前缀 `v2` + 每行一个 cookie，字段以竖线分隔（名称、Base64 编码的值、域、路径、过期时间、secure、hostOnly、httpOnly）。Cookie 值本身可能含 `|`（如 `2|1:0|…`），故值必须 Base64 编码；旧版本未编码的值在重启读回时字段错位损坏，因此旧格式数据读取时整体丢弃（需重新登录一次）。CookieJar 按主机/父域匹配返回，保证域级 cookie（`.v2ex.com` 的 A2/A2O）随请求发送。

## 本地存储

全部状态保存在本机 SharedPreferences，无其他持久化：

| prefs 文件 | 内容 |
|---|---|
| `v2ex_cookies` | 持久化 cookie（格式见「登录与会话机制」） |
| `session` | 会话主机 origin（使用默认 www 时为空） |
| `proxy` | 代理启用开关 / 地址 / 端口 |
| `settings` | 主题模式（跟随系统 / 浅色 / 深色） |
| `blocks` | 屏蔽规则：标题关键词 + 节点黑名单 |
| `topic_draft` | 发帖草稿自动保存 |
| `home_tabs` | 首页板块自定义列表与选中项（JSON） |
| `recent_topics` | 最近浏览：服务端列表与本机浏览记录（JSON，按 id 合并去重） |
| `nav_nodes` | 节点导航分组（JSON，首页 Curated Nodes 区块解析更新） |
| `domain` | 自定义站点域名（底层保留，暂无 UI 入口） |

## 已迁移的功能（第六轮）

| 功能 | 说明 |
|---|---|
| 代理默认关闭 | 代理默认不启用（未配置时直连）；修复「保存代理」按钮在开关关闭后被禁用、导致关闭状态无法持久化的问题——关闭开关后同样可保存，新连接立即直连 |

## 已迁移的功能（第七轮）

| 功能 | 说明 |
|---|---|
| UI 对齐 V2Fun 截图 | 首页顶栏改「头像 + 搜索胶囊 + 创作」搜索行；板块 Tab 改自绘文字 Tab + 选中指示条 + 行尾菜单入口；列表项改「节点 chip + 标题 / 元信息一行（回复 · 时间 · 最后回复于）」；主题换为 V2Fun 默认蓝色系令牌（亮/暗两套） |
| 首页板块编辑页 | `sortTabs` 页：我的板块四列网格（点击切换板块；编辑态删除角标/拖拽排序/重置）、更多板块点击添加、「添加节点」走节点选择器；板块列表与选中项持久化于 `home_tabs` prefs |
| 首页左右滑动切换板块 | 列表区以 HorizontalPager 承载板块页：左右滑动切换板块，与 Tab 行高亮、持久化选中项双向同步；各板块页保留自身滚动位置与续载状态 |
| 节点 / VXNA 首页 Tab | 首页 Tab 支持普通子版、最近（分页）、节点（`/go/` 分页）与 VXNA（`/xna` 分页）四类加载；新增 `HomeTabsStore`、`XnaParser`（含单测） |
| 帖子详情改版 | 头部改「用户名 + 节点 chip / 时间 · 点击」两行 + 更多菜单（分享/忽略）；底部操作条改投票胶囊（顶/踩）+ 回顶/感谢(心)/收藏(星)/回复数(气泡)/作者头像，感谢收藏激活实时着色 |
| 评论输入面板 | 回复气泡打开贴底圆角覆盖面板：输入框 + 「+ Base64」（选中文本替换为 Base64 串）+「图片」（Imgur 上传插直链）+「发送」 |
| 创作新主题改版 | 节点字段改只读框打开节点选择器（`/api/nodes/all.json` 全量 + 本地过滤）；正文格式单选「V2EX 原生格式 / Markdown」随草稿保存；发布按钮全圆大按钮 |

## 已迁移的功能（第八轮）

| 功能 | 说明 |
|---|---|
| 「我的」页改版 | 改 V2Fun 图标菜单（56dp 行：24dp 图标 + 17sp 中等字重标签）：登录态显示 节点收藏 / 主题收藏 / 特别关注 / 未读提醒（带未读数角标），通用显示 历史最热 / 最近浏览 / 节点导航 / 社区排行 / 屏蔽规则 / 网络代理；用户信息卡加「个人主页 ›」入口；「消息通知」改名「未读提醒」 |
| 节点收藏 | `/my/nodes` 收藏节点：解析节点名后对齐全量节点表取标题与头像，四列网格（48dp 头像 + 标题），点击进节点页；空态「目前还没有收藏节点」 |
| 主题收藏 | `/my/topics` 收藏帖子分页列表（屏蔽规则过滤），点击进帖子详情 |
| 特别关注 | `/my/following` 关注流分页 + 「我关注的人」列表；顶部 Tab 行（全部关注 + 各关注对象，带 20dp 小头像）左右滑动切换；成员 Tab 列表隐藏作者头像 |
| 历史最热 | v2exday.com 按日接口：顶栏「‹ 日期 ›」换日（日期文字可点按弹日期选择器，范围 2018-08-05 ~ 昨天），内容区昨天/今天/明天三页滑动换日；列表项「节点 chip + 作者 / 标题」 |
| 最近浏览 | 本机记录合并：服务端首页 `#my-recent-topics` 区块（登录态响应钩子更新）+ 应用内打开帖子记录（置顶去重、上限 200）；支持标题搜索与清除（带确认） |
| 节点导航 | 左侧分组栏 + 右侧三列节点网格；分组来自首页「Curated Nodes」区块解析并持久化（登录态页面通常无该区块，此时仅显示「全部节点」） |
| 响应钩子 | 解析页面时顺带刷新最近浏览列表与节点导航分组（与 V2Fun 响应拦截器的 updateRecentTopics / updateNavNodes 一致） |
| 正文图片渲染修复 | 正文/回复图片预取成功但不显示：ImageSpan 高度测量依赖 drawable bounds（默认首绘才设、绘后不重排致图高恒 0）；改为入缓存即设 bounds。imgur 区域受限的图会显示占位图（换代理节点看原图，同上传区域限制机制） |

## 已迁移的功能（第九轮）

| 功能 | 说明 |
|---|---|
| 代理开关拨动即生效 | 「启用代理」开关拨动后立即保存生效（此前拨开关只改界面状态、需再点「保存代理」才写入，造成「开关不生效」的错觉）；启用时仍校验地址与端口，保存按钮保留用于修改地址/端口 |
| 运行态深链跳转 | MainActivity 改 singleTop：应用运行中收到 v2exnative:// 深链经 onNewIntent 投递到栈顶单实例消费（此前 standard 模式每次外部启动叠一个新实例，旧实例的收集协程会抢消费并置空路由，新实例停在首页不跳转） |
| 正文图片直连验证 | 正文 imgur 直链直连返回 200 原图（310KB / 331KB），手机浏览器直连打开显示原图；应用内经代理出口看到的占位图是 imgur 区域受限页（见第八轮条目） |
| 点击图片放大 | 正文/回复内图片点击开应用内全屏看图器（对应 V2Fun 全局看图器）：双指缩放、双击 1x/2.5x 切换、未缩放时横向滑动切换同组图片、单击/返回关闭；回复内 `<a><img></a>` 包裹图此前跳浏览器，现统一应用内放大；看图按屏宽采样拉原图（走应用代理设置） |
| 图片限高与看图器占满 | 内联图片限高 1/3 屏（等比缩，长截图不再撑满屏）；看图器未缩放时等比占满屏幕不裁剪（此前按原尺寸绘制，长图溢出、横图不满屏） |
| 图片上传记录 | 匿名上传 imgur 无账号列表：本机记录每次上传成功（时间 + 直链，新在前、上限 200）；「我的」菜单入口，点条目跳浏览器在 imgur 网站查看该图 |
| 底栏计数展示修复 | 计数角标此前用 surface 底色矩形贴图标右上，盖掉图标右上四分之一（爱心缺右瓣/星星缺右角/气泡缺右缘）；改为右侧上标计数、不遮图标 |
| 我的页余额展示 | 金/银/铜币改从 /balance 页「当前账户余额」区获取（首页 Rightbar 已不含余额，Referral 盒子 balance_area 不干扰）；修会话探测主线程网络致恢复恒失败、页面响应覆盖余额两处问题 |
| 账户余额页 | 我的页余额行改金币图标 + 计数（站方图标，非文字）并可点入「账户余额」页：头部当前账户余额（金币图标 + 数量），下方获取历史（类型 / 数额（负数红）/ 余额 / 时间 / 描述）按 /balance?p=N 分页「加载更多」追加 |
| 签到入口改版 | 「每日签到」整宽按钮移除；用户卡头像/名字后改小按钮，登录态探测今日签到状态：已签到显示「已签到」并禁用 |
| 记事本 | 服务端 /notes 功能：列表（条目带文件夹图标对齐站点样式、字符数·日期）、编辑（正文全文、保存/删除）、新建；进入即刷新、空态可点重试 |
| 用户标签 | 用户名同行展示标签：帖子详情头部与用户主页支持新建（弹窗输入）/ 删除（确认弹窗），回复行仅展示（点用户名进用户主页操作）；数据取自站点记事本「--用户标签--」条目（与 V2Next 脚本共用同一存储，正文为前缀 + 用户→标签 JSON），写回即时、失败回滚 |

## 尚未迁移（后续迭代）

- 编辑/追加已发帖子（发帖已迁移，edit/append 未做）
- 服务器端忽略/拉黑的列表管理（详情页「忽略」入口已做）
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

## 真机安装与调试

无线 adb 安装到真机（本项目调试机为联想手机，serial 为 mDNS 名）：

```sh
adb connect <手机IP>:<端口>            # 或经 adb mdns services 选择设备
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am force-stop com.v2exnative
adb shell am start -n com.v2exnative/.app.MainActivity
```

注意：applicationId 是 `com.v2exnative`，而 Activity 全限定名为 `com.v2exnative.app.MainActivity`，组件需写 `com.v2exnative/.app.MainActivity`。

深链验证：

```sh
adb shell am start -a android.intent.action.VIEW -d "v2exnative://topic/123" com.v2exnative
```

debug 包可调试，可用 `run-as` 直接读本地数据排查登录态：

```sh
adb exec-out screencap -p > screen.png
adb shell run-as com.v2exnative cat shared_prefs/session.xml
adb shell run-as com.v2exnative cat shared_prefs/v2ex_cookies.xml
```

网络说明：应用所有请求经应用内配置的代理（我的 → 网络代理）；调试时可指向 PC 上的 HTTP 代理（如 FlClash），并用同一代理的 curl 复现请求做对照。

## 说明

- 应用仅抓取公开页面，不存储用户密码；登录态仅以 Cookie 形式持久化在本机。
- 站点结构变化时，解析器（`core/data/parse`）是唯一需要修改的地方，UI 层不感知。
- V2EX 对登录有速率限制：同一 IP 连续验证码失败多次后会暂时禁止登录（「短时间内登录尝试次数太多」），服务器 problem 文案会展示在登录页；验证码与 2FA 验证码需在设备上手动输入。
