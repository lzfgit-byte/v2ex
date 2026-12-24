package com.v2exnative.app.ui.node

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 节点帖子列表：/go/{name}?p={page} */
class NodeViewModel(private val nodeName: String) : ViewModel() {

    data class UiState(
        val nodeName: String = "",
        val topics: List<Topic> = emptyList(),
        val page: Int = 0,
        val lastPage: Int = 1,
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState(nodeName = nodeName))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 屏蔽规则（列表渲染前过滤） */
    val blockRules: StateFlow<BlockRules> = V2ex.blockStore.rules

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val data = V2ex.nodeRepository.topics(nodeName, 1)
                _uiState.update {
                    it.copy(
                        topics = data.list,
                        page = data.page,
                        lastPage = data.lastPage,
                        loading = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.page <= 0 || state.page >= state.lastPage) return

        val nextPage = state.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val data = V2ex.nodeRepository.topics(nodeName, nextPage)
                _uiState.update { state ->
                    state.copy(
                        topics = (state.topics + data.list).distinctBy { it.id },
                        page = data.page,
                        lastPage = data.lastPage,
                        loading = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }
}
