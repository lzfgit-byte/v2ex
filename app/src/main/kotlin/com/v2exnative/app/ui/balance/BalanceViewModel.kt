package com.v2exnative.app.ui.balance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.BalanceEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BalanceViewModel : ViewModel() {

    private val _entries = MutableStateFlow<List<BalanceEntry>>(emptyList())
    val entries: StateFlow<List<BalanceEntry>> = _entries.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _canLoadMore = MutableStateFlow(false)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore.asStateFlow()

    private var page = 0
    private var maxPage: Int? = null

    fun load() {
        if (_loading.value || page > 0) return
        _loading.value = true
        viewModelScope.launch {
            try {
                val result = V2ex.balanceRepository.page(1)
                val max = result.maxPage
                _entries.value = result.entries
                page = 1
                maxPage = max
                _canLoadMore.value = max != null && page < max
            } catch (_: Exception) {
                // 保持空列表，用户可重试加载
            } finally {
                _loading.value = false
            }
        }
    }

    fun loadMore() {
        val max = maxPage ?: return
        if (_loading.value || page >= max) return
        _loading.value = true
        viewModelScope.launch {
            try {
                val result = V2ex.balanceRepository.page(page + 1)
                val max = result.maxPage
                _entries.value = _entries.value + result.entries
                page += 1
                maxPage = max
                _canLoadMore.value = max != null && page < max
            } catch (_: Exception) {
                // 保持已有列表
            } finally {
                _loading.value = false
            }
        }
    }
}
