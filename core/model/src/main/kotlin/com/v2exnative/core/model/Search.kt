package com.v2exnative.core.model

/** SOV2EX 搜索参数 */
data class SearchQuery(
    val q: String,
    val size: Int = 20,
    /** sumup = 按热度（感谢数），created = 按创建时间 */
    val sort: String = "sumup",
    /** "1" 降序，"0" 升序 */
    val order: String = "1",
    /** 分页偏移，0 起步 */
    val from: Int = 0,
    /** 用户名过滤 */
    val username: String? = null,
    /** 节点 id 过滤 */
    val node: String? = null,
)

/** 搜索结果中的单条命中 */
data class SearchHit(
    val id: Long,
    val title: String,
    val content: String,
    val member: String,
    val nodeId: Int? = null,
    /** 创建时间（毫秒时间戳）；无法解析时为 null */
    val createdMillis: Long? = null,
    val replies: Int = 0,
    /** 带 <em> 高亮标记的标题片段 */
    val titleHighlight: String? = null,
    /** 带 <em> 高亮标记的内容片段 */
    val contentHighlight: String? = null,
)

/** SOV2EX 搜索响应 */
data class SearchResult(
    val took: Int,
    val total: Int,
    val from: Int,
    val size: Int,
    val hits: List<SearchHit>,
)