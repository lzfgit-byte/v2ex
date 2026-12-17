package com.v2exnative.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 首页 Tab：对应 V2Fun 的 homeTabsAtom（首轮取常用子集） */
data class HomeTab(
    val title: String,
    val key: String,
    /** 「最近」走 /recent 分页接口；其余为 ?tab={key} 单页 */
    val recent: Boolean = false,
)

val DEFAULT_HOME_TABS =
    listOf(
        HomeTab("最近", "recent", recent = true),
        HomeTab("最热", "hot"),
        HomeTab("技术", "tech"),
        HomeTab("创意", "creative"),
        HomeTab("好玩", "play"),
        HomeTab("Apple", "apple"),
        HomeTab("酷工作", "jobs"),
        HomeTab("交易", "deals"),
        HomeTab("城市", "city"),
        HomeTab("问与答", "qna"),
        HomeTab("全部", "all"),
        HomeTab("R2", "r2"),
        HomeTab("刚更新", "changes"),
    )

data class TabState(
    val topics: List<Topic> = emptyList(),
    val page: Int = 0,
    val lastPage: Int = 1,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
)

data class HomeUiState(
    val tabs: List<HomeTab> = DEFAULT_HOME_TABS,
    val selectedTab: Int = 0,
    val tabStates: Map<String, TabState> = emptyMap(),
) {
    val currentTab: HomeTab
        get() = tabs[selectedTab.coerceIn(tabs.indices)]

    val currentTabState: TabState
        get() = tabStates[currentTab.key] ?: TabState()
}

class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** 登录态（控制发帖入口） */
    val loggedIn: StateFlow<Boolean> =
        V2ex.client.profileStore.profile
            .map { it != null }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                V2ex.client.profileStore.profile.value != null,
            )

    /** 屏蔽规则（列表渲染前过滤） */
    val blockRules: StateFlow<BlockRules> = V2ex.blockStore.rules

    init {
        loadTab(0)
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        val state = _uiState.value
        val existing = state.tabStates[state.currentTab.key]
        if (existing == null || existing.error != null) {
            loadTab(index)
        }
    }

    fun refresh() {
        loadTab(_uiState.value.selectedTab, refreshing = true)
    }

    fun loadMore() {
        val state = _uiState.value
        val tab = state.currentTab
        if (!tab.recent) return
        val current = state.tabStates[tab.key] ?: return
        if (current.loading || current.page <= 0 || current.page >= current.lastPage) return

        val nextPage = current.page + 1
        viewModelScope.launch {
            _uiState.update {
                it.copy(tabStates = it.tabStates + (tab.key to current.copy(loading = true, error = null)))
            }
            try {
                val data = V2ex.topicRepository.recent(nextPage)
                _uiState.update { state ->
                    val latest = state.tabStates[tab.key] ?: current
                    state.copy(
                        tabStates =
                            state.tabStates +
                                (tab.key to
                                    latest.copy(
                                        topics = latest.topics + data.list,
                                        page = data.page,
                                        lastPage = data.lastPage,
                                        loading = false,
                                    ))
                    )
                }
            } catch (_: Exception) {
                _uiState.update { state ->
                    val latest = state.tabStates[tab.key] ?: current
                    state.copy(tabStates = state.tabStates + (tab.key to latest.copy(loading = false)))
                }
            }
        }
    }

    private fun loadTab(index: Int, refreshing: Boolean = false) {
        val tab = _uiState.value.tabs[index]
        val existing = _uiState.value.tabStates[tab.key]

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    tabStates =
                        it.tabStates +
                            (tab.key to
                                (existing ?: TabState()).copy(
                                    loading = !refreshing,
                                    refreshing = refreshing,
                                    error = null,
                                ))
                )
            }
            try {
                val topics: List<Topic>
                val page: Int
                val lastPage: Int
                if (tab.recent) {
                    val data = V2ex.topicRepository.recent(1)
                    topics = data.list
                    page = data.page
                    lastPage = data.lastPage
                } else {
                    topics = V2ex.topicRepository.tab(tab.key)
                    page = 1
                    lastPage = 1
                }
                _uiState.update {
                    it.copy(tabStates = it.tabStates + (tab.key to TabState(topics, page, lastPage)))
                }
            } catch (error: Exception) {
                _uiState.update { state ->
                    val latest = state.tabStates[tab.key] ?: TabState()
                    state.copy(
                        tabStates =
                            state.tabStates +
                                (tab.key to
                                    latest.copy(
                                        loading = false,
                                        refreshing = false,
                                        error = error.message ?: "加载失败",
                                    ))
                    )
                }
            }
        }
    }
}
