package com.v2exnative.core.data.net

import com.v2exnative.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局登录态：与 V2Fun 的 profileAtom 对应。
 *
 * V2EX 没有独立的「我的信息」接口，登录用户信息从任意页面右侧栏顺带解析；
 * 因此每次 HTML 响应都会尝试刷新它（见 [V2exClient]），页面出现登录链接时清空。
 */
class ProfileStore {

    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile.asStateFlow()

    fun update(profile: Profile) {
        if (_profile.value != profile) {
            _profile.value = profile
        }
    }

    fun reset() {
        if (_profile.value != null) {
            _profile.value = null
        }
    }
}