package com.v2exnative.core.data.parse

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.util.Base64

/**
 * 内容处理：base64 文本还原、图片 URL 规范化、HTML 清洗。
 * 对应 V2Fun 的 `parseBase64Text` / `parseImage`。
 */
object ContentParser {

    private val base64TokenRegex = Regex("[A-z0-9+/=]+")

    private val blacklist =
        setOf(
            "bilibili",
            "Bilibili",
            "MyTomato",
            "InDesign",
            "Encrypto",
            "encrypto",
            "Window10",
            "USERNAME",
            "airpords",
            "Windows7",
            "Windows11",
        )

    /** 允许的字符集：中文、ASCII 可见字符、少量中文标点；出现其它字符视为解码失败 */
    private val specialCharRegex =
        Regex(
            "[^\u4e00-\u9fa5!-~\u3002\uFF1F\uFF01\uFF0C\u3001\uFF1B\uFF1A\u201C\u201D\u2018\u2019\uFF08\uFF09\u300A\u300B\u3008\u3009\u3010\u3011\u300E\u300F\u300C\u300D\uFE43\uFE44\u3014\u3015\u2026\u2014\uFF5E\uFE4F\uFFE5]"
        )

    /**
     * 把正文里被 base64 编码的文本还原出来，追加显示在原文之后。
     * 返回处理后的 HTML；没有任何可还原内容时返回 null。
     */
    fun parseBase64Text(str: String?): String? {
        if (str.isNullOrEmpty()) return str

        val document = Jsoup.parse(str)
        val linkTexts = document.select("a").map { it.outerHtml() }
        val rawText = document.html()

        val parsedText =
            base64TokenRegex.replace(rawText) { match ->
                val text = match.value
                if (text.length % 4 != 0 || text.length < 8) return@replace text
                if (linkTexts.any { it.contains(text) }) return@replace text
                if (blacklist.contains(text)) return@replace text
                try {
                    val decodedBytes = Base64.getMimeDecoder().decode(text)
                    val decodedText = String(decodedBytes, Charsets.UTF_8).trim()
                    if (specialCharRegex.containsMatchIn(decodedText)) text
                    else "$text<a href=\"base64:$decodedText\">($decodedText)</a>"
                } catch (_: Exception) {
                    text
                }
            }

        return if (rawText != parsedText) parsedText else null
    }

    // ── 图片 URL 规范化 ─────────────────────────────────────────────

    private val commonImgUrlRegex = Regex("/.+\\.(jpeg|jpg|gif|png|svg|webp)$")
    private val imgurUrlRegex = Regex("^https?://imgur\\.com/[a-zA-Z0-9]{7}$")
    private val mdImgRegex = Regex("!\\[(.*?)\\]\\s*\\((.*?)\\)")
    private val escapedImgTagRegex = Regex("&lt;img.*?src=\"(.*?)\"[^>]*&gt;")
    private val dirtyScriptRegex = Regex("<(?:/|)script>")
    private val urlRegex =
        Regex("((http(s)?:)?//.)?(www\\.)?[-a-zA-Z0-9@:%._\\+~#=]{2,256}\\.[a-z]{2,6}\\b([-a-zA-Z0-9@:%_\\+.~#?&//=]*)")

    fun isImageUrl(url: String): Boolean =
        url.contains(commonImgUrlRegex) || imgurUrlRegex.matches(url)

    private fun convertImgUrl(url: String): String {
        var result = url.replace(" ", "")
        if (imgurUrlRegex.matches(result)) result += ".png"
        if (isImageUrl(result)) {
            if (
                !result.startsWith("//") &&
                !result.startsWith("http://") &&
                !result.startsWith("https://")
            ) {
                result = "https://$result"
            }
        }
        return result
    }

    /**
     * 把 markdown 图片、纯文本图片 URL、imgur 链接统一转成 <img> 标签，
     * 并把脏 script 标签转义。返回处理后的 HTML；无需处理时返回 null。
     */
    fun parseImage(str: String?): String? {
        if (str.isNullOrEmpty()) return str

        var showParsed = false
        var document = Jsoup.parse(str)

        // 1. 恢复出原始文本：<img> 还原为 src，图床链接还原为 URL 文本
        for (img in document.select("img")) {
            img.replaceWith(TextNode(img.attr("src")))
        }
        for (a in document.select("a")) {
            val href = a.attr("href")
            val text = a.text().replace(" ", "")
            if (isImageUrl(href) && isImageUrl(text)) {
                a.replaceWith(TextNode(convertImgUrl(text)))
            }
        }

        // 2. 重新解析文本
        var html = document.html()
        html =
            mdImgRegex.replace(html) { match ->
                val target = convertImgUrl(match.groupValues[2])
                if (isImageUrl(target)) {
                    showParsed = true
                    "<a target=\"_blank\" href=\"$target\"><img src=\"$target\" alt=\"${match.groupValues[1]}\" /></a>"
                } else {
                    match.value
                }
            }
        document = Jsoup.parse(html)
        html =
            escapedImgTagRegex.replace(html) { match ->
                val target = convertImgUrl(match.groupValues[1])
                "<a target=\"_blank\" href=\"$target\"><img src=\"$target\" /></a>"
            }
        document = Jsoup.parse(html)

        val body = document.selectFirst("body")
        if (body != null) {
            val builder = StringBuilder()
            for (node in body.childNodes()) {
                if (node is TextNode && urlRegex.containsMatchIn(node.text())) {
                    builder.append(
                        urlRegex.replace(node.text()) { match ->
                            if (isImageUrl(match.value)) {
                                "<a target=\"_blank\" href=\"${match.value}\"><img src=\"${match.value}\" /></a>"
                            } else {
                                match.value
                            }
                        }
                    )
                } else {
                    builder.append(node.outerHtml())
                }
            }
            html = builder.toString()
        }

        // 3. 脏字符转义
        html =
            dirtyScriptRegex.replace(html) { match ->
                if (match.value.startsWith("<s")) "&lt;script&gt;" else "&lt;/script&gt;"
            }

        val originalImgCount = Jsoup.parse(str).select("img").size
        val parsedImgCount = Jsoup.parse(html).select("img").size
        return if (showParsed || originalImgCount < parsedImgCount) html else null
    }

    /** 渲染前清洗：去掉脚本/样式/表单等标签，避免注入与无关元素 */
    fun sanitize(html: String): String {
        val document = Jsoup.parseBodyFragment(html)
        document.select("script, style, iframe, form, input, button, link, meta, object, embed").remove()
        return document.selectFirst("body")?.html() ?: document.html()
    }
}
