package com.v2exnative.core.data.parse

import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.NodeRef
import com.v2exnative.core.model.Xna
import org.jsoup.nodes.Document

/** /xna 活动列表解析（对应 V2Fun 的 parseXnaItems） */
object XnaParser {

    fun parseItems(document: Document): List<Xna> =
        document.select(".xna-entry.cell").mapNotNull { item ->
            val titleLink = item.selectFirst(".xna-entry-title a") ?: return@mapNotNull null
            val href = titleLink.attr("href")
            val title = titleLink.text()
            if (href.isEmpty() || title.isEmpty()) return@mapNotNull null

            val nodeElement = item.selectFirst(".node")
            val node =
                nodeElement?.let {
                    val name = it.attr("href").removePrefix("/go/").trim()
                    if (name.isEmpty()) null else NodeRef(name = name, title = it.text())
                }

            val avatarImage = item.selectFirst(".xna-entry-avatar-container a > img")
            val username = avatarImage?.attr("alt")?.takeIf { it.isNotEmpty() }
            val avatarUrl =
                avatarImage?.attr("data-src")?.takeIf { it.isNotEmpty() }
                    ?: avatarImage?.attr("src")?.takeIf { it.isNotEmpty() }

            Xna(
                id = href,
                title = title,
                member = username?.let { MemberRef(username = it, avatar = avatarUrl) },
                node = node,
                lastTouched = item.selectFirst(".xna-entry-date")?.text()?.trim(),
            )
        }
}