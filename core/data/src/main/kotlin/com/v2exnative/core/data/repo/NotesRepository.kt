package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.NotesParser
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
}
