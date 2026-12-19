package com.v2exnative.core.data.repo

import com.v2exnative.core.data.net.V2exBizError
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.parse.XnaParser
import com.v2exnative.core.data.parse.TopicParser
import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.NodeRef
import com.v2exnative.core.model.PageData
import com.v2exnative.core.model.Topic
import org.json.JSONObject

/**
 * 帖子：对应 V2Fun 的 topicRouter。
 * 所有写操作（回复/收藏/感谢/投票）都需要 once 令牌（来自登录态）。
 */
class TopicRepository(
    private val client: V2exClient,
    private val nodeRepository: NodeRepository,
) {

    /** 首页 Tab：?tab={tab}；changes 走 /changes */
    suspend fun tab(tab: String): List<Topic> {
        val document =
            if (tab == "changes") {
                client.getDocument("/changes")
            } else {
                client.getDocument("/", mapOf("tab" to tab))
            }
        return TopicParser.parseTopicItems(document, "#Main .box .cell.item")
    }

    /** 最近（/recent），支持分页 */
    suspend fun recent(page: Int): PageData<Topic> {
        val document = client.getDocument("/recent", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = TopicParser.parseTopicItems(document, "#Main .box .cell.item"),
        )
    }

    /** VXNA 活动（/xna），支持分页 */
    suspend fun xna(page: Int): PageData<com.v2exnative.core.model.Xna> {
        val document = client.getDocument("/xna", mapOf("p" to page.toString()))
        return PageData(
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            list = XnaParser.parseItems(document),
        )
    }

    /** 帖子详情（回复分页：/t/{id}?p={page}） */
    suspend fun detail(id: Long, page: Int): com.v2exnative.core.model.TopicDetail {
        val document = client.getDocument("/t/$id", mapOf("p" to page.toString()))
        val topic = TopicParser.parseTopic(document).copy(id = id)
        if (topic.title.isEmpty()) {
            throw V2exBizError("帖子加载失败")
        }
        return com.v2exnative.core.model.TopicDetail(
            topic = topic,
            page = page,
            lastPage = TopicParser.parseLastPage(document),
            imageCount = document.select("#Main .embedded_image").size,
        )
    }

    /** 回复帖子 */
    suspend fun reply(topicId: Long, content: String, once: String) {
        client.postForm("/t/$topicId", mapOf("content" to content, "once" to once))
    }

    /** 编辑预填：GET /edit/topic/{id} 编辑表单（正文 textarea + 语法选中项） */
    suspend fun editInfo(topicId: Long): EditInfo {
        val document = client.getDocument("/edit/topic/$topicId")
        val content = document.selectFirst("#topic_content")?.text().orEmpty()
        val options = document.select("#select_syntax option")
        // 无 selected 属性时浏览器默认首项
        val selected = options.firstOrNull { it.hasAttr("selected") } ?: options.firstOrNull()
        val syntax =
            when {
                selected == null -> "default"
                selected.text().trim().equals("Default", ignoreCase = true) -> "default"
                else -> "markdown"
            }
        return EditInfo(content = content, syntax = syntax)
    }

    data class EditInfo(val content: String, val syntax: String)

    /** 保存编辑：POST /edit/topic/{id}（title/content/syntax 0|1）；节点变更先移动 */
    suspend fun edit(
        topicId: Long,
        title: String,
        content: String?,
        nodeName: String,
        prevNodeName: String?,
        syntax: String,
        once: String,
    ) {
        if (nodeName.isNotEmpty() && nodeName != prevNodeName) {
            client.postForm("/move/topic/$topicId", mapOf("destination" to nodeName, "once" to once))
        }
        val params = linkedMapOf(
            "title" to title,
            "syntax" to if (syntax == "markdown") "1" else "0",
        )
        content?.let { params["content"] = it }
        client.postForm("/edit/topic/$topicId", params)
    }

    /** 追加附言：POST /append/topic/{id}（新附言进附言区，不占楼层） */
    suspend fun append(topicId: Long, content: String, once: String) {
        client.postForm(
            "/append/topic/$topicId",
            mapOf("content" to content, "once" to once, "syntax" to "default"),
        )
    }

    /** 收藏/取消收藏 */
    suspend fun like(id: Long, once: String, cancel: Boolean) {
        val type = if (cancel) "unfavorite" else "favorite"
        client.getDocument("/$type/topic/$id", mapOf("once" to once))
    }

    /** 感谢帖子 */
    suspend fun thank(id: Long, once: String) {
        client.postForm("/thank/topic/$id", mapOf("once" to once))
    }

    /** 感谢回复 */
    suspend fun thankReply(id: Long, once: String) {
        client.postForm("/thank/reply/$id", mapOf("once" to once))
    }

    /** 顶/踩，返回最新票数（响应为 JSON，html 字段里是票数片段） */
    suspend fun vote(id: Long, once: String, up: Boolean): Int {
        val type = if (up) "up" else "down"
        val text = client.postFormRaw("/$type/topic/$id", mapOf("once" to once))
        val html =
            try {
                JSONObject(text).optString("html")
            } catch (_: Exception) {
                text
            }
        return org.jsoup.Jsoup.parse(html).selectFirst(".vote")?.text()?.trim()?.toIntOrNull() ?: 0
    }

    /** 忽略/取消忽略帖子 */
    suspend fun ignore(id: Long, once: String, cancel: Boolean) {
        val type = if (cancel) "unignore" else "ignore"
        client.getDocument("/$type/topic/$id", mapOf("once" to once))
    }

    /** 发布新帖 */
    /** 发布新帖：POST /write 成功后重定向到 /t/{id}，返回新帖 id */
    suspend fun write(title: String, content: String?, nodeName: String, syntax: String, once: String): Long {
        val params = linkedMapOf(
            "title" to title,
            "node_name" to nodeName,
            "syntax" to syntax,
            "once" to once,
        )
        content?.let { params["content"] = it }
        val (_, finalUrl) = client.postFormRedirect("/write", params, referer = "/write")
        return Regex("/t/(\\d+)").find(finalUrl)?.groupValues?.get(1)?.toLongOrNull()
            ?: throw V2exBizError("发帖失败")
    }

    /** 历史最热：v2exday.com 的按日接口（api.php?date=YYYY-MM-DD），
     *  返回当日最热主题（标题 / 作者 / 节点标题 / 帖子链接）；节点标题对齐全量表取节点名 */
    suspend fun hotest(date: String): List<Topic> {
        val text = client.getExternalText(HOTEST_API_URL, mapOf("date" to date))
        val array =
            try {
                org.json.JSONArray(text)
            } catch (_: Exception) {
                throw V2exBizError("查询失败")
            }
        val nodeMap = nodeRepository.all().associateBy { it.title }
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val match = Regex("t/(\\d+)(?:.+reply(\\d+))?").find(obj.optString("url"))
            val id = match?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            val replies = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            val nodeTitle = obj.optString("node")
            Topic(
                id = id,
                title = obj.optString("title"),
                replyCount = replies,
                member = MemberRef(username = obj.optString("user")),
                node = nodeMap[nodeTitle]?.let { NodeRef(name = it.name, title = it.title) },
            )
        }
    }

    private companion object {
        /** 历史最热数据源（V2Fun 同源：v2exday.com） */
        const val HOTEST_API_URL = "https://v2exday.com/api.php"
    }
}
