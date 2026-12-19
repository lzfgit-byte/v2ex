package com.v2exnative.core.model

/** 首页板块 Tab 的加载方式 */
enum class HomeTabType {
    /** 普通子版：首页 `/?tab={key}` 单页 */
    TAB,
    /** 最近：`/recent` 分页 */
    RECENT,
    /** 节点板块：`/go/{key}` 分页 */
    NODE,
    /** VXNA 活动：`/xna` 分页 */
    XNA,
}

/** 首页板块配置（用户可自定义、持久化） */
data class HomeTabConfig(
    val title: String,
    val key: String,
    val type: HomeTabType = HomeTabType.TAB,
)

/** 默认板块，顺序与 V2Fun 一致 */
object DefaultHomeTabs {
    val list =
        listOf(
            HomeTabConfig("最热", "hot"),
            HomeTabConfig("最近", "recent", HomeTabType.RECENT),
            HomeTabConfig("技术", "tech"),
            HomeTabConfig("创意", "creative"),
            HomeTabConfig("好玩", "play"),
            HomeTabConfig("Apple", "apple"),
            HomeTabConfig("酷工作", "jobs"),
            HomeTabConfig("交易", "deals"),
            HomeTabConfig("城市", "city"),
            HomeTabConfig("问与答", "qna"),
            HomeTabConfig("全部", "all"),
            HomeTabConfig("R2", "r2"),
            HomeTabConfig("VXNA", "xna", HomeTabType.XNA),
            HomeTabConfig("节点", "nodes"),
            HomeTabConfig("关注", "members"),
            HomeTabConfig("刚更新", "changes"),
        )
}