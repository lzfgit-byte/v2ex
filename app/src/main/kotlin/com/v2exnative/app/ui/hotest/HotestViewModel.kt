package com.v2exnative.app.ui.hotest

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
import java.time.LocalDate

/**
 * 历史最热：v2exday.com 按日接口（对应 V2Fun 的 topicRouter.hotest）。
 * 日期范围 2018-08-05 ~ 昨天；翻页器承载 昨天/今天/明天 三页，滑动换日。
 * 各日期状态保存在 ViewModel，换回已加载日期不重复拉取。
 */
class HotestViewModel : ViewModel() {

    data class DayState(
        val topics: List<Topic> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
        val loaded: Boolean = false,
    )

    data class UiState(
        val date: LocalDate = LocalDate.now().minusDays(1),
        val dayStates: Map<LocalDate, DayState> = emptyMap(),
    ) {
        val dayState: DayState
            get() = dayStates[date] ?: DayState()
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 屏蔽规则（列表渲染前过滤） */
    val blockRules: StateFlow<BlockRules> = V2ex.blockStore.rules

    val minDate: LocalDate = LocalDate.of(2018, 8, 5)
    val maxDate: LocalDate
        get() = LocalDate.now().minusDays(1)

    init {
        load(_uiState.value.date)
    }

    fun isSelectable(date: LocalDate): Boolean =
        !date.isBefore(minDate) && !date.isAfter(maxDate)

    /** 选中日期（日期选择器确认 / 滑动换日）；不可选则忽略 */
    fun setDate(date: LocalDate) {
        val clamped =
            if (date.isBefore(minDate)) minDate
            else if (date.isAfter(maxDate)) maxDate
            else date
        _uiState.update { it.copy(date = clamped) }
        // 与 V2Fun 的 lazyPreloadDistance=1 一致：当前日与相邻两日都预拉
        load(clamped)
        load(clamped.minusDays(1))
        load(clamped.plusDays(1))
    }

    /** 换日（翻页器滑到相邻页） */
    fun shiftDays(days: Long) {
        setDate(_uiState.value.date.plusDays(days))
    }

    fun retry(date: LocalDate) {
        _uiState.update {
            it.copy(dayStates = it.dayStates + (date to DayState()))
        }
        load(date)
    }

    private fun load(date: LocalDate) {
        if (!isSelectable(date)) return
        val current = _uiState.value.dayStates[date]
        if (current != null && (current.loading || current.loaded)) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(dayStates = it.dayStates + (date to DayState(loading = true)))
            }
            try {
                val topics = V2ex.topicRepository.hotest(date.toString())
                setState(date, DayState(topics = topics, loaded = true))
            } catch (error: Exception) {
                setState(date, DayState(error = error.message ?: "加载失败"))
            }
        }
    }

    private fun setState(date: LocalDate, state: DayState) {
        _uiState.update { it.copy(dayStates = it.dayStates + (date to state)) }
    }
}