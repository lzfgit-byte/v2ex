package com.v2exnative.app.ui.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Notice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 消息通知：对应 V2Fun 的 notificationRouter */
class NotificationsViewModel : ViewModel() {

    data class UiState(
        val notices: List<Notice> = emptyList(),
        val page: Int = 0,
        val lastPage: Int = 1,
        val loading: Boolean = false,
        val refreshing: Boolean = false,
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        load(page = 1, refreshing = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.page <= 0 || state.page >= state.lastPage) return
        load(state.page + 1, refreshing = false)
    }

    private fun load(page: Int, refreshing: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(loading = !refreshing, refreshing = refreshing, error = null)
            }
            try {
                val data = V2ex.notificationRepository.list(page)
                _uiState.update {
                    it.copy(
                        notices = if (refreshing) data.list else it.notices + data.list,
                        page = data.page,
                        lastPage = data.lastPage,
                        loading = false,
                        refreshing = false,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = ErrorText.describe(error, "加载失败"),
                    )
                }
            }
        }
    }

    /** 删除（已读）通知；成功后从列表移除 */
    fun delete(notice: Notice) {
        val once = notice.once
        viewModelScope.launch {
            try {
                if (once != null) {
                    V2ex.notificationRepository.delete(notice.id, once)
                }
                _uiState.update { state ->
                    state.copy(notices = state.notices.filterNot { it.id == notice.id })
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(error = ErrorText.describe(error, "删除失败"))
                }
            }
        }
    }
}