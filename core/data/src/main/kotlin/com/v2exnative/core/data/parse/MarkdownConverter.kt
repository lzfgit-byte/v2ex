package com.v2exnative.core.data.parse

/**
 * Markdown → HTML 最小转换（发布前预览用，与站点渲染形态近似）：
 * 块级：代码围栏、标题、分割线、引用、无序/有序列表、段落（段内换行 <br>）；
 * 行内：代码、加粗、斜体、链接；图片语法原样保留交 [ContentParser.parseImage] 统一转 <img>。
 * 先转义 HTML 特殊字符（用户手打的标签按文本展示），属性引号再单独转义。
 */
object MarkdownConverter {

    fun toHtml(text: String): String {
        val out = StringBuilder()
        val para = StringBuilder()
        var inCodeFence = false
        var inQuote = false
        var listType: Char? = null // 'u'=无序 'o'=有序

        fun flushParagraph() {
            if (para.isEmpty()) return
            out.append("<p>").append(para).append("</p>")
            para.setLength(0)
        }

        fun closeList() {
            when (listType) {
                'u' -> out.append("</ul>")
                'o' -> out.append("</ol>")
                else -> {}
            }
            listType = null
        }

        fun closeQuote() {
            if (inQuote) {
                out.append("</blockquote>")
                inQuote = false
            }
        }

        // 块判定按原始行（转义移进行内处理，避免引用/列表标记被转义失配）
        for (raw in text.split("\n")) {
            if (raw.trimStart().startsWith("```")) {
                flushParagraph()
                closeList()
                closeQuote()
                if (inCodeFence) {
                    out.append("</code></pre>")
                    inCodeFence = false
                } else {
                    out.append("<pre><code>")
                    inCodeFence = true
                }
                continue
            }
            if (inCodeFence) {
                out.append(escape(raw)).append("\n")
                continue
            }
            val trimmed = raw.trim()
            when {
                trimmed.isEmpty() -> {
                    flushParagraph()
                    closeList()
                    closeQuote()
                }
                // 前缀匹配：块标记后还有正文
                Regex("^#{1,4}\\s").containsMatchIn(trimmed) -> {
                    flushParagraph()
                    closeList()
                    closeQuote()
                    val level = trimmed.takeWhile { it == '#' }.length
                    out.append("<h").append(level).append(">").append(inline(trimmed.drop(level).trimStart())).append("</h").append(level).append(">")
                }
                Regex("^(-{3,}|\\*{3,})$").matches(trimmed) -> {
                    flushParagraph()
                    closeList()
                    closeQuote()
                    out.append("<hr/>")
                }
                trimmed.startsWith("> ") -> {
                    flushParagraph()
                    closeList()
                    if (!inQuote) {
                        out.append("<blockquote>")
                        inQuote = true
                    }
                    out.append(inline(trimmed.removePrefix("> "))).append("<br/>")
                }
                Regex("^[-*+]\\s").containsMatchIn(trimmed) -> {
                    flushParagraph()
                    closeQuote()
                    if (listType != 'u') {
                        closeList()
                        out.append("<ul>")
                        listType = 'u'
                    }
                    out.append("<li>").append(inline(trimmed.replaceFirst(Regex("^[-*+]\\s"), ""))).append("</li>")
                }
                Regex("^\\d+\\.\\s").containsMatchIn(trimmed) -> {
                    flushParagraph()
                    closeQuote()
                    if (listType != 'o') {
                        closeList()
                        out.append("<ol>")
                        listType = 'o'
                    }
                    out.append("<li>").append(inline(trimmed.replaceFirst(Regex("^\\d+\\.\\s"), ""))).append("</li>")
                }
                else -> {
                    closeList()
                    closeQuote()
                    if (para.isNotEmpty()) para.append("<br/>")
                    para.append(inline(trimmed))
                }
            }
        }
        flushParagraph()
        closeList()
        closeQuote()
        if (inCodeFence) out.append("</code></pre>")
        return out.toString()
    }

    /** 行内：先转义 HTML 特殊字符，再代码、加粗、斜体、链接（图片语法保留交 parseImage） */
    private fun inline(text: String): String {
        var result = escape(text)
        // 代码片段优先（内部不再解析其他语法）
        result = Regex("`([^`]+)`").replace(result) { m -> "<code>${m.groupValues[1]}</code>" }
        result = Regex("\\*\\*([^*]+)\\*\\*").replace(result) { m -> "<strong>${m.groupValues[1]}</strong>" }
        result = Regex("__([^_]+)__").replace(result) { m -> "<strong>${m.groupValues[1]}</strong>" }
        result = Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)").replace(result) { m -> "<em>${m.groupValues[1]}</em>" }
        // 链接语法转 <a>；图片语法（! 前缀）保留交 parseImage 统一转 <img>
        result =
            Regex("(?<!!)\\[([^\\]]+)\\]\\(([^)]+)\\)").replace(result) { m ->
                val href = escapeAttr(m.groupValues[2])
                "<a href=\"$href\">${m.groupValues[1]}</a>"
            }
        return result
    }

    private fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun escapeAttr(text: String): String = escape(text).replace("\"", "&quot;")
}