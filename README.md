# V2EX Native

V2EX 的 Android 原生客户端（Kotlin + Jetpack Compose）。

> V2EX 没有公开的内容 API：本应用抓取 V2EX 页面 HTML 并用 jsoup 解析，登录态靠 Cookie 会话维护。

## 文档

- [doc/design.md](doc/design.md)：架构分层、数据流与关键技术决策
- [doc/changelog.md](doc/changelog.md)：每次修改的日志（新在上）
- [doc/rules.md](doc/rules.md)：提交、代码、真机调试与文档约定

## 技术栈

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

## 功能

### 首页

- 顶栏：头像 + 搜索胶囊 + 创作入口；搜索走 SOV2EX 引擎（按热度/按时间排序、分页），支持深链带词搜索
- 板块 Tab 行：自绘文字 Tab + 选中指示条（primary 色半粗 + 指示条）+ 行尾菜单入口；列表区左右滑动切换板块，与 Tab 高亮、持久化选中项双向同步；各板块页保留自身滚动位置与续载状态
- 板块：最近 / 最热 / 技术 / 创意 / 好玩 / Apple / 酷工作 / 交易 / 城市 / 问与答 / 全部 / R2 / 刚更新 等；信息流分页加载 + 下拉刷新
- 板块编辑页：我的板块四列网格（点击切换板块；编辑态删除角标/拖拽排序/重置）、更多板块点击添加、「添加节点」走节点选择器；板块列表与选中项持久化于本机
- 板块加载类型：普通子版、最近（分页）、节点（`/go/` 分页）、VXNA（`/xna` 分页）
- 列表项：节点 chip + 标题 / 元信息一行（回复 · 时间 · 最后回复于）
- 屏蔽规则：标题关键词 + 节点黑名单（仅存本机）；首页/节点列表渲染前过滤，被屏蔽帖子可展开查看命中原因；「我的」页管理入口
- 解析页面时顺带刷新最近浏览列表与节点导航分组（响应钩子）
- 深链：`v2exnative://topic/{id}`、`member/{name}`、`node/{name}`、`search?q={词}`（也支持 `/t/`、`/go/` 路径形式）；应用运行中收到深链跳转栈顶单实例消费

### 帖子详情

- 头部：头像 + 用户名（同行用户标签 chip）+ 节点 chip / 发布时间 · 点击数；更多菜单：分享、忽略/取消忽略；作者另见 编辑、附言（入口可见性跟随站点头部 `.op` 链接：编辑仅发帖后短窗口出现、附言老帖才有）
- 正文：HTML 渲染（base64 文本还原、图片链接规范化）；附言按「第 N 条附言 + 时间」分隔块渲染
- 图片：内联图限高 1/3 屏（等比缩，长截图不撑满屏）；未就绪显示 loading 占位图（灰底圆角 + 居中弧线），预取成功逐张替换；图片缓存全局共享（按内存上限 LRU 淘汰），滚出视窗再滑回、退出帖子再进直接命中不重新下载；点击开应用内全屏看图器（双指缩放、双击 1x/2.5x 切换、未缩放时横向滑动切换同组图片、单击/返回关闭；未缩放等比占满屏幕不裁剪）
- 正文链接：站内 `/t/`、`/go/` 应用内导航；其余（如 `/member/`）交浏览器
- 回复：分页加载（滚动到底自动续载）；楼中楼：子回复按引用楼层/@提及推断父楼层，紧跟父楼层缩进显示 + 底色分组；嵌套时去掉正文开头重复的 @提及；OP/MOD/PRO 徽章；回复行脚注带回复图标：点击打开评论面板并预填「@用户 #楼层」，发送携带父楼层 id 成楼（跨页回楼层站点末页平铺渲染，按带楼层号的 @提及推断成楼）
- 回复行：用户名同行用户标签 chip（仅展示，点用户名进用户主页增删）；感谢回复心形图标（未感谢红边框空心、已感谢红色实心，计数在右侧，感谢前弹确认框）
- 底部操作条：投票胶囊（顶/踩）+ 回顶 / 感谢(心) / 收藏(星) / 回复数(气泡) / 作者头像；计数右侧上标不遮图标；感谢未感谢态点击先弹确认框（「确认花费 10 个铜币感谢该主题？」）；激活态实时着色
- 评论输入面板：贴底圆角覆盖面板（半透明遮罩点击收起）；输入框 + 「+ Base64」（选中文本替换为 Base64 串）+「图片」（Imgur 上传插直链）+ 发送；发送中面板保持打开显示「发送中」，回复成功（重拉回复）后才收起，失败保留面板与输入内容可修改重发；面板展开时返回键先收起面板
- 附言：评论面板附言模式（占位「添加附言」），发送走追加接口，新附言进附言区不占楼层；关闭时序与回复一致
- 编辑：复用创作新主题页（顶栏「编辑主题」、按钮「保存」）；预填标题/节点取帖子详情、正文取编辑表单；站点编辑表单无语法字段，编辑页不提供语法切换、保存不送 syntax；节点变更先移动节点；成功后回详情页重拉

### 发布

- 创作新主题：节点字段只读框打开节点选择器（全量节点 + 本地过滤）；标题；正文格式单选「V2EX 原生格式 / Markdown」；草稿本机自动保存；发布成功后跳新帖详情
- 图片上传：发帖页与回复框「上传图片」：系统照片选择器 → Imgur 匿名通道（脚本 Client-ID 池随机取用、失败重试）→ 成功后以 Markdown 图片语法插入正文/回复；失败提示原因（如区域限制需换代理节点）
- 图片上传记录：本机记录每次上传成功（时间 + 直链，新在前、上限 200）；「我的」菜单入口，点条目跳浏览器打开 imgur 网站该图页

### 用户与登录

- 登录：表单登录（验证码图片经 Cookie 会话拉取）、两步验证（2FA）、退出登录；登录失败在界面展示服务器 problem 原因
- 会话：冷启动自动恢复登录态；会话主机确认与持久化（见「登录与会话机制」）
- 用户主页：头像/格言/会员号/加入时间/活跃度/公司职位/个人简介/挂件/余额；主题与回复两个分页 Tab；登录后可关注/取消关注、拉黑/取消拉黑；列表页用户名、详情页头部与回复、搜索结果均可点入
- 用户标签：用户名同行展示；帖子详情头部与用户主页支持新建（弹窗输入）/ 删除（确认弹窗）；数据取自站点记事本「--用户标签--」条目（与 V2Next 脚本共用同一存储，正文为前缀 + 用户→标签 JSON），写回即时、失败回滚
- 消息通知：分页列表、下拉刷新、逐条删除（已读）；「我的」页入口带未读数角标

### 我的

- 用户卡：头像 / 名字 / 「个人主页 ›」入口；签到小按钮（登录态探测今日签到状态：已签到显示「已签到」并禁用）；余额行金币图标 + 计数（点入账户余额页）
- 图标菜单（登录态在前）：节点收藏 / 主题收藏 / 特别关注 / 未读提醒（带未读数角标）；通用：历史最热 / 最近浏览 / 节点导航 / 社区排行 / 屏蔽规则 / 网络代理
- 节点收藏：节点名对齐全量节点表取标题与头像，四列网格（48dp 头像 + 标题），点击进节点页；空态「目前还没有收藏节点」
- 主题收藏：收藏帖子分页列表（屏蔽规则过滤），点击进帖子详情
- 特别关注：关注流分页 + 「我关注的人」列表；顶部 Tab 行（全部关注 + 各关注对象，带 20dp 小头像）左右滑动切换；成员 Tab 列表隐藏作者头像
- 历史最热：v2exday.com 按日接口：顶栏「‹ 日期 ›」换日（日期文字可点按弹日期选择器，范围 2018-08-05 ~ 昨天），内容区昨天/今天/明天三页滑动换日；列表项「节点 chip + 作者 / 标题」
- 最近浏览：本机记录合并：服务端首页 `#my-recent-topics` 区块（登录态响应钩子更新）+ 应用内打开帖子记录（置顶去重、上限 200）；支持标题搜索与清除（带确认）
- 节点导航：左侧分组栏 + 右侧三列节点网格；分组来自首页「Curated Nodes」区块解析并持久化（登录态页面通常无该区块，此时仅显示「全部节点」）
- 账户余额页：头部当前账户余额（金币图标 + 数量），下方获取历史（类型 / 数额（负数红）/ 余额 / 时间 / 描述）按 `/balance?p=N` 分页「加载更多」追加
- 记事本：服务端 /notes 功能：列表（条目带文件夹图标对齐站点样式、字符数 · 日期）、编辑（正文全文、保存/删除）、新建；进入即刷新、空态可点重试
- 主题切换：跟随系统 / 浅色 / 深色；退出登录
- 网络代理：启用开关 / 地址 / 端口；拨动开关即对新连接生效；启用时校验地址与端口

## 登录与会话机制

V2EX 登录完全靠 Cookie 会话（无 token API），本应用逐层处理：

| 环节 | 行为 |
|---|---|
| 登录表单 | `GET /signin` 会 302 到边缘节点（如 `edge.v2ex.com`）；表单字段名（hash）、`once` 令牌与验证码都绑定在该边缘会话上。因此登录页文档以最终 URL 作 baseUri 解析、验证码按 `abs:src` 从同会话拉取、表单提交发往文档所在主机 |
| 两步验证 | 开启 2FA 的账号提交后进入 `/2fa` 页（`#otp_code` 表单）；2FA 提交同样发往下发会话的主机 |
| 会话主机确认 | 登录成功后先探测默认主机 `www.v2ex.com` 首页：实测登录重定向链会在 www 下发会话 cookie，www 已登录即用默认主机；仅当 www 匿名时才退回「/signin 302 边缘节点」探测并固定会话主机（持久化于 `session` prefs，启动时清除非法历史值） |
| 冷启动恢复 | 应用启动即恢复登录态；代理链路瞬断重试一次，失败保持匿名、不阻塞主流程 |
| 登录态刷新 | 每个 HTML 响应都尝试从右侧栏刷新登录态（余额、通知等）；页面出现登录链接（匿名页）时清空登录态 |
| 退出登录 | 清空 cookie、会话主机与本机登录态 |

Cookie 持久化在 `v2ex_cookies` prefs：版本前缀 `v2` + 每行一个 cookie，字段以竖线分隔（名称、Base64 编码的值、域、路径、过期时间、secure、hostOnly、httpOnly）。Cookie 值本身可能含 `|`（如 `2|1:0|…`），故值必须 Base64 编码；旧格式数据读取时整体丢弃（需重新登录一次）。CookieJar 按主机/父域匹配返回，保证域级 cookie（`.v2ex.com` 的 A2/A2O）随请求发送。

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

无线 adb 安装到真机（调试机为联想手机，serial 为 mDNS 名）：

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