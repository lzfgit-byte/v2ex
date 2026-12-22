package com.v2exnative.core.data.parse

import com.v2exnative.core.model.BalanceEntry
import org.jsoup.nodes.Document

/**
 * /balance 页解析：获取历史表（table.data）与总页数。
 * 当前账户余额区块复用 [MemberParser.parseCurrentBalance]。
 */
object BalanceParser {

    /** 历史表：首行是表头跳过；不足五列的行丢弃 */
    fun parseHistory(document: Document): List<BalanceEntry> =
        document.select("table.data tr").drop(1).mapNotNull { tr ->
            val tds = tr.select("td")
            if (tds.size < 5) return@mapNotNull null
            BalanceEntry(
                time = tds[0].text().trim(),
                type = tds[1].text().trim(),
                amount = tds[2].text().trim(),
                balanceAfter = tds[3].text().trim(),
                description = tds[4].text().trim(),
            )
        }

    /** 签到奖励铜币：获取历史「每日活跃度奖励」行数额列（兼容旧标签「每日登录」）；缺失 null */
    fun parseDailyReward(document: Document): Int? =
        parseHistory(document)
            .firstOrNull { entry ->
                entry.type.contains("每日活跃度奖励") || entry.type.contains("每日登录")
            }
            ?.amount?.let { amountText -> Regex("(\\d+)").find(amountText)?.value?.toIntOrNull() }

    /** 总页数（页码输入框 max）；缺失时 null */
    fun parseMaxPage(document: Document): Int? =
        document.selectFirst("input.page_input")?.attr("max")?.toIntOrNull()
}
