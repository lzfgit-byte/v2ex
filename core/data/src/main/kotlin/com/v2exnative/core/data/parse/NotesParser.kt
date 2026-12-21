package com.v2exnative.core.data.parse

import com.v2exnative.core.model.FolderOption
import com.v2exnative.core.model.Note
import org.jsoup.nodes.Document

/** 记事本（/notes）解析：列表条目（含站点原生文件夹行）、文件夹下拉、编辑页正文 */
object NotesParser {

    /** 列表页 .note_item：文件夹行（/notes/list/{name}）、条目行（/notes/{id}）；返回上一层行跳过 */
    fun parseNoteList(document: Document): List<Note> =
        document.select(".note_item").mapNotNull { item ->
            val link = item.selectFirst(".note_item_title a") ?: return@mapNotNull null
            val href = link.attr("href")
            val title = link.text().trim()
            when {
                href == "/notes" -> null // 文件夹视图的「返回上一层」行
                href.startsWith("/notes/list/") ->
                    Note(
                        id = 0L,
                        title = title,
                        info = item.selectFirst(".note_item_info")?.text()?.trim().orEmpty(),
                        isFolder = true,
                        folderName = href.substringAfterLast('/'),
                    )
                else -> {
                    val id = Regex("/notes/(\\d+)").find(href)?.groupValues?.get(1)?.toLongOrNull()
                        ?: return@mapNotNull null
                    Note(
                        id = id,
                        title = title,
                        info = item.selectFirst(".note_item_info")?.text()?.trim().orEmpty(),
                    )
                }
            }
        }

    /** 新建页文件夹下拉 select#select_folder：value=文件夹id（0=根），文本=/URL名 */
    fun parseFolderOptions(document: Document): List<FolderOption> =
        document.selectFirst("#select_folder")
            ?.select("option")
            ?.mapNotNull { option ->
                val id = option.attr("value").toLongOrNull() ?: return@mapNotNull null
                if (id == 0L) return@mapNotNull null
                val text = option.text().trim().removePrefix("/")
                if (text.isEmpty()) null else FolderOption(id = id, name = text)
            }
            .orEmpty()

    /** 编辑页 textarea#note_content 正文（去掉标记自带的首尾换行） */
    fun parseEditorContent(document: Document): String? =
        document.selectFirst("#note_content")?.text()?.trim()
}