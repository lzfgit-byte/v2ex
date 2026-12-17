package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.RankParser
import com.v2exnative.core.model.RankEntry

/** 社区排行：对应 V2Fun 的 topRouter（/top/rich 与 /top/player） */
class RankRepository(private val client: V2exClient) {

    /** 财富排行 */
    suspend fun rich(): List<RankEntry> = RankParser.parseRank(client.getDocument("/top/rich"))

    /** 消费排行 */
    suspend fun player(): List<RankEntry> = RankParser.parseRank(client.getDocument("/top/player"))
}