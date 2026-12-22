package com.v2exnative.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.BuildConfig
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.max

class ProfileViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    // 登录态恢复由 MainActivity 启动时发起（resumeSession 幂等，重复调用不重复探测）

    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile
    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode

    /** 未读通知数（右侧栏解析） */
    val notificationCount: StateFlow<Int> =
        V2ex.client.profileStore.profile
            .map { it?.myNotification ?: 0 }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                V2ex.client.profileStore.profile.value?.myNotification ?: 0,
            )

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
                _message.value = error.message ?: "签到失败"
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
                _message.value = error.message ?: "退出登录失败"
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    /** 检查更新进行中（弹窗结果前防重复点击） */
    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    /** 检查结果文案（null 不弹窗） */
    private val _updateMessage = MutableStateFlow<String?>(null)
    val updateMessage: StateFlow<String?> = _updateMessage.asStateFlow()

    /** 有新版本时的 release 页地址（null 无跳转） */
    private val _updateUrl = MutableStateFlow<String?>(null)
    val updateUrl: StateFlow<String?> = _updateUrl.asStateFlow()

    fun checkUpdate() {
        if (_checkingUpdate.value) return
        viewModelScope.launch {
            _checkingUpdate.value = true
            val release =
                runCatching { withContext(Dispatchers.IO) { GitHubReleases.latest() } }.getOrNull()
            val current = BuildConfig.VERSION_NAME
            if (release == null) {
                _updateMessage.value = "检查失败：无法获取 GitHub Releases 最新版本"
            } else if (isNewer(release.first, current)) {
                _updateMessage.value = "发现新版本 ${release.first}（当前 ${current}）"
                _updateUrl.value = release.second
            } else {
                _updateMessage.value = "当前已是最新版本 ${current}"
            }
            _checkingUpdate.value = false
        }
    }

    fun clearUpdate() {
        _updateMessage.value = null
        _updateUrl.value = null
    }

    /** 语义化版本比较：latest 各段逐位大于 current 才提示更新 */
    private fun isNewer(latest: String, current: String): Boolean {
        val left = versionParts(latest)
        val right = versionParts(current)
        for (index in 0 until max(left.size, right.size)) {
            val l = left.getOrElse(index) { 0 }
            val r = right.getOrElse(index) { 0 }
            if (l != r) return l > r
        }
        return false
    }

    private fun versionParts(version: String): List<Int> =
        version.removePrefix("v").split('.').mapNotNull { part ->
            part.trim().takeWhile { it.isDigit() }.toIntOrNull()
        }

    /** GitHub Releases latest：仓库 lzfgit-byte/v2ex；tag_name / html_url 正则提取免引 JSON 库 */
    private object GitHubReleases {
        private val client by lazy {
            OkHttpClient.Builder()
                .proxySelector(V2ex.client.proxySelector)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun latest(): Pair<String, String>? {
            val request =
                Request.Builder()
                    .url("https://api.github.com/repos/lzfgit-byte/v2ex/releases/latest")
                    .header("User-Agent", V2exClient.USER_AGENT)
                    .get()
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string() ?: return null
                val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                    ?: return null
                val url = Regex("\"html_url\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                    ?: return null
                return tag to url
            }
        }
    }
}
