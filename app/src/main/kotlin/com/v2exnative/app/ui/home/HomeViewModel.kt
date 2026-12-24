package com.v2exnative.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.lazy.LazyListState
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.HomeTabConfig
import com.v2exnative.core.model.HomeTabType
import com.v2exnative.core.model.MemberRef
import com.v2exnative.core.model.Topic
import com.v2exnative.core.model.Xna
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.v2exnative.app.ui.common.ErrorText

/** 单个板块的加载状态（recent/node/xna 支持分页） */
data class TabState(
    val topics: List<Topic> = emptyList(),
    val xnas: List<Xna> = emptyList(),
    val page: Int = 0,
    val lastPage: Int = 1,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
) {
    val loaded: Boolean
        get() = topics.isNotEmpty() || xnas.isNotEmpty() || page > 0
}

data class HomeUiState(
    val tabs: List<HomeTabConfig> = emptyList(),
    val selectedKey: String = "",
    val tabStates: Map<String, TabState> = emptyMap(),
) {
    val selectedTab: HomeTabConfig?
        get() = tabs.firstOrNull { it.key == selectedKey } ?: tabs.firstOrNull()

    val currentTabState: TabState
        get() = selectedTab?.let { tabStates[it.key] } ?: TabState()
}

/** 首页：板块列表与选中项由 [HomeTabsStore] 持久化驱动 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** 各板块滚动状态：持在 ViewModel（随回退栈存活），进帖子退出后重建组合不丢滚动位置 */
    private val listStates = mutableMapOf<String, LazyListState>()

    fun listStateFor(tabKey: String): LazyListState = listStates.getOrPut(tabKey) { LazyListState() }

    /** 登录态（控制发帖入口） */
    val loggedIn: StateFlow<Boolean> =
        V2ex.client.profileStore.profile
            .map { it != null }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                V2ex.client.profileStore.profile.value != null,
            )

    /** 当前用户头像（顶栏左侧） */
    val profile: StateFlow<MemberRef?> =
        V2ex.client.profileStore.profile
            .map { profile -> profile?.let { MemberRef(it.username, it.avatar) } }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                V2ex.client.profileStore.profile.value?.let { MemberRef(it.username, it.avatar) },
            )

    /** 屏蔽规则（列表渲染前过滤） */
    val blockRules: StateFlow<BlockRules> = V2ex.blockStore.rules

    init {
        viewModelScope.launch {
            combine(V2ex.homeTabsStore.tabs, V2ex.homeTabsStore.selectedKey) { tabs, selected ->
                tabs to selected
            }
                .collect { (tabs, selected) ->
                    _uiState.update { it.copy(tabs = tabs, selectedKey = selected) }
                    val tab = tabs.firstOrNull { it.key == selected } ?: tabs.firstOrNull()
                    if (tab != null) {
                        val state = _uiState.value.tabStates[tab.key]
                        if (state == null || !state.loaded) loadTab(tab)
                    }
                }
        }
    }

    fun selectTab(key: String) {
        V2ex.homeTabsStore.setSelectedKey(key)
    }

    fun refresh() {
        val tab = _uiState.value.selectedTab ?: return
        loadTab(tab, refreshing = true)
    }

    /** 指定板块重新加载（错误态重试） */
    fun reload(key: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.key == key } ?: return
        loadTab(tab, refreshing = true)
    }

    /** 指定板块加载更多（默认当前选中板块；滑动切页时传目标板块 key） */
    fun loadMore(key: String? = null) {
        val state = _uiState.value
        val tab =
            key?.let { k -> state.tabs.firstOrNull { it.key == k } } ?: state.selectedTab ?: return
        if (!tab.type.isPaged) return
        val current = state.tabStates[tab.key] ?: return
        if (current.loading || current.page <= 0 || current.page >= current.lastPage) return

        val nextPage = current.page + 1
        viewModelScope.launch {
            _uiState.update {
                it.copy(tabStates = it.tabStates + (tab.key to current.copy(loading = true, error = null)))
            }
            try {
                when (tab.type) {
                    HomeTabType.RECENT -> {
                        val data = V2ex.topicRepository.recent(nextPage)
                        appendToTab(tab.key, current, data.list, data.page, data.lastPage)
                    }
                    HomeTabType.NODE -> {
                        val data = V2ex.nodeRepository.topics(tab.key, nextPage)
                        appendToTab(tab.key, current, data.list, data.page, data.lastPage)
                    }
                    HomeTabType.XNA -> {
                        val data = V2ex.topicRepository.xna(nextPage)
                        appendXnaToTab(tab.key, current, data.list, data.page, data.lastPage)
                    }
                    HomeTabType.TAB -> Unit
                }
            } catch (_: Exception) {
                _uiState.update { state ->
                    val latest = state.tabStates[tab.key] ?: current
                    state.copy(tabStates = state.tabStates + (tab.key to latest.copy(loading = false)))
                }
            }
        }
    }

    private fun appendToTab(
        key: String,
        previous: TabState,
        topics: List<Topic>,
        page: Int,
        lastPage: Int,
    ) {
        _uiState.update { state ->
            val latest = state.tabStates[key] ?: previous
            state.copy(
                tabStates =
                    state.tabStates +
                        (key to
                            latest.copy(
                                // 翻页去重：站点列表随新帖插入整体下移，跨页边界会重复条目
                                topics = (latest.topics + topics).distinctBy { it.id },
                                page = page,
                                lastPage = lastPage,
                                loading = false,
                            ))
            )
        }
    }

    private fun appendXnaToTab(
        key: String,
        previous: TabState,
        xnas: List<Xna>,
        page: Int,
        lastPage: Int,
    ) {
        _uiState.update { state ->
            val latest = state.tabStates[key] ?: previous
            state.copy(
                tabStates =
                    state.tabStates +
                        (key to
                            latest.copy(
                                xnas = (latest.xnas + xnas).distinctBy { it.id },
                                page = page,
                                lastPage = lastPage,
                                loading = false,
                            ))
            )
        }
    }

    private fun loadTab(tab: HomeTabConfig, refreshing: Boolean = false) {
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
                when (tab.type) {
                    HomeTabType.RECENT -> {
                        val data = V2ex.topicRepository.recent(1)
                        setState(tab.key, TabState(topics = data.list, page = data.page, lastPage = data.lastPage))
                    }
                    HomeTabType.NODE -> {
                        val data = V2ex.nodeRepository.topics(tab.key, 1)
                        setState(tab.key, TabState(topics = data.list, page = data.page, lastPage = data.lastPage))
                    }
                    HomeTabType.XNA -> {
                        val data = V2ex.topicRepository.xna(1)
                        setState(tab.key, TabState(xnas = data.list, page = data.page, lastPage = data.lastPage))
                    }
                    HomeTabType.TAB -> {
                        val topics = V2ex.topicRepository.tab(tab.key)
                        setState(tab.key, TabState(topics = topics, page = 1, lastPage = 1))
                    }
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
                                        error = ErrorText.describe(error, "加载失败"),
                                    ))
                    )
                }
            }
        }
    }

    private fun setState(key: String, state: TabState) {
        _uiState.update { it.copy(tabStates = it.tabStates + (key to state)) }
    }
}

/** 分页类型：最近 / 节点 / VXNA */
private val HomeTabType.isPaged: Boolean
    get() = this == HomeTabType.RECENT || this == HomeTabType.NODE || this == HomeTabType.XNA
