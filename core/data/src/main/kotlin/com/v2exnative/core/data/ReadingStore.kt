package com.v2exnative.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 阅读字号与间距设置（SharedPreferences 文件：reading）：帖子正文与评论两类独立配置；
 * 字号单位 sp、行间距为每行额外前导 dp、字间距为字符间跟踪 sp。StateFlow 实时推送，滑调即时生效。
 */
class ReadingStore(context: Context) {

    data class ReadingConfig(
        val topicFontSize: Int = DEFAULT_TOPIC_FONT_SIZE,
        val topicLineSpacing: Int = DEFAULT_TOPIC_LINE_SPACING,
        val topicLetterSpacing: Float = 0f,
        val replyFontSize: Int = DEFAULT_REPLY_FONT_SIZE,
        val replyLineSpacing: Int = DEFAULT_REPLY_LINE_SPACING,
        val replyLetterSpacing: Float = 0f,
    )

    private val prefs = context.getSharedPreferences("reading", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ReadingConfig> = _config.asStateFlow()

    private fun load(): ReadingConfig =
        ReadingConfig(
            topicFontSize = prefs.getInt("topic_font_size", DEFAULT_TOPIC_FONT_SIZE),
            topicLineSpacing = prefs.getInt("topic_line_spacing", DEFAULT_TOPIC_LINE_SPACING),
            topicLetterSpacing = prefs.getFloat("topic_letter_spacing", 0f),
            replyFontSize = prefs.getInt("reply_font_size", DEFAULT_REPLY_FONT_SIZE),
            replyLineSpacing = prefs.getInt("reply_line_spacing", DEFAULT_REPLY_LINE_SPACING),
            replyLetterSpacing = prefs.getFloat("reply_letter_spacing", 0f),
        )

    fun setTopic(fontSize: Int, lineSpacing: Int, letterSpacing: Float) {
        prefs.edit()
            .putInt("topic_font_size", fontSize)
            .putInt("topic_line_spacing", lineSpacing)
            .putFloat("topic_letter_spacing", letterSpacing)
            .apply()
        _config.value =
            _config.value.copy(topicFontSize = fontSize, topicLineSpacing = lineSpacing, topicLetterSpacing = letterSpacing)
    }

    fun setReply(fontSize: Int, lineSpacing: Int, letterSpacing: Float) {
        prefs.edit()
            .putInt("reply_font_size", fontSize)
            .putInt("reply_line_spacing", lineSpacing)
            .putFloat("reply_letter_spacing", letterSpacing)
            .apply()
        _config.value =
            _config.value.copy(replyFontSize = fontSize, replyLineSpacing = lineSpacing, replyLetterSpacing = letterSpacing)
    }

    companion object {
        const val DEFAULT_TOPIC_FONT_SIZE = 16
        const val DEFAULT_TOPIC_LINE_SPACING = 5
        const val DEFAULT_REPLY_FONT_SIZE = 16
        const val DEFAULT_REPLY_LINE_SPACING = 5
    }
}
