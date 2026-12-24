# 约定与规则

## 输出

- 输出给用户看的内容一律使用简体中文：包括最终回复、总结、说明、Release 正文，
  以及工具调用前后的过程性说明文字（不得夹带英文叙述）。

## 提交与文档

- **一个功能/修复一个提交**：主题中文，按需带 `feat:` / `fix:` / `docs:` / `chore:` 前缀；无关重构不混入功能提交。
- 每次修改同步三处：
  1. 主 [README](../README.md) 功能表（按轮次追加表格行，机制类说明写入对应章节）；
  2. [changelog.md](changelog.md) 记一条（日期、哈希、主题、变更要点；新在上）；
  3. 架构或关键决策变化时更新 [design.md](design.md)，约定变化时更新本文。
- 文档自身也是交付物：用户可见的机制（会话、存储、调试命令）写主 README；工程内部知识写 doc/。

## 代码

- 工程约定与 `ghs-mobile-android` 一致：Compose Material3、单 Activity + Navigation Compose、每屏 ViewModel + UiState data class + StateFlow。
- 模块边界：`core/model` 纯 JVM；`core/data` 为 Android 库；UI 壳层只认识 model。
- 解析器只放 `core/data/parse`；站点结构变化只改这里。baseUri 必须带响应最终 URL。
- 写操作依赖的 `once` 令牌在解析时提取、POST 时回传。
- Cookie 持久化格式带版本前缀；格式变化时升前缀并整体丢弃旧数据（用户重登一次可接受）。
- 会话主机持久化前校验为合法 http(s) origin；非法历史值启动时清除。
- SharedPreferences 按关注点分文件，不混存。
- 解析器改动后跑 `:core:data:testDebugUnitTest`；`tmp/` 真实样本（gitignore）存在时额外验证。
- **网络请求一律 suspend 函数**（`V2exClient` 内部统一 `withContext(Dispatchers.IO)` 调度）；
  不得新增可从主线程调用的阻塞式网络接口——suspend 由编译器保证不在非挂起上下文误用；
  `MainActivity` 的 StrictMode 主线程网络检测（penaltyLog）为运行时兜底。
- **错误文案必须可解释**：统一 `ErrorText.describe`——异常带消息直接用，无消息附加异常类名
  并记堆栈到 logcat（tag V2exNative）；不得只展示笼统的「加载失败」。

## 真机与调试

- 无线 adb 安装（调试机为联想手机，serial 为 mDNS 名）；设备全部流量走应用内代理（我的 → 网络代理），调试时指向 PC 的 HTTP 代理（FlClash），并用同一代理的 curl 复现请求对照。
- 构建环境（本机）：`JAVA_HOME` 指向项目内 `tmp/fakejdk`、`GRADLE_USER_HOME` 指向 `.gradle-home`，使用 `.gradle-home/gradle-dist/gradle-8.9/bin/gradle.bat`。
- 启动组件为 `com.v2exnative/.app.MainActivity`（applicationId 与包名不同，易错）。
- 深链测试前先 `am force-stop`；截图用 `adb exec-out screencap -p`。
- 测试截图不留在手机上：一律 `adb exec-out screencap -p` 流式落到 PC 工作目录（tmp/）；
  抓动画中间帧需设备端 `screencap -p /sdcard/…` 时，pull 后立即 `adb shell rm` 删除设备文件。
- debug 包可 `run-as com.v2exnative cat shared_prefs/…` 直接读本地状态排查。
- release 构建用 debug 签名（与已装调试包同签名，可直接覆盖安装）；release APK 推送到手机 `/sdcard/Download/` 供手动安装。
- **版本号约定**：测试包用下两个正式号加 beta（如 0.1.66-beta1、0.1.66-beta2，beta 序号随测试打包递增）；
  **只有发版时才定稿新的正式版本号**（去 beta 为 0.1.66 首次发布）；versionCode 每次打包 +1（保证覆盖安装）；
  「我的」页脚版本读 `BuildConfig.VERSION_NAME` 随打包自动；包文件名带版本号，替换下载目录里旧版本包。
- **GitHub Release 只在用户明确要求时发布**：打包、推送 APK 到下载目录都不自动创建 Release；
  未经明确要求不得发布。
- **发 Release 流程**（用户说「发个 release」时按序执行）：
  1. 总结上一次 GitHub Release 到本次之间的全部更新（对照该区间提交历史与 changelog 条目，不漏）；
  2. 将修改项归纳为简明扼要的要点（带 feat:/fix: 前缀）作为 Release 正文；
  3. 创建 GitHub Release（打 tag、填正文、上传 APK）。
- **发布到 GitHub Release 必须带更新日志**：Release 正文写明该版本更新日志（从
  [changelog.md](changelog.md) 对应条目提炼要点；更新日志正文不带 versionCode/versionName
  行，版本信息弹窗标题行已展示）；应用内「检查更新」发现新版本时弹窗展示
  该更新日志，并提供「应用内下载」（流式下载 APK 后调系统安装器）与「浏览器打开」两个入口。
- 验证码与 2FA 验证码在手机上手动输入（adb 输入丢大小写）；避免盲目重试验证码提交（V2EX 按 IP 限速登录）。
- 测试发帖只向 sandbox 节点（https://www.v2ex.com/go/sandbox）发送主题，不发到其他节点。
- 测试评论只向 sandbox 节点下的主题回复评论，不回复其他节点的主题。
- **真机测试含 @ 提及的评论不点发送**：@ 提及功能只验证候选列表弹出与点选追加到输入框；
  带 @ 的测试回复一律不发送，避免真实 @ 到站点用户、产生提及通知。
- 改动涉及网络/请求路径后，真机必须实际打开受影响功能页验证；只看日志或审计不够
  （0.1.57 节点导航加载失败即因验证未打开该页而漏过）。

## 功能范围

- 迁移目标为 V2Fun 功能集；每轮迁移在 README 与 changelog 留痕；未迁移项集中在 README「尚未迁移（后续迭代）」。
