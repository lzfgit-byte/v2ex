package com.v2exnative.app.ui.mynodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.NodeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 节点收藏：/my/nodes 收藏列表对齐全量节点表 */
class MyNodesViewModel : ViewModel() {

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
                val nodes = V2ex.myRepository.nodes()
                _uiState.update { it.copy(nodes = nodes, loading = false) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }
}