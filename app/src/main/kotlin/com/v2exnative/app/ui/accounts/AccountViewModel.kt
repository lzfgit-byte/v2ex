package com.v2exnative.app.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 账号管理：多账号列表、切换、移除与添加账号入口。
 * 切换 = 整体换回目标账号的 cookie 快照并重新探测登录态；成功后按账号重拉
 * 用户标签与首页板块配置（两者仅登录/登录态恢复时拉取，与登录页行为一致）。
 */
class AccountViewModel : ViewModel() {

    val accounts: StateFlow<List<AccountStore.Account>> = V2ex.accountStore.accounts
    val activeUsername: StateFlow<String?> = V2ex.authRepository.activeUsername
    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile

    /** 切换中的用户名（该行显示 loading）；null 未在切换 */
    private val _switchingUsername = MutableStateFlow<String?>(null)
    val switchingUsername: StateFlow<String?> = _switchingUsername.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun switchTo(username: String) {
        if (_switchingUsername.value != null || username == activeUsername.value) return
        viewModelScope.launch {
            _switchingUsername.value = username
            val logged = runCatching { V2ex.authRepository.switchAccount(username) }.getOrDefault(false)
            _switchingUsername.value = null
            if (logged) {
                viewModelScope.launch { runCatching { V2ex.tagRepository.refresh() } }
                viewModelScope.launch { runCatching { V2ex.homeTabsStore.refreshFromNotes() } }
                _message.value = "已切换到 $username"
            } else {
                _message.value = "登录态已失效，请重新登录"
            }
        }
    }

    /** 移除账号条目（仅本机记录；移除当前账号时同时清本地会话） */
    fun forget(username: String) {
        V2ex.authRepository.forgetAccount(username)
    }

    /** 添加账号：当前会话先记入列表，再清本地会话转匿名（调用方随后跳登录页） */
    fun beginAddAccount() {
        V2ex.authRepository.beginAddAccount()
    }

    fun clearMessage() {
        _message.value = null
    }
}