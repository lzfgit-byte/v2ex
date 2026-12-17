package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.PageData
import com.v2exnative.core.model.Topic

/** 节点：对应 V2Fun 的 nodeRouter（仅迁移帖子列表部分） */
class NodeRepository(private val client: V2exClient) {

    suspend fun topics(name: String, page: Int): PageData<Topic> {
        val document = client.getDocument("/go/$name", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#TopicsNode .cell"),
        )
    }
}