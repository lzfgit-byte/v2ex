package com.v2exnative.core.data.net

import android.content.Context
import com.v2exnative.core.data.parse.MemberParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * V2EX 站点客户端：所有接口都是「抓 HTML 页面 + jsoup 解析」，
 * 登录态靠 Cookie（对应 V2Fun 的 axios 实例 + Cookie 管理）。
 */
class V2exClient(
    context: Context,
    proxyStore: ProxyStore,
    private val domainStore: DomainStore,
) {
    val cookieJar = PersistentCookieJar(context)
    val profileStore = ProfileStore()

    /** 当前站点根地址：自定义域名优先，未设置时用默认站点 */
    val baseUrl: String
        get() = domainStore.domain.value ?: DEFAULT_BASE_URL

    /** 代理选择器：连接时实时读取代理设置，公开给正文图片加载器复用 */
    val proxySelector: ProxySelector = SettingsProxySelector(proxyStore)

    private val okHttp: OkHttpClient =
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .proxySelector(proxySelector)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

    /** GET 页面并解析为 jsoup Document；自动处理 problem 区块、刷新登录态 */
    suspend fun getDocument(path: String, query: Map<String, String> = emptyMap()): Document =
        withContext(Dispatchers.IO) {
            val url = buildUrl(path, query)
            val request =
                Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { handleResponse(it) }
        }

    /** POST 表单并解析为 jsoup Document */
    suspend fun postForm(
        path: String,
        params: Map<String, String>,
        referer: String? = null,
    ): Document = withContext(Dispatchers.IO) {
        val raw = postFormRaw(path, params, referer)
        handleHtml(raw)
    }

    /** POST 表单，返回原始响应文本（用于响应为 JSON 的接口，如投票） */
    suspend fun postFormRaw(
        path: String,
        params: Map<String, String>,
        referer: String? = null,
    ): String =
        withContext(Dispatchers.IO) {
            val url = buildUrl(path, emptyMap())
            val form = FormBody.Builder()
            params.forEach { (key, value) -> form.add(key, value) }
            val builder =
                Request.Builder().url(url).header("User-Agent", USER_AGENT).post(form.build())
            referer?.let {
                val ref = if (it.startsWith("http")) it else "$baseUrl$it"
                builder.header("Referer", ref).header("Origin", originOf(url))
            }
            okHttp.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw V2exHttpException(response.code, response.message)
                }
                response.body?.string() ?: throw V2exBizError("空响应")
            }
        }

    /** POST（查询参数拼在 URL 上、无表单体），如 /delete/notification/{id}?once= */
    suspend fun postWithQuery(
        path: String,
        query: Map<String, String> = emptyMap(),
        referer: String? = null,
    ): Document =
        withContext(Dispatchers.IO) {
            val builder =
                Request.Builder().url(buildUrl(path, query)).header("User-Agent", USER_AGENT)
                    .post(FormBody.Builder().build())
            referer?.let { builder.header("Referer", "$baseUrl$referer") }
            okHttp.newCall(builder.build()).execute().use { handleResponse(it) }
        }

    /** POST 表单并返回（最终文档, 最终 URL）；用于依赖重定向目标的写操作（如发帖后跳 /t/{id}） */
    suspend fun postFormRedirect(
        path: String,
        params: Map<String, String>,
        referer: String? = null,
    ): Pair<Document, String> =
        withContext(Dispatchers.IO) {
            val form = FormBody.Builder()
            params.forEach { (key, value) -> form.add(key, value) }
            val builder =
                Request.Builder().url(buildUrl(path, emptyMap())).header("User-Agent", USER_AGENT)
                    .post(form.build())
            referer?.let {
                builder.header("Referer", "$baseUrl$referer").header("Origin", baseUrl)
            }
            okHttp.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw V2exHttpException(response.code, response.message)
                }
                val body = response.body?.string() ?: throw V2exBizError("空响应")
                Pair(handleHtml(body, response.request.url.toString()), response.request.url.toString())
            }
        }

    /** 拉取图片（带 Cookie，用于验证码等受保护资源） */
    suspend fun fetchImageBytes(url: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val resolved =
                when {
                    url.startsWith("http") -> url
                    url.startsWith("//") -> "https:$url"
                    else -> "$baseUrl$url"
                }
            val request =
                Request.Builder().url(resolved).header("User-Agent", USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.bytes()
            }
        }

    /** 请求外部主机（如 SOV2EX 搜索接口），返回原始文本 */
    suspend fun getExternalText(url: String, query: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val fullUrl =
                if (query.isEmpty()) {
                    url
                } else {
                    val encoded =
                        query.entries.joinToString("&") { (key, value) ->
                            "${java.net.URLEncoder.encode(key, "UTF-8")}=${java.net.URLEncoder.encode(value, "UTF-8")}"
                        }
                    "$url${if (url.contains("?")) "&" else "?"}$encoded"
                }
            val request =
                Request.Builder().url(fullUrl).header("User-Agent", USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw V2exHttpException(response.code, response.message)
                }
                response.body?.string() ?: throw V2exBizError("空响应")
            }
        }

    /**
     * 上传图片到 Imgur（对应 V2Next 脚本的发帖/回复传图功能）：
     * multipart 字段 `image` + `Authorization: Client-ID`（公开客户端池随机取），
     * 成功后返回图片直链（如 https://i.imgur.com/xxxx.png）。
     */
    suspend fun uploadImageToImgur(bytes: ByteArray, mimeType: String): String =
        withContext(Dispatchers.IO) {
            val mediaType = (if (mimeType.startsWith("image/")) mimeType else "image/jpeg").toMediaType()
            var lastError: String? = null
            repeat(3) { attempt ->
                val clientId = IMGUR_CLIENT_IDS.random()
                val form =
                    MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart(
                            "image",
                            "upload.png",
                            bytes.toRequestBody(mediaType),
                        )
                        .build()
                val request =
                    Request.Builder()
                        .url(IMGUR_UPLOAD_URL)
                        .header("Authorization", "Client-ID $clientId")
                        .header("User-Agent", USER_AGENT)
                        .post(form)
                        .build()
                try {
                    okHttp.newCall(request).execute().use { response ->
                        val text = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            val link =
                                Regex("\"link\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                            if (link != null) return@use link
                            lastError = "上传响应缺少 link"
                        } else if (response.code == 403 || text.contains("region")) {
                            lastError = "上传失败 403：Imgur 区域限制，请切换代理节点后重试"
                        } else {
                            lastError = "上传失败 ${response.code}"
                        }
                        null
                    }?.let { return@withContext it }
                } catch (error: Exception) {
                    lastError = error.message
                }
            }
            throw V2exBizError(lastError ?: "图片上传失败")
        }

    fun resolveUrl(path: String): String =
        if (path.startsWith("http")) path else "$baseUrl$path"

    private fun buildUrl(path: String, query: Map<String, String>): String {
        val full =
            if (path.startsWith("http")) path
            else baseUrl + (if (path.startsWith("/")) path else "/$path")
        val builder = StringBuilder(full)
        if (query.isNotEmpty()) {
            builder.append('?')
            builder.append(
                query.entries.joinToString("&") { (key, value) ->
                    "${java.net.URLEncoder.encode(key, "UTF-8")}=${java.net.URLEncoder.encode(value, "UTF-8")}"
                }
            )
        }
        return builder.toString()
    }

    private fun handleResponse(response: Response): Document {
        if (!response.isSuccessful) {
            throw V2exHttpException(response.code, response.message)
        }
        val body = response.body?.string() ?: throw V2exBizError("空响应")
        return handleHtml(body, response.request.url.toString())
    }

    /** 解析 HTML 但不抛 problem（登录 2FA 页自带"请输入验证码"提示） */
    fun parseDocument(body: String, baseUri: String): Document =
        handleHtml(body, baseUri, throwOnProblem = false)

    private fun handleHtml(body: String, baseUri: String = "", throwOnProblem: Boolean = true): Document {
        val document = Jsoup.parse(body, baseUri)

        // 站点 problem 区块视为业务错误（与 V2Fun 的响应拦截器一致）
        if (throwOnProblem) {
            val problem =
                document.selectFirst("#Main > div.box > div.problem > ul > li")?.text()?.trim()
            if (!problem.isNullOrEmpty()) {
                throw V2exBizError(problem)
            }
        }

        // 顺带刷新登录态（与 V2Fun 的 updateProfile 一致）
        try {
            val hasProfile =
                document.selectFirst("#Rightbar #money") != null ||
                    document.selectFirst("#Rightbar #member-activity") != null ||
                    document.selectFirst("#Rightbar .light-toggle") != null
            if (hasProfile) {
                MemberParser.parseProfile(document)?.let(profileStore::update)
            } else if (
                document.selectFirst("#Top div.tools > a:nth-child(3)")
                    ?.attr("href")
                    ?.contains("signin") == true
            ) {
                profileStore.reset()
            }
        } catch (_: Exception) {
            // 解析失败不影响主流程
        }

        return document
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://www.v2ex.com"
        const val IMGUR_UPLOAD_URL = "https://api.imgur.com/3/upload"

        /** 匿名上传客户端池（来自 V2Next 脚本），随机取用分摊配额 */
        val IMGUR_CLIENT_IDS =
            listOf(
                "3107b9ef8b316f3",
                "442b04f26eefc8a",
                "59cfebe717c09e4",
                "60605aad4a62882",
                "6c65ab1d3f5452a",
                "83e123737849aa9",
                "9311f6be1c10160",
                "c4a4a563f698595",
                "81be04b9e4a08ce",
            )

        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}

/** 按 [ProxyStore] 的当前设置选择代理；未启用时直连 */
private class SettingsProxySelector(private val proxyStore: ProxyStore) : ProxySelector() {
    override fun select(address: URI): List<Proxy> {
        val config = proxyStore.config.value
        return if (config.enabled && config.host.isNotEmpty() && config.port in 1..65535) {
            listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(config.host, config.port)))
        } else {
            listOf(Proxy.NO_PROXY)
        }
    }

    override fun connectFailed(address: URI, socketAddress: SocketAddress?, ioException: IOException?) {
        // 连接失败由 OkHttp 常规错误处理抛出，这里无需额外动作
    }
}

/** 从 URL 取 origin（scheme://host[:port]），用于 Referer/Origin 与登录提交主机 */
internal fun originOf(url: String): String {
    val uri = URI(url)
    val port = uri.port
    val suffix =
        when {
            port == -1 -> ""
            port == 443 && uri.scheme == "https" -> ""
            port == 80 && uri.scheme == "http" -> ""
            else -> ":$port"
        }
    return "${uri.scheme}://${uri.host}$suffix"
}
