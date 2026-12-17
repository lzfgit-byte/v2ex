package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.model.SearchHit
import com.v2exnative.core.model.SearchQuery
import com.v2exnative.core.model.SearchResult
import org.json.JSONArray
import org.json.JSONObject

/**
 * 搜索：基于第三方 SOV2EX 引擎（与 V2Fun 一致）。
 */
class SearchRepository(private val client: V2exClient) {

    private companion object {
        const val SEARCH_URL = "https://www.sov2ex.com/api/search"
    }

    suspend fun search(query: SearchQuery): SearchResult {
        val params = linkedMapOf(
            "q" to query.q,
            "size" to query.size.toString(),
            "sort" to query.sort,
            "order" to query.order,
            "from" to query.from.toString(),
        )
        query.username?.let { params["username"] = it }
        query.node?.let { params["node"] = it }

        val text = client.getExternalText(SEARCH_URL, params)
        val json = JSONObject(text)

        val hitsArray = json.optJSONArray("hits") ?: JSONArray()
        val hits =
            (0 until hitsArray.length()).mapNotNull { index ->
                val hit = hitsArray.optJSONObject(index) ?: return@mapNotNull null
                val source = hit.optJSONObject("_source") ?: JSONObject()
                val highlight = hit.optJSONObject("highlight")
                SearchHit(
                    id = source.optLong("id"),
                    title = source.optString("title"),
                    content = source.optString("content"),
                    member = source.optString("member"),
                    nodeId = if (source.has("node")) source.optInt("node") else null,
                    createdMillis = parseCreated(source.opt("created")),
                    replies = source.optInt("replies"),
                    titleHighlight = highlight?.optJSONArray("title")?.optString(0)?.ifEmpty { null },
                    contentHighlight =
                        highlight?.optJSONArray("content")?.optString(0)?.ifEmpty { null },
                )
            }

        return SearchResult(
            took = json.optInt("took"),
            total = json.optInt("total"),
            from = query.from,
            size = query.size,
            hits = hits,
        )
    }

    private fun parseCreated(value: Any?): Long? =
        when (value) {
            is Number -> value.toLong()
            is String ->
                value.toLongOrNull()
                    ?: try {
                        java.time.Instant.parse(value).toEpochMilli()
                    } catch (_: Exception) {
                        null
                    }
            else -> null
        }
}