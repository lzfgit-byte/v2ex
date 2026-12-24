package com.v2exnative.app.ui.home

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.TopicItem
import com.v2exnative.app.ui.common.XnaItem
import com.v2exnative.app.ui.common.handleInternalLink
import com.v2exnative.app.switchTab
import com.v2exnative.core.data.TopicFilter
import com.v2exnative.core.model.HomeTabConfig
import kotlinx.coroutines.flow.drop

/** 首页：搜索行 + 板块 Tab 行 + 左右滑切换的板块页（对齐 V2Fun 截图） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val loggedIn by viewModel.loggedIn.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val blockRules by viewModel.blockRules.collectAsState()
    val currentState = uiState.currentTabState
    val context = LocalContext.current

    val selectedIndex =
        uiState.tabs.indexOfFirst { it.key == uiState.selectedKey }.coerceAtLeast(0)
    val pagerState =
        rememberPagerState(initialPage = selectedIndex, pageCount = { uiState.tabs.size.coerceAtLeast(1) })

    // 滑动翻页 → 同步选中板块（持久化、Tab 行高亮）；
    // drop(1) 跳过启动初值，避免覆盖恢复的选中板块
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .drop(1)
            .collect { page ->
                val tab = uiState.tabs.getOrNull(page) ?: return@collect
                if (tab.key != viewModel.uiState.value.selectedKey) viewModel.selectTab(tab.key)
            }
    }
    // 外部切换选中板块（板块编辑页点击 chip）→ 同步翻页
    LaunchedEffect(uiState.selectedKey) {
        val index = uiState.tabs.indexOfFirst { it.key == uiState.selectedKey }
        if (index >= 0 && index != pagerState.currentPage) pagerState.scrollToPage(index)
    }

    Column(Modifier.fillMaxSize()) {
        SearchRow(navController, loggedIn, profile)
        TabRow(
            uiState,
            viewModel::selectTab,
            onMenu = { navController.navigate("sortTabs") },
            onEdit = { navController.navigate("sortTabs?edit=1") },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        PullToRefreshBox(
            isRefreshing = currentState.refreshing,
            onRefresh = viewModel::refresh,
            state = rememberPullToRefreshState(),
            modifier = Modifier.fillMaxSize(),
        ) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val tab = uiState.tabs.getOrNull(page) ?: return@HorizontalPager
                val state = uiState.tabStates[tab.key] ?: TabState()
                TabPage(
                    tab = tab,
                    state = state,
                    viewModel = viewModel,
                    navController = navController,
                    context = context,
                    blockRules = blockRules,
                )
            }
        }
    }
}

/** 单个板块页：屏蔽过滤 + 列表 + 滚动续载 */
@Composable
private fun TabPage(
    tab: HomeTabConfig,
    state: TabState,
    viewModel: HomeViewModel,
    navController: NavController,
    context: Context,
    blockRules: com.v2exnative.core.data.BlockRules,
) {
    // 滚动状态持在 ViewModel：进帖子退出后组合重建仍回到原位置
    val listState = viewModel.listStateFor(tab.key)
    var blockedExpanded by remember(tab.key) { mutableStateOf(false) }

    val (visibleTopics, blockedTopics) =
        remember(state.topics, blockRules) {
            TopicFilter.split(state.topics, blockRules)
        }

    // 滚动接近底部自动加载下一页（分页板块）
    LaunchedEffect(listState, tab.key) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total =
                viewModel.uiState.value.tabStates[tab.key]?.let { s -> s.topics.size + s.xnas.size }
                    ?: 0
            lastVisible to total
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) {
                    viewModel.loadMore(tab.key)
                }
            }
    }

    when {
        state.error != null && state.topics.isEmpty() && state.xnas.isEmpty() -> {
            ErrorState(message = state.error, onRetry = { viewModel.reload(tab.key) })
        }

        state.loading && state.topics.isEmpty() && state.xnas.isEmpty() -> {
            FullScreenLoading()
        }

        else -> {
            // 底部留边让末项滚到胶囊上方（首页视口不留底栏边，列表从胶囊下穿过）
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 72.dp),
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
                                onClick = { navController.navigate("topic/${blocked.topic.id}") },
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
                            topic.node?.let { { navController.navigate("node/${it.name}") } },
                        onMemberClick =
                            topic.member?.username?.let { { navController.navigate("member/$it") } },
                    )
                    HorizontalDivider()
                }

                items(state.xnas.size) { index ->
                    val xna = state.xnas[index]
                    XnaItem(
                        xna = xna,
                        onClick = { handleInternalLink(xna.id, navController, context) },
                        onNodeClick = xna.node?.let { { navController.navigate("node/${it.name}") } },
                        onMemberClick =
                            xna.member?.username?.let { { navController.navigate("member/$it") } },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

/** 顶栏搜索行：头像 + 搜索胶囊 + 创作按钮 */
@Composable
private fun SearchRow(
    navController: NavController,
    loggedIn: Boolean,
    profile: com.v2exnative.core.model.MemberRef?,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { navController.switchTab("profile") },
            contentAlignment = Alignment.Center,
        ) {
            if (profile != null) {
                AsyncImage(
                    model = profile.avatar,
                    contentDescription = profile.username,
                    placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                    error = painterResource(R.drawable.ic_avatar_placeholder),
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Row(
            modifier =
                Modifier.weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { navController.navigate("search") }
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "搜索V2EX内容",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = {
                if (loggedIn) navController.navigate("write") else navController.navigate("login")
            }
        ) {
            Icon(Icons.Default.Edit, contentDescription = "发帖")
        }
    }
}

/** 板块 Tab 行：横向文字 Tab + 选中指示条 + 行尾菜单入口；选中变化（含左右滑动翻页）自动滚动到可视区 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabRow(
    uiState: HomeUiState,
    onSelect: (String) -> Unit,
    onMenu: () -> Unit,
    onEdit: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    // 记录各 Tab 宽与滚动视口宽，计算选中 Tab 进入可视区的最小滚动偏移
    val tabWidths = remember { mutableStateMapOf<Int, Int>() }
    var viewportWidth by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.selectedKey) {
        val index = uiState.tabs.indexOfFirst { it.key == uiState.selectedKey }
        if (index < 0 || viewportWidth == 0) return@LaunchedEffect
        var start = (16.dp.value * density.density).toInt()
        for (i in 0 until index) start += tabWidths[i] ?: 0
        val end = start + (tabWidths[index] ?: 0)
        val current = scrollState.value
        val target =
            when {
                start < current -> start
                end > current + viewportWidth -> end - viewportWidth
                else -> current
            }
        if (target != current) scrollState.animateScrollTo(target)
    }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(40.dp)
                .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            // 视口宽须在 horizontalScroll 之前测量：之后节点是无限宽的内容节点（量到内容宽）
            modifier =
                Modifier.weight(1f)
                    .onGloballyPositioned { viewportWidth = it.size.width }
                    .horizontalScroll(scrollState)
                    .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            uiState.tabs.forEachIndexed { index, tab ->
                val active = tab.key == uiState.selectedKey
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        // 长按直接进板块编辑态（免走行尾 ≡ 再点编辑）；点击仍切换板块
                        Modifier.combinedClickable(
                            onClick = { onSelect(tab.key) },
                            onLongClick = { onEdit() },
                        )
                        .onGloballyPositioned { tabWidths[index] = it.size.width }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    // 选中板块与未选中明显区分：primary 色半粗 + 指示条；未选中灰 normal 无指示条
                    Text(
                        text = tab.title,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(3.dp))
                    // 指示条固定宽：fillMaxWidth 在横向滚动无限宽约束下会塌成零宽（真机指示条不显示）
                    Box(
                        modifier =
                            Modifier.width(24.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                ),
                    )
                }
            }
        }
        IconButton(onClick = onMenu, modifier = Modifier.padding(horizontal = 2.dp)) {
            Icon(Icons.Default.Menu, contentDescription = "首页板块")
        }
    }
}

@Composable
private fun BlockedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (expanded) "收起被屏蔽的 $count 条帖子" else "已按屏蔽规则隐藏 $count 条帖子",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (expanded) "▼" else "▶",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider()
}
