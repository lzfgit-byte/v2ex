package com.v2exnative.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    // 登录态恢复由 MainActivity 启动时发起（resumeSession 幂等，重复调用不重复探测）

    val profile: StateFlow<Profile?> = V2ex.client.profileStore.profile
    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode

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

    /** 今天是否已签到（登录态探测 /mission/daily；无领取按钮即已签到） */
    private val _checkedIn = MutableStateFlow(false)
    val checkedIn: StateFlow<Boolean> = _checkedIn.asStateFlow()

    fun probeCheckin() {
        viewModelScope.launch {
            _checkedIn.value =
                runCatching { V2ex.authRepository.isCheckedInToday() }.getOrDefault(false)
        }
    }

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
                _checkedIn.value = true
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

    fun clearMessage() {
        _message.value = null
    }
}
