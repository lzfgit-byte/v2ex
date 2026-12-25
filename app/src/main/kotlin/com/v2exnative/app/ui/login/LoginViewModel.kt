package com.v2exnative.app.ui.login

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.repo.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

class LoginViewModel : ViewModel() {

    data class UiState(
        val loadingInfo: Boolean = false,
        val info: AuthRepository.SigninInfo? = null,
        /** 验证码图片（经 Cookie 会话拉取后解码） */
        val captcha: androidx.compose.ui.graphics.ImageBitmap? = null,
        val username: String = "",
        val password: String = "",
        val code: String = "",
        val twoStepCode: String = "",
        val submitting: Boolean = false,
        val error: String? = null,
        /** 非空表示进入两步验证（2FA）步骤 */
        val twoStepOnce: String? = null,
        /** 2FA 页所在边缘主机 origin */
        val twoStepOrigin: String? = null,
        val success: Boolean = false,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun loadInfo() {
        viewModelScope.launch {
            // 不清除 error：登录失败后刷新验证码时保留服务器返回的原因，供界面展示
            _uiState.update { it.copy(loadingInfo = true) }
            try {
                val info = V2ex.authRepository.signinInfo()
                val captcha =
                    info.captchaUrl?.let { url ->
                        V2ex.client.fetchImageBytes(url)?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }
                    }
                _uiState.update { it.copy(loadingInfo = false, info = info, captcha = captcha) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loadingInfo = false, error = ErrorText.describe(error, "登录页加载失败"))
                }
            }
        }
    }

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value) }
    }

    fun onCodeChange(value: String) {
        _uiState.update { it.copy(code = value) }
    }

    fun onTwoStepCodeChange(value: String) {
        _uiState.update { it.copy(twoStepCode = value) }
    }

    fun submit() {
        val state = _uiState.value
        val info = state.info ?: return
        if (state.submitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, error = null) }
            try {
                val outcome =
                    V2ex.authRepository.signin(state.username, state.password, state.code, info)
                if (outcome.need2fa) {
                    _uiState.update {
                        it.copy(
                            submitting = false,
                            twoStepOnce = outcome.once,
                            twoStepOrigin = outcome.formOrigin,
                        )
                    }
                } else {
                    // 登录成功：会话记入多账号列表并标为当前账号（支持多账号切换）
                    V2ex.authRepository.captureAccount(state.username)
                    _uiState.update { it.copy(submitting = false, success = true) }
                    // 登录成功即拉取用户标签（Cookie 已写入，无需等页面解析登录态）
                    viewModelScope.launch { runCatching { V2ex.tagRepository.refresh() } }
                    viewModelScope.launch { runCatching { V2ex.homeTabsStore.refreshFromNotes() } }
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(submitting = false, error = ErrorText.describe(error, "登录失败"))
                }
                // 失败后刷新验证码与 once（与 V2Fun 行为一致）
                loadInfo()
            }
        }
    }

    fun submit2fa() {
        val state = _uiState.value
        val once = state.twoStepOnce ?: return
        val origin = state.twoStepOrigin ?: return
        if (state.submitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, error = null) }
            try {
                V2ex.authRepository.twoStepSignin(state.twoStepCode, once, origin)
                // 2FA 登录成功：会话记入多账号列表并标为当前账号
                V2ex.authRepository.captureAccount(state.username)
                _uiState.update { it.copy(submitting = false, success = true) }
                // 2FA 登录成功同样拉取用户标签
                viewModelScope.launch { runCatching { V2ex.tagRepository.refresh() } }
                viewModelScope.launch { runCatching { V2ex.homeTabsStore.refreshFromNotes() } }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(submitting = false, error = ErrorText.describe(error, "登录失败"))
                }
            }
        }
    }
}
