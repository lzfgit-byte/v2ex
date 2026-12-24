package com.v2exnative.core.data.parse

import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.NodeRef
import com.v2exnative.core.model.Supplement
import com.v2exnative.core.model.Topic
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** 从链接中解析出的帖子摘要（列表项） */
data class TopicStub(val id: Long, val title: String, val replyCount: Int)

/**
 * 帖子解析：列表项与详情页。对应 V2Fun 的 `parseTopicItems` / `parseTopic`。
 */
object TopicParser {

    fun parseLastPage(document: Document): Int =
        document.selectFirst(".page_input")?.attr("max")?.toIntOrNull() ?: 1

    /** 解析 URL 查询参数（对应 getURLSearchParams） */
    fun parseQueryParams(url: String): Map<String, String> {
        val query = if (url.contains("?")) url.substringAfter("?") else url
        return query
            .split("&")
            .mapNotNull { pair ->
                val index = pair.indexOf('=')
                if (index < 0) null else pair.substring(0, index) to pair.substring(index + 1)
            }
            .toMap()
    }

    fun parseArgByATag(element: Element, path: String): String {
        val regex = Regex("$path/(.+)")
        return regex.find(element.attr("href"))?.groupValues?.get(1)?.trim() ?: ""
    }

    fun parseNodeByATag(element: Element?): NodeRef? {
        val href = element?.attr("href")
        if (href.isNullOrEmpty()) return null
        return NodeRef(name = parseArgByATag(element!!, "go"), title = element.text())
    }

    /** 从帖子链接解析 id / 标题 / 最后回复楼层号 */
    fun parseTopicByATag(element: Element): TopicStub? {
        val match = Regex("t/(\\d+)(?:.+reply(\\d+))?").find(element.attr("href")) ?: return null
        val id = match.groupValues[1].toLongOrNull() ?: return null
        val replies = match.groupValues[2].toIntOrNull() ?: 0
        return TopicStub(id, element.text(), replies)
    }

    private fun Element.childOrNull(index: Int): Element? {
        val children = children()
        return if (index < children.size) children[index] else null
    }

    private fun String?.digitsOrNull(): Int? =
        this?.let { Regex("^\\d+").find(it.trim())?.value?.toIntOrNull() }

    /**
     * 解析帖子列表。selector 决定容器：
     * 首页/最近用 `#Main .box .cell.item`，节点页用 `#TopicsNode .cell`。
     */
    fun parseTopicItems(document: Document, selector: String): List<Topic> =
        document.select(selector).mapNotNull { table ->
            val topicItem = table.selectFirst("table tr:first-child") ?: return@mapNotNull null
            val topicInfo = topicItem.selectFirst(".topic_info")
            val avatar = topicItem.selectFirst("td:first-child a > img")
            val titleLink = topicItem.selectFirst(".item_title a") ?: return@mapNotNull null
            val stub = parseTopicByATag(titleLink) ?: return@mapNotNull null
            val nodeElement = topicItem.selectFirst(".node")
            val hasNode = !nodeElement?.attr("href").isNullOrEmpty()
            val lastTouchedTitle = topicInfo?.selectFirst("span[title]")?.text()?.trim()

            val node: NodeRef?
            val lastTouched: String
            if (hasNode) {
                node = parseNodeByATag(nodeElement)
                lastTouched = lastTouchedTitle ?: topicInfo?.childOrNull(3)?.text()?.trim().orEmpty()
            } else {
                node = null
                lastTouched = lastTouchedTitle ?: topicInfo?.childOrNull(1)?.text()?.trim().orEmpty()
            }

            Topic(
                id = stub.id,
                title = stub.title,
                replyCount = stub.replyCount,
                node = node,
                lastTouched = lastTouched.ifBlank { null },
                member =
                    MemberRef(
                        username = topicInfo?.selectFirst("strong a")?.text()?.trim().orEmpty(),
                        avatar =
                            avatar?.attr("data-src")?.ifBlank { null } ?: avatar?.attr("src")?.ifBlank { null },
                    ),
                pro = topicInfo?.selectFirst(".badges .badge.pro") != null,
                votes = topicItem.selectFirst(".votes")?.text()?.trim()?.digitsOrNull() ?: 0,
                lastReplyBy =
                    topicInfo
                        ?.selectFirst("strong:nth-of-type(2) a")
                        ?.let { parseArgByATag(it, "member") }
                        ?.ifBlank { null },
                pinToTop = table.attr("style").contains("corner_star"),
            )
        }

    /**
     * 解析帖子详情页（不含 id，由调用方填充）。
     * 返回的 replies 已完成楼中楼引用解析。
     */
    fun parseTopic(document: Document): Topic {
        // 登录态页面存在多个 .header（管理栏等排在主头部之前）：
        // 取「含头像的头部」解析作者、取「含 /go/ 链接的头部」解析节点，避免取到无关节制头部
        val headers = document.select(".header")
        val avatar =
            headers.firstOrNull { it.selectFirst(".avatar") != null }?.selectFirst(".avatar")
                ?: document.selectFirst("#Main img.avatar")
        val opHrefs = document.select(".header .op").map { it.attr("href") }
        val content = document.selectFirst("#Main .topic_content")?.html().orEmpty()

        var views = 0
        var likes = 0
        var thanks = 0
        document.selectFirst(".topic_stats")?.text()?.split("\u2219")?.forEach { value ->
            when {
                value.contains("点击") -> views = value.digitsOrNull() ?: 0
                value.contains("收藏") -> likes = value.digitsOrNull() ?: 0
                value.contains("感谢") -> thanks = value.digitsOrNull() ?: 0
            }
        }
        // 匿名/英文页面没有 topic_stats：从头部文本兜底解析点击数（"23117 views" / "23117 点击"）
        if (views == 0) {
            val headerText = document.selectFirst(".header")?.text().orEmpty()
            views =
                Regex("(\\d+)\\s*(?:views|点击)").find(headerText)?.groupValues?.get(1)?.toIntOrNull()
                    ?: 0
        }

        val tbHref = document.selectFirst(".topic_buttons .tb")?.attr("href")
        val once = tbHref?.let { parseQueryParams(it)["once"] }
        val liked = document.selectFirst(".topic_buttons a[href*=\"unfavorite\"]") != null
        val ignored = document.selectFirst(".topic_buttons a[onclick*=\"unignore\"]") != null
        val editable = opHrefs.any { it.contains("/edit/topic") }
        val appendable = opHrefs.any { it.contains("/append/topic") }

        val supplements =
            document.select("#Main .subtle").map { subtle ->
                val subContent = subtle.selectFirst(".topic_content")?.html().orEmpty()
                Supplement(
                    created = subtle.selectFirst(".fade > span")?.text()?.trim().orEmpty(),
                    content = subContent,
                    parsedContent = ContentParser.parseBase64Text(subContent),
                )
            }

        // 回复总数："201 replies • ..." / "201 回复 • ..."——取第一个数字后跟回复字样的 .gray；
        // 字样约束避免头部 .gray 在用户名以数字开头时被误命中为回复数
        val replyCount =
            document.select("#Main .gray").firstNotNullOfOrNull { element ->
                Regex("^(\\d+)[\\s\\u00A0]*(?:条)?[\\s\\u00A0]*(?:回复|replies|reply)")
                    .find(element.text().trim())
                    ?.groupValues?.get(1)
                    ?.toIntOrNull()
            } ?: 0

        val replies =
            ReplyParser.parseReplies(document).map { reply ->
                val parsedImage = ContentParser.parseImage(reply.content)
                reply.copy(
                    parsedContent =
                        if (parsedImage != null) {
                            ContentParser.parseBase64Text(parsedImage) ?: parsedImage
                        } else {
                            ContentParser.parseBase64Text(reply.content)
                        }
                )
            }

        return Topic(
            id = 0,
            title = document.selectFirst("h1")?.text().orEmpty(),
            content = content,
            parsedContent = ContentParser.parseBase64Text(content),
            // 面包屑里的节点链接（真实页面结构验证：含 /go/ 链接的 .header 内第一个）
            node =
                parseNodeByATag(
                    headers.firstNotNullOfOrNull { it.selectFirst("a[href^=\"/go/\"]") }
                ),
            member =
                MemberRef(
                    username = avatar?.attr("alt").orEmpty(),
                    avatar = avatar?.attr("src")?.ifBlank { null },
                ),
            created = document.selectFirst("small.gray > span")?.text()?.trim(),
            replyCount = replyCount,
            replies = replies,
            votes = document.selectFirst(".votes a")?.text()?.trim()?.digitsOrNull() ?: 0,
            views = views,
            likes = likes,
            thanks = thanks,
            liked = liked,
            ignored = ignored,
            thanked = document.selectFirst(".topic_thanked") != null,
            once = once,
            editable = editable,
            appendable = appendable,
            supplements = supplements,
        )
    }
}
