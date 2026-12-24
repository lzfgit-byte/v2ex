package com.v2exnative.app.ui.notification

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.v2exnative.app.ui.common.HtmlText
import com.v2exnative.core.model.Notice

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    navController: NavController,
    viewModel: NotificationsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val pullRefreshState = rememberPullToRefreshState()

    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to viewModel.uiState.value.notices.size
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) viewModel.loadMore()
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("未读提醒") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        val errorMessage = state.error
        when {
            errorMessage != null && state.notices.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = errorMessage, onRetry = viewModel::refresh)
                }
            }

            state.loading && state.notices.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            else -> {
                PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    state = pullRefreshState,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                ) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(state.notices.size) { index ->
                            NoticeItem(
                                notice = state.notices[index],
                                onTopicClick = {
                                    val notice = state.notices[index]
                                    notice.topicId?.let { tid ->
                                        // 带锚点 + 载荷引用跳转：帖子页优先按载荷纯文本匹配目标回复
                                        // （感谢类锚点为生成时回复数而非被感谢楼层），未匹配回落锚点楼层
                                        val rid = notice.replyId
                                        val hint = notice.payloadText?.let { Uri.encode(it) }
                                        navController.navigate(
                                            buildString {
                                                append("topic/$tid")
                                                if (rid != null) append("?reply=$rid")
                                                if (hint != null) {
                                                    append(if (rid != null) "&hint=$hint" else "?hint=$hint")
                                                }
                                            }
                                        )
                                    }
                                },
                                onDelete = { viewModel.delete(state.notices[index]) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeItem(
    notice: Notice,
    onTopicClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        // 整行可点跳转（不只标题）；删除按钮为嵌套可点，点按优先消费
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTopicClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = notice.member.avatar,
            contentDescription = notice.member.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier = Modifier.size(34.dp).clip(CircleShape),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = notice.member.username,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
                notice.prevActionText?.let {
                    Text(text = it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            notice.topicTitle?.let {
                Text(
                    text = it,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            notice.nextActionText?.let {
                Text(text = it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            notice.contentHtml?.let {
                Spacer(Modifier.height(4.dp))
                HtmlText(
                    html = it,
                    fontSize = 13.sp,
                    textColor = MaterialTheme.colorScheme.onSurface,
                )
            }
            notice.created?.let {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        OutlinedButton(onClick = onDelete, modifier = Modifier.padding(start = 8.dp)) {
            Text("删除", fontSize = 12.sp)
        }
    }
}
