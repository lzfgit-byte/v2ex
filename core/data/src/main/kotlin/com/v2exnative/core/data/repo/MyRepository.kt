package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.MyParser
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.FollowingPage
import com.v2exnative.core.model.NodeOption
import com.v2exnative.core.model.PageData
import com.v2exnative.core.model.Topic

/** 「我的」数据：对应 V2Fun 的 myRouter（节点收藏 / 主题收藏 / 特别关注） */
class MyRepository(
    private val client: V2exClient,
    private val nodeRepository: NodeRepository,
) {

    /** 节点收藏（/my/nodes）：解析收藏的节点名，再对齐全量节点表取标题与头像（缺失的丢弃） */
    suspend fun nodes(): List<NodeOption> {
        val document = client.getDocument("/my/nodes")
        val names = MyParser.parseMyNodeNames(document)
        if (names.isEmpty()) return emptyList()
        val nodeMap = nodeRepository.all().associateBy { it.name }
        return names.mapNotNull { nodeMap[it] }
    }

    /** 主题收藏（/my/topics），分页 */
    suspend fun topics(page: Int): PageData<Topic> {
        val document = client.getDocument("/my/topics", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#Main .box .cell.item"),
        )
    }

    /** 特别关注（/my/following），分页；右侧栏带「我关注的人」列表 */
    suspend fun following(page: Int): FollowingPage {
        val document = client.getDocument("/my/following", mapOf("p" to page.toString()))
        return FollowingPage(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#Main .box .cell.item"),
            following = MyParser.parseFollowingMembers(document),
        )
    }
}