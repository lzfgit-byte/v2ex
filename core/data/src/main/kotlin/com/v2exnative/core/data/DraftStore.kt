package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.Draft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * 主题草稿（本机持久化）：创作页显式「存为草稿」保存、编辑已存草稿时自动续存；
 * 草稿列表支持一键发送与二次编辑。新在前，超上限丢最旧。
 * 草稿同步到记事本（[attachSync] 注入）：保存防抖合并为一次上行，删除即时上行。
 */
class DraftStore(context: Context) {

    private val prefs = context.getSharedPreferences("topic_drafts", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null
    private var syncUpsert: (suspend (Draft) -> Unit)? = null
    private var syncRemove: (suspend (Long) -> Unit)? = null

    /** 注入记事本同步回调（V2ex 初始化时在仓储就绪后调用） */
    fun attachSync(upsert: suspend (Draft) -> Unit, remove: suspend (Long) -> Unit) {
        syncUpsert = upsert
        syncRemove = remove
    }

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

    /** 保存/更新一条草稿（新在前，超上限丢最旧）；sync=false 仅落本机（显式存草稿走自有同步流程） */
    fun save(draft: Draft, sync: Boolean = true) {
        val updated =
            ((_items.value.filter { it.id != draft.id } + listOf(draft)))
                .sortedByDescending { it.id }
                .take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
        if (!sync) return
        // 同步记事本：逐键自动续存防抖合并（停笔 SYNC_DEBOUNCE_MS 后单次上行）
        syncJob?.cancel()
        syncJob =
            scope.launch {
                delay(SYNC_DEBOUNCE_MS)
                runCatching { syncUpsert?.invoke(draft) }
            }
    }

    /** 删除草稿；返回记事本上行 Job（调用方可 join 后刷新，避免合并列表残留） */
    fun remove(id: Long): Job? {
        val updated = _items.value.filter { it.id != id }
        _items.value = updated
        persist(updated)
        return scope.launch { runCatching { syncRemove?.invoke(id) } }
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
        const val SYNC_DEBOUNCE_MS = 1500L
    }
}