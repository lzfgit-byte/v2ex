package com.v2exnative.core.data.parse

import com.v2exnative.core.model.HomeTabConfig
import com.v2exnative.core.model.HomeTabType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 首页板块记事本同步格式：存放在标题以 "--首页板块--" 开头的记事本条目里，
 * 正文 = 前缀 + 板块 JSON 数组（与本机 home_tabs prefs 存储同构，仅多前缀行）；
 * 多设备间以此条目同步「看哪些板块 + 顺序」。
 */
object HomeTabsNoteFormat {

    /** 记事本正文前缀（条目列表标题含该前缀即命中） */
    const val NOTE_PREFIX = "--首页板块--"

    /** 解析记事本完整正文（带前缀）：前缀缺失或 JSON 损坏返回 null；空数组返回空列表 */
    fun parseNoteContent(content: String): List<HomeTabConfig>? {
        val text = content.trim()
        if (!text.startsWith(NOTE_PREFIX)) return null
        return parseArray(text.substring(NOTE_PREFIX.length).trim())
    }

    /** 解析板块 JSON 数组：损坏返回 null；丢弃 key 空的对象 */
    fun parseArray(json: String): List<HomeTabConfig>? {
        if (json.isBlank()) return emptyList()
        return runCatching {
                Json.parseToJsonElement(json)
                    .jsonArray
                    .map { element ->
                        val obj = element.jsonObject
                        val key = obj["key"]?.jsonPrimitive?.content.orEmpty()
                        HomeTabConfig(
                            title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
                            key = key,
                            type =
                                runCatching {
                                    HomeTabType.valueOf(obj["type"]?.jsonPrimitive?.content ?: "TAB")
                                }
                                    .getOrDefault(HomeTabType.TAB),
                        )
                    }
                    .filter { it.key.isNotEmpty() }
            }
            .getOrNull()
    }

    /** 序列化板块 JSON 数组（单行紧凑） */
    fun serializeArray(tabs: List<HomeTabConfig>): String {
        val array =
            buildJsonArray {
                tabs.forEach { tab ->
                    addJsonObject {
                        put("title", tab.title)
                        put("key", tab.key)
                        put("type", tab.type.name)
                    }
                }
            }
        return array.toString()
    }

    /** 记事本正文：前缀 + JSON 数组 */
    fun serialize(tabs: List<HomeTabConfig>): String = NOTE_PREFIX + serializeArray(tabs)
}
