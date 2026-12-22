package com.v2exnative.core.data.parse

import com.v2exnative.core.model.ActivityBar
import com.v2exnative.core.model.Member
import com.v2exnative.core.model.MemberReplyItem
import com.v2exnative.core.model.Profile
import com.v2exnative.core.model.Widget
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * 用户信息解析：当前登录用户（右侧栏）与用户主页。
 * 对应 V2Fun 的 `parseProfile` / `parseMember` / `parseBalance`。
 */
object MemberParser {

    data class Balance(val gold: Int?, val silver: Int?, val bronze: Int?)

    /** 解析余额区块（金/银/铜币） */
    fun parseBalance(document: Document, selector: String): Balance {
        return extractBalance(document.selectFirst(selector)?.html())
    }

    /** 从余额区块 HTML 提取金/银/铜币（排行榜等逐行解析复用） */
    fun extractBalance(balanceHtml: String?): Balance {
        fun extract(level: String): Int? {
            val match =
                balanceHtml?.let { Regex("(\\d+)\\s<img\\ssrc=\"\\/static\\/img/$level").find(it) }
            return match?.groupValues?.get(1)?.toIntOrNull()
        }
        return Balance(extract("gold"), extract("silver"), extract("bronze"))
    }

    /**
     * 解析 /balance 页的「当前账户余额」区块：登录态首页 Rightbar 已不含余额区，
     * 金/银/铜币需单独取自 /balance。同页 Referral 盒子内也有 balance_area（只含部分币），
     * 优先取带 bigger 类的主余额区。
     */
    fun parseCurrentBalance(document: Document): Balance {
        val element =
            document.selectFirst(".balance_area.bigger")
                ?: document
                    .select(".balance_area")
                    .firstOrNull { it.html()?.contains("/static/img/gold") == true }
        return extractBalance(element?.html())
    }

    /** 侧栏活跃度进度条填充档位色兜底（页面样式表解析失败时用站点内置档位色） */
    val FALLBACK_TIER_COLORS =
        mapOf(
            "done" to "#333333",
            "almost" to "#FFA800",
            "half" to "#7EC222",
            "fourth" to "#A9DE62",
            "start" to "#CCCCCC",
        )

    /** 侧栏活跃度进度条：填充 div 内联宽度百分比 + 填充档位色（色表从页面链接样式表解析，非固定） */
    fun parseActivityBar(
        document: Document,
        tierColors: Map<String, String> = FALLBACK_TIER_COLORS,
    ): ActivityBar? {
        val fill = document.selectFirst("#member-activity .member-activity-bar > div") ?: return null
        val percent =
            Regex("width\\s*:\\s*(\\d+(?:\\.\\d+)?)%")
                .find(fill.attr("style"))
                ?.groupValues?.get(1)?.toFloatOrNull()?.toInt()
                ?: return null
        val tier =
            fill.className()
                .split(' ')
                .firstOrNull { it.startsWith("member-activity-") }
                ?.removePrefix("member-activity-")
        val colorHex = tierColors[tier.orEmpty()] ?: FALLBACK_TIER_COLORS["done"] ?: "#333333"
        return ActivityBar(percent.coerceIn(0, 100), colorHex)
    }

    /** 样式表文本解析档位色表：.member-activity-<tier>{...background-color:#hex...}（站点颜色非固定，随样式表变化） */
    fun extractActivityTierColors(cssText: String): Map<String, String> =
        Regex("""\.member-activity-(done|almost|half|fourth|start)\s*\{[^}]*?background-color\s*:\s*(#[0-9a-fA-F]{3,8})""")
            .findAll(cssText)
            .associate { match -> match.groupValues[1] to normalizeColorHex(match.groupValues[2]) }

    /** 三位简写 hex 扩为六位（android Color.parseColor 仅支持六位/八位） */
    private fun normalizeColorHex(hex: String): String {
        val match = Regex("^#([0-9a-fA-F])([0-9a-fA-F])([0-9a-fA-F])$").find(hex) ?: return hex
        val (r, g, b) = match.destructured
        return "#$r$r$g$g$b$b"
    }

    private fun String?.digitsOrNull(): Int? =
        this?.let { Regex("^\\d+").find(it.trim())?.value?.toIntOrNull() }

    /** 解析当前登录用户信息；未登录（无用户名）时返回 null */
    fun parseProfile(document: Document): Profile? {
        val firstCell = document.select("#Rightbar .box .cell").firstOrNull() ?: return null
        val tds = firstCell.select("table").getOrNull(1)?.select("td").orEmpty()

        val username =
            firstCell.selectFirst("a")?.let { TopicParser.parseArgByATag(it, "member") }.orEmpty()
        if (username.isEmpty()) return null

        val balance = parseBalance(document, ".balance_area")
        val notificationLink = document.selectFirst("#Rightbar a[href\$=\"notifications\"]")

        return Profile(
            username = username,
            avatar = firstCell.selectFirst("img")?.attr("src")?.ifBlank { null },
            motto =
                firstCell
                    .selectFirst("table:nth-child(1) > tbody > tr > td:nth-child(3) > span.fade")
                    ?.text()
                    ?.ifBlank { null },
            gold = balance.gold,
            silver = balance.silver,
            bronze = balance.bronze,
            myNodes = tds.getOrNull(0)?.selectFirst(".bigger")?.text()?.digitsOrNull(),
            myTopics = tds.getOrNull(1)?.selectFirst(".bigger")?.text()?.digitsOrNull(),
            myFollowing = tds.getOrNull(2)?.selectFirst(".bigger")?.text()?.digitsOrNull(),
            myNotification = notificationLink?.text()?.digitsOrNull() ?: 0,
            once =
                document.select(".site-nav .tools a").lastOrNull()
                    ?.attr("onclick")
                    ?.let { Regex("once=(\\d+)").find(it)?.groupValues?.get(1) },
        )
    }

    /** 解析用户主页 */
    fun parseMember(document: Document, username: String): Member {
        val profile = document.selectFirst("#Main .box")
        val infoText = profile?.selectFirst(".gray")?.text().orEmpty()
        val postInfo =
            document.select("#Main .box span").firstOrNull { it.text().contains("🏢") }

        val buttons = profile?.select(".fr")?.firstOrNull()?.select("input").orEmpty()

        val balance = parseBalance(document, ".balance_area")

        val widgets =
            document.select(".widgets a").map { a ->
                Widget(
                    uri = a.selectFirst("img")?.attr("src").orEmpty(),
                    title = a.text().trim(),
                    link = a.attr("href"),
                )
            }

        return Member(
            // 站点可能返回中文版或英文版页面（无 Cookie 时默认英文），两种都解析
            id =
                Regex("V2EX\\s第\\s(\\d+)").find(infoText)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("V2EX\\smember\\s#(\\d+)").find(infoText)?.groupValues?.get(1)?.toIntOrNull(),
            username = username,
            avatar = profile?.selectFirst("img")?.attr("src")?.ifBlank { null },
            created =
                Regex("加入于\\s(.+\\+08:00)").find(infoText)?.groupValues?.get(1)
                    ?: Regex("joined\\s+on\\s(.+\\+08:00)").find(infoText)?.groupValues?.get(1),
            activity =
                document.selectFirst("a[href=\"/top/dau\"]")?.text()?.digitsOrNull(),
            online = document.selectFirst(".online") != null,
            pro = profile?.selectFirst(".badges .badge.pro") != null,
            motto = document.selectFirst(".bigger")?.text()?.ifBlank { null },
            widgets = widgets.ifEmpty { null },
            company = postInfo?.selectFirst("strong")?.text()?.ifBlank { null },
            title = postInfo?.text()?.split("/")?.getOrNull(1)?.trim()?.ifBlank { null },
            overview =
                profile?.select(".cell")?.let { cells -> cells.getOrNull(1)?.html() }?.ifBlank { null },
            blocked = buttons.getOrNull(1)?.attr("value")?.trim()?.lowercase() == "unblock",
            followed = buttons.getOrNull(0)?.attr("value")?.contains("取消") == true,
            once =
                buttons.getOrNull(0)
                    ?.attr("onclick")
                    ?.let { Regex("once=(\\d+)").find(it)?.groupValues?.get(1) },
            gold = balance.gold,
            silver = balance.silver,
            bronze = balance.bronze,
        )
    }

    /**
     * 解析用户主页的回复列表（/member/{username}/replies）。
     * 对应 V2Fun 的 parseMemberReplies：每条 = 所属帖子信息 + 回复内容。
     */
    fun parseMemberReplies(document: Document): List<MemberReplyItem> =
        document.select("#Main .box .dock_area").mapNotNull { dockArea ->
            val dock = dockArea.selectFirst("table tbody tr td") ?: return@mapNotNull null
            // 回复内容在 dock_area 的下一个元素兄弟里（真实页 dock_area 前还有分页表格等兄弟，
            // siblingElements 含前置兄弟，改为按父元素子节点顺序向后找首个含 .reply_content 的兄弟）
            val children = dockArea.parent().children()
            val contentElement =
                children.drop(children.indexOf(dockArea) + 1)
                    .firstNotNullOfOrNull { it.selectFirst(".reply_content") }
            val content = contentElement?.html().orEmpty()

            val grayLinks = dock.select(".gray a")
            val topicLink = grayLinks.getOrNull(2) ?: return@mapNotNull null
            val stub = TopicParser.parseTopicByATag(topicLink) ?: return@mapNotNull null

            MemberReplyItem(
                topicId = stub.id,
                topicTitle = stub.title,
                replyCount = stub.replyCount,
                node = TopicParser.parseNodeByATag(grayLinks.getOrNull(1)),
                memberUsername = grayLinks.getOrNull(0)?.text()?.trim().orEmpty(),
                created = dock.selectFirst(".fr")?.text()?.trim().orEmpty(),
                content = content,
                parsedContent = ContentParser.parseBase64Text(content),
            )
        }
}
