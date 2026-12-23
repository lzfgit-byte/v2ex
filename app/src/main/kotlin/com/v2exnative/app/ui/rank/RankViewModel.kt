package com.v2exnative.app.ui.rank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.RankEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 社区排行：对应 V2Fun 的 RankScreen（/top/rich 财富榜、/top/player 消费榜） */
class RankViewModel : ViewModel() {

    data class UiState(
        /** 0 = 财富排行，1 = 消费排行 */
        val tab: Int = 0,
        val rich: List<RankEntry> = emptyList(),
        val player: List<RankEntry> = emptyList(),
        val richLoading: Boolean = false,
        val playerLoading: Boolean = false,
        val richLoaded: Boolean = false,
        val playerLoaded: Boolean = false,
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        selectTab(0)
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(tab = tab, error = null) }
        val state = _uiState.value
        if (tab == 0 && !state.richLoaded && !state.richLoading) {
            loadRich()
        } else if (tab == 1 && !state.playerLoaded && !state.playerLoading) {
            loadPlayer()
        }
    }

    fun refresh() {
        _uiState.update {
            if (it.tab == 0) it.copy(richLoaded = false) else it.copy(playerLoaded = false)
        }
        selectTab(_uiState.value.tab)
    }

    private fun loadRich() {
        viewModelScope.launch {
            _uiState.update { it.copy(richLoading = true) }
            try {
                val list = V2ex.rankRepository.rich()
                _uiState.update { it.copy(rich = list, richLoading = false, richLoaded = true) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(richLoading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }

    private fun loadPlayer() {
        viewModelScope.launch {
            _uiState.update { it.copy(playerLoading = true) }
            try {
                val list = V2ex.rankRepository.player()
                _uiState.update { it.copy(player = list, playerLoading = false, playerLoaded = true) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(playerLoading = false, error = ErrorText.describe(error, "加载失败"))
                }
            }
        }
    }
}