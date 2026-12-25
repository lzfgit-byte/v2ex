package com.v2exnative.core.data.net

import android.content.Context
import com.v2exnative.core.data.CheckinStore
import com.v2exnative.core.data.NavNodesStore
import com.v2exnative.core.data.RecentTopicsStore
import com.v2exnative.core.data.parse.MyParser
import com.v2exnative.core.data.parse.MemberParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * V2EX 站点客户端：所有接口都是「抓 HTML 页面 + jsoup 解析」，
 * 登录态靠 Cookie（对应 V2Fun 的 axios 实例 + Cookie 管理）。
 */
class V2exClient(
    context: Context,
    proxyStore: ProxyStore,
    private val domainStore: DomainStore,
    private val recentTopicsStore: RecentTopicsStore? = null,
    private val navNodesStore: NavNodesStore? = null,
    private val imgurUploadStore: ImgurUploadStore? = null,
    private val checkinStore: CheckinStore? = null,
) {
    val cookieJar = PersistentCookieJar(context)
    val profileStore = ProfileStore()

    /**
     * 登录会话主机：V2EX 的登录 cookie（PB3_SESSION）是 host-only 的，
     * 登录发生在 302 后的边缘节点（如 edge.v2ex.com），之后所有请求必须发往
     * 同一主机，否则 www 会话视为匿名、页面解析会把登录态清空。持久化以便重启续用。
     */
    private val sessionPrefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _sessionOrigin =
        MutableStateFlow(sessionPrefs.getString("origin", null)?.takeIf { isValidOrigin(it) })
    val sessionOrigin: StateFlow<String?> = _sessionOrigin.asStateFlow()

    init {
        // 清掉非法的历史值（旧版本 2FA 路径曾写入 "null://null"），避免 baseUrl 指向非法地址
        val stored = sessionPrefs.getString("origin", null)
        if (stored != null && !isValidOrigin(stored)) {
            sessionPrefs.edit().remove("origin").apply()
        }
    }

    fun setSessionOrigin(origin: String?) {
        val valid = origin != null && isValidOrigin(origin)
        sessionPrefs.edit().putString("origin", if (valid) origin else null).apply()
        _sessionOrigin.value = if (valid) origin else null
    }

    /** 会话主机必须是合法 http(s) origin；非法值（如空 baseUri 算出的 "null://null"）一律拒绝 */
    private fun isValidOrigin(origin: String): Boolean =
        try {
            val uri = URI(origin)
            (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }

    private var resumeAttempted = false

    /**
     * 重启后恢复登录态。实测 V2EX 登录重定向链会在默认主机 www 也下发会话 cookie，
     * 因此先直接试 www 首页（会话在 www 即登录，无需固定主机）；www 匿名时再退回到
     * 「/signin 302 边缘节点」的老探测路径（会话只存在于边缘主机的极端情况）。
     * force：多账号切换后强制重新探测（进程内只探测一次的幂等保护跳过）。
     */
    suspend fun resumeSession(force: Boolean = false) {
        if (resumeAttempted && !force) return
        resumeAttempted = true
        // 代理链路偶发瞬断（连接 000），重试一次避免误判为会话失效
        repeat(2) { attempt ->
            if (probeHome(DEFAULT_BASE_URL) || resumeOnce()) {
                refreshBalance()
                return
            }
            if (attempt == 0) delay(1500)
        }
    }

    /** 登录态首页 Rightbar 已不含余额区；金/银/铜币需单独取 /balance 的「当前账户余额」 */
    suspend fun refreshBalance() {
        if (profileStore.profile.value == null) return
        try {
            val balance = MemberParser.parseCurrentBalance(getDocument("/balance"))
            profileStore.updateBalance(balance.gold, balance.silver, balance.bronze)
        } catch (_: Exception) {
            // 失败保持旧值，等下次刷新
        }
    }

    /** 登录成功后确认会话主机：www 已登录则用默认主机；否则尝试登录发生的主机 */
    suspend fun adoptSessionHost(loginOrigin: String) {
        if (probeHome(DEFAULT_BASE_URL)) return
        if (probeHome(loginOrigin)) setSessionOrigin(loginOrigin)
    }

    /** 直接请求某主机首页并判断是否登录（handleHtml 顺带刷新 profileStore） */
    private suspend fun probeHome(origin: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val request =
                    Request.Builder().url("$origin/").header("User-Agent", USER_AGENT).get().build()
                okHttp.newCall(request).execute().use { handleResponse(it) }
                profileStore.profile.value != null
            } catch (_: Exception) {
                false
            }
        }

    /** 单次探测：www /signin 302 的边缘主机首页是否仍登录；是则持久化该主机 */
    private suspend fun resumeOnce(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val request =
                    Request.Builder().url("$baseUrl/signin").header("User-Agent", USER_AGENT).get().build()
                val location =
                    okHttpNoRedirect.newCall(request).execute().use { resp ->
                        if (resp.code in 300..399) resp.header("Location") else null
                    }
                if (location == null || !location.startsWith("http")) return@withContext false
                val edgeOrigin = originOf(location)
                if (probeHome(edgeOrigin)) {
                    setSessionOrigin(edgeOrigin)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }

    /** 当前站点根地址：自定义域名 > 登录会话主机 > 默认站点 */
    val baseUrl: String
        get() = domainStore.domain.value ?: _sessionOrigin.value ?: DEFAULT_BASE_URL

    /** 进程级静态缓存：平时不会改变的接口（样式表、全量节点表等）首次拉取后缓存文本，
     *  应用退出前一直有效；缓存命中不发请求（审计里也不再出现重复条目） */
    private val staticCache = ConcurrentHashMap<String, String>()

    /** 缓存键：去掉主机只留路径与查询——同一路径在不同边缘主机内容一致，避免按主机重复拉取 */
    private fun staticCacheKey(url: String): String =
        runCatching {
                val uri = URI(url)
                uri.path + uri.rawQuery?.let { "?$it" }.orEmpty()
            }
            .getOrDefault(url)

    /** 读静态资源文本：缓存命中直接返回，未命中走网络并写入缓存；
     *  suspend + IO 调度：任何线程调用都安全（阻塞网络在主线程会被平台拦截抛异常） */
    suspend fun getStaticText(url: String): String =
        staticCache[staticCacheKey(url)]
            ?: withContext(Dispatchers.IO) {
                val request =
                    Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
                val text =
                    okHttp.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw V2exHttpException(response.code, response.message)
                        }
                        response.body?.string() ?: throw V2exBizError("空响应")
                    }
                text.also { staticCache[staticCacheKey(url)] = it }
            }

    /** 代理选择器：连接时实时读取代理设置，公开给正文图片加载器复用 */
    val proxySelector: ProxySelector = SettingsProxySelector(proxyStore)

    private val okHttp: OkHttpClient =
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .proxySelector(proxySelector)
            // 网络审计：记录各请求地址 / 请求体 / 响应体与是否经代理（最近 100 条倒序）
            .addInterceptor(NetworkAuditInterceptor(proxyStore))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

    /** 不自动跟随重定向的克隆：用于读取 302 Location（恢复登录态探测） */
    private val okHttpNoRedirect: OkHttpClient = okHttp.newBuilder().followRedirects(false).build()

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
        val (body, finalUrl) = executePost(path, params, referer)
        handleHtml(body, finalUrl)
    }

    /** POST 表单，返回原始响应文本（用于响应为 JSON 的接口，如投票） */
    suspend fun postFormRaw(
        path: String,
        params: Map<String, String>,
        referer: String? = null,
    ): String = executePost(path, params, referer).first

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
            val (body, finalUrl) = executePost(path, params, referer)
            Pair(handleHtml(body, finalUrl), finalUrl)
        }

    /** 执行 POST 表单，返回（响应体, 最终 URL）；最终 URL 作为文档 baseUri，保证解析与登录态刷新基于真实响应主机 */
    private suspend fun executePost(
        path: String,
        params: Map<String, String>,
        referer: String?,
    ): Pair<String, String> =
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
                val body = response.body?.string() ?: throw V2exBizError("空响应")
                body to response.request.url.toString()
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
                            if (link != null) {
                                // 匿名上传无账号列表：记到本机上传记录供查看
                                imgurUploadStore?.record(link)
                                return@use link
                            }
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

    private suspend fun handleResponse(response: Response): Document {
        if (!response.isSuccessful) {
            throw V2exHttpException(response.code, response.message)
        }
        val body = response.body?.string() ?: throw V2exBizError("空响应")
        return handleHtml(body, response.request.url.toString())
    }

    /** 解析 HTML 但不抛 problem（登录 2FA 页自带"请输入验证码"提示） */
    suspend fun parseDocument(body: String, baseUri: String): Document =
        handleHtml(body, baseUri, throwOnProblem = false)

    private suspend fun handleHtml(body: String, baseUri: String = "", throwOnProblem: Boolean = true): Document {
        val document = Jsoup.parse(body, baseUri)

        // 站点 problem 区块视为业务错误（与 V2Fun 的响应拦截器一致）；
        // 嵌套层级因页面而异（创作页报错重渲染为 #Main > div.box > div.box > form > div.problem），
        // 子选择器会漏掉、真实原因被吞成通用错误，故用后代选择器兜全
        if (throwOnProblem) {
            val problem =
                document.selectFirst("#Main .problem ul li")?.text()?.trim()
                    ?: document.selectFirst(".problem ul li")?.text()?.trim()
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
                // 侧栏活跃度进度条：随登录态在响应钩子刷新（区块存在才更新）；
                // 档位色非固定：从页面链接样式表解析（href 变化才重拉一次）
                checkinStore?.let { store ->
                    refreshActivityTierColors(document, store)
                    MemberParser.parseActivityBar(document, store.tierColors.value)
                        ?.let(store::updateActivityBar)
                }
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

        // 顺带更新最近浏览与节点导航（与 V2Fun 的 updateRecentTopics / updateNavNodes 一致）
        try {
            if (recentTopicsStore != null && document.selectFirst("#my-recent-topics") != null) {
                recentTopicsStore.updateFromPage(MyParser.parseRecentTopics(document))
            }
            if (navNodesStore != null) {
                val navGroups = MyParser.parseNavNodeGroups(document)
                if (navGroups.isNotEmpty()) navNodesStore.save(navGroups)
            }
        } catch (_: Exception) {
            // 解析失败不影响主流程
        }

        return document
    }

    /** 活跃度进度条档位色样式表地址：变化才重拉一次 */
    private var activityCssHref: String? = null

    /** 从页面链接样式表解析活跃度进度条填充档位色表（站点颜色非固定）；失败保留内置兜底 */
    private suspend fun refreshActivityTierColors(document: Document, store: CheckinStore) {
        val href = document.selectFirst("link[rel=stylesheet]")?.attr("href")
        if (href.isNullOrEmpty() || href == activityCssHref) return
        val cssText =
            runCatching { getStaticText(URI(document.baseUri()).resolve(href).toString()) }
                .getOrNull()
                ?: return // 拉取失败不记 href，下次解析再试；保留内置兜底色
        activityCssHref = href
        store.updateTierColors(MemberParser.extractActivityTierColors(cssText))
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
    val scheme = uri.scheme ?: return ""
    val host = uri.host ?: return ""
    val port = uri.port
    val suffix =
        when {
            port == -1 -> ""
            port == 443 && uri.scheme == "https" -> ""
            port == 80 && uri.scheme == "http" -> ""
            else -> ":$port"
        }
    return "$scheme://$host$suffix"
}
