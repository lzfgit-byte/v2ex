package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.NotificationParser
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.Notice
import com.v2exnative.core.model.PageData

/** 消息通知：对应 V2Fun 的 notificationRouter */
class NotificationRepository(private val client: V2exClient) {

    /** 通知列表（/notifications?p={page}），分页 */
    suspend fun list(page: Int): PageData<Notice> {
        val document = client.getDocument("/notifications", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = NotificationParser.parseNotifications(document),
        )
    }

    /** 删除（已读）通知：POST /delete/notification/{id}?once= */
    suspend fun delete(id: Long, once: String) {
        client.postWithQuery("/delete/notification/$id", mapOf("once" to once))
    }
}