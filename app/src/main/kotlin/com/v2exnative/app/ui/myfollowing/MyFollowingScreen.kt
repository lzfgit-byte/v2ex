package com.v2exnative.app.ui.myfollowing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.TopicFilter
import kotlinx.coroutines.flow.drop

/**
 * 特别关注：顶部 Tab 行（全部关注 + 各关注对象，带小头像）+ 左右滑动切换的帖子流。
 * 成员 Tab 的列表隐藏作者头像（与 V2Fun 一致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFollowingScreen(
    navController: NavController,
    viewModel: MyFollowingViewModel = viewModel(factory = vmFactory { MyFollowingViewModel() }),
) {
    val uiState by viewModel.uiState.collectAsState()
    val blockRules by viewModel.blockRules.collectAsState()

    val pagerState =
        rememberPagerState(
            initialPage = 0,
            pageCount = {
                (1 + uiState.following.size).coerceAtLeast(1)
            },
        )

    // 滑动翻页 → 同步选中 Tab；drop(1) 跳过启动初值，避免覆盖选中项
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .drop(1)
            .collect { page ->
                val keys =
                    listOf(MyFollowingViewModel.ALL_KEY) +
                        viewModel.uiState.value.following.map { it.username }
                val key = keys.getOrNull(page) ?: return@collect
                if (key != viewModel.uiState.value.selectedKey) viewModel.select(key)
            }
    }
    // 点击 Tab → 同步翻页
    LaunchedEffect(uiState.selectedKey) {
        val keys =
            listOf(MyFollowingViewModel.ALL_KEY) + uiState.following.map { it.username }
        val index = keys.indexOfFirst { it == uiState.selectedKey }
        if (index >= 0 && index != pagerState.currentPage) pagerState.scrollToPage(index)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("特别关注") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(uiState, onSelect = viewModel::select)
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val keys =
                    listOf(MyFollowingViewModel.ALL_KEY) + uiState.following.map { it.username }
                val key = keys.getOrNull(page) ?: return@HorizontalPager
                val state = uiState.states[key] ?: MyFollowingViewModel.TabState()
                FollowingTabPage(
                    key = key,
                    hideAvatar = key != MyFollowingViewModel.ALL_KEY,
                    state = state,
                    blockRules = blockRules,
                    viewModel = viewModel,
                    navController = navController,
                )
            }
        }
    }
}

/** 单个关注 Tab 的帖子流：屏蔽过滤 + 列表 + 滚动续载 */
@Composable
private fun FollowingTabPage(
    key: String,
    hideAvatar: Boolean,
    state: MyFollowingViewModel.TabState,
    blockRules: BlockRules,
    viewModel: MyFollowingViewModel,
    navController: NavController,
) {
    val listState = remember(key) { LazyListState() }

    val (visibleTopics, blockedTopics) =
        remember(state.topics, blockRules) {
            TopicFilter.split(state.topics, blockRules)
        }

    LaunchedEffect(listState, key) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = viewModel.uiState.value.states[key]?.topics?.size ?: 0
            lastVisible to total
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) {
                    viewModel.loadMore(key)
                }
            }
    }

    when {
        state.error != null && state.topics.isEmpty() -> {
            ErrorState(message = state.error!!, onRetry = { viewModel.reload(key) })
        }

        state.loading && state.topics.isEmpty() -> {
            FullScreenLoading()
        }

        else -> {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (blockedTopics.isNotEmpty()) {
                    item {
                        Text(
                            text = "已按屏蔽规则隐藏 ${blockedTopics.size} 条帖子",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (visibleTopics.isEmpty() && blockedTopics.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "目前还没有主题",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                        hideAvatar = hideAvatar,
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Tab 行：全部关注 + 关注对象（20dp 小头像 + 用户名），选中加粗 + 指示条 */
@Composable
private fun TabRow(
    uiState: MyFollowingViewModel.UiState,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(40.dp)
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabItem(
            title = "全部关注",
            avatar = null,
            active = uiState.selectedKey == MyFollowingViewModel.ALL_KEY,
            onClick = { onSelect(MyFollowingViewModel.ALL_KEY) },
        )
        uiState.following.forEach { member ->
            Spacer(Modifier.size(16.dp))
            TabItem(
                title = member.username,
                avatar = member.avatar,
                active = uiState.selectedKey == member.username,
                onClick = { onSelect(member.username) },
            )
        }
    }
}

@Composable
private fun TabItem(
    title: String,
    avatar: String?,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (avatar != null) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                    error = painterResource(R.drawable.ic_avatar_placeholder),
                    modifier = Modifier.size(20.dp).clip(CircleShape),
                )
                Spacer(Modifier.size(6.dp))
            }
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (active) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent)
        )
    }
}
