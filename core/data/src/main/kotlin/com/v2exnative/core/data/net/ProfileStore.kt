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
        // 首页/帖子页 Rightbar 不含余额区（解析结果全为 null）：保留 /balance 刷新来的余额，
        // 否则每次页面响应都会把已刷新的金/银/铜币覆盖回空
        val current = _profile.value
        val merged =
            if (current != null && profile.gold == null && profile.silver == null && profile.bronze == null)
                profile.copy(gold = current.gold, silver = current.silver, bronze = current.bronze)
            else
                profile
        if (_profile.value != merged) {
            _profile.value = merged
        }
    }

    /** 仅更新金/银/铜币计数：余额取自 /balance，其余字段由页面 Rightbar 解析 */
    fun updateBalance(gold: Int?, silver: Int?, bronze: Int?) {
        val current = _profile.value ?: return
        _profile.value = current.copy(gold = gold, silver = silver, bronze = bronze)
    }

    fun reset() {
        if (_profile.value != null) {
            _profile.value = null
        }
    }
}
