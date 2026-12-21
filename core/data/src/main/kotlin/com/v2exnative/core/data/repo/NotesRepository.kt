package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.DraftNoteFormat
import com.v2exnative.core.data.parse.NotesParser
import com.v2exnative.core.model.Draft
import com.v2exnative.core.model.Note

/**
 * 记事本：服务端 /notes 功能（列表 / 文件夹视图 / 新建文件夹 / 编辑页正文 / 保存 / 删除）；
 * 文件夹为站点原生能力：条目归属由 parent_id 决定（新建页文件夹下拉 value 为文件夹 id）。
 */
class NotesRepository(private val client: V2exClient) {

    /** 根列表：文件夹行 + 条目行 */
    suspend fun list(): List<Note> = NotesParser.parseNoteList(client.getDocument("/notes"))

    /** 文件夹视图列表（/notes/list/{name}）：该文件夹内条目 */
    suspend fun listFolder(folder: String): List<Note> =
        NotesParser.parseNoteList(client.getDocument("/notes/list/$folder"))

    /** 文件夹下拉选项（/notes/new 页 select#select_folder，不含根） */
    suspend fun folderOptions(): List<com.v2exnative.core.model.FolderOption> =
        NotesParser.parseFolderOptions(client.getDocument("/notes/new"))

    /** 新建文件夹（URL 名半角 a-Z0-9.-_、标题可中文）：once 取自 mkdir 页隐藏域 */
    suspend fun mkdir(name: String, title: String, description: String): Boolean {
        val once =
            runCatching {
                    client.getDocument("/notes/mkdir")
                        .selectFirst("input[name=once]")
                        ?.attr("value")
                        .orEmpty()
                }
                .getOrDefault("")
        return runCatching {
                client.postForm(
                    "/notes/mkdir",
                    mapOf("name" to name, "title" to title, "description" to description, "once" to once),
                )
            }
            .isSuccess
    }

    /** 保存：id > 0 编辑、否则新建；parentId 为归属文件夹（null/0=根），编辑携带即移动归属 */
    suspend fun save(id: Long, content: String, parentId: Long? = null): Boolean =
        runCatching {
                client.postForm(
                    if (id > 0) "/notes/edit/$id" else "/notes/new",
                    mapOf(
                        "content" to content,
                        "syntax" to "0",
                        "parent_id" to (parentId ?: 0L).toString(),
                    ),
                )
            }
            .isSuccess

    /** 删除（once 为登录态会话令牌，站点删除链接自带） */
    suspend fun delete(id: Long): Boolean {
        val once = client.profileStore.profile.value?.once.orEmpty()
        return runCatching { client.getDocument("/notes/delete/$id", mapOf("once" to once)) }
            .isSuccess
    }

    /** 草稿候选条目 id：根列表 + 各文件夹视图（标题前缀为草稿标记；草稿可能在任意文件夹内） */
    private suspend fun draftCandidateIds(): List<Long> {
        val ids = mutableListOf<Long>()
        collectDraftIds(list(), ids)
        runCatching { folderOptions() }
            .getOrNull()
            .orEmpty()
            .forEach { option ->
                runCatching { listFolder(option.name) }.getOrNull().orEmpty().let {
                    collectDraftIds(it, ids)
                }
            }
        return ids
    }

    private fun collectDraftIds(notes: List<Note>, ids: MutableList<Long>) {
        notes.filter { !it.isFolder && it.title.startsWith(DraftNoteFormat.MARKER) }
            .forEach { ids.add(it.id) }
    }

    /** 草稿对应记事条目 id：按条目正文内嵌草稿id 匹配（列表标题仅标记行，需逐条取正文解析） */
    private suspend fun findNoteIdByDraftId(draftId: Long): Long? {
        for (noteId in draftCandidateIds()) {
            val parsed = runCatching { DraftNoteFormat.parse(editorContent(noteId)) }.getOrNull()
            if (parsed?.id == draftId) return noteId
        }
        return null
    }

    /** 记事本内全部草稿条目解析为草稿（根 + 各文件夹视图） */
    suspend fun listDraftNotes(): List<Draft> =
        draftCandidateIds().mapNotNull { noteId ->
            runCatching { DraftNoteFormat.parse(editorContent(noteId)) }.getOrNull()
        }

    /** 草稿同步到记事本：已有对应条目则更新、否则新建；草稿固定归内置草稿文件夹 */
    suspend fun upsertDraftNote(draft: Draft): Boolean = upsertDraftNoteTo(draft, null)

    /** 显式指定目标条目同步（null=按内嵌草稿id 查找、无则新建）；文件夹缺失自动新建 */
    suspend fun upsertDraftNoteTo(draft: Draft, noteId: Long?): Boolean {
        val target = noteId ?: findNoteIdByDraftId(draft.id)
        return save(target ?: 0L, DraftNoteFormat.serialize(draft), ensureDraftFolderId())
    }

    /** 按标题查记事本草稿条目（根 + 各文件夹视图）；排除同草稿id（自身更新不算重复） */
    suspend fun findDraftNoteIdByTitle(title: String, excludeDraftId: Long): Long? {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return null
        for (noteId in draftCandidateIds()) {
            val parsed = runCatching { DraftNoteFormat.parse(editorContent(noteId)) }.getOrNull()
            if (parsed == null || parsed.id == excludeDraftId) continue
            if (parsed.title.trim() == trimmed) return noteId
        }
        return null
    }

    /** 删除草稿对应的记事条目 */
    suspend fun removeDraftNote(draftId: Long): Boolean {
        val noteId = runCatching { findNoteIdByDraftId(draftId) }.getOrNull() ?: return false
        return delete(noteId)
    }

    /** 确保内置草稿文件夹存在（URL 名 draft / 标题 草稿）：缺失则新建；返回文件夹 id */
    private suspend fun ensureDraftFolderId(): Long? {
        val options = runCatching { folderOptions() }.getOrNull().orEmpty()
        options.firstOrNull { it.name == DRAFT_FOLDER_NAME }?.let { return it.id }
        runCatching { mkdir(DRAFT_FOLDER_NAME, DRAFT_FOLDER_TITLE, "") }
        return runCatching { folderOptions() }.getOrNull().orEmpty()
            .firstOrNull { it.name == DRAFT_FOLDER_NAME }?.id
    }

    private companion object {
        /** 内置草稿文件夹：URL 名半角、标题中文 */
        const val DRAFT_FOLDER_NAME = "draft"
        const val DRAFT_FOLDER_TITLE = "草稿"
    }

    /** 编辑页正文；新建（id <= 0）为空串 */
    suspend fun editorContent(id: Long): String =
        if (id <= 0) "" else NotesParser.parseEditorContent(client.getDocument("/notes/edit/$id")).orEmpty()
}