package com.v2exnative.core.data.parse

import com.v2exnative.core.model.Member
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
        val balanceHtml = document.selectFirst(selector)?.html()

        fun extract(level: String): Int? {
            val match =
                balanceHtml?.let { Regex("(\\d+)\\s<img\\ssrc=\"\\/static\\/img/$level").find(it) }
            return match?.groupValues?.get(1)?.toIntOrNull()
        }

        return Balance(extract("gold"), extract("silver"), extract("bronze"))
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
            id = Regex("V2EX\\s第\\s(\\d+)").find(infoText)?.groupValues?.get(1)?.toIntOrNull(),
            username = username,
            avatar = profile?.selectFirst("img")?.attr("src")?.ifBlank { null },
            created = Regex("加入于\\s(.+\\+08:00)").find(infoText)?.groupValues?.get(1),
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
}
