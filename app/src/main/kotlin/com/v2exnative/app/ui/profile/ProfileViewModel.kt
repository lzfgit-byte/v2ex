package com.v2exnative.app.ui.profile

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.BuildConfig
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.GithubReleaseParser
import com.v2exnative.core.model.ReleaseInfo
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
import java.io.File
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

    /** 有新版本时的 release 信息（更新日志 + APK 直链）；拉取失败为 null */
    private val _updateInfo = MutableStateFlow<ReleaseInfo?>(null)
    val updateInfo: StateFlow<ReleaseInfo?> = _updateInfo.asStateFlow()

    /** 应用内下载进度（百分比）；null 未在下载 */
    private val _downloadProgress = MutableStateFlow<Int?>(null)
    val downloadProgress: StateFlow<Int?> = _downloadProgress.asStateFlow()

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
                _updateInfo.value =
                    runCatching { withContext(Dispatchers.IO) { GitHubReleases.releaseInfo(release.second) } }
                        .getOrNull()
            } else {
                _updateMessage.value = "当前已是最新版本 ${current}"
            }
            _checkingUpdate.value = false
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
                    runCatching { GitHubReleases.download(info.apkUrl, file) { _downloadProgress.value = it } }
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

    /** GitHub Releases latest：仓库 lzfgit-byte/v2ex；web /latest 302 到 tag 页取最终地址
     *  （REST API 无令牌共享出口 IP 易 403 限流，web 页不限流） */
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
                    .url("https://github.com/lzfgit-byte/v2ex/releases/latest")
                    .header("User-Agent", V2exClient.USER_AGENT)
                    .get()
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val url = response.request.url.toString()
                val tag = Regex("/releases/tag/([^/?#]+)").find(url)?.groupValues?.get(1)
                    ?: return null
                return tag to url
            }
        }

        /** release 页：只拉 HTML，更新日志与直链解析在 core/data 解析器 */
        fun releaseInfo(pageUrl: String): ReleaseInfo? {
            val request =
                Request.Builder().url(pageUrl).header("User-Agent", V2exClient.USER_AGENT).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                return GithubReleaseParser.parseReleasePage(response.body?.string().orEmpty(), pageUrl)
            }
        }

        /** APK 流式下载落到文件，回调百分比进度 */
        fun download(url: String, file: File, onProgress: (Int) -> Unit): Boolean {
            val request =
                Request.Builder().url(url).header("User-Agent", V2exClient.USER_AGENT).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val total = response.body?.contentLength() ?: -1L
                val input = response.body?.byteStream() ?: return false
                input.use { source ->
                    file.outputStream().use { sink ->
                        val buffer = ByteArray(16 * 1024)
                        var done = 0L
                        while (true) {
                            val read = source.read(buffer)
                            if (read < 0) break
                            sink.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            return true
        }
    }
}
