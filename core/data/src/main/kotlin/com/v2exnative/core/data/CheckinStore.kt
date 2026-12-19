package com.v2exnative.core.data

import android.content.Context
import java.time.LocalDate

/**
 * 每日签到状态当日缓存（SharedPreferences 文件：checkin）。
 *
 * 记录「已确认今日已签到」的本地日期：同一天内无需再探测站点 /mission/daily
 * （站点每日任务按北京时间零点重置，设备处于东八区，本地日期与站点一致；
 * 跨日缓存自然失效）。退出登录时清除，避免同日换账号误判。
 */
class CheckinStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences("checkin", Context.MODE_PRIVATE)

    /** 今日是否已确认签到（缓存命中：无需再探测站点） */
    fun isCheckedInToday(): Boolean = prefs.getString(KEY_CHECKED_IN_DATE, null) == today()

    /** 标记今日已签到 */
    fun markCheckedInToday() {
        prefs.edit().putString(KEY_CHECKED_IN_DATE, today()).apply()
    }

    /** 清除缓存（退出登录时调用：同日再次登录会重新探测一次） */
    fun clear() {
        prefs.edit().remove(KEY_CHECKED_IN_DATE).apply()
    }

    private fun today(): String = LocalDate.now().toString()

    private companion object {
        const val KEY_CHECKED_IN_DATE = "checkedInDate"
    }
}
