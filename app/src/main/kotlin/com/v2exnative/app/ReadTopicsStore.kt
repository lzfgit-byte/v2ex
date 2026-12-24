package com.v2exnative.app

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf

/**
 * 已读标记（纯内存态，不持久化）：帖子详情加载成功后打标记，
 * 列表项据此加已读背景色；进程退出即清空（标记生效范围 = app 退出前）。
 */
object ReadTopicsStore {

    private val _readIds = mutableStateOf(emptySet<Long>())
    val readIds: State<Set<Long>> = _readIds

    /** 标记已读（重复标记幂等） */
    fun mark(topicId: Long) {
        if (topicId <= 0) return
        val current = _readIds.value
        if (current.contains(topicId)) return
        _readIds.value = current + topicId
    }

    /** 清空（预留：退出登录等场景） */
    fun clear() {
        _readIds.value = emptySet()
    }
}