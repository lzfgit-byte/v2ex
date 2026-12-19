package com.v2exnative.core.data.parse

import com.v2exnative.core.model.Note
import org.jsoup.nodes.Document

/** 记事本（/notes）解析：列表条目与编辑页正文 */
object NotesParser {

    /** 列表页 .note_item：标题链接（/notes/{id}）+ 信息行（字符数 · 日期） */
    fun parseNoteList(document: Document): List<Note> =
        document.select(".note_item").mapNotNull { item ->
            val link = item.selectFirst(".note_item_title a") ?: return@mapNotNull null
            val id =
                Regex("/notes/(\\d+)").find(link.attr("href"))?.groupValues?.get(1)?.toLongOrNull()
                    ?: return@mapNotNull null
            Note(
                id = id,
                title = link.text().trim(),
                info = item.selectFirst(".note_item_info")?.text()?.trim().orEmpty(),
            )
        }

    /** 编辑页 textarea#note_content 正文（去掉标记自带的首尾换行） */
    fun parseEditorContent(document: Document): String? =
        document.selectFirst("#note_content")?.text()?.trim()
}
