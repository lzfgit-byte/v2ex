package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 屏蔽规则：标题关键字 + 节点黑名单（对应 V2Fun 的 blockKeywordsAtom） */
data class BlockRules(
    val keywords: List<String> = emptyList(),
    val nodeNames: List<String> = emptyList(),
)

/** 被规则命中的帖子及原因 */
data class BlockedTopic(
    val topic: Topic,
    val reasons: List<String>,
)

/**
 * 屏蔽规则存储（SharedPreferences "blocks"）。
 * 与 V2Fun 不同：规则只存本机，UI 层在渲染前过滤列表。
 */
class BlockStore(context: Context) {

    private val prefs = context.getSharedPreferences("blocks", Context.MODE_PRIVATE)

    private val _rules = MutableStateFlow(load())
    val rules: StateFlow<BlockRules> = _rules.asStateFlow()

    private fun load(): BlockRules =
        BlockRules(
            keywords = prefs.getStringSet("keywords", emptySet())?.toList().orEmpty(),
            nodeNames = prefs.getStringSet("nodeNames", emptySet())?.toList().orEmpty(),
        )

    fun addKeyword(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        val current = _rules.value.keywords.toMutableSet()
        if (!current.add(trimmed)) return
        save(keywords = current.toList(), nodes = _rules.value.nodeNames)
    }

    fun removeKeyword(keyword: String) {
        val current = _rules.value.keywords.toMutableSet()
        if (!current.remove(keyword)) return
        save(keywords = current.toList(), nodes = _rules.value.nodeNames)
    }

    fun addNode(nodeName: String) {
        val trimmed = nodeName.trim()
        if (trimmed.isEmpty()) return
        val current = _rules.value.nodeNames.toMutableSet()
        if (!current.add(trimmed)) return
        save(keywords = _rules.value.keywords, nodes = current.toList())
    }

    fun removeNode(nodeName: String) {
        val current = _rules.value.nodeNames.toMutableSet()
        if (!current.remove(nodeName)) return
        save(keywords = _rules.value.keywords, nodes = current.toList())
    }

    private fun save(keywords: List<String>, nodes: List<String>) {
        prefs.edit()
            .putStringSet("keywords", keywords.toSet())
            .putStringSet("nodeNames", nodes.toSet())
            .apply()
        _rules.value = BlockRules(keywords, nodes)
    }
}

/** 按规则拆分帖子列表（对应 V2Fun 的 splitTopicsByBlockRules） */
object TopicFilter {

    fun split(topics: List<Topic>, rules: BlockRules): Pair<List<Topic>, List<BlockedTopic>> {
        val keywords =
            rules.keywords.map { it.trim() }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
        val nodes = rules.nodeNames.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        if (keywords.isEmpty() && nodes.isEmpty()) return topics to emptyList()

        val visible = mutableListOf<Topic>()
        val blocked = mutableListOf<BlockedTopic>()
        topics.forEach { topic ->
            val reasons = mutableListOf<String>()
            val title = topic.title.lowercase()
            keywords.forEach { keyword ->
                if (title.contains(keyword.lowercase())) reasons.add("关键字「$keyword」")
            }
            topic.node?.name?.let { name ->
                if (nodes.contains(name)) reasons.add("节点「${topic.node?.title ?: name}」")
            }
            if (reasons.isEmpty()) {
                visible.add(topic)
            } else {
                blocked.add(BlockedTopic(topic, reasons))
            }
        }
        return visible to blocked
    }
}
