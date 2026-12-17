package com.v2exnative.app.ui.block

import androidx.lifecycle.ViewModel
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.flow.StateFlow

/** 屏蔽规则管理：对应 V2Fun 的 TopicBlockSettingsScreen（规则仅存本机） */
class BlockListViewModel : ViewModel() {

    val rules: StateFlow<BlockRules> = V2ex.blockStore.rules

    fun addKeyword(keyword: String) = V2ex.blockStore.addKeyword(keyword)

    fun removeKeyword(keyword: String) = V2ex.blockStore.removeKeyword(keyword)

    fun addNode(nodeName: String) = V2ex.blockStore.addNode(nodeName)

    fun removeNode(nodeName: String) = V2ex.blockStore.removeNode(nodeName)
}