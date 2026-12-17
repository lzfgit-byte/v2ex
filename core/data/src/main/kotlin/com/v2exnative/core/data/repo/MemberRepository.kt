package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.MemberParser
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.Member
import com.v2exnative.core.model.MemberReplyItem
import com.v2exnative.core.model.PageData
import com.v2exnative.core.model.Topic

/** 用户：对应 V2Fun 的 memberRouter */
class MemberRepository(private val client: V2exClient) {

    suspend fun byUsername(username: String): Member {
        val document = client.getDocument("/member/$username")
        return MemberParser.parseMember(document, username)
    }

    /** 用户发布的主题（/member/{username}/topics），分页 */
    suspend fun topics(username: String, page: Int): PageData<Topic> {
        val document = client.getDocument("/member/$username/topics", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#Main .box .cell.item"),
        )
    }

    /** 用户的回复（/member/{username}/replies），分页 */
    suspend fun replies(username: String, page: Int): PageData<MemberReplyItem> {
        val document = client.getDocument("/member/$username/replies", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = MemberParser.parseMemberReplies(document),
        )
    }

    /** 关注/取消关注（GET /follow/{id}?once= 与 /unfollow/{id}?once=） */
    suspend fun follow(id: Int, once: String, unfollow: Boolean) {
        val type = if (unfollow) "unfollow" else "follow"
        client.getDocument("/$type/$id", mapOf("once" to once))
    }

    /** 拉黑/取消拉黑（GET /block/{id}?once= 与 /unblock/{id}?once=） */
    suspend fun block(id: Int, once: String, unblock: Boolean) {
        val type = if (unblock) "unblock" else "block"
        client.getDocument("/$type/$id", mapOf("once" to once))
    }
}