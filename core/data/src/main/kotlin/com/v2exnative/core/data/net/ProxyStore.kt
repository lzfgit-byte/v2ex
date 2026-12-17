package com.v2exnative.core.data.net

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 网络代理设置：OkHttp 在建立连接时实时读取，修改后对新连接立即生效。
 * 端口以字符串持久化（便于外部工具直接写入 SharedPreferences）。
 */
class ProxyStore(context: Context) {

    data class ProxyConfig(val enabled: Boolean, val host: String, val port: Int)

    private val prefs = context.getSharedPreferences("proxy", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ProxyConfig> = _config.asStateFlow()

    private fun load(): ProxyConfig =
        ProxyConfig(
            enabled = prefs.getBoolean("enabled", false),
            host = prefs.getString("host", "").orEmpty(),
            port = prefs.getString("port", "").orEmpty().toIntOrNull() ?: 0,
        )

    fun set(enabled: Boolean, host: String, port: Int) {
        val trimmedHost = host.trim()
        prefs.edit()
            .putBoolean("enabled", enabled)
            .putString("host", trimmedHost)
            .putString("port", if (port > 0) port.toString() else "")
            .apply()
        _config.value = ProxyConfig(enabled, trimmedHost, port)
    }
}