package com.v2exnative.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.DomainStore
import com.v2exnative.core.data.net.ProxyStore
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile
    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode
    val proxyConfig: StateFlow<ProxyStore.ProxyConfig> = V2ex.proxyStore.config
    val domain: StateFlow<String?> = V2ex.domainStore.domain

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

    fun saveProxy(enabled: Boolean, host: String, portText: String) {
        val port = portText.trim().toIntOrNull()
        if (enabled && (host.isBlank() || port == null || port !in 1..65535)) {
            _message.value = "请输入有效的代理地址和端口"
            return
        }
        V2ex.proxyStore.set(enabled, host, port ?: 0)
        _message.value = "代理已保存，新连接立即生效"
    }

    /** 自定义域名：空 = 恢复默认 www.v2ex.com */
    fun saveDomain(domainText: String) {
        V2ex.domainStore.set(domainText.ifBlank { null })
        val saved = V2ex.domainStore.domain.value
        _message.value = if (saved != null) "域名已保存：$saved" else "已恢复默认域名"
    }

    fun clearMessage() {
        _message.value = null
    }
}
