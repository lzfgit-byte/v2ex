package com.v2exnative.app.update

import com.v2exnative.app.BuildConfig
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.GithubReleaseParser
import com.v2exnative.core.model.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** 检出的新版本：tag 与 release 页地址（更新日志与 APK 直链手动检查时再拉取） */
data class NewVersion(val tag: String, val pageUrl: String)

/**
 * 更新检查单例（应用级状态，跨页面存活）：
 * - 启动后台静默检查：仅比对版本，有新版本时置红点状态，不弹窗；
 * - 手动检查：带 loading，结果驱动「我的」检查更新弹窗。
 * GitHub Releases latest 走 web /latest 302 取 tag（REST API 无令牌共享出口 IP 易 403 限流，web 页不限流）。
 */
object UpdateChecker {

    /** 有新版本（null 无更新或未检出）：驱动「检查更新」瓦片红点 */
    private val _newVersion = MutableStateFlow<NewVersion?>(null)
    val newVersion: StateFlow<NewVersion?> = _newVersion.asStateFlow()

    /** 手动检查进行中：瓦片 loading 标识、防重复点击 */
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** 手动检查结果（弹窗文案由调用方拼装） */
    sealed interface ManualResult {

        /** 拉取失败 */
        data object Failure : ManualResult

        /** 已是最新 */
        data class UpToDate(val current: String) : ManualResult

        /** 有新版本：tag、release 页地址与 release 信息（更新日志/APK 直链，拉取失败为 null） */
        data class Available(val tag: String, val pageUrl: String, val info: ReleaseInfo?) : ManualResult
    }

    private var launchProbed = false

    /** 应用启动后台静默检查：失败不打扰；有新版本仅置红点状态（每进程一次） */
    suspend fun checkSilently() {
        if (launchProbed) return
        launchProbed = true
        val latestTag =
            runCatching { withContext(Dispatchers.IO) { newerTags(BuildConfig.VERSION_NAME) } }
                .getOrNull()?.lastOrNull() ?: return
        _newVersion.value = NewVersion(latestTag, pageUrl(latestTag))
    }

    /** 手动检查：置 loading 后比对版本；有新版本再拉 release 页信息供弹窗 */
    suspend fun checkManual(): ManualResult {
        if (_checking.value) return ManualResult.Failure
        _checking.value = true
        try {
            val current = BuildConfig.VERSION_NAME
            val tags = runCatching { withContext(Dispatchers.IO) { newerTags(current) } }.getOrNull()
                ?: return ManualResult.Failure
            val latestTag = tags.lastOrNull()
            if (latestTag == null) {
                _newVersion.value = null
                return ManualResult.UpToDate(current)
            }
            _newVersion.value = NewVersion(latestTag, pageUrl(latestTag))
            // 错过的版本日志合并展示（升序逐版拉正文加版本标题）；APK 直链取最新版
            val info = runCatching { withContext(Dispatchers.IO) { combinedInfo(tags) } }.getOrNull()
            return ManualResult.Available(latestTag, pageUrl(latestTag), info)
        } finally {
            _checking.value = false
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

    private val client by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** web /latest 302 到 tag 页取最终地址解析 tag */
    private fun latest(): Pair<String, String>? {
        val request =
            Request.Builder()
                .url("https://github.com/lzfgit-byte/v2ex/releases/latest")
                .header("User-Agent", V2exClient.USER_AGENT)
                .get()
                .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val url = response.request.url.toString()
            val tag = Regex("/releases/tag/([^/?#]+)").find(url)?.groupValues?.get(1) ?: return null
            return tag to url
        }
    }

    /** release 页：只拉 HTML，更新日志与直链解析在 core/data 解析器 */
    private fun releaseInfo(pageUrl: String): ReleaseInfo? {
        val request =
            Request.Builder().url(pageUrl).header("User-Agent", V2exClient.USER_AGENT).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return GithubReleaseParser.parseReleasePage(response.body?.string().orEmpty(), pageUrl)
        }
    }

    /** release 页地址（web 路线不限流） */
    private fun pageUrl(tag: String) = "https://github.com/lzfgit-byte/v2ex/releases/tag/$tag"

    /** 拉 Releases Atom feed 文本（web 路线不限流） */
    private fun atom(): String? {
        val request =
            Request.Builder()
                .url("https://github.com/lzfgit-byte/v2ex/releases.atom")
                .header("User-Agent", V2exClient.USER_AGENT)
                .get()
                .build()
        client.newCall(request).execute().use { response ->
            return if (response.isSuccessful) response.body?.string() else null
        }
    }

    /** 新于当前的版本列表（升序、旧在前）：Atom feed 取 tag 逐段过滤；拉取失败回落 /latest 单标签 */
    private fun newerTags(current: String): List<String> {
        val tags =
            GithubReleaseParser.parseReleaseTags(atom().orEmpty())
                .distinct()
                .filter { isNewer(it, current) }
        if (tags.isEmpty()) {
            val single = latest()?.first ?: return emptyList()
            return if (isNewer(single, current)) listOf(single) else emptyList()
        }
        return tags.sortedWith { a, b ->
            when {
                isNewer(b, a) -> -1
                isNewer(a, b) -> 1
                else -> 0
            }
        }
    }

    /** 合并错过版本的更新日志：升序逐版拉 release 页解析正文加版本标题；APK 直链与页取最新版 */
    private fun combinedInfo(tags: List<String>): ReleaseInfo? {
        val latest = runCatching { releaseInfo(pageUrl(tags.last())) }.getOrNull() ?: return null
        val parts =
            tags.mapNotNull { tag ->
                val info =
                    if (tag == tags.last()) latest
                    else runCatching { releaseInfo(pageUrl(tag)) }.getOrNull()
                info?.let { tag to it.notesHtml }
            }
        return latest.copy(notesHtml = GithubReleaseParser.combineNotes(parts))
    }

    /** 语义化版本比较：latest 各段逐位大于 current 才提示更新；beta 后缀低于同序号正式版
     *  （正式取最高档），beta 测试包才能检出正式发版的更新 */
    internal fun isNewer(latest: String, current: String): Boolean {
        val left = versionParts(latest)
        val right = versionParts(current)
        for (index in 0 until max(left.size, right.size)) {
            val l = left.getOrElse(index) { 0 to 0 }
            val r = right.getOrElse(index) { 0 to 0 }
            if (l.first != r.first) return l.first > r.first
            if (l.second != r.second) return l.second > r.second
        }
        return false
    }

    /** 逐段解析：数字值 + 后缀档（betaN 取 N、无后缀取最高档，正式版高于同序号 beta） */
    internal fun versionParts(version: String): List<Pair<Int, Int>> =
        version.removePrefix("v").split('.').mapNotNull { part ->
            val trimmed = part.trim()
            val digits = trimmed.takeWhile { it.isDigit() }
            val num = digits.toIntOrNull() ?: return@mapNotNull null
            val suffix = trimmed.substring(digits.length)
            val rank =
                if (suffix.isEmpty()) Int.MAX_VALUE
                else suffix.filter { it.isDigit() }.toIntOrNull() ?: 0
            num to rank
        }
}
