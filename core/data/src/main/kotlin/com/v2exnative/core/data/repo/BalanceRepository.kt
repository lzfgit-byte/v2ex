package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.BalanceParser
import com.v2exnative.core.model.BalanceEntry

/** 账户余额获取历史（/balance?p=N 分页） */
class BalanceRepository(private val client: V2exClient) {

    data class BalancePage(val entries: List<BalanceEntry>, val maxPage: Int?)

    suspend fun page(p: Int): BalancePage {
        val document = client.getDocument("/balance", mapOf("p" to p.toString()))
        return BalancePage(BalanceParser.parseHistory(document), BalanceParser.parseMaxPage(document))
    }
}
