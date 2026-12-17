package com.v2exnative.app.ui.topic

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.HtmlText
import com.v2exnative.app.ui.common.ImageUploadButton
import com.v2exnative.app.ui.common.handleInternalLink
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.model.Reply
import com.v2exnative.core.model.ReplyQuote
import com.v2exnative.core.model.Supplement
import com.v2exnative.core.model.Topic

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    topicId: Long,
    navController: NavController,
) {
    val viewModel: TopicDetailViewModel =
        viewModel(
            key = "topic_$topicId",
            factory = vmFactory { TopicDetailViewModel(topicId) },
        )
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    // 楼中楼：子回复紧跟父楼层缩进显示
    val replyNodes =
        remember(state.replies) { ReplyTree.flatten(ReplyTree.build(state.replies)) }

    // 滚动接近底部时自动加载下一页回复（避免用户漏掉「加载更多」按钮）
    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val ui = viewModel.uiState.value
            val total = ui.replies.size
            val hasMore = ui.page > 0 && ui.page < ui.lastPage
            Triple(lastVisible, total, hasMore)
        }
            .collect { (lastVisible, total, hasMore) ->
                if (hasMore && total > 0 && lastVisible >= total - 3) {
                    viewModel.loadMore()
                }
            }
    }

    LaunchedEffect(state.actionMessage) {
        val message = state.actionMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("帖子") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        bottomBar = {
            if (state.topic != null) {
                ReplyBox(replying = state.replying, onSend = viewModel::reply)
            }
        },
    ) { padding ->
        val errorMessage = state.error
        when {
            errorMessage != null && state.topic == null -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = errorMessage, onRetry = viewModel::load)
                }
            }

            state.loading && state.topic == null -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    state.topic?.let { topic ->
                        item {
                            TopicHeader(
                                topic = topic,
                                onNodeClick =
                                    topic.node?.let { node ->
                                        { navController.navigate("node/${node.name}") }
                                    },
                                onMemberClick =
                                    topic.member?.username?.let { username ->
                                        { navController.navigate("member/$username") }
                                    },
                            )
                        }
                        item {
                            HtmlText(
                                html = topic.parsedContent ?: topic.content,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                textColor = MaterialTheme.colorScheme.onSurface,
                                onInternalLinkClick = { href ->
                                    handleInternalLink(href, navController, context)
                                },
                            )
                        }
                        items(topic.supplements.size) { index ->
                            SupplementCard(topic.supplements[index])
                        }
                        item {
                            ActionRow(
                                topic = topic,
                                onLike = viewModel::toggleLike,
                                onThank = viewModel::thank,
                                onVoteUp = { viewModel.vote(true) },
                                onVoteDown = { viewModel.vote(false) },
                            )
                            HorizontalDivider()
                        }
                    }

                    items(replyNodes.size) { index ->
                        val node = replyNodes[index]
                        ReplyItem(
                            reply = node.reply,
                            depth = node.depth,
                            onThank = { viewModel.thankReply(node.reply.id) },
                            onMemberClick = {
                                navController.navigate("member/${node.reply.member.username}")
                            },
                            onInternalLinkClick = { href ->
                                handleInternalLink(href, navController, context)
                            },
                        )
                        HorizontalDivider()
                    }

                    if (state.page > 0 && state.page < state.lastPage) {
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::loadMore,
                                    enabled = !state.loading,
                                ) {
                                    Text(if (state.loading) "加载中..." else "加载更多回复")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicHeader(
    topic: Topic,
    onNodeClick: (() -> Unit)?,
    onMemberClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = topic.member?.avatar,
            contentDescription = topic.member?.username,
            modifier =
                Modifier.size(44.dp)
                    .clip(CircleShape)
                    .then(if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick) else Modifier),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                text = topic.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topic.member?.username?.let { username ->
                    Text(
                        text = username,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier =
                            if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                            else Modifier,
                    )
                }
                topic.node?.let { node ->
                    Text(
                        text = node.title,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier =
                            if (onNodeClick != null) Modifier.clickable { onNodeClick() }
                            else Modifier,
                    )
                }
                topic.created?.let {
                    Text(
                        text = it,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatLabel(topic.views, "点击")
                StatLabel(topic.likes, "收藏")
                StatLabel(topic.thanks, "感谢")
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun StatLabel(value: Int, label: String) {
    Text(
        text = "$value $label",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SupplementCard(supplement: Supplement) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                text = "编辑记录 · ${supplement.created}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            HtmlText(
                html = supplement.parsedContent ?: supplement.content,
                fontSize = 13.sp,
                textColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ActionRow(
    topic: Topic,
    onLike: () -> Unit,
    onThank: () -> Unit,
    onVoteUp: () -> Unit,
    onVoteDown: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onLike) {
            Text(text = if (topic.liked) "已收藏 ${topic.likes}" else "收藏 ${topic.likes}", fontSize = 13.sp)
        }
        OutlinedButton(onClick = onThank, enabled = !topic.thanked) {
            Text(text = if (topic.thanked) "已感谢" else "感谢 ${topic.thanks}", fontSize = 13.sp)
        }
        OutlinedButton(onClick = onVoteUp) {
            Text(text = "顶 ${topic.votes}", fontSize = 13.sp)
        }
        OutlinedButton(onClick = onVoteDown) {
            Text(text = "踩", fontSize = 13.sp)
        }
    }
}

@Composable
private fun ReplyItem(
    reply: Reply,
    depth: Int = 0,
    onThank: () -> Unit,
    onMemberClick: () -> Unit,
    onInternalLinkClick: (String) -> Unit,
) {
    val indent = (16 + depth.coerceAtMost(3) * 14).dp
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .then(
                    if (depth > 0)
                        Modifier.background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    else Modifier
                )
                .padding(start = indent, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = reply.member.avatar,
            contentDescription = reply.member.username,
            modifier =
                Modifier.size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMemberClick),
        )
        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = reply.member.username,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp).clickable(onClick = onMemberClick),
                )
                if (reply.op) BadgeChip("OP")
                if (reply.mod) BadgeChip("MOD")
                if (reply.pro) BadgeChip("PRO")
                Text(
                    text = "#${reply.no}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (depth > 0) {
                // 已嵌套在父楼层下：引用简化为一行「回复 @xxx」
                reply.references.firstOrNull()?.let { reference ->
                    Text(
                        text =
                            buildString {
                                append("回复 @${reference.username}")
                                reference.no?.let { append(" #$it") }
                            },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                reply.references.forEach { reference ->
                    ReferenceQuote(quote = reference, modifier = Modifier.padding(top = 6.dp), depth = 0)
                }
            }

            HtmlText(
                html = reply.parsedContent ?: reply.content,
                modifier = Modifier.padding(top = 6.dp),
                fontSize = 14.sp,
                textColor = MaterialTheme.colorScheme.onSurface,
                onInternalLinkClick = onInternalLinkClick,
            )

            Row(
                modifier = Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = reply.created,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text =
                        if (reply.thanked) "已感谢"
                        else if (reply.thanks > 0) "感谢 (${reply.thanks})"
                        else "感谢",
                    fontSize = 12.sp,
                    color =
                        if (reply.thanked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable { onThank() },
                )
            }
        }
    }
}

@Composable
private fun BadgeChip(label: String) {
    Text(
        text = label,
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier =
            Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun ReferenceQuote(
    quote: ReplyQuote,
    modifier: Modifier = Modifier,
    depth: Int,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(6.dp),
    ) {
        Column(Modifier.padding(8.dp)) {
            Text(
                text =
                    buildString {
                        append("@${quote.username}")
                        quote.no?.let { append(" #$it") }
                    },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
            val text = quote.text
            if (!text.isNullOrBlank()) {
                Text(
                    text = text,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (depth < 2) {
                quote.earlier.forEach { earlier ->
                    ReferenceQuote(
                        quote = earlier,
                        modifier = Modifier.padding(top = 4.dp),
                        depth = depth + 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplyBox(
    replying: Boolean,
    onSend: (String) -> Unit,
) {
    var content by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ImageUploadButton(
                onUploaded = { link ->
                    uploadError = null
                    content = content + " ![img](" + link + ") "
                },
                onError = { uploadError = it },
            )
            uploadError?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp, max = 140.dp),
                placeholder = { Text("写下你的回复...") },
                enabled = !replying,
            )
            Button(
                onClick = {
                    onSend(content)
                    content = ""
                },
                enabled = !replying && content.isNotBlank(),
            ) {
                Text(if (replying) "发送中..." else "回复")
            }
        }
    }
}
