package com.v2exnative.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 阅读字号与行距设置（SharedPreferences 文件：reading）：帖子正文与评论两类独立配置；
 * 字号单位 sp、行距为每行额外前导 dp。StateFlow 实时推送，UI 滑调即时生效。
 */
class ReadingStore(context: Context) {

    data class ReadingConfig(
        val topicFontSize: Int = DEFAULT_TOPIC_FONT_SIZE,
        val topicLineSpacing: Int = DEFAULT_TOPIC_LINE_SPACING,
        val replyFontSize: Int = DEFAULT_REPLY_FONT_SIZE,
        val replyLineSpacing: Int = DEFAULT_REPLY_LINE_SPACING,
    )

    private val prefs = context.getSharedPreferences("reading", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ReadingConfig> = _config.asStateFlow()

    private fun load(): ReadingConfig =
        ReadingConfig(
            topicFontSize = prefs.getInt("topic_font_size", DEFAULT_TOPIC_FONT_SIZE),
            topicLineSpacing = prefs.getInt("topic_line_spacing", DEFAULT_TOPIC_LINE_SPACING),
            replyFontSize = prefs.getInt("reply_font_size", DEFAULT_REPLY_FONT_SIZE),
            replyLineSpacing = prefs.getInt("reply_line_spacing", DEFAULT_REPLY_LINE_SPACING),
        )

    fun setTopic(fontSize: Int, lineSpacing: Int) {
        prefs.edit()
            .putInt("topic_font_size", fontSize)
            .putInt("topic_line_spacing", lineSpacing)
            .apply()
        _config.value = _config.value.copy(topicFontSize = fontSize, topicLineSpacing = lineSpacing)
    }

    fun setReply(fontSize: Int, lineSpacing: Int) {
        prefs.edit()
            .putInt("reply_font_size", fontSize)
            .putInt("reply_line_spacing", lineSpacing)
            .apply()
        _config.value = _config.value.copy(replyFontSize = fontSize, replyLineSpacing = lineSpacing)
    }

    companion object {
        const val DEFAULT_TOPIC_FONT_SIZE = 16
        const val DEFAULT_TOPIC_LINE_SPACING = 5
        const val DEFAULT_REPLY_FONT_SIZE = 16
        const val DEFAULT_REPLY_LINE_SPACING = 5
    }
}