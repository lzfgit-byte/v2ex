package com.v2exnative.core.data.parse

import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.Notice
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * 消息通知解析（/notifications）。对应 V2Fun 的 notificationRouter.list。
 * 结构：#notifications .cell[id^=n_] > tr > td（0=头像，1=动作+载荷）。
 */
object NotificationParser {

    fun parseNotifications(document: Document): List<Notice> =
        document.select("#notifications .cell[id^=n_]").mapNotNull { cell ->
            val id = cell.attr("id").removePrefix("n_").trim().toLongOrNull() ?: return@mapNotNull null
            val row = cell.selectFirst("tr") ?: return@mapNotNull null
            val tds = row.select("td")
            if (tds.size < 2) return@mapNotNull null

            val avatar = tds[0].selectFirst("a > img")
            val member =
                MemberRef(
                    username = avatar?.attr("alt").orEmpty(),
                    avatar = avatar?.attr("src")?.ifBlank { null },
                )

            val actionTd = tds[1]
            val once =
                actionTd.selectFirst(".node")?.attr("onclick")
                    ?.let { Regex(",\\s(\\d+)\\)").find(it)?.groupValues?.get(1) }

            val links = actionTd.select("a")
            val topicLink = links.getOrNull(1)
            val topic = topicLink?.let { TopicParser.parseTopicByATag(it) }
            val prevActionText = textAfterLink(links.getOrNull(0))
            val nextActionText = textAfterLink(links.getOrNull(1))
            // 站点各类型通知的主题链接都带 #reply 锚点（楼层号）：锚点 >0 时进帖定位到
            // 该楼（回复/提及/感谢类指向对应楼层）；收藏类为 #reply0（主题本身）不定位进帖顶
            val replyId =
                topicLink?.attr("href")
                    ?.let { Regex("#reply(\\d+)").find(it)?.groupValues?.get(1)?.toLongOrNull() }
                    ?.takeIf { it > 0 }

            Notice(
                id = id,
                member = member,
                topicId = topic?.id,
                topicTitle = topic?.title,
                replyId = replyId,
                prevActionText = textAfterLink(links.getOrNull(0)),
                nextActionText = textAfterLink(links.getOrNull(1)),
                created = actionTd.selectFirst(".snow")?.text()?.trim(),
                contentHtml = actionTd.selectFirst(".payload")?.html(),
                payloadText = normalizeText(actionTd.selectFirst(".payload")?.text()),
                once = once,
            )
        }

    /** 空白（含换行/多空格）折叠为单空格并去首尾；空串归 null。进帖目标回复匹配用 */
    fun normalizeText(raw: String?): String? =
        raw?.replace(Regex("\\s+"), " ")?.trim()?.ifBlank { null }

    /** 链接节点后面的相邻文本节点（如「感谢了」「在」）；相邻若是元素则跳过 */
    private fun textAfterLink(link: Element?): String? {
        val sibling = link?.nextSibling() ?: return null
        return if (sibling is org.jsoup.nodes.TextNode) {
            sibling.text().trim().ifBlank { null }
        } else {
            null
        }
    }
}
