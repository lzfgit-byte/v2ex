package com.v2exnative.core.model

/** 帖子作者 / 回复者的轻量引用（列表页只带用户名与头像） */
data class MemberRef(
    val username: String,
    val avatar: String? = null,
)

/** 节点引用（列表页只有名字与标题） */
data class NodeRef(
    val name: String,
    val title: String,
)

/** 节点选择器选项（/api/nodes/all.json 全量列表项） */
data class NodeOption(
    val name: String,
    val title: String,
    val avatar: String? = null,
)

/** VXNA 活动条目（/xna 页面）；[id] 为目标页链接 */
data class Xna(
    val id: String,
    val title: String,
    val member: MemberRef? = null,
    val node: NodeRef? = null,
    val lastTouched: String? = null,
)

/**
 * 回复。支持楼中楼：[parentId] 指向被回复的回复 id，[references] 是回复里显式引用的楼层。
 */
data class Reply(
    val id: Long,
    val no: Int,
    /** 原始 HTML 内容 */
    val content: String,
    /** 纯文本内容 */
    val text: String,
    /** 经过 base64 还原 / 图片规范化后的 HTML；为 null 表示无需处理，直接渲染 [content] */
    val parsedContent: String? = null,
    val created: String,
    val member: MemberRef,
    val thanks: Int = 0,
    val thanked: Boolean = false,
    val mod: Boolean = false,
    val op: Boolean = false,
    val pro: Boolean = false,
    val parentId: Long? = null,
    val references: List<ReplyQuote> = emptyList(),
)

/** 回复中引用的其它楼层（楼中楼引用链） */
data class ReplyQuote(
    val id: Long? = null,
    val no: Int? = null,
    val username: String,
    val text: String? = null,
    val content: String? = null,
    /** 被进一步引用的更早楼层 */
    val earlier: List<ReplyQuote> = emptyList(),
)

/** 帖子编辑记录（supplementary content） */
data class Supplement(
    val created: String,
    val content: String,
    val parsedContent: String? = null,
)

/** 帖子（列表项与详情页共用；列表项 content/replies 为空） */
data class Topic(
    val id: Long,
    val title: String,
    val content: String = "",
    val parsedContent: String? = null,
    val node: NodeRef? = null,
    val member: MemberRef? = null,
    val created: String? = null,
    val lastTouched: String? = null,
    val lastReplyBy: String? = null,
    val replyCount: Int = 0,
    val votes: Int = 0,
    val views: Int = 0,
    val likes: Int = 0,
    val thanks: Int = 0,
    val liked: Boolean = false,
    val ignored: Boolean = false,
    val thanked: Boolean = false,
    /** 操作令牌（like/thank/reply 等需要携带） */
    val once: String? = null,
    val editable: Boolean = false,
    val appendable: Boolean = false,
    val pro: Boolean = false,
    val pinToTop: Boolean = false,
    val supplements: List<Supplement> = emptyList(),
    val replies: List<Reply> = emptyList(),
)

/** 帖子详情页：含回复分页信息 */
data class TopicDetail(
    val topic: Topic,
    val page: Int,
    val lastPage: Int,
    val imageCount: Int = 0,
)

/** 分页数据 */
data class PageData<T>(
    val page: Int,
    val lastPage: Int,
    val list: List<T>,
)

/** 消息通知（/notifications 页面解析） */
data class Notice(
    val id: Long,
    val member: MemberRef,
    val topicId: Long? = null,
    val topicTitle: String? = null,
    /** 回复楼层锚点：主题链接 #reply 片段（数值为楼层号，未读提醒定位到该楼用） */
    val replyId: Long? = null,
    /** 动作描述片段，如「感谢了」「提及了你」 */
    val prevActionText: String? = null,
    val nextActionText: String? = null,
    val created: String? = null,
    /** 通知载荷（回复内容等），原始 HTML */
    val contentHtml: String? = null,
    /** 载荷纯文本（空白折叠）：进帖定位目标回复用（感谢类锚点为生成时回复数，非被感谢楼层） */
    val payloadText: String? = null,
    /** 删除通知所需令牌 */
    val once: String? = null,
)

/** 用户主页的回复条目（/member/{username}/replies） */
data class MemberReplyItem(
    val topicId: Long,
    val topicTitle: String,
    val replyCount: Int,
    val node: NodeRef? = null,
    val memberUsername: String,
    val created: String,
    val content: String,
    val parsedContent: String? = null,
)

/** GitHub Release 信息（检查更新发现新版本弹窗）：更新日志正文 HTML、APK 直链、release 页地址 */
data class ReleaseInfo(
    val version: String,
    val notesHtml: String,
    val apkUrl: String,
    val pageUrl: String,
)

/** 排行榜条目（/top/rich 财富榜、/top/player 消费榜） */
data class RankEntry(
    val username: String,
    val avatar: String? = null,
    val motto: String? = null,
    val website: String? = null,
    val id: Int? = null,
    /** 消费榜的消耗文本（铜币等） */
    val costText: String? = null,
    val gold: Int? = null,
    val silver: Int? = null,
    val bronze: Int? = null,
)

/** 当前登录用户信息（从页面右侧栏解析） */
data class Profile(
    val username: String,
    val avatar: String?,
    val motto: String? = null,
    val gold: Int? = null,
    val silver: Int? = null,
    val bronze: Int? = null,
    val myNodes: Int? = null,
    val myTopics: Int? = null,
    val myFollowing: Int? = null,
    val myNotification: Int? = null,
    val once: String? = null,
)

/** 余额获取历史（/balance 页 table.data 一行） */
data class BalanceEntry(
    val time: String,
    val type: String,
    val amount: String,
    val balanceAfter: String,
    val description: String,
)

/** 侧栏签到进度条（#member-activity）：内联宽度百分比 + 填充档位类对应颜色（站点 CSS 档位 done/almost/half/fourth/start） */
data class ActivityBar(
    val percent: Int,
    val colorHex: String,
)

/** 记事本条目（服务端 /notes）：标题为内容首行（站点截断），info 为字符数·日期；
 *  文件夹行（站点原生 /notes 文件夹）isFolder=true，folderName 为 URL 名 */
data class Note(
    val id: Long,
    val title: String,
    val info: String,
    val isFolder: Boolean = false,
    val folderName: String = "",
)

/** 站点记事本文件夹选项（/notes/new 页文件夹下拉）：id=0 为根（未归文件夹） */
data class FolderOption(
    val id: Long,
    val name: String,
)

/** Imgur 上传记录（本机持久化）：上传时间 + 图片直链 */
data class ImgurUpload(
    val time: String,
    val link: String,
)

/** 主题草稿（本机持久化）：创作页显式保存；草稿列表支持一键发送与二次编辑 */
data class Draft(
    val id: Long,
    val title: String,
    val nodeName: String,
    val nodeTitle: String,
    val content: String,
    /** "default"=V2EX 原生格式，"markdown"=Markdown */
    val syntax: String = "default",
    val savedAt: String,
)
