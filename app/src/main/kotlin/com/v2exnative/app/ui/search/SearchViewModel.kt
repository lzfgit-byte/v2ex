package com.v2exnative.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.SearchHit
import com.v2exnative.core.model.SearchQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 搜索：基于 SOV2EX（与 V2Fun 一致） */
class SearchViewModel : ViewModel() {

    data class UiState(
        val query: String = "",
        val sort: String = "sumup",
        val results: List<SearchHit> = emptyList(),
        val total: Int = 0,
        val from: Int = 0,
        val size: Int = 20,
        val loading: Boolean = false,
        val error: String? = null,
        val searched: Boolean = false,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var submittedQuery: String = ""

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun submit(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        submittedQuery = trimmed
        load(from = 0, replace = true)
    }

    fun setSort(sort: String) {
        if (submittedQuery.isEmpty() || sort == _uiState.value.sort) return
        _uiState.update { it.copy(sort = sort) }
        load(from = 0, replace = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.from + state.size >= state.total) return
        load(from = state.from + state.size, replace = false)
    }

    private fun load(from: Int, replace: Boolean) {
        if (submittedQuery.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = true,
                    error = null,
                    results = if (replace) emptyList() else it.results,
                )
            }
            try {
                val result =
                    V2ex.searchRepository.search(
                        SearchQuery(
                            q = submittedQuery,
                            size = _uiState.value.size,
                            sort = _uiState.value.sort,
                            order = "1",
                            from = from,
                        )
                    )
                _uiState.update { state ->
                    state.copy(
                        results = if (replace) result.hits else state.results + result.hits,
                        total = result.total,
                        from = result.from,
                        loading = false,
                        searched = true,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = ErrorText.describe(error, "搜索失败"), searched = true)
                }
            }
        }
    }
}