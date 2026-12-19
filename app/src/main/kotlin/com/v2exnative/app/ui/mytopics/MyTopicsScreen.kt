package com.v2exnative.app.ui.mytopics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.TopicItem
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.TopicFilter

/** 主题收藏：收藏的帖子分页列表（屏蔽规则过滤），点击进帖子详情 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTopicsScreen(
    navController: NavController,
    viewModel: MyTopicsViewModel = viewModel(factory = vmFactory { MyTopicsViewModel() }),
) {
    val state by viewModel.uiState.collectAsState()
    val blockRules by viewModel.blockRules.collectAsState()
    val listState = rememberLazyListState()

    val (visibleTopics, blockedTopics) =
        remember(state.topics, blockRules) {
            TopicFilter.split(state.topics, blockRules)
        }

    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to viewModel.uiState.value.topics.size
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
                title = { Text("主题收藏") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.error != null && state.topics.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = state.error!!, onRetry = viewModel::load)
                }
            }

            state.loading && state.topics.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                ) {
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
                                    text = "目前还没有收藏主题",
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
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}