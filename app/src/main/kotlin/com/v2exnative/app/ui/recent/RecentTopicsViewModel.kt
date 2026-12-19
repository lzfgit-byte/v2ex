package com.v2exnative.app.ui.recent

import androidx.lifecycle.ViewModel
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.RecentTopic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 最近浏览：本机记录（服务端列表 + 应用内浏览记录合并），支持清空 */
class RecentTopicsViewModel : ViewModel() {

    val items: StateFlow<List<RecentTopic>> = V2ex.recentTopicsStore.items

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clear() {
        V2ex.recentTopicsStore.clear()
        _message.value = "清除成功"
    }

    fun clearMessage() {
        _message.value = null
    }
}