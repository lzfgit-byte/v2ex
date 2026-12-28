package com.v2exnative.app.ui.profile

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.BuildConfig
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.update.NewVersion
import com.v2exnative.app.update.UpdateChecker
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.model.ActivityBar
import com.v2exnative.core.model.Profile
import com.v2exnative.core.model.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.v2exnative.app.ui.common.ErrorText

class ProfileViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    // 登录态恢复由 MainActivity 启动时发起（resumeSession 幂等，重复调用不重复探测）

    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile
    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode

    /** 已保存的多账号列表（账号管理页与未登录切换入口用） */
    val accounts: StateFlow<List<AccountStore.Account>> = V2ex.accountStore.accounts

    /** 当前账号用户名（退出登录后为 null：条目保留、无当前账号） */
    val activeUsername: StateFlow<String?> = V2ex.authRepository.activeUsername

    /** 切换中的用户名（下拉项显示 loading）；null 未在切换 */
    private val _switchingUsername = MutableStateFlow<String?>(null)
    val switchingUsername: StateFlow<String?> = _switchingUsername.asStateFlow()

    /** 未读通知数（右侧栏解析） */
    val notificationCount: StateFlow<Int> =
        V2ex.client.profileStore.profile
            .map { it?.myNotification ?: 0 }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                V2ex.client.profileStore.profile.value?.myNotification ?: 0,
            )

    /** 侧栏签到进度条（响应钩子刷新）：顶栏标题展示 */
    val checkinActivity: StateFlow<ActivityBar?> = V2ex.checkinStore.activityBar

    /** 检查签到进行中 */
    private val _checkingIn = MutableStateFlow(false)
    val checkingIn: StateFlow<Boolean> = _checkingIn.asStateFlow()

    /** 今天是否已签到（登录态探测 /mission/daily；无领取按钮即已签到） */
    private val _checkedIn = MutableStateFlow(false)
    val checkedIn: StateFlow<Boolean> = _checkedIn.asStateFlow()

    fun probeCheckin() {
        viewModelScope.launch {
            _checkedIn.value =
                runCatching { V2ex.authRepository.isCheckedInToday() }.getOrDefault(false)
        }
    }

    /** 下拉刷新进行中（指示器旋转） */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** 下拉刷新：清空今日签到状态缓存后重新探测登录态刷新用户资料/未读数/活跃度进度条，
     *  并刷新余额与今日签到状态（不再依赖当日缓存，站点状态以本次探测为准） */
    fun refresh() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                // 清空签到状态缓存：下拉强制重新探测今日签到状态
                V2ex.checkinStore.clear()
                V2ex.client.resumeSession(force = true)
                V2ex.client.refreshBalance()
                _checkedIn.value =
                    runCatching { V2ex.authRepository.isCheckedInToday() }.getOrDefault(false)
            } finally {
                _refreshing.value = false
            }
        }
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        settingsRepository.setThemeMode(mode)
    }

    fun checkin() {
        if (_checkingIn.value) return
        viewModelScope.launch {
            _checkingIn.value = true
            try {
                val amount = V2ex.authRepository.dailyCheckin()
                _checkedIn.value = true
                _message.value =
                    if (amount > 0) "签到成功，已领取 $amount 铜币" else "今天已经签到过了"
            } catch (error: Exception) {
                _message.value = ErrorText.describe(error, "签到失败")
            }
            _checkingIn.value = false
        }
    }

    fun signout() {
        viewModelScope.launch {
            try {
                V2ex.authRepository.signout(profile.value?.once)
                _message.value = "已退出登录"
            } catch (error: Exception) {
                _message.value = ErrorText.describe(error, "退出登录失败")
            }
        }
    }

    /** 切换账号（头像长按下拉入口）：整体换回目标账号 cookie 快照并重新探测登录态；
     *  成功后按账号重拉用户标签与首页板块配置（与账号管理页行为一致） */
    fun switchTo(username: String) {
        if (_switchingUsername.value != null || username == activeUsername.value) return
        viewModelScope.launch {
            _switchingUsername.value = username
            val logged = runCatching { V2ex.authRepository.switchAccount(username) }.getOrDefault(false)
            _switchingUsername.value = null
            if (logged) {
                viewModelScope.launch { runCatching { V2ex.tagRepository.refresh() } }
                viewModelScope.launch { runCatching { V2ex.homeTabsStore.refreshFromNotes() } }
                _message.value = "已切换到 $username"
            } else {
                _message.value = "登录态已失效，请重新登录"
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    /** 有新版本（启动后台静默检查或手动检查结果）：驱动「检查更新」瓦片红点 */
    val updateAvailable: StateFlow<NewVersion?> = UpdateChecker.newVersion

    /** 手动检查进行中（瓦片 loading、防重复点击） */
    val checkingUpdate: StateFlow<Boolean> = UpdateChecker.checking

    /** 检查结果文案（null 不弹窗） */
    private val _updateMessage = MutableStateFlow<String?>(null)
    val updateMessage: StateFlow<String?> = _updateMessage.asStateFlow()

    /** 有新版本时的 release 页地址（null 无跳转） */
    private val _updateUrl = MutableStateFlow<String?>(null)
    val updateUrl: StateFlow<String?> = _updateUrl.asStateFlow()

    /** 有新版本时的 release 信息（更新日志 + APK 直链）；拉取失败为 null */
    private val _updateInfo = MutableStateFlow<ReleaseInfo?>(null)
    val updateInfo: StateFlow<ReleaseInfo?> = _updateInfo.asStateFlow()

    /** 应用内下载进度（百分比）；null 未在下载 */
    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress.asStateFlow()

    /** 手动检查更新：检查中 loading，完成弹窗结果（发现新版本 / 已是最新 / 失败） */
    fun checkUpdate() {
        if (UpdateChecker.checking.value) return
        viewModelScope.launch {
            when (val result = UpdateChecker.checkManual()) {
                is UpdateChecker.ManualResult.Failure ->
                    _updateMessage.value = "检查失败：无法获取 GitHub Releases 最新版本"
                is UpdateChecker.ManualResult.UpToDate ->
                    _updateMessage.value = "当前已是最新版本 ${result.current}"
                is UpdateChecker.ManualResult.Available -> {
                    _updateMessage.value = "发现新版本 ${result.tag}（当前 ${BuildConfig.VERSION_NAME}）"
                    _updateUrl.value = result.pageUrl
                    _updateInfo.value = result.info
                }
            }
        }
    }

    fun clearUpdate() {
        _updateMessage.value = null
        _updateUrl.value = null
        _updateInfo.value = null
        _downloadProgress.value = null
    }

    /** 应用内下载：APK 流式下载到 cache/update（带进度），完成后 FileProvider 调系统安装器 */
    fun downloadUpdate(context: Context) {
        val info = _updateInfo.value ?: return
        if (_downloadProgress.value != null) return
        viewModelScope.launch {
            _downloadProgress.value = 0
            val dir = File(context.cacheDir, "update")
            dir.mkdirs()
            val file = File(dir, "v2ex-native-${info.version}-release.apk")
            val downloaded =
                withContext(Dispatchers.IO) {
                    runCatching { UpdateChecker.download(info.apkUrl, file) { _downloadProgress.value = it } }
                        .getOrDefault(false)
                }
            _downloadProgress.value = null
            if (!downloaded) {
                _message.value = "下载失败：请重试或用浏览器打开下载"
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            clearUpdate()
        }
    }
}
