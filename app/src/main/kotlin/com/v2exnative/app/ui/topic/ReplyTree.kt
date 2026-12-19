package com.v2exnative.app.ui.topic

import com.v2exnative.core.model.Reply

/** 楼中楼节点：回复 + 深度 + 子回复 */
data class ReplyNode(
    val reply: Reply,
    val depth: Int,
    val children: List<ReplyNode>,
)

/**
 * 把平铺回复列表组装成楼中楼树（对应 V2Fun 的 buildReplyThreads）。
 *
 * 父楼层推断顺序（与 V2Fun 一致）：
 * 1. 解析器给出的 parentId（data-parent-id / 引用楼层 id）；
 * 2. 引用楼层号 no；
 * 3. 平铺模式下 @提及 只有用户名：取该用户最近一条更早的回复作为父楼层。
 * 父楼层楼层号必须小于当前楼层（天然无环），否则视为根。
 */
object ReplyTree {

    fun build(replies: List<Reply>): List<ReplyNode> {
        val sorted = replies.sortedBy { it.no }
        val byId = sorted.associateBy { it.id }
        val byNo = sorted.associateBy { it.no }
        val latestByName = mutableMapOf<String, Reply>()
        val parentOf = mutableMapOf<Long, Long>()

        sorted.forEach { reply ->
            val parsed = reply.parentId?.let { byId[it] }?.takeIf { it.no < reply.no }
            var parentId: Long? = parsed?.id
            if (parentId == null) {
                for (reference in reply.references) {
                    val target =
                        when {
                            reference.id != null -> byId[reference.id]
                            reference.no != null -> byNo[reference.no]
                            else -> latestByName[reference.username.lowercase()]
                        }
                    if (target == null || target.no >= reply.no) continue
                    if (
                        reference.id == null &&
                        target.member.username.lowercase() != reference.username.lowercase()
                    ) {
                        continue
                    }
                    parentId = target.id
                    break
                }
            }
            if (parentId != null) parentOf[reply.id] = parentId
            latestByName[reply.member.username.lowercase()] = reply
        }

        val childrenOf = linkedMapOf<Long, MutableList<Reply>>()
        val roots = mutableListOf<Reply>()
        sorted.forEach { reply ->
            val parentId = parentOf[reply.id]
            if (parentId != null) {
                childrenOf.getOrPut(parentId) { mutableListOf() }.add(reply)
            } else {
                roots.add(reply)
            }
        }

        fun node(reply: Reply, depth: Int, parent: Reply?): ReplyNode {
            // 嵌套回复紧跟父楼层：去掉正文开头对父楼层的 @提及，避免重复
            val display =
                if (depth > 0 && parent != null) stripLeadingMention(reply, parent.member.username)
                else reply
            return ReplyNode(
                reply = display,
                depth = depth,
                children = childrenOf[reply.id]?.map { node(it, depth + 1, reply) } ?: emptyList(),
            )
        }

        return roots.map { node(it, 0, null) }
    }

    /** 深度优先展平（父在前、子紧随其后） */
    fun flatten(nodes: List<ReplyNode>): List<ReplyNode> =
        nodes.flatMap { listOf(it) + flatten(it.children) }

    private fun stripLeadingMention(reply: Reply, username: String): Reply {
        // 站点把 @用户名 渲染成链接（@ 可能在链接外或链接文本内）；
        // 正文带结构包裹（markdown_body 的 div/p、成楼引用的 span.reply-at），允许开头结构标签
        val regex =
            Regex(
                "^\\s*(?:<div[^>]*>|</div>|<p>|</p>|<span[^>]*>|</span>|<br\\s*/?>|\\s)*@?\\s*" +
                    "<a[^>]*href=\"/member/${Regex.escape(username)}\"[^>]*>\\s*@?\\s*[^<]*</a>\\s*" +
                    "(?:</span>)?\\s*",
                RegexOption.IGNORE_CASE,
            )
        val parsed = reply.parsedContent?.replaceFirst(regex, "")
        val content = reply.content.replaceFirst(regex, "")
        if (parsed == reply.parsedContent && content == reply.content) return reply
        return reply.copy(content = content, parsedContent = parsed)
    }
}