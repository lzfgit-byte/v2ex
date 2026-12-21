package com.v2exnative.core.data.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer

/** 审计记录的请求体文本长度上限（超长截断，multipart 二进制不展开） */
private const val MAX_REQUEST_BODY_CHARS = 4096

/** 单条网络审计记录：时间 / 方法 / 地址 / 请求体 / 状态 / 响应体（失败时带错误）/ 是否经代理 */
data class AuditEntry(
    val time: Long,
    val method: String,
    val url: String,
    val requestBody: String?,
    val status: Int,
    val responseBody: String?,
    val error: String? = null,
    val viaProxy: Boolean = false,
    val proxyAddress: String? = null,
)

/**
 * 网络审计：按时间倒序记录各请求的地址 / 请求体 / 响应体，
 * 仅保留最近 100 条（内存存储，重启清空）。
 */
object NetworkAudit {
    const val MAX_ENTRIES = 100

    private val _entries = MutableStateFlow<List<AuditEntry>>(emptyList())
    val entries: StateFlow<List<AuditEntry>> = _entries.asStateFlow()

    fun record(entry: AuditEntry) {
        _entries.update { (listOf(entry) + it).take(MAX_ENTRIES) }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}

/** OkHttp 审计拦截器：记录请求地址、请求体、响应体与是否经代理；二进制响应记尺寸标记不展开 */
class NetworkAuditInterceptor(private val proxyStore: ProxyStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val requestBody = request.body?.let { peekRequestBody(it) }
        val start = System.currentTimeMillis()
        val (viaProxy, proxyAddress) = currentProxy()
        return try {
            val response = chain.proceed(request)
            NetworkAudit.record(
                AuditEntry(
                    time = start,
                    method = request.method,
                    url = request.url.toString(),
                    requestBody = requestBody,
                    status = response.code,
                    responseBody = peekResponseBody(response),
                    viaProxy = viaProxy,
                    proxyAddress = proxyAddress,
                )
            )
            response
        } catch (error: Throwable) {
            NetworkAudit.record(
                AuditEntry(
                    time = start,
                    method = request.method,
                    url = request.url.toString(),
                    requestBody = requestBody,
                    status = 0,
                    responseBody = null,
                    error = error.message,
                    viaProxy = viaProxy,
                    proxyAddress = proxyAddress,
                )
            )
            throw error
        }
    }

    /** 当前是否经代理（与 SettingsProxySelector 同判定：启用 + 地址非空 + 端口合法），返回标记与代理地址 */
    private fun currentProxy(): Pair<Boolean, String?> {
        val config = proxyStore.config.value
        val via = config.enabled && config.host.isNotEmpty() && config.port in 1..65535
        return via to if (via) "${config.host}:${config.port}" else null
    }

    /** 请求体可重复读（FormBody/MultipartBody），writeTo 不消费；超长截断（multipart 二进制） */
    private fun peekRequestBody(body: RequestBody): String {
        val buffer = Buffer()
        body.writeTo(buffer)
        val text = buffer.readUtf8()
        return if (text.length > MAX_REQUEST_BODY_CHARS) {
            text.take(MAX_REQUEST_BODY_CHARS) + "…(截断)"
        } else {
            text
        }
    }

    /** peekBody 读副本不消费原响应体；二进制响应不展开为文本 */
    private fun peekResponseBody(response: Response): String? {
        val body = response.body ?: return null
        val subtype = body.contentType()?.subtype?.lowercase() ?: ""
        val isText =
            subtype.contains("text") || subtype.contains("json") || subtype.contains("xml") ||
                subtype.contains("html")
        return if (isText) response.peekBody(Long.MAX_VALUE).string()
        else "<二进制 ${body.contentLength()} 字节>"
    }
}
