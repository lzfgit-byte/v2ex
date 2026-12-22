package com.v2exnative.app.checkin

import android.content.Context
import android.widget.Toast
import com.v2exnative.core.data.V2ex

/**
 * 启动自动签到：MainActivity 会话恢复完成后调用。登录态下探测今日签到状态，
 * 未签到直接补签到一次，成功领取后提示（文案对齐参考工程 V2Fun 自动签到）；
 * 未登录 / 已签到 / 失败均静默不打扰。当日确认结果随 CheckinStore 缓存，
 * 同一进程重复调用（配置变更重建 Activity）不会重复签到。
 */
object AutoCheckin {

    suspend fun runOnLaunch(context: Context) {
        // 未登录（资料为空）跳过；登录态探测 /mission/daily 无领取按钮即已签到
        if (V2ex.client.profileStore.profile.value == null) return
        val checked = runCatching { V2ex.authRepository.isCheckedInToday() }.getOrDefault(true)
        if (checked) return
        val amount = runCatching { V2ex.authRepository.dailyCheckin() }.getOrNull() ?: return
        if (amount > 0) {
            Toast.makeText(context, "自动签到成功，已领取 $amount 铜币", Toast.LENGTH_SHORT).show()
        }
    }
}