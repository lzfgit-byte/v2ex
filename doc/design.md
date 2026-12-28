# 设计文档

## 1. 目标与范围

把 V2Fun（React Native 版 V2EX 第三方客户端）的功能集重实现为 Android 原生应用（Kotlin + Jetpack Compose），工程约定与 `ghs-mobile-android` 保持一致。

站点提供 REST API，本应用未使用；与 V2Fun 相同：**抓取 V2EX 页面 HTML，用 jsoup 解析**，登录态完全靠 Cookie 会话维护。已迁移与未迁移功能清单见主 README。

## 2. 模块分层

```
.
├── core/model    纯 JVM：数据模型（Topic / Reply / Member / Profile / Search…）
├── core/data     Android 库：抓取与解析层
│   ├── net       V2exClient / PersistentCookieJar / ProxyStore / DomainStore / ProfileStore
│   ├── parse     TopicParser / ReplyParser / MemberParser / ContentParser / NotificationParser / RankParser
│   └── repo      Auth / Topic / Search(SOV2EX) / Node / Member / Notification / Rank 仓储
└── app           Compose UI 壳层
    ├── ui        home / topic / write / search / node / member / notification / rank / block / proxy / login / profile / accounts
    ├── settings  主题模式等本地设置
    └── theme     浅色/深色主题
```

边界约束：

- `core/model` 不依赖 Android，可独立单元测试。
- UI 层只认识 model，不接触 HTML / jsoup / 站点结构；站点结构变化只改 `core/data/parse`。
- 没有 DI 框架：`V2ex` object 是轻量服务定位器，`V2ex.init(context)` 在 MainActivity 启动时初始化全部仓储。

## 3. 数据流

```
Compose UI
  ↑ collectAsState / StateFlow
ViewModel（UiState data class + MutableStateFlow）
  ↑ suspend 调用
Repository（按域聚合：Auth / Topic / Search / Node / Member / Notification / Rank）
  ↑
V2exClient（OkHttp：PersistentCookieJar + 动态 ProxySelector）
  ↑↓
V2EX HTML → Jsoup.parse(body, 最终URL) → handleHtml → Parser → model
```

`handleHtml` 是所有响应的统一收口，做三件事：

1. problem 区块（`#Main .problem` 后代选择器，兜全各页嵌套层级；写操作报错重渲染层级更深）
   视为业务错误抛 `V2exBizError`（登录/2FA 页例外，不抛）；
2. 尝试从右侧栏刷新登录态（余额、通知等）写入 `ProfileStore`；
3. 页面出现登录链接（匿名页）时清空登录态 —— 与 V2Fun 的响应拦截器一致。

## 4. 关键技术决策

### 4.1 抓取与解析

- 每类页面一个解析器对象（`core/data/parse`），输出 model；UI 不感知 HTML。
- **baseUri 纪律**：文档解析必须带响应的最终 URL（跟随重定向后），否则 `abs:` 属性（验证码、图片）与登录态刷新会绑定到错误主机。POST 统一走 `executePost` 返回（响应体, 最终 URL）。
- 写操作依赖的 `once` 令牌在解析时一并提取（Profile.once 等），POST 时回传；无表单体但带查询参数的写操作走 `postWithQuery`。
- **线程纪律**：网络请求一律 suspend 函数，`V2exClient` 内部统一 `withContext(Dispatchers.IO)` 调度（含静态缓存拉取 `getStaticText` 与 `handleHtml`/`parseDocument` 链）；主线程阻塞网络会被平台拦截抛无消息的 `NetworkOnMainThreadException`（0.1.57 节点导航加载失败根因）。`MainActivity` 启用 StrictMode 主线程网络检测（penaltyLog 只记日志不崩溃）兜底。

### 4.2 会话与 Cookie

详见主 README「登录与会话机制」。要点：

- 登录表单与验证码绑定在 302 后的边缘节点会话上，提交必须发往文档所在主机。
- 登录重定向链会在默认主机 www 下发会话 cookie，因此会话主机**自适应确认**：先试 www 首页，www 匿名才退回「/signin 302 边缘节点」探测并固定主机；冷启动 `resumeSession()` 同方式恢复。
- Cookie 持久化格式带版本前缀（当前 `v2`，值 Base64 编码）；格式变化时升前缀并整体丢弃旧数据。
- CookieJar 按主机/父域匹配返回，域级 cookie（`.v2ex.com` 的 A2/A2O）随请求发送。
- **多账号管理**：账号列表（`AccountStore`，`accounts` prefs）存每账号的 cookie 快照
  （`PersistentCookieJar` 导出，同 `v2ex_cookies` 格式）与会话主机、头像、最近活跃时间；
  登录成功/会话恢复记入并标当前账号，切换账号 = 整体换回目标快照进 CookieJar 并
  `resumeSession(force)` 强制重新探测（入口：账号管理页点行、以及「我的」页长按用户卡
  头像下拉点选，共用同一 `switchAccount` 逻辑）；退出登录保留条目、清当前标记，移除账号仅删本机
  记录（不注销服务端会话）。登录态不存密码，仅存 Cookie。
- **逐账号签到**：账号管理页进入时逐个探测各账号今日签到状态（依次临时换回各账号
  Cookie 会话探测，完成后统一恢复原会话）；非当前账号签到 = 临时换回其会话执行今日签到后
  恢复原会话（`checkinSavedAccount` / `restoreSession`，异常时 finally 恢复避免会话停留在
  非当前账号）；当前账号直接在现有会话签到。

### 4.3 代理

- `ProxyStore` 持久化开关/地址/端口；**默认关闭**（未配置即直连），保存按钮在关闭状态同样可点，保证关闭可持久化；`SettingsProxySelector` 在每次建立连接时实时读取，改配置即对新连接生效。
- 选择器公开给正文图片加载器（Coil）复用，保证图片与请求同出口。
- 入口在「我的 → 更多」列表页。

### 4.4 渲染

- 正文 base64 文本还原（`ContentParser`）、图片链接规范化；回复支持 @提及引用解析。
- 正文/回复用 `Html.fromHtml` 渲染（`HtmlText`）：首帧同步渲染、图片后台预取后补渲染，避免首帧空白；渲染前剥离尾部换行。
- 上传图片走 Imgur 匿名通道（脚本 Client-ID 池随机取用、失败重试），成功后以 Markdown 图片语法 `![img](url)` 插入光标处。
- 楼中楼：子回复按引用楼层/@提及推断父楼层（与 V2Fun buildReplyThreads 一致），紧跟父楼层缩进 + 底色分组；嵌套时去掉正文开头重复的 @提及。

### 4.5 本地状态

全部状态在本机 SharedPreferences，按关注点分文件（清单见主 README「本地存储」）。登录态不存密码，仅存 Cookie。
已读标记为纯内存态（`ReadTopicsStore` 单例、不持久化）：帖子详情加载成功即打标记，
列表项据此加淡色背景；进程退出即清空（生效范围 = app 退出前）。

### 4.6 UI 结构

- 单 Activity + Navigation Compose；底部导航仅「首页 / 我的」；搜索在首页标题栏；
  底栏「我的」图标与「未读提醒」入口的未读红点由 profileStore.myNotification 实时驱动
  （每个 HTML 响应右侧栏解析刷新）。
- 每屏一个 ViewModel + UiState data class + StateFlow；错误以文案上屏（服务器 problem 原文优先），统一经 `ErrorText.describe`：异常无消息时附加异常类名并记堆栈到 logcat，保证失败可解释。
- 深链：`v2exnative://topic/{id}`、`member/{name}`、`node/{name}`、`search?q={词}`（兼容 `/t/`、`/go/` 路径形式）。
- 「我的」页低频入口（节点收藏 / 社区排行 / 屏蔽规则 / 网络代理）收敛进「更多」页：
  「更多」瓦片跳列表页，功能逐条展示（图标 + 标题 + 行尾箭头、整行可点跳转）；
  节点收藏条目仅登录态显示（与收敛前瓦片可见性一致）。
- 评论面板输入框（EditText）实例持在帖子页层级、面板只负责覆盖层附着/脱离：未发送文字
  （含内联图标与光标）跨开合不丢，发送成功才清空；头像 AsyncImage 统一挂默认占位图。
- 首页板块成员与顺序以站点记事本 "--首页板块--" 条目为同步源（本机 home_tabs prefs 作缓存）：
  登录/恢复拉取覆盖（条目不存在不同步）、编辑变更立即写回失败回滚、选中项仅本机；
  板块编辑拖拽工作序持本地、抬手一次性提交，chip 位置弹簧动画（拖中跟手、重排滑向新槽位）。
- 未读提醒跳转经路由参数携带通知载荷纯文本（`hint`）：详情页优先按文本匹配目标回复
  （感谢类站点锚点为生成时回复数、非被感谢楼层），未匹配回落锚点楼层号；定位在列表
  测量稳定后复核一次，避免组合期条目数滞后偏行。
- 板块 chip 长按手势（首页 Tab 行与板块编辑页网格）进入编辑态：Tab 行长按经路由 edit
  参数直接以编辑态进编辑页；点击语义不变（Tab 行切换板块、编辑页浏览态切板块/追加）。
- 主题：跟随系统/浅色/深色（SettingsRepository 持久化）。

### 4.7 测试

- JUnit 5 解析器单元测试（`core/data/src/test`）：合成样本覆盖各解析路径。
- `tmp/` 下存在真实页面样本时（gitignore 不入库）额外用真实结构做验证与诊断。
- 解析器改动后必须跑 `:core:data:testDebugUnitTest`。

## 5. 登录流程（时序）

1. `GET /signin`：CookieJar 带会话 cookie，跟随重定向落到边缘节点；以最终 URL 解析表单字段名（hash）、`once`、验证码；验证码按 `abs:src` 从同一会话拉取。
2. `POST /signin` 发往文档所在主机，带完整表单体（重定向不丢 body）。
3. 响应含 `#otp_code` → 进入 2FA 步骤；`POST /2fa` 提交验证码，同样发往下发会话的主机。
4. 登录成功（页面含 signout 标记）→ `adoptSessionHost()`：先探 www 首页确认会话，www 已登录用默认主机；否则探登录主机并固定。
5. Cookie 持久化落盘；冷启动由 `resumeSession()` 恢复登录态；登录成功/恢复后会话
   cookie 快照记入多账号列表（`accounts` prefs）并标为当前账号。
6. 退出登录：清空 cookie、会话主机与本机登录态（账号条目保留、当前标记清除）。

## 6. 已知限制与 backlog

- 帖内图片用 `Html.fromHtml` 而非完整渲染器。
- 未做：编辑/追加帖子、VXNA/关注流 Tab、服务器端 ignore/拉黑列表同步。
- 工程侧：release 签名未配；https 证书 autoVerify 未配。
- 详见主 README「尚未迁移（后续迭代）」。
