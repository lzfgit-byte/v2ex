package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.HomeTabsNoteFormat
import com.v2exnative.core.data.parse.NotesParser
import com.v2exnative.core.model.DefaultHomeTabs
import com.v2exnative.core.model.HomeTabConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 首页板块（用户自定义 Tab 集合与选中项）持久化 + 记事本同步，对应 V2Fun 的 homeTabsAtom。
 * 本机 SharedPreferences 文件 home_tabs（tabs=JSON 数组、selectedKey=选中板块 key）作缓存；
 * 板块成员与顺序以站点记事本 "--首页板块--" 条目为同步源（多设备一致）：
 * 登录/登录态恢复时拉取覆盖本机（条目不存在不同步）；变更乐观更新本机后立即写回，失败回滚；
 * 选中项仅本机记忆（不参与同步），拉取后选中项不在新列表时回退到第一个。
 */
class HomeTabsStore(context: Context, private val client: V2exClient) {

    private val prefs = context.getSharedPreferences("home_tabs", Context.MODE_PRIVATE)

    private val _tabs = MutableStateFlow(loadTabs())
    val tabs: StateFlow<List<HomeTabConfig>> = _tabs.asStateFlow()

    private val _selectedKey = MutableStateFlow(loadSelectedKey())
    val selectedKey: StateFlow<String> = _selectedKey.asStateFlow()

    /** 板块记事本条目 id（懒创建：首次写回或首次同步种子时创建） */
    private var noteId: Long? = null

    private fun loadTabs(): List<HomeTabConfig> {
        val raw = prefs.getString("tabs", null) ?: return DefaultHomeTabs.list
        val parsed = HomeTabsNoteFormat.parseArray(raw)
        return if (parsed.isNullOrEmpty()) DefaultHomeTabs.list else parsed
    }

    private fun loadSelectedKey(): String =
        prefs.getString("selectedKey", null) ?: _tabs.value.firstOrNull()?.key.orEmpty()

    /** 本机落盘并刷新流；选中项不在新列表时回退第一个 */
    private fun applyTabs(list: List<HomeTabConfig>) {
        prefs.edit().putString("tabs", HomeTabsNoteFormat.serializeArray(list)).apply()
        _tabs.value = list
        if (_selectedKey.value !in list.map { it.key }) {
            setSelectedKey(list.firstOrNull()?.key.orEmpty())
        }
    }

    /** 拉取板块配置：条目存在则解析覆盖本机；条目不存在不同步（保持本机，编辑时才写回） */
    suspend fun refreshFromNotes(): Boolean =
        runCatching {
                val notes = NotesParser.parseNoteList(client.getDocument("/notes"))
                val note = notes.firstOrNull { it.title.contains(HomeTabsNoteFormat.NOTE_PREFIX) }
                    ?: return@runCatching false
                val content =
                    NotesParser.parseEditorContent(client.getDocument("/notes/edit/${note.id}"))
                        .orEmpty()
                val parsed = HomeTabsNoteFormat.parseNoteContent(content) ?: return@runCatching false
                noteId = note.id
                applyTabs(parsed)
                true
            }
            .getOrDefault(false)

    /** 保存板块：乐观更新本机后写回记事本，失败回滚 */
    suspend fun saveTabs(list: List<HomeTabConfig>): Boolean {
        val before = _tabs.value
        applyTabs(list)
        var id = noteId ?: findNoteId()
        if (id == null) id = createNote(list)
        noteId = id
        if (id == null) {
            applyTabs(before)
            return false
        }
        val ok =
            runCatching {
                    client.postForm(
                        "/notes/edit/$id",
                        mapOf(
                            "content" to HomeTabsNoteFormat.serialize(list),
                            "syntax" to "0",
                        ),
                    )
                }
                .isSuccess
        if (!ok) applyTabs(before)
        return ok
    }

    fun setSelectedKey(key: String) {
        prefs.edit().putString("selectedKey", key).apply()
        _selectedKey.value = key
    }

    /** 恢复默认板块并回到第一个（同步写回记事本） */
    suspend fun reset(): Boolean {
        val ok = saveTabs(DefaultHomeTabs.list)
        setSelectedKey(DefaultHomeTabs.list.first().key)
        return ok
    }

    private suspend fun findNoteId(): Long? =
        runCatching {
                val notes = NotesParser.parseNoteList(client.getDocument("/notes"))
                notes.firstOrNull { it.title.contains(HomeTabsNoteFormat.NOTE_PREFIX) }?.id
            }
            .getOrNull()

    /** 创建板块条目：POST /notes/new 重定向到 /notes/{id}，从最终 URL 取 id */
    private suspend fun createNote(tabs: List<HomeTabConfig>): Long? =
        runCatching {
                val (_, finalUrl) =
                    client.postFormRedirect(
                        "/notes/new",
                        mapOf(
                            "content" to HomeTabsNoteFormat.serialize(tabs),
                            "parent_id" to "0",
                            "syntax" to "0",
                        ),
                    )
                Regex("/notes/(\\d+)").find(finalUrl)?.groupValues?.get(1)?.toLongOrNull()
            }
            .getOrNull()
}