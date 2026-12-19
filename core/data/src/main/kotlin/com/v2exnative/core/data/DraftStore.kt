package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.Draft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 主题草稿（本机持久化）：创作页显式「存为草稿」保存、编辑已存草稿时自动续存；
 * 草稿列表支持一键发送与二次编辑。新在前，超上限丢最旧。
 */
class DraftStore(context: Context) {

    private val prefs = context.getSharedPreferences("topic_drafts", Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Draft>> = _items.asStateFlow()

    private fun load(): List<Draft> {
        val raw = prefs.getString("drafts", null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                (0 until array.length())
                    .map { index ->
                        val obj = array.getJSONObject(index)
                        Draft(
                            id = obj.optLong("id"),
                            title = obj.optString("title"),
                            nodeName = obj.optString("node"),
                            nodeTitle = obj.optString("nodeTitle"),
                            content = obj.optString("content"),
                            syntax = obj.optString("syntax", "default"),
                            savedAt = obj.optString("savedAt"),
                        )
                    }
            }
            .getOrNull()
            .orEmpty()
    }

    /** 保存/更新一条草稿（新在前，超上限丢最旧） */
    fun save(draft: Draft) {
        val updated =
            ((_items.value.filter { it.id != draft.id } + listOf(draft)))
                .sortedByDescending { it.id }
                .take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
    }

    fun remove(id: Long) {
        val updated = _items.value.filter { it.id != id }
        _items.value = updated
        persist(updated)
    }

    fun get(id: Long): Draft? = _items.value.firstOrNull { it.id == id }

    private fun persist(list: List<Draft>) {
        val array = JSONArray()
        list.forEach { draft ->
            array.put(
                JSONObject().apply {
                    put("id", draft.id)
                    put("title", draft.title)
                    put("node", draft.nodeName)
                    put("nodeTitle", draft.nodeTitle)
                    put("content", draft.content)
                    put("syntax", draft.syntax)
                    put("savedAt", draft.savedAt)
                }
            )
        }
        prefs.edit().putString("drafts", array.toString()).apply()
    }

    private companion object {
        const val MAX_ITEMS = 50
    }
}