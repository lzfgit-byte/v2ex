package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.NodeOption
import com.v2exnative.core.model.PageData
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** 节点：对应 V2Fun 的 nodeRouter（仅迁移帖子列表部分） */
class NodeRepository(private val client: V2exClient) {

    /** 全量节点列表：/api/nodes/all.json（节点选择器用）；拉取与解析都在 IO 线程 */
    suspend fun all(): List<NodeOption> =
        withContext(Dispatchers.IO) {
            val text = client.getStaticText(client.resolveUrl("/api/nodes/all.json"))
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val name = obj.optString("name")
                if (name.isEmpty()) return@mapNotNull null
                NodeOption(
                    name = name,
                    title = obj.optString("title").ifEmpty { name },
                    avatar = obj.optString("avatar_large").takeIf { it.isNotEmpty() },
                )
            }
        }

    suspend fun topics(name: String, page: Int): PageData<Topic> {
        val document = client.getDocument("/go/$name", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#TopicsNode .cell"),
        )
    }
}
