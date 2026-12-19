package com.v2exnative.core.data.parse

import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.Reply
import com.v2exnative.core.model.ReplyQuote
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * 回复解析：对应 V2Fun 的 `parseReplies`，支持原站楼中楼样式。
 *
 * 处理要点：
 * - 跳过嵌套在 reply-quote / template 内的回复（那些是引用副本）
 * - 通过 `data-parent-id`、`.reply-group` 前序楼层、`data-depth` 祖先链推断父楼层
 * - 从 `.reply-strip` / `.reply-chip` / `.reply-quote` / `.reply-to a` 提取引用楼层
 * - 无引用链时，从正文中的 @用户名 文本推断引用
 */
object ReplyParser {

    fun parseReplies(document: Document): List<Reply> {
        val ancestors = mutableListOf<Long>()

        return document.select("#Main [id^=\"r_\"]").mapNotNull { element ->
            // 引用副本（reply-quote / template 内部）不算真实回复
            if (element.parents().any { it.hasClass("reply-quote") || it.tagName() == "template" }) {
                return@mapNotNull null
            }

            val reply = element.clone()
            reply.select("[id^=\"r_\"], .reply-group, .reply-answered, template").remove()

            val id = element.attr("id").removePrefix("r_").toLongOrNull()
            if (id == null || id <= 0) return@mapNotNull null
            val references = parseReferences(element).toMutableList()
            var parentId = element.attr("data-parent-id").toLongOrNull() ?: references.firstOrNull()?.id

            val group = closestWithSelf(element, ".reply-group")
            if (parentId == null && group != null) {
                val previousReply = previousElementUntil(group, matchingReply = true)
                parentId =
                    previousReply?.attr("data-reply-id")?.toLongOrNull()
                        ?: group.parents().firstOrNull { it.attr("id").startsWith("r_") }
                            ?.attr("id")
                            ?.removePrefix("r_")
                            ?.toLongOrNull()
            }

            val depthAttr = element.attr("data-depth")
            val depth = depthAttr.toIntOrNull()
            if (depthAttr.isNotEmpty() && depth != null && depth >= 0 && depth <= ancestors.size) {
                if (parentId == null && depth >= 1) {
                    parentId = ancestors[depth - 1]
                }
                while (ancestors.size <= depth) ancestors.add(0L)
                ancestors[depth] = id
                while (ancestors.size > depth + 1) ancestors.removeAt(ancestors.size - 1)
            }

            // 从正文中移除引用装饰
            reply.select(".reply-strip, .reply-quote, .reply-to, .reply-chip").remove()
            val contentElement = reply.selectFirst(".reply_content")

            // 无引用链时从正文 @成员 推断引用：楼中楼关闭时全量推断；
            // 开启时只取带楼层号的提及——跨页回某楼的回复站点在末页平铺渲染，
            // 正文仅留 @提及（无引用装饰），据此才能成楼
            val threadBox = closestWithSelf(element, ".reply-threads")
            val threadsOff = threadBox == null || threadBox.hasClass("reply-threads-off")
            if (references.isEmpty()) {
                contentElement?.select("a[href^=\"/member/\"]")?.forEach { link ->
                    val username =
                        Regex("^/member/([A-Za-z0-9_]+)$").find(link.attr("href"))
                            ?.groupValues?.get(1)
                    val previous = link.previousSibling()
                    val prefixMention =
                        previous is TextNode && Regex("@\\s*$").containsMatchIn(previous.text())
                    // 站点把整段 @用户名 渲染成链接时前序文本为空：链接文本自带 @ 也算提及
                    val linkMention = link.text().startsWith("@")
                    if (username != null && (prefixMention || linkMention)) {
                        val next = link.nextSibling()
                        val no =
                            if (next is TextNode) {
                                Regex("^\\s*#(\\d+)").find(next.text())?.groupValues?.get(1)?.toIntOrNull()
                            } else {
                                null
                            }
                        if (no != null || threadsOff) {
                            references.add(ReplyQuote(username = username, no = no))
                        }
                    }
                }
            }

            val avatar = reply.selectFirst(".avatar")
            val no = reply.selectFirst(".no")?.text()?.trim()?.toIntOrNull()
            if (no == null || no <= 0) return@mapNotNull null

            Reply(
                id = id,
                parentId = parentId,
                references = references,
                member =
                    MemberRef(
                        username = avatar?.attr("alt").orEmpty(),
                        avatar = avatar?.attr("src")?.ifBlank { null },
                    ),
                no = no,
                created = reply.selectFirst(".ago")?.text()?.trim().orEmpty(),
                content = contentElement?.html().orEmpty(),
                text = contentElement?.text()?.trim().orEmpty(),
                thanks = reply.selectFirst(".small.fade")?.text()?.trim()?.let {
                    Regex("^\\d+").find(it)?.value?.toIntOrNull()
                } ?: 0,
                thanked = reply.selectFirst(".thanked") != null,
                op = reply.selectFirst(".badge.op") != null,
                mod = reply.selectFirst(".badge.mod") != null,
                pro = reply.selectFirst(".badge.pro") != null,
            )
        }
    }

    /** cheerio `closest` 语义：包含自身 */
    private fun closestWithSelf(element: Element, selector: String): Element? {
        var current: Element? = element
        while (current != null) {
            if (current.`is`(selector)) return current
            current = current.parent()
        }
        return null
    }

    /** 向前查找最近的兄弟节点（可选仅匹配 [id^=r_]） */
    private fun previousElementUntil(element: Element, matchingReply: Boolean): Element? {
        val siblings = element.parentNode()?.siblingNodes().orEmpty()
        val index = siblings.indexOf(element)
        for (i in index - 1 downTo 0) {
            val sibling = siblings[i]
            if (sibling is Element) {
                if (!matchingReply || sibling.attr("id").startsWith("r_")) return sibling
            }
        }
        return null
    }

    private fun parseReferences(reply: Element): List<ReplyQuote> {
        val references = mutableListOf<ReplyQuote>()
        val quotes = reply.select(".reply-strip, .reply-chip, .reply-quote, .reply-to a")
        for (quote in quotes) {
            if (quote.parents().any { it.hasClass("reply-answered") || it.hasClass("reply-quote") }) {
                continue
            }
            val reference = readReference(quote) ?: continue
            if (reference.id != null && references.any { it.id == reference.id }) continue
            val earlier = quote.select(".reply-quote").mapNotNull { readReference(it) }
            references.add(reference.copy(earlier = earlier))
        }
        return references
    }

    private fun readReference(source: Element): ReplyQuote? {
        val quote = source.clone()
        quote.select(".reply-quote-up, .reply-quote").remove()

        val link =
            if (quote.tagName() == "a") quote else quote.selectFirst("a[href*=\"#r_\"]")
        val id =
            link?.attr("href")?.let { href ->
                Regex("#r_(\\d+)").find(href)?.groupValues?.get(1)?.toLongOrNull()
            }
        if (id == null) return null

        val text = quote.text().trim()
        val usernameRaw =
            quote.selectFirst(".reply-strip-who, .reply-quote-head a.dark")?.text()?.trim().orEmpty()
        val username =
            Regex("[A-Za-z0-9_]+").find(usernameRaw)?.value
                ?: Regex("\u21a9\\s*([A-Za-z0-9_]+)").find(text)?.groupValues?.get(1)
                ?: ""

        return ReplyQuote(
            id = id,
            no = Regex("#(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull(),
            username = username,
            text = quote.selectFirst(".reply-strip-text")?.text()?.trim(),
            content = quote.selectFirst(".reply-quote-text")?.html(),
        )
    }
}
