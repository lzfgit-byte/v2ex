package com.v2exnative.core.data.parse

/**
 * 正文预览渲染管线（与正文/回复渲染同一处理链）：
 * markdown 语法经 [MarkdownConverter] 转 HTML、原生格式纯文本转义 + 换行 <br>；
 * 再统一转图片（markdown 图 / 纯文本图 URL / imgur 链接 → <img>）、还原 base64 文本；
 * 最终清洗与表情/链接渲染由展示层 HtmlText 承担。
 */
object ContentPreview {

    fun render(content: String, syntax: String): String {
        var html =
            if (syntax == "markdown") MarkdownConverter.toHtml(content)
            else plainToHtml(content)
        html = ContentParser.parseImage(html) ?: html
        html = ContentParser.parseBase64Text(html) ?: html
        return html
    }

    /** 原生格式：纯文本转义 + 换行转 <br>（图片 URL 交 parseImage 统一处理） */
    private fun plainToHtml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .split("\n")
            .joinToString("<br/>")
}