package com.v2exnative.core.data.parse

import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.NavNodeGroup
import com.v2exnative.core.model.RecentTopic
import org.jsoup.nodes.Document

/**
 * 「我的」相关页面解析（对应 V2Fun 的 myRouter 与 helper 的 parseNavAtoms / parseRecentTopics）。
 * 这些区块只在登录态出现：节点收藏（/my/nodes）、特别关注（/my/following 右侧栏）、
 * 最近浏览（首页 `#my-recent-topics`）、节点导航（首页 Curated Nodes 区块）。
 */
object MyParser {

    /** 节点收藏：`#my-nodes a` 链接里的节点名（href 形如 /go/{name}） */
    fun parseMyNodeNames(document: Document): List<String> =
        document.select("#my-nodes a").mapNotNull { link ->
            Regex("go/(.+)").find(link.attr("href"))?.groupValues?.get(1)?.trim()
        }

    /** 特别关注：右侧栏「我关注的人」盒子中的头像与用户名 */
    fun parseFollowingMembers(document: Document): List<MemberRef> {
        val box =
            document.select("#Rightbar .box").firstOrNull { candidate ->
                candidate.selectFirst(".cell")?.text()?.contains("我关注的人") == true
            }
                ?: return emptyList()
        return box.select("a > img").mapNotNull { img ->
            val username = img.attr("alt")
            if (username.isEmpty()) null
            else MemberRef(username = username, avatar = img.attr("src").takeIf { it.isNotEmpty() })
        }
    }

    /** 最近浏览：首页 `#my-recent-topics` 盒子（仅登录态存在）；
     *  每条 cell 首个链接是头像、第二个链接是主题（标题 + /t/{id}） */
    fun parseRecentTopics(document: Document): List<RecentTopic> =
        document.select("#my-recent-topics .cell:not(:first-child)").mapNotNull { cell ->
            val topicLink = cell.select("a").getOrNull(1) ?: return@mapNotNull null
            val id = Regex("\\d+").find(topicLink.attr("href"))?.value?.toLongOrNull()
                ?: return@mapNotNull null
            val title = topicLink.text()
            if (title.isEmpty()) return@mapNotNull null
            val avatar = cell.selectFirst("a img")
            RecentTopic(
                id = id,
                title = title,
                username = avatar?.attr("alt").orEmpty(),
                avatar = avatar?.attr("src")?.takeIf { it.isNotEmpty() },
            )
        }

    /** 节点导航：首页含 `.fr a[href="/planes"]` 的盒子（Curated Nodes）；
     *  除首行（标题行）外每个 div.cell 内表格两格：分组名 + 节点链接列表 */
    fun parseNavNodeGroups(document: Document): List<NavNodeGroup> {
        val boxes = document.select("#Main .box").ifEmpty { document.select("div.box") }
        val nodesBox =
            boxes.firstOrNull { it.selectFirst(".fr a[href=\"/planes\"]") != null } ?: return emptyList()
        return nodesBox.children()
            .filter { it.tagName() == "div" }
            .drop(1)
            .mapNotNull { row ->
                val cells = row.select("td")
                val title = cells.getOrNull(0)?.text()?.trim() ?: return@mapNotNull null
                if (title.isEmpty()) return@mapNotNull null
                val names =
                    cells.getOrNull(1)?.select("a")?.mapNotNull { link ->
                        Regex("go/(.+)").find(link.attr("href"))?.groupValues?.get(1)?.trim()
                    }?.filter { it.isNotEmpty() }.orEmpty()
                NavNodeGroup(title = title, nodeNames = names)
            }
    }
}