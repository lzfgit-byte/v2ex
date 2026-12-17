package com.v2exnative.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.TopicItem
import com.v2exnative.core.data.TopicFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val loggedIn by viewModel.loggedIn.collectAsState()
    val blockRules by viewModel.blockRules.collectAsState()
    val currentState = uiState.currentTabState
    val listState = rememberLazyListState()
    val pullRefreshState = rememberPullToRefreshState()
    var blockedExpanded by remember { mutableStateOf(false) }

    // 屏蔽规则过滤（对应 V2Fun 的 splitTopicsByBlockRules）
    val (visibleTopics, blockedTopics) =
        remember(currentState.topics, blockRules) {
            TopicFilter.split(currentState.topics, blockRules)
        }

    // 滚动接近底部时自动加载下一页（仅「最近」Tab 有分页）
    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = viewModel.uiState.value.currentTabState.topics.size
            lastVisible to total
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) {
                    viewModel.loadMore()
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("V2EX") },
                actions = {
                    IconButton(onClick = { navController.navigate("search") }) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    if (loggedIn) {
                        IconButton(onClick = { navController.navigate("write") }) {
                            Icon(Icons.Default.Create, contentDescription = "发帖")
                        }
                    }
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = currentState.refreshing,
            onRefresh = viewModel::refresh,
            state = pullRefreshState,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ScrollableTabRow(
                    selectedTabIndex = uiState.selectedTab,
                    edgePadding = 12.dp,
                ) {
                    uiState.tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = index == uiState.selectedTab,
                            onClick = { viewModel.selectTab(index) },
                        ) {
                            Text(
                                text = tab.title,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                when {
                    currentState.error != null && currentState.topics.isEmpty() -> {
                        ErrorState(message = currentState.error, onRetry = viewModel::refresh)
                    }

                    currentState.loading && currentState.topics.isEmpty() -> {
                        FullScreenLoading()
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (blockedTopics.isNotEmpty()) {
                                item {
                                    BlockedHeader(
                                        count = blockedTopics.size,
                                        expanded = blockedExpanded,
                                        onToggle = { blockedExpanded = !blockedExpanded },
                                    )
                                }
                                if (blockedExpanded) {
                                    items(blockedTopics.size) { index ->
                                        val blocked = blockedTopics[index]
                                        TopicItem(
                                            topic = blocked.topic,
                                            onClick = {
                                                navController.navigate("topic/${blocked.topic.id}")
                                            },
                                            onNodeClick =
                                                blocked.topic.node?.let {
                                                    { navController.navigate("node/${it.name}") }
                                                },
                                            onMemberClick =
                                                blocked.topic.member?.username?.let {
                                                    { navController.navigate("member/$it") }
                                                },
                                            dimmed = true,
                                            subtitle = blocked.reasons.joinToString("、"),
                                        )
                                        HorizontalDivider()
                                    }
                                }
                            }

                            items(visibleTopics.size) { index ->
                                val topic = visibleTopics[index]
                                TopicItem(
                                    topic = topic,
                                    onClick = { navController.navigate("topic/${topic.id}") },
                                    onNodeClick =
                                        topic.node?.let {
                                            { navController.navigate("node/${it.name}") }
                                        },
                                    onMemberClick =
                                        topic.member?.username?.let {
                                            { navController.navigate("member/$it") }
                                        },
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (expanded) "收起被屏蔽的 $count 条帖子" else "已按屏蔽规则隐藏 $count 条帖子",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (expanded) "▼" else "▶",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider()
}