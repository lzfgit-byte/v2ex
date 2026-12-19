package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.RecentTopic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 最近浏览持久化（对应 V2Fun 的 recentTopicsAtom + 应用内浏览记录合并）。
 * SharedPreferences 文件：recent_topics（server=服务端列表、viewed=应用内浏览记录）。
 *
 * 与 V2Fun 一致的语义：
 *  - server：页面出现 `#my-recent-topics` 区块时整体替换（V2Fun 的 updateRecentTopics）；
 *  - viewed：应用内打开帖子详情时记录，置顶去重、超出上限丢弃最旧；
 *  - 对外列表按 server → viewed 顺序合并、按 id 去重（V2Fun 列表页的合并逻辑）。
 */
class RecentTopicsStore(context: Context) {

    private val prefs = context.getSharedPreferences("recent_topics", Context.MODE_PRIVATE)

    private val _server = MutableStateFlow(load("server"))
    private val _viewed = MutableStateFlow(load("viewed"))

    private val _items = MutableStateFlow(merge(_server.value, _viewed.value))
    /** 合并后的最近浏览列表（服务端在前、应用内浏览记录在后，按 id 去重） */
    val items: StateFlow<List<RecentTopic>> = _items.asStateFlow()

    private fun load(key: String): List<RecentTopic> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                (0 until array.length())
                    .map { index ->
                        val obj = array.getJSONObject(index)
                        RecentTopic(
                            id = obj.optLong("id"),
                            title = obj.optString("title"),
                            username = obj.optString("username"),
                            avatar = obj.optString("avatar").takeIf { it.isNotEmpty() },
                        )
                    }
                    .filter { it.id > 0 && it.title.isNotEmpty() }
            }
                .getOrNull()
                .orEmpty()
    }

    private fun merge(server: List<RecentTopic>, viewed: List<RecentTopic>): List<RecentTopic> =
        (server + viewed).distinctBy { it.id }

    private fun recompute() {
        _items.value = merge(_server.value, _viewed.value)
    }

    /** 服务端列表整体替换（页面带 `#my-recent-topics` 区块时调用） */
    fun updateFromPage(list: List<RecentTopic>) {
        _server.value = list
        prefs.edit().putString("server", encode(list)).apply()
        recompute()
    }

    /** 记录一次应用内浏览（置顶去重，超上限丢弃最旧） */
    fun record(id: Long, title: String, username: String, avatar: String?) {
        if (id <= 0 || title.isEmpty()) return
        val updated = mutableListOf(RecentTopic(id, title, username, avatar))
        updated += _viewed.value.filter { it.id != id }
        val trimmed =
            if (updated.size > MAX_VIEWED) updated.subList(0, MAX_VIEWED).toList() else updated
        _viewed.value = trimmed
        prefs.edit().putString("viewed", encode(trimmed)).apply()
        recompute()
    }

    /** 清空（「最近浏览」页的清除按钮） */
    fun clear() {
        prefs.edit().remove("server").remove("viewed").apply()
        _server.value = emptyList()
        _viewed.value = emptyList()
        recompute()
    }

    private fun encode(list: List<RecentTopic>): String {
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("username", item.username)
                    .put("avatar", item.avatar.orEmpty())
            )
        }
        return array.toString()
    }

    private companion object {
        /** 应用内浏览记录上限（服务端列表由站点控制，不限制） */
        const val MAX_VIEWED = 200
    }
}