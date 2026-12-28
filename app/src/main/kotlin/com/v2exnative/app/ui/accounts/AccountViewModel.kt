package com.v2exnative.app.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.ui.common.ErrorText
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.data.repo.AuthRepository
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 账号今日签到状态（进入账号管理页逐个探测） */
enum class AccountCheckinState {
    /** 探测中 */
    PROBING,

    /** 今日已签到 */
    CHECKED_IN,

    /** 今日未签到 */
    NOT_CHECKED_IN,

    /** 登录态已失效 */
    EXPIRED,
}

/**
 * 账号管理：多账号列表、切换、移除与添加账号入口，以及逐账号签到。
 * 切换 = 整体换回目标账号的 cookie 快照并重新探测登录态；成功后按账号重拉
 * 用户标签与首页板块配置（两者仅登录/登录态恢复时拉取，与登录页行为一致）。
 * 签到状态：进入页面逐个换回各账号会话探测今日签到情况，结束后恢复原会话；
 * 签到：当前账号直接在现有会话签到，其他账号临时换回其会话签到后恢复原会话。
 */
class AccountViewModel : ViewModel() {

    val accounts: StateFlow<List<AccountStore.Account>> = V2ex.accountStore.accounts
    val activeUsername: StateFlow<String?> = V2ex.authRepository.activeUsername
    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile

    /** 切换中的用户名（该行显示 loading）；null 未在切换 */
    private val _switchingUsername = MutableStateFlow<String?>(null)
    val switchingUsername: StateFlow<String?> = _switchingUsername.asStateFlow()

    /** 签到中的用户名（该行按钮显示 loading）；null 未在签到 */
    private val _checkingUsername = MutableStateFlow<String?>(null)
    val checkingUsername: StateFlow<String?> = _checkingUsername.asStateFlow()

    /** 各账号今日签到状态（无条目 = 未探测） */
    private val _checkinStates = MutableStateFlow<Map<String, AccountCheckinState>>(emptyMap())
    val checkinStates: StateFlow<Map<String, AccountCheckinState>> = _checkinStates.asStateFlow()

    /** 批量探测进行中（行交互临时锁定，避免会话争用） */
    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing.asStateFlow()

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

    /**
     * 进入页面逐个探测所有账号今日签到状态：依次临时换回各账号会话探测，
     * 全部完成后统一恢复原会话；探测失败不影响页面（状态保持原样）。
     */
    fun probeCheckinStates() {
        if (_probing.value || _checkingUsername.value != null) return
        val usernames = V2ex.accountStore.accounts.value.map { it.username }
        if (usernames.isEmpty()) return
        viewModelScope.launch {
            _probing.value = true
            val prevUsername = V2ex.accountStore.activeUsername.value
            try {
                for (username in usernames) {
                    _checkinStates.value =
                        _checkinStates.value + (username to AccountCheckinState.PROBING)
                    val checked =
                        runCatching { V2ex.authRepository.probeAccountCheckin(username) }
                            .getOrNull()
                    _checkinStates.value =
                        _checkinStates.value +
                            (
                                username to
                                    when (checked) {
                                        true -> AccountCheckinState.CHECKED_IN
                                        false -> AccountCheckinState.NOT_CHECKED_IN
                                        null -> AccountCheckinState.EXPIRED
                                    }
                            )
                }
            } catch (_: Exception) {
                // 探测失败不影响页面
            } finally {
                // 探测结束（含失败）统一恢复原会话，避免会话停留在非当前账号
                runCatching { V2ex.authRepository.restoreSession(prevUsername) }
                _probing.value = false
            }
        }
    }

    /** 对指定账号签到：当前账号直接在现有会话签到；其他账号临时换回其会话签到，
     *  完成后恢复原会话（不改变当前账号） */
    fun checkin(username: String) {
        if (_checkingUsername.value != null || _probing.value) return
        viewModelScope.launch {
            _checkingUsername.value = username
            try {
                val isCurrentSession =
                    username == activeUsername.value &&
                        V2ex.client.profileStore.profile.value != null
                if (isCurrentSession) {
                    val amount = V2ex.authRepository.dailyCheckin()
                    _checkinStates.value =
                        _checkinStates.value + (username to AccountCheckinState.CHECKED_IN)
                    _message.value =
                        if (amount > 0) "签到成功，已领取 $amount 铜币" else "今日已签到"
                } else {
                    when (val result = V2ex.authRepository.checkinSavedAccount(username)) {
                        null -> _message.value = "账号记录不存在"
                        AuthRepository.AccountCheckin.Expired -> {
                            _checkinStates.value =
                                _checkinStates.value + (username to AccountCheckinState.EXPIRED)
                            _message.value = "$username 登录态已失效，请重新登录"
                        }
                        AuthRepository.AccountCheckin.Already -> {
                            _checkinStates.value =
                                _checkinStates.value + (username to AccountCheckinState.CHECKED_IN)
                            _message.value = "$username 今日已签到"
                        }
                        is AuthRepository.AccountCheckin.Redeemed -> {
                            _checkinStates.value =
                                _checkinStates.value + (username to AccountCheckinState.CHECKED_IN)
                            _message.value = "$username 签到成功，已领取 ${result.amount} 铜币"
                        }
                    }
                }
            } catch (error: Exception) {
                _message.value = ErrorText.describe(error, "签到失败")
            }
            _checkingUsername.value = null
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