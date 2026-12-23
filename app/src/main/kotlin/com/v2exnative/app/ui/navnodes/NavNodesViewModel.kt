package com.v2exnative.app.ui.navnodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.NavNodeGroup
import com.v2exnative.core.model.NodeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/**
 * 节点导航：左侧分组栏（首页 Curated Nodes 解析的分组 + 全部节点），右侧节点网格。
 * 全量节点来自 /api/nodes/all.json；分组节点按名称对齐全量表。
 */
class NavNodesViewModel : ViewModel() {

    /** 分组列表（持久化于 nav_nodes，页面解析钩子更新；可为空 → 仅「全部节点」） */
    val groups: StateFlow<List<NavNodeGroup>> = V2ex.navNodesStore.groups

    data class UiState(
        val nodes: List<NodeOption> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val nodes = V2ex.nodeRepository.all()
                _uiState.update { it.copy(nodes = nodes, loading = false) }
            } catch (error: Exception) {
                _uiState.update { it.copy(loading = false, error = ErrorText.describe(error, "加载失败")) }
            }
        }
    }
}