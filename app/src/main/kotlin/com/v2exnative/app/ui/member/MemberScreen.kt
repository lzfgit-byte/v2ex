package com.v2exnative.app.ui.member

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.v2exnative.app.ui.common.TopicItem
import com.v2exnative.app.ui.common.UserTagChips
import com.v2exnative.app.ui.common.openExternal
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.model.MemberReplyItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberScreen(
    username: String,
    navController: NavController,
) {
    val viewModel: MemberViewModel =
        viewModel(
            key = "member_$username",
            factory = vmFactory { MemberViewModel(username) },
        )
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.actionMessage) {
        val message = state.actionMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(username) },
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
            errorMessage != null && state.member == null -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = errorMessage, onRetry = viewModel::load)
                }
            }

            state.loading && state.member == null -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            else -> {
                Column(Modifier.padding(padding).fillMaxSize()) {
                    ScrollableTabRow(
                        selectedTabIndex = state.selectedTab,
                        edgePadding = 12.dp,
                    ) {
                        Tab(
                            selected = state.selectedTab == 0,
                            onClick = { viewModel.selectTab(0) },
                        ) {
                            Text("主题", modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                        }
                        Tab(
                            selected = state.selectedTab == 1,
                            onClick = { viewModel.selectTab(1) },
                        ) {
                            Text("回复", modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                        }
                    }

                    if (state.selectedTab == 0) {
                        TopicTab(state, viewModel, navController)
                    } else {
                        RepliesTab(state, viewModel, navController)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicTab(
    state: MemberViewModel.UiState,
    viewModel: MemberViewModel,
    navController: NavController,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = viewModel.uiState.value.topics.size + 1 // +1 头部卡片
            lastVisible to total
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) viewModel.loadMoreTopics()
            }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        state.member?.let { member ->
            item { MemberHeader(member = member, state = state, viewModel = viewModel) }
        }
        items(state.topics.size) { index ->
            val topic = state.topics[index]
            TopicItem(
                topic = topic,
                onClick = { navController.navigate("topic/${topic.id}") },
                onNodeClick = topic.node?.let { { navController.navigate("node/${it.name}") } },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun RepliesTab(
    state: MemberViewModel.UiState,
    viewModel: MemberViewModel,
    navController: NavController,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to viewModel.uiState.value.replies.size
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) viewModel.loadMoreReplies()
            }
    }

    if (state.repliesLoading && state.replies.isEmpty()) {
        FullScreenLoading()
        return
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(state.replies.size) { index ->
            MemberReplyRow(
                item = state.replies[index],
                onTopicClick = { navController.navigate("topic/${state.replies[index].topicId}") },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun MemberHeader(
    member: com.v2exnative.core.model.Member,
    state: MemberViewModel.UiState,
    viewModel: MemberViewModel,
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = member.avatar,
                    contentDescription = member.username,
                    placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                    error = painterResource(R.drawable.ic_avatar_placeholder),
                    modifier = Modifier.size(56.dp).clip(CircleShape),
                )
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = member.username,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (member.pro) {
                            Text(
                                text = "PRO",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        if (member.online) {
                            Text(text = "● 在线", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        // 用户标签与用户名同行（V2Next 约定，存站点记事本）：可增删
                        UserTagChips(username = member.username, showAdd = true)
                    }
                    member.motto?.let {
                        Text(
                            text = it,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    buildString {
                        member.id?.let { append("V2EX 第 $it 号会员") }
                        member.created?.let {
                            if (isNotEmpty()) append(" · ")
                            append("加入于 $it")
                        }
                    }.takeIf { it.isNotEmpty() }?.let {
                        Text(text = it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    member.activity?.let {
                        Text(text = "活跃 $it 天", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        member.gold?.let { Text("金 $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        member.silver?.let { Text("银 $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        member.bronze?.let { Text("铜 $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }

            if (!member.company.isNullOrBlank() || !member.title.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = listOfNotNull(member.company, member.title).joinToString(" / "),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            member.overview?.let {
                Spacer(Modifier.height(8.dp))
                HtmlText(html = it, fontSize = 13.sp, textColor = MaterialTheme.colorScheme.onSurface)
            }

            member.widgets?.let { widgets ->
                if (widgets.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        widgets.forEach { widget ->
                            OutlinedButton(
                                onClick = {
                                    if (widget.link.isNotBlank()) openExternal(context, widget.link)
                                },
                            ) {
                                Text(widget.title.ifBlank { "挂件" }, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (viewModel.canOperate) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.follow(unfollow = state.member?.followed == true) },
                        enabled = !state.working,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (state.member?.followed == true) "取消关注" else "关注")
                    }
                    OutlinedButton(
                        onClick = { viewModel.block(unblock = state.member?.blocked == true) },
                        enabled = !state.working,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (state.member?.blocked == true) "取消拉黑" else "拉黑")
                    }
                }
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun MemberReplyRow(
    item: MemberReplyItem,
    onTopicClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = item.topicTitle,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onTopicClick),
        )
        Spacer(Modifier.height(4.dp))
        HtmlText(
            html = item.parsedContent ?: item.content,
            fontSize = 13.sp,
            textColor = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item.node?.let {
                Text(text = it.title, fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
            }
            Text(text = item.created, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
