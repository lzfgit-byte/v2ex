package com.v2exnative.app.ui.proxy

import androidx.lifecycle.ViewModel
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.ProxyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ProxyViewModel : ViewModel() {

    val proxyConfig: StateFlow<ProxyStore.ProxyConfig> = V2ex.proxyStore.config

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun saveProxy(enabled: Boolean, host: String, portText: String) {
        val port = portText.trim().toIntOrNull()
        if (enabled && (host.isBlank() || port == null || port !in 1..65535)) {
            _message.value = "请输入有效的代理地址和端口"
            return
        }
        V2ex.proxyStore.set(enabled, host, port ?: 0)
        _message.value = "代理已保存，新连接立即生效"
    }

    fun clearMessage() {
        _message.value = null
    }
}
