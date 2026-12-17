package com.v2exnative.core.data.parse

import com.v2exnative.core.model.RankEntry
import org.jsoup.nodes.Document

/**
 * 社区排行解析（/top/rich 财富榜、/top/player 消费榜）。
 * 对应 V2Fun 的 parseRank：#Main > div.box > div.inner > table tr。
 */
object RankParser {

    fun parseRank(document: Document): List<RankEntry> =
        document.select("#Main > div.box > div.inner > table tr").mapNotNull { row ->
            val avatar = row.selectFirst("a:first-child img") ?: return@mapNotNull null
            val username = avatar.attr("alt").orEmpty()
            if (username.isEmpty()) return@mapNotNull null

            val secondTd = row.selectFirst("td:nth-child(2)")
            val mottoElement = secondTd?.selectFirst(".f12")
            val motto =
                if (mottoElement != null && mottoElement.selectFirst("a") == null) {
                    mottoElement.text().trim().ifBlank { null }
                } else {
                    null
                }

            val balance = MemberParser.extractBalance(row.selectFirst(".balance_area")?.html())

            RankEntry(
                username = username,
                avatar = avatar.attr("src")?.ifBlank { null },
                motto = motto,
                website = secondTd?.selectFirst(".gray a")?.attr("href")?.ifBlank { null },
                id =
                    secondTd?.selectFirst(".fade")?.text()
                        ?.let { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() },
                costText = row.selectFirst(".balance_area")?.text()?.trim()?.ifBlank { null },
                gold = balance.gold,
                silver = balance.silver,
                bronze = balance.bronze,
            )
        }
}