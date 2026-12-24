package com.v2exnative.app.ui.myfollowing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/**
 * 特别关注：/my/following 的分页帖子流 + 「我关注的人」列表；
 * 每个关注对象一个 Tab（全部关注 + 各成员的主题，成员主题走 /member/{username}/topics）。
 * 各 Tab 状态保存在 ViewModel，切换 Tab 不丢失、不重复拉取。
 */
class MyFollowingViewModel : ViewModel() {

    data class TabState(
        val topics: List<Topic> = emptyList(),
        val page: Int = 0,
        val lastPage: Int = 1,
        val loading: Boolean = false,
        val error: String? = null,
    ) {
        val loaded: Boolean
            get() = topics.isNotEmpty() || page > 0
    }

    data class UiState(
        val following: List<MemberRef> = emptyList(),
        val selectedKey: String = ALL_KEY,
        val states: Map<String, TabState> = emptyMap(),
    ) {
        val selectedState: TabState
            get() = states[selectedKey] ?: TabState()
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** 屏蔽规则（列表渲染前过滤） */
    val blockRules: StateFlow<BlockRules> = V2ex.blockStore.rules

    init {
        select(ALL_KEY)
    }

    /** Tab 顺序：全部关注在前，关注对象按站点返回顺序 */
    fun tabKeys(state: UiState): List<String> =
        listOf(ALL_KEY) + state.following.map { it.username }

    fun select(key: String) {
        _uiState.update { it.copy(selectedKey = key) }
        val current = _uiState.value.states[key]
        if (current == null || !current.loaded) load(key)
    }

    fun refresh() {
        load(_uiState.value.selectedKey)
    }

    fun reload(key: String) {
        load(key)
    }

    fun loadMore(key: String? = null) {
        val state = _uiState.value
        val targetKey = key ?: state.selectedKey
        val current = state.states[targetKey] ?: return
        if (current.loading || current.page <= 0 || current.page >= current.lastPage) return

        val nextPage = current.page + 1
        viewModelScope.launch {
            _uiState.update {
                it.copy(states = it.states + (targetKey to current.copy(loading = true, error = null)))
            }
            try {
                when {
                    targetKey == ALL_KEY -> {
                        val data = V2ex.myRepository.following(nextPage)
                        appendToTab(targetKey, current, data.list, data.page, data.lastPage)
                    }
                    else -> {
                        val data = V2ex.memberRepository.topics(targetKey, nextPage)
                        appendToTab(targetKey, current, data.list, data.page, data.lastPage)
                    }
                }
            } catch (_: Exception) {
                _uiState.update { latest ->
                    val currentTab = latest.states[targetKey] ?: current
                    latest.copy(states = latest.states + (targetKey to currentTab.copy(loading = false)))
                }
            }
        }
    }

    private fun load(key: String) {
        val existing = _uiState.value.states[key]

        viewModelScope.launch {
            _uiState.update {
                it.copy(states = it.states + (key to (existing ?: TabState()).copy(loading = true, error = null)))
            }
            try {
                when {
                    key == ALL_KEY -> {
                        val data = V2ex.myRepository.following(1)
                        _uiState.update {
                            it.copy(
                                following = data.following.ifEmpty { it.following },
                                states = it.states + (key to TabState(topics = data.list, page = data.page, lastPage = data.lastPage)),
                            )
                        }
                    }
                    else -> {
                        val data = V2ex.memberRepository.topics(key, 1)
                        setState(key, TabState(topics = data.list, page = data.page, lastPage = data.lastPage))
                    }
                }
            } catch (error: Exception) {
                _uiState.update { latest ->
                    val currentTab = latest.states[key] ?: TabState()
                    latest.copy(
                        states = latest.states + (key to currentTab.copy(loading = false, error = ErrorText.describe(error, "加载失败")))
                    )
                }
            }
        }
    }

    private fun appendToTab(key: String, previous: TabState, topics: List<Topic>, page: Int, lastPage: Int) {
        _uiState.update { latest ->
            val currentTab = latest.states[key] ?: previous
            latest.copy(
                states = latest.states + (key to currentTab.copy(topics = (currentTab.topics + topics).distinctBy { it.id }, page = page, lastPage = lastPage, loading = false))
            )
        }
    }

    private fun setState(key: String, state: TabState) {
        _uiState.update { it.copy(states = it.states + (key to state)) }
    }

    companion object {
        const val ALL_KEY = "all"
    }
}
