package com.v2exnative.core.model

/** 用户主页挂件（个人网站、GitHub 等） */
data class Widget(
    val uri: String,
    val title: String,
    val link: String,
)

/** 用户主页信息 */
data class Member(
    val id: Int? = null,
    val username: String,
    val avatar: String? = null,
    val motto: String? = null,
    val created: String? = null,
    val activity: Int? = null,
    val online: Boolean = false,
    val pro: Boolean = false,
    val widgets: List<Widget>? = null,
    val company: String? = null,
    val title: String? = null,
    val overview: String? = null,
    val blocked: Boolean = false,
    val followed: Boolean = false,
    val once: String? = null,
    val gold: Int? = null,
    val silver: Int? = null,
    val bronze: Int? = null,
)