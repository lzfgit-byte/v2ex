package com.v2exnative.core.data.parse

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 用户标签解析/序列化（沿用 V2Next 脚本约定）：
 * 存放在标题以 "--用户标签--" 开头的记事本条目里，
 * 正文 = 前缀 + {"用户名":["标签",...]}（JSON 单行，与脚本共用同一条数据）。
 */
object TagParser {

    /** 记事本正文前缀（与脚本 DefaultUser.tagPrefix 一致） */
    const val NOTE_PREFIX = "--用户标签--"

    private val tagsSerializer =
        MapSerializer(String.serializer(), ListSerializer(String.serializer()))

    /** 解析记事本完整正文（带前缀）：前缀缺失或 JSON 损坏时返回空表 */
    fun parseNoteContent(content: String): Map<String, List<String>> {
        val text = content.trim()
        if (!text.startsWith(NOTE_PREFIX)) return emptyMap()
        return parseTags(text.substring(NOTE_PREFIX.length).trim())
    }

    /** 解析 {"用户名":["标签",...]}：坏 JSON 返回空表；空白标签丢弃 */
    fun parseTags(json: String): Map<String, List<String>> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
                Json.parseToJsonElement(json)
                    .jsonObject
                    .entries
                    .associate { (username, value) ->
                        username to
                            runCatching { value.jsonArray.map { it.jsonPrimitive.content } }
                                .getOrDefault(emptyList())
                                .filter { it.isNotBlank() }
                    }
            }
            .getOrDefault(emptyMap())
    }

    /** 序列化：丢弃空标签列表的用户（与脚本 saveTags 一致），并补上前缀 */
    fun serializeTags(tags: Map<String, List<String>>): String =
        NOTE_PREFIX + Json.encodeToString(tagsSerializer, tags.filterValues { it.isNotEmpty() })
}
