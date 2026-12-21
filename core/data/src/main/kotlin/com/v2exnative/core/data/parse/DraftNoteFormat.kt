package com.v2exnative.core.data.parse

import com.v2exnative.core.model.Draft

/**
 * 草稿在记事本里的结构化格式（与用户标签条目同用 "--标记--" 前缀约定）：
 * 首行标记 "--草稿--"——站点列表以正文首行作标题，据此前缀识别草稿条目；
 * 字段每行一条：标题/节点/节点名/语法/保存时间/草稿id（节点信息随草稿一并结构化）；
 * "--正文--" 分隔行之后为正文原文（多行原样保留，发送形态不受影响）。
 */
object DraftNoteFormat {

    const val MARKER = "--草稿--"
    const val BODY_SEPARATOR = "--正文--"

    private const val TITLE_PREFIX = "标题: "
    private const val NODE_PREFIX = "节点: "
    private const val NODE_TITLE_PREFIX = "节点名: "
    private const val SYNTAX_PREFIX = "语法: "
    private const val SAVED_AT_PREFIX = "保存时间: "
    private const val DRAFT_ID_PREFIX = "草稿id: "

    /** 草稿序列化为记事本条目正文 */
    fun serialize(draft: Draft): String =
        buildString {
            appendLine(MARKER)
            appendLine(TITLE_PREFIX + draft.title)
            appendLine(NODE_PREFIX + draft.nodeName)
            appendLine(NODE_TITLE_PREFIX + draft.nodeTitle)
            appendLine(SYNTAX_PREFIX + draft.syntax)
            appendLine(SAVED_AT_PREFIX + draft.savedAt)
            appendLine(DRAFT_ID_PREFIX + draft.id)
            appendLine(BODY_SEPARATOR)
            append(draft.content)
        }

    /** 记事本条目正文解析为草稿；非草稿条目（首行非标记）或缺标题/草稿id 返回 null */
    fun parse(content: String): Draft? {
        val lines = content.split("\n")
        if (lines.firstOrNull()?.trim() != MARKER) return null
        var title: String? = null
        var nodeName = ""
        var nodeTitle = ""
        var syntax = "default"
        var savedAt = ""
        var id: Long? = null
        val bodyLines = mutableListOf<String>()
        var inBody = false
        for (line in lines.drop(1)) {
            val trimmed = line.trimEnd('\r')
            if (!inBody) {
                when {
                    trimmed == BODY_SEPARATOR -> inBody = true
                    trimmed.startsWith(TITLE_PREFIX) -> title = trimmed.removePrefix(TITLE_PREFIX)
                    trimmed.startsWith(NODE_TITLE_PREFIX) -> nodeTitle = trimmed.removePrefix(NODE_TITLE_PREFIX)
                    trimmed.startsWith(NODE_PREFIX) -> nodeName = trimmed.removePrefix(NODE_PREFIX)
                    trimmed.startsWith(SYNTAX_PREFIX) -> syntax = trimmed.removePrefix(SYNTAX_PREFIX).ifEmpty { "default" }
                    trimmed.startsWith(SAVED_AT_PREFIX) -> savedAt = trimmed.removePrefix(SAVED_AT_PREFIX)
                    trimmed.startsWith(DRAFT_ID_PREFIX) -> id = trimmed.removePrefix(DRAFT_ID_PREFIX).toLongOrNull()
                }
            } else {
                bodyLines.add(trimmed)
            }
        }
        val parsedTitle = title ?: return null
        val parsedId = id ?: return null
        return Draft(
            id = parsedId,
            title = parsedTitle,
            nodeName = nodeName,
            nodeTitle = nodeTitle,
            content = bodyLines.joinToString("\n"),
            syntax = syntax,
            savedAt = savedAt,
        )
    }
}