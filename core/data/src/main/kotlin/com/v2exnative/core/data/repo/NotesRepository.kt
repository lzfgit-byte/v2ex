package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.DraftNoteFormat
import com.v2exnative.core.data.parse.NotesParser
import com.v2exnative.core.model.Draft
import com.v2exnative.core.model.Note

/** 记事本：服务端 /notes 功能（列表 / 编辑页正文 / 保存 / 删除） */
class NotesRepository(private val client: V2exClient) {

    suspend fun list(): List<Note> = NotesParser.parseNoteList(client.getDocument("/notes"))

    /** 编辑页正文；新建（id <= 0）为空串 */
    suspend fun editorContent(id: Long): String =
        if (id <= 0) "" else NotesParser.parseEditorContent(client.getDocument("/notes/edit/$id")).orEmpty()

    /** 保存：id > 0 编辑、否则新建；语法默认纯文本 */
    suspend fun save(id: Long, content: String): Boolean =
        runCatching {
                client.postForm(
                    if (id > 0) "/notes/edit/$id" else "/notes/new",
                    mapOf("content" to content, "syntax" to "0"),
                )
            }
            .isSuccess

    /** 删除（once 为登录态会话令牌，站点删除链接自带） */
    suspend fun delete(id: Long): Boolean {
        val once = client.profileStore.profile.value?.once.orEmpty()
        return runCatching { client.getDocument("/notes/delete/$id", mapOf("once" to once)) }
            .isSuccess
    }

    /** 草稿对应记事条目 id：按条目正文内嵌草稿id 匹配（列表标题仅标记行，需逐条取正文解析） */
    private suspend fun findNoteIdByDraftId(draftId: Long): Long? =
        list()
            .filter { it.title.startsWith(DraftNoteFormat.MARKER) }
            .mapNotNull { note ->
                val parsed =
                    runCatching { DraftNoteFormat.parse(editorContent(note.id)) }.getOrNull()
                if (parsed?.id == draftId) note.id else null
            }
            .firstOrNull()

    /** 草稿同步到记事本：已有对应条目则更新、否则新建 */
    suspend fun upsertDraftNote(draft: Draft): Boolean {
        val noteId = runCatching { findNoteIdByDraftId(draft.id) }.getOrNull()
        return save(noteId ?: 0L, DraftNoteFormat.serialize(draft))
    }

    /** 删除草稿对应的记事条目 */
    suspend fun removeDraftNote(draftId: Long): Boolean {
        val noteId = runCatching { findNoteIdByDraftId(draftId) }.getOrNull() ?: return false
        return delete(noteId)
    }
}
