package com.v2exnative.core.model

/** 最近浏览主题（本机记录：应用内浏览记录 + 服务端 `#my-recent-topics` 列表合并） */
data class RecentTopic(
    val id: Long,
    val title: String,
    val username: String,
    val avatar: String? = null,
)

/** 节点导航分组（首页「Curated Nodes」区块解析而来，对应 V2Fun 的 navNodesAtom） */
data class NavNodeGroup(
    val title: String,
    val nodeNames: List<String> = emptyList(),
)

/** 特别关注页数据：帖子列表 + 「我关注的人」列表（右侧栏解析，仅首页有） */
data class FollowingPage(
    val page: Int,
    val lastPage: Int,
    val list: List<Topic>,
    val following: List<MemberRef> = emptyList(),
)