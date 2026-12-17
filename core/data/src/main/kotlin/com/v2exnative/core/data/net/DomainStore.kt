package com.v2exnative.core.data.net

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 自定义站点域名：对应 V2Fun 的 baseUrlAtom / ConfigureDomainScreen。
 * 为空时使用默认 `https://www.v2ex.com`；修改后对新请求立即生效。
 */
class DomainStore(context: Context) {

    private val prefs = context.getSharedPreferences("domain", Context.MODE_PRIVATE)

    private val _domain = MutableStateFlow(load())
    val domain: StateFlow<String?> = _domain.asStateFlow()

    private fun load(): String? =
        prefs.getString("domain", "")?.trim()?.ifBlank { null }?.let { normalize(it) }

    fun set(domain: String?) {
        val normalized = domain?.trim()?.ifBlank { null }?.let { normalize(it) }
        prefs.edit().putString("domain", normalized.orEmpty()).apply()
        _domain.value = normalized
    }

    /** 统一为 https://host 形式（去掉协议前缀与路径、末尾斜杠） */
    private fun normalize(raw: String): String {
        val withoutScheme = raw.removePrefix("https://").removePrefix("http://")
        val host = withoutScheme.substringBefore("/").trimEnd('/')
        return if (host.isEmpty()) raw.trim().trimEnd('/') else "https://$host"
    }
}