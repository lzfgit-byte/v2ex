package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.NotesParser
import com.v2exnative.core.data.parse.TagParser
import com.v2exnative.core.model.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 用户标签：与 V2Next 脚本共用存储——/notes 里标题前缀 "--用户标签--" 的条目，
 * 正文 = 前缀 + {"用户名":["标签",...]}。
 * [refresh] 读取标签；[addTag]/[removeTag] 乐观更新并立即写回，失败回滚。
 */
class TagRepository(private val client: V2exClient) {

    private val _tags = MutableStateFlow<Map<String, List<String>>>(emptyMap())

    /** 当前标签：用户名 -> 标签列表（UI 可观察，写回成功后即时刷新） */
    val tags: StateFlow<Map<String, List<String>>> = _tags.asStateFlow()

    /** 标签记事本条目 id（懒创建：首次写回时才建条目） */
    private var noteId: Long? = null

    /** 本进程是否已刷新过、上次结果与刷新时刻：间隔守卫依据（见 [refresh]） */
    private var refreshed = false
    private var lastResult = false
    private var lastRefreshAt = 0L

    /** 读取标签：/notes 列表找标签条目 → 编辑页正文解析；条目不存在时置空（不建条目） */
    suspend fun refresh(): Boolean {
        // 间隔守卫：开帖/进用户页都会顺带刷新，间隔内复用上次结果不再请求网络
        if (refreshed && System.currentTimeMillis() - lastRefreshAt < REFRESH_INTERVAL_MS) {
            return lastResult
        }
        val ok =
            runCatching {
                    val note = findTagNote()
                    if (note == null) {
                        noteId = null
                        _tags.value = emptyMap()
                        return@runCatching false
                    }
                    val content =
                        NotesParser.parseEditorContent(client.getDocument("/notes/edit/${note.id}"))
                            .orEmpty()
                    noteId = note.id
                    _tags.value = TagParser.parseNoteContent(content)
                    true
                }
                .getOrDefault(false)
        refreshed = true
        lastResult = ok
        lastRefreshAt = System.currentTimeMillis()
        return ok
    }

    /** 添加标签：已存在则跳过；乐观更新后写回，失败回滚 */
    suspend fun addTag(username: String, tag: String): Boolean {
        val trimmed = tag.trim()
        if (username.isBlank() || trimmed.isEmpty()) return false
        val updated = _tags.value.toMutableMap()
        val userTags = updated[username].orEmpty().toMutableList()
        if (trimmed in userTags) return false
        userTags.add(trimmed)
        updated[username] = userTags
        return save(updated)
    }

    /** 删除标签：乐观更新后写回，失败回滚 */
    suspend fun removeTag(username: String, tag: String): Boolean {
        val updated = _tags.value.toMutableMap()
        val userTags = updated[username].orEmpty().toMutableList()
        if (!userTags.remove(tag)) return false
        updated[username] = userTags
        return save(updated)
    }

    private suspend fun save(updated: Map<String, List<String>>): Boolean {
        val before = _tags.value
        var id = noteId
        if (id == null) {
            id = findTagNote()?.id ?: createTagNote()
            noteId = id
        }
        if (id == null) return false
        _tags.value = updated
        val ok =
            runCatching {
                    client.postForm(
                        "/notes/edit/$id",
                        mapOf("content" to TagParser.serializeTags(updated), "syntax" to "0"),
                    )
                }
                .isSuccess
        if (!ok) _tags.value = before
        else lastRefreshAt = System.currentTimeMillis()
        return ok
    }

    private suspend fun findTagNote(): Note? {
        val notes = NotesParser.parseNoteList(client.getDocument("/notes"))
        return notes.firstOrNull { it.title.contains(TagParser.NOTE_PREFIX) }
    }

    /** 创建空标签条目：POST /notes/new 重定向到 /notes/{id}，从最终 URL 取 id */
    private suspend fun createTagNote(): Long? =
        runCatching {
                val (_, finalUrl) =
                    client.postFormRedirect(
                        "/notes/new",
                        mapOf(
                            "content" to TagParser.NOTE_PREFIX,
                            "parent_id" to "0",
                            "syntax" to "0",
                        ),
                    )
        Regex("/notes/(\\d+)").find(finalUrl)?.groupValues?.get(1)?.toLongOrNull()
            }
            .getOrNull()

    private companion object {
        /** 标签刷新间隔：间隔内不重复拉 /notes 与编辑页（增删写回成功后即时记时） */
        const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L
    }
}
