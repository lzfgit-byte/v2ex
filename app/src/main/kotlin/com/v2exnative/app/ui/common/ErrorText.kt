package com.v2exnative.app.ui.common

import android.util.Log

/**
 * 统一错误文案：异常带消息时直接用消息（HTTP 状态、站点 problem 等已说明原因）；
 * 无消息的平台异常（如主线程网络拦截 NetworkOnMainThreadException）附加异常类名，
 * 并把完整堆栈记入 logcat——保证「出了什么问题」在界面上可解释、在日志里可排查。
 */
object ErrorText {
    fun describe(error: Throwable, fallback: String): String {
        Log.e("V2exNative", "$fallback：$error", error)
        val message = error.message?.trim().orEmpty()
        return if (message.isNotEmpty()) message else "$fallback（${error::class.java.simpleName}）"
    }
}