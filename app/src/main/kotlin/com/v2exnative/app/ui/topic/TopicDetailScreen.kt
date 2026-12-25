package com.v2exnative.app.ui.topic

import android.content.Context
import android.content.Intent
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ImageSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.ArrowCircleUp
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.theme.LocalV2exColors
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.EMOTICON_INLINE_SCALE
import com.v2exnative.app.ui.common.EmojiPickerPanel
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.SmileyIcon
import com.v2exnative.app.ui.common.HtmlText
import com.v2exnative.app.ui.common.ImageUploadButton
import com.v2exnative.app.ui.common.LoadingPlaceholderDrawable
import com.v2exnative.app.ui.common.NodeTagChip
import com.v2exnative.app.ui.common.PrimaryPillButton
import com.v2exnative.app.ui.common.UserTagChips
import com.v2exnative.app.ui.common.classicEmoticons
import com.v2exnative.app.ui.common.handleInternalLink
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.parse.NotificationParser
import com.v2exnative.core.model.Reply
import com.v2exnative.core.model.ReplyQuote
import com.v2exnative.core.model.Supplement
import com.v2exnative.core.model.Topic
import java.util.Base64
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    topicId: Long,
    navController: NavController,
    replyId: Long? = null,
    payloadHint: String? = null,
) {
    val viewModel: TopicDetailViewModel =
        viewModel(
            key = "topic_$topicId",
            factory = vmFactory { TopicDetailViewModel(topicId) },
        )
    val state by viewModel.uiState.collectAsState()
    // 登录态（自帖判定：发帖人是自己时隐藏感谢按钮）：profileStore 随响应解析实时刷新
    val profile by V2ex.client.profileStore.profile.collectAsState()
    // 正文/评论字号行距（更多菜单「字号行距」弹窗滑调，实时生效并持久化）
    val reading by V2ex.readingStore.config.collectAsState()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var composing by remember { mutableStateOf(false) }
    // 评论输入框实例跨面板开合保留：未发送的输入文字（含表情图标/光标位置）不丢；
    // 发送成功清空；随帖子退出销毁
    val composerEdit = remember { EditText(context) }
    // 评论面板的附言模式：发送走 /append（新附言进附言区，不占楼层）
    var appendMode by remember { mutableStateOf(false) }
    // 回复目标楼层：null=普通回复；非 null=回复该楼（输入框预填 @提及引用）
    var replyTarget by remember { mutableStateOf<Reply?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmThank by remember { mutableStateOf(false) }
    // 回复气泡：回复行内按钮触发，展示被回复的那条回复（树父楼层）内容
    var parentBubble by remember { mutableStateOf<ReplyBubble?>(null) }
    // 字号行距设置弹窗：更多菜单打开
    var readingDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 评论面板打开时返回键先收起编辑面板（退出编辑），不直接退出帖子
    BackHandler(enabled = composing) { composing = false }
    // 系统返回键退出帖子显式走 popBackStack：与顶栏返回按钮同一路径，
    // 保证帖子路由的进入/退出过渡动画生效
    BackHandler(enabled = !composing) { navController.popBackStack() }

    // 楼中楼：子回复紧跟父楼层缩进显示
    val replyNodes =
        remember(state.replies) { ReplyTree.flatten(ReplyTree.build(state.replies)) }

    // 楼中楼连接线的父楼层映射：深度优先序中，深度 d 节点的父为最近一个深度 d-1 的节点
    val parentOf =
        remember(replyNodes) {
            val map = mutableMapOf<Long, Long>()
            val lastAtDepth = mutableMapOf<Int, Long>()
            replyNodes.forEach { node ->
                if (node.depth > 0) lastAtDepth[node.depth - 1]?.let { map[node.reply.id] = it }
                lastAtDepth[node.depth] = node.reply.id
                lastAtDepth.keys.filter { it > node.depth }.forEach { lastAtDepth.remove(it) }
            }
            map
        }

    // 各回复行在根坐标的位置（回收离屏时清除）与画布根位置：覆盖画布据此画头像间连接线
    val rowRects = remember { mutableStateMapOf<Long, Rect>() }
    val canvasRoot = remember { mutableStateOf(IntOffset.Zero) }
    // 连接线颜色在 Composable 作用域取出（Canvas 的 DrawScope lambda 内不可读 MaterialTheme）
    val connectorColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    // 提及候选：当前页已加载到的人员（发帖人在前、回复作者按加载顺序），按用户名去重；
    // @ 按钮列表首条固定 Livid，其后由该列表填充
    val loadedPeople =
        remember(state.topic, state.replies) {
            buildList {
                state.topic?.member?.let { add(it.username to it.avatar) }
                state.replies.forEach { add(it.member.username to it.member.avatar) }
            }.distinctBy { it.first }
        }

    // 未读提醒跳转定位：优先按载荷纯文本匹配目标回复（提及类载荷即目标回复内容）；
    // 未匹配回落锚点楼层（#reply 片段为楼层号）。目标可能在后页，
    // 未找到且还有页时自动翻页直到找到或无更多
    val targetIndex =
        remember(replyNodes, replyId, payloadHint) {
            findReplyTargetIndex(replyNodes, replyId, payloadHint)
        }
    LaunchedEffect(replyId, payloadHint, targetIndex, state.page, state.lastPage, state.loading) {
        if ((replyId != null || payloadHint != null) && targetIndex < 0 && !state.loading && state.page > 0 && state.page < state.lastPage) {
            viewModel.loadMore()
        }
    }
    // 定位到目标楼层并闪烁几次提示（flashTarget 驱动对应行脉冲背景）
    var flashTarget by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(replyId, payloadHint, targetIndex, state.topic) {
        if (targetIndex >= 0 && (replyId != null || payloadHint != null)) {
            val topic = state.topic ?: return@LaunchedEffect
            val headerCount = 4 + topic.supplements.size
            listState.scrollToItem(headerCount + targetIndex)
            flashTarget = replyNodes[targetIndex].reply.id
            // 列表测量稳定后复核一次定位：组合期 scrollToItem 在条目数滞后时可能偏行数
            delay(150)
            val latest = viewModel.uiState.value
            val latestTopic = latest.topic
            if (latestTopic != null) {
                val latestIndex =
                    findReplyTargetIndex(
                        ReplyTree.flatten(ReplyTree.build(latest.replies)),
                        replyId,
                        payloadHint,
                    )
                if (latestIndex >= 0) {
                    listState.scrollToItem(4 + latestTopic.supplements.size + latestIndex)
                }
            }
        }
    }

    // 滚动接近底部时自动加载下一页回复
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
            val topic = state.topic ?: return@Scaffold
            // 发帖人是自己：隐藏感谢按钮（自己的帖无需感谢）
            val self = profile?.username == topic.member?.username
            if (!composing) {
                TopicActionBar(
                    topic = topic,
                    showThank = !self,
                    onScrollTop = { scope.launch { listState.scrollToItem(0) } },
                    onReply = {
                        composing = true
                        appendMode = false
                        replyTarget = null
                    },
                    onMemberClick = {
                        topic.member?.username?.let { navController.navigate("member/$it") }
                    },
                    onVoteUp = { viewModel.vote(true) },
                    onVoteDown = { viewModel.vote(false) },
                    // 感谢前确认花费 10 铜币（与站点一致）；已感谢不再弹
                    onThank = { if (!topic.thanked) confirmThank = true },
                    onLike = { viewModel.toggleLike() },
                    onIgnore = { viewModel.ignore(topic.ignored) },
                )
            }
        },
    ) { padding ->
        if (confirmThank) {
            AlertDialog(
                onDismissRequest = { confirmThank = false },
                title = { Text("感谢") },
                text = { Text("确认花费 10 个铜币感谢该主题？") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmThank = false
                            viewModel.thank()
                        }
                    ) { Text("感谢") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmThank = false }) { Text("取消") }
                },
            )
        }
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
                Box(Modifier.padding(padding).fillMaxSize()) {
                    // 楼中楼连接线覆盖画布：画在列表底下，端点被不透明头像盖住，
                    // 视觉上自子回复头像引出、接到被回复楼层的头像
                    Canvas(
                        modifier =
                            Modifier.fillMaxSize()
                                .onGloballyPositioned { coordinates ->
                                    val bounds = coordinates.boundsInRoot()
                                    canvasRoot.value =
                                        IntOffset(bounds.left.toInt(), bounds.top.toInt())
                                }
                    ) {
                        val rootX = canvasRoot.value.x.toFloat()
                        val rootY = canvasRoot.value.y.toFloat()
                        replyNodes.forEach { node ->
                            if (node.depth == 0) return@forEach
                            val parentId = parentOf[node.reply.id] ?: return@forEach
                            val childRect = rowRects[node.reply.id] ?: return@forEach
                            val parentRect = rowRects[parentId] ?: return@forEach
                            // 头像中心高度 = 行顶 + 10dp 上 padding + 30dp 头像一半
                            val childAvatarLeft =
                                childRect.left + (16 + node.depth.coerceAtMost(3) * 14).dp.toPx() -
                                    rootX
                            val childAvatarCenterY = childRect.top + 25.dp.toPx() - rootY
                            val parentAvatarLeft =
                                parentRect.left +
                                    (16 + (node.depth - 1).coerceAtMost(3) * 14).dp.toPx() - rootX
                            val parentAvatarCenterY = parentRect.top + 25.dp.toPx() - rootY
                            // 竖段走父头像左缘内 4dp（同深度中间行的头像在其右侧，不遮挡）
                            val vertX = parentAvatarLeft + 4.dp.toPx()
                            val path =
                                Path().apply {
                                    moveTo(childAvatarLeft + 4.dp.toPx(), childAvatarCenterY)
                                    lineTo(vertX, childAvatarCenterY)
                                    lineTo(vertX, parentAvatarCenterY)
                                }
                            drawPath(
                                path,
                                connectorColor,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        state.topic?.let { topic ->
                            val self = profile?.username == topic.member?.username
                            item {
                                TopicHeader(
                                    topic = topic,
                                    menuExpanded = menuExpanded,
                                    onMenuToggle = { menuExpanded = !menuExpanded },
                                    onReading = { menuExpanded = false; readingDialog = true },
                                    onNodeClick =
                                        topic.node?.let { node ->
                                            { navController.navigate("node/${node.name}") }
                                        },
                                    onMemberClick =
                                        topic.member?.username?.let { username ->
                                            { navController.navigate("member/$username") }
                                        },
                                    onShare = {
                                        menuExpanded = false
                                        val url = V2ex.client.resolveUrl("/t/${topic.id}")
                                        context.startActivity(
                                            Intent(Intent.ACTION_SEND)
                                                .setType("text/plain")
                                                .putExtra(Intent.EXTRA_TEXT, url)
                                        )
                                    },
                                    onIgnore = {
                                        menuExpanded = false
                                        viewModel.ignore(topic.ignored)
                                    },
                                    showIgnore = !self,
                                    // 站点头部 .op 链接决定：编辑（预填原帖保存编辑）/ 附言（追加附言区）
                                    onEdit =
                                        if (topic.editable) {
                                            {
                                                menuExpanded = false
                                                navController.navigate("edit/${topic.id}")
                                            }
                                        } else null,
                                    onAppend =
                                        if (topic.appendable) {
                                            {
                                                menuExpanded = false
                                                appendMode = true
                                                replyTarget = null
                                                composing = true
                                            }
                                        } else null,
                                )
                            }
                            item {
                                Text(
                                    text = topic.title,
                                    modifier =
                                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            item {
                                HtmlText(
                                    html = topic.parsedContent ?: topic.content,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    fontSize = reading.topicFontSize.sp,
                                    lineSpacingDp = reading.topicLineSpacing.toFloat(),
                                    letterSpacing = reading.topicLetterSpacing,
                                    textColor = MaterialTheme.colorScheme.onSurface,
                                    onInternalLinkClick = { href ->
                                        handleInternalLink(href, navController, context)
                                    },
                                )
                            }
                            items(topic.supplements.size) { index ->
                                SupplementCard(topic.supplements[index], index)
                            }
                            // 正文与回复之间的分割：对齐 V2Fun「全部回复」头部行（上分割线 + 标签）
                            item {
                                Column(Modifier.padding(horizontal = 16.dp)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "全部回复",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }

                        items(replyNodes.size) { index ->
                            val node = replyNodes[index]
                            ReplyItem(
                                reply = node.reply,
                                depth = node.depth,
                                hasParentReply = parentOf.containsKey(node.reply.id),
                                highlight = flashTarget == node.reply.id,
                                onShowParent = {
                                    // 气泡展示被回复的那条回复（树父楼层）：无上级则提示；固定居中展示
                                    val parent =
                                        parentOf[node.reply.id]?.let { pid ->
                                            replyNodes.firstOrNull { it.reply.id == pid }?.reply
                                        }
                                    if (parent == null) {
                                        Toast.makeText(context, "这条回复没有上级回复", Toast.LENGTH_SHORT)
                                            .show()
                                    } else {
                                        parentBubble = ReplyBubble(target = parent)
                                    }
                                },
                                onThank = { viewModel.thankReply(node.reply.id) },
                                onReplyFloor = {
                                    replyTarget = node.reply
                                    appendMode = false
                                    composing = true
                                },
                                onMemberClick = {
                                    navController.navigate("member/${node.reply.member.username}")
                                },
                                onInternalLinkClick = { href ->
                                    handleInternalLink(href, navController, context)
                                },
                                onRowPosition = { id, rect ->
                                    if (rect == null) rowRects.remove(id) else rowRects[id] = rect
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

                    parentBubble?.let { bubble ->
                        ReplyParentBubble(
                            target = bubble.target,
                            onInternalLinkClick = { href -> handleInternalLink(href, navController, context) },
                            onDismiss = { parentBubble = null },
                        )
                    }

                    if (readingDialog) {
                        ReadingSettingsDialog(onDismiss = { readingDialog = false })
                    }

                    if (composing) {
                        ReplyComposerOverlay(
                            editText = composerEdit,
                            replying = state.replying,
                            append = appendMode,
                            // 提及候选：当前页已加载到的人员（列表首条固定 Livid）
                            people = loadedPeople,
                            // 回复该楼：输入框预填 @用户 #楼层 引用（站点解析成楼中楼）
                            prefixText =
                                replyTarget?.let { target ->
                                    buildString {
                                        append("@${target.member.username}")
                                        target.no?.let { append(" #$it") }
                                        append(" ")
                                    }
                                }.orEmpty(),
                            onDismiss = {
                                composing = false
                                appendMode = false
                                replyTarget = null
                            },
                            // 发送成功后才收起面板；失败保留面板与输入内容，可修改重发
                            onSend = { content ->
                                if (appendMode) {
                                    viewModel.append(content) { success ->
                                        if (success) {
                                            composing = false
                                            appendMode = false
                                            composerEdit.setText("")
                                        }
                                    }
                                } else {
                                    // 回复该楼：携带父楼层 id，站点据此成楼
                                    viewModel.reply(content, replyTarget?.id) { success ->
                                        if (success) {
                                            composing = false
                                            composerEdit.setText("")
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 跳转目标回复索引（扁平列表内）：优先载荷纯文本匹配（相等或包含，双方均 ≥6 字才按包含），
 * 感谢类通知锚点为生成时回复数而非被感谢楼层，文本匹配更可靠；未匹配回落锚点楼层号。
 */
private fun findReplyTargetIndex(
    nodes: List<ReplyNode>,
    replyId: Long?,
    hint: String?,
): Int {
    if (nodes.isEmpty()) return -1
    val normalizedHint = NotificationParser.normalizeText(hint)
    if (normalizedHint != null) {
        val byText =
            nodes.indexOfFirst { node ->
                val text = NotificationParser.normalizeText(node.reply.text)
                if (text == null) return@indexOfFirst false
                when {
                    text == normalizedHint -> true
                    normalizedHint.length >= 6 && text.contains(normalizedHint) -> true
                    text.length >= 6 && normalizedHint.contains(text) -> true
                    else -> false
                }
            }
        if (byText >= 0) return byText
    }
    if (replyId == null) return -1
    return nodes.indexOfFirst { it.reply.no?.toLong() == replyId }
}

/** 头部：头像 + 用户名/节点 + 时间·点击 + 更多菜单 */
@Composable
private fun TopicHeader(
    topic: Topic,
    menuExpanded: Boolean,
    onMenuToggle: () -> Unit,
    onNodeClick: (() -> Unit)?,
    onMemberClick: (() -> Unit)?,
    onShare: () -> Unit,
    onIgnore: () -> Unit,
    showIgnore: Boolean,
    onEdit: (() -> Unit)? = null,
    onAppend: (() -> Unit)? = null,
    onReading: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = topic.member?.avatar,
            contentDescription = topic.member?.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier =
                Modifier.size(48.dp)
                    .clip(CircleShape)
                    .then(if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick) else Modifier),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = topic.member?.username.orEmpty(),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 用户标签与用户名同行（V2Next 约定，存站点记事本）：头部可增删
                topic.member?.username?.let { username ->
                    UserTagChips(
                        username = username,
                        showAdd = true,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                topic.node?.let { node ->
                    Spacer(Modifier.width(8.dp))
                    NodeTagChip(title = node.title, onClick = onNodeClick)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topic.created?.let { created ->
                    Text(
                        text = created,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${topic.views} 点击",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            IconButton(onClick = onMenuToggle) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "更多",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = onMenuToggle) {
                DropdownMenuItem(text = { Text("分享") }, onClick = onShare)
                if (showIgnore) {
                    DropdownMenuItem(
                        text = { Text(if (topic.ignored) "取消忽略" else "忽略") },
                        onClick = onIgnore,
                    )
                }
                onEdit?.let { DropdownMenuItem(text = { Text("编辑") }, onClick = it) }
                onAppend?.let { DropdownMenuItem(text = { Text("附言") }, onClick = it) }
                DropdownMenuItem(
                    text = { Text("字号行距") },
                    onClick = onReading,
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}

@Composable
private fun SupplementCard(supplement: Supplement, index: Int) {
    val reading by V2ex.readingStore.config.collectAsState()
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "第${index + 1}条附言",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = supplement.created,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        HtmlText(
            html = supplement.parsedContent ?: supplement.content,
            fontSize = reading.topicFontSize.sp,
            lineSpacingDp = reading.topicLineSpacing.toFloat(),
            letterSpacing = reading.topicLetterSpacing,
            textColor = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 底部操作条：投票胶囊 + 回顶/感谢/收藏/回复/作者头像 */
@Composable
private fun TopicActionBar(
    topic: Topic,
    showThank: Boolean = true,
    onScrollTop: () -> Unit,
    onReply: () -> Unit,
    onMemberClick: () -> Unit,
    onVoteUp: () -> Unit,
    onVoteDown: () -> Unit,
    onThank: () -> Unit,
    onLike: () -> Unit,
    onIgnore: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 投票胶囊：主色 10% 底 + 赞同/反对
        Row(
            modifier =
                Modifier.clip(RoundedCornerShape(20.dp))
                    .background(LocalV2exColors.current.primarySoft)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.clickable(onClick = onVoteUp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.ThumbUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (topic.votes > 0) "${topic.votes}" else "赞同",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box(
                modifier =
                    Modifier.width(1.dp)
                        .height(18.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            )
            Box(modifier = Modifier.clickable(onClick = onVoteDown).padding(start = 8.dp)) {
                Icon(
                    Icons.Default.ThumbDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.clickable(onClick = onScrollTop)) {
                Icon(
                    Icons.Default.ArrowCircleUp,
                    contentDescription = "回到顶部",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            // 发帖人是自己时隐藏感谢按钮（自己的帖无需感谢）
            if (showThank) {
                CountBadge(count = topic.thanks) {
                    // 感谢：未感谢红边框空心、已感谢红色实心（对齐站点感谢心形）
                    Icon(
                        if (topic.thanked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "感谢",
                        tint = LocalV2exColors.current.heart,
                        modifier = Modifier.clickable(onClick = onThank).size(24.dp),
                    )
                }
            }
            CountBadge(count = topic.likes) {
                Icon(
                    if (topic.liked) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "收藏",
                    tint =
                        if (topic.liked) LocalV2exColors.current.starActive
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onLike).size(24.dp),
                )
            }
            CountBadge(count = topic.replyCount) {
                Icon(
                    Icons.Outlined.ModeComment,
                    contentDescription = "回复",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onReply).size(24.dp),
                )
            }
            AsyncImage(
                model = topic.member?.avatar,
                contentDescription = topic.member?.username,
                placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                error = painterResource(R.drawable.ic_avatar_placeholder),
                modifier =
                    Modifier.size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMemberClick),
            )
        }
    }
}

/**
 * 图标右侧计数（上标样式）。
 * 此前角标用 surface 底色矩形贴在图标右上（align TopEnd），底色会盖掉图标右上四分之一
 * （爱心右瓣 / 星星右角 / 气泡右缘被遮），表现为「图标展示不全」；改为右侧计数不遮图标。
 */
@Composable
private fun CountBadge(count: Int, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        content()
        if (count > 0) {
            Text(
                text = "$count",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

/** 评论输入面板：遮罩 + 贴底圆角面板（富编辑：经典表情内联图标）；
 * 输入框实例由外部传入并跨面板开合保留（未发送文字不丢） */
@Composable
private fun ReplyComposerOverlay(
    editText: EditText,
    replying: Boolean,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
    append: Boolean = false,
    // 提及候选（当前页已加载到的人员；列表首条固定 Livid）
    people: List<Pair<String, String?>> = emptyList(),
    prefixText: String = "",
) {
    // 表情面板开关（定义对齐 V2Next 脚本：经典表情码 + Unicode 表情分组）
    var emojiOpen by remember { mutableStateOf(false) }
    // 提及候选列表开关（与表情面板互斥）
    var mentionOpen by remember { mutableStateOf(false) }
    // 提及候选：首条固定 Livid，其后为当前加载到的人员（按用户名去重）
    val mentionList: List<Pair<String, String?>> =
        remember(people) {
            buildList {
                add("Livid" to null)
                people.forEach { if (it.first != "Livid") add(it) }
            }
        }
    // 是否可发送（富编辑纯文本非空）
    var canSend by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fgColor = MaterialTheme.colorScheme.onSurface

    // 样式配置：实例跨开合复用只配置一次（富编辑视图：经典表情码在输入框内联显示为图标，
    // 占位符字符对应 ImageSpan source，纯文本保持码形态供发送/Base64 使用）
    remember(editText) {
        editText.apply {
            setBackgroundColor(0)
            setPadding(0, 0, 0, 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, COMPOSER_FONT_SP)
            setTextColor(fgColor.toAndroidColor())
            gravity = Gravity.TOP or Gravity.START
            maxLines = 6
            setHorizontallyScrolling(false)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
    }
    // 提示随模式（评论/附言）变化：实例复用时同步更新
    LaunchedEffect(editText, append) {
        editText.hint = if (append) "添加附言" else "发送你的评论"
    }
    // 文本/焦点监听随面板进入/离开组合增删；重开面板按当前内容初始化可发送态
    DisposableEffect(editText) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                canSend = plainOf(s).isNotBlank()
            }
        }
        editText.addTextChangedListener(watcher)
        editText.setOnFocusChangeListener { _, hasFocus -> focused = hasFocus }
        canSend = plainOf(editText.editableText).isNotBlank()
        onDispose {
            editText.removeTextChangedListener(watcher)
            editText.setOnFocusChangeListener(null)
        }
    }

    fun caretAt(): Int =
        if (editText.selectionEnd >= 0) editText.selectionEnd else editText.length()

    fun insertPlain(text: String) {
        val at = caretAt()
        editText.editableText.insert(at, text)
        editText.setSelection(at + text.length)
    }

    // 提及追加到输入框末尾（@用户名）；已有内容末尾非空白时先补一个空格分隔
    fun appendMention(name: String) {
        val current = editText.text.toString()
        val suffix =
            if (current.isNotEmpty() && !current.last().isWhitespace()) " @$name" else "@$name"
        editText.editableText.append(suffix)
        editText.setSelection(editText.length())
    }

    // 按钮组拆为命名组合函数：窄屏（手机）拆两行平铺、宽屏单行右锚发送，共用同一实例与逻辑
    val base64Button: @Composable () -> Unit = {
        // Base64 入口纯图标化（替代「+ Base64」文字胶囊）：code 符号，点击替换选中文本
        IconButton(
            onClick = {
                val start = min(editText.selectionStart, editText.selectionEnd).coerceAtLeast(0)
                val end = max(editText.selectionStart, editText.selectionEnd).coerceAtMost(editText.length())
                if (start == end) {
                    Toast.makeText(context, "请选择文字后再点击", Toast.LENGTH_SHORT).show()
                } else {
                    val encoded =
                        Base64.getEncoder()
                            .encodeToString(plainOf(editText.editableText, start, end).toByteArray())
                    editText.editableText.replace(start, end, encoded)
                    editText.setSelection(start + encoded.length)
                }
            },
        ) {
            Icon(
                Icons.Filled.Code,
                contentDescription = "Base64",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
    val imageButton: @Composable () -> Unit = {
        ImageUploadButton(
            onUploaded = { url -> insertPlain(url) },
            onError = { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() },
            iconOnly = true,
        )
    }
    val emojiButton: @Composable () -> Unit = {
        // 表情入口用站点回复框同款圆框笑脸符号（展开/收起表情面板）
        IconButton(
            onClick = {
                emojiOpen = !emojiOpen
                if (emojiOpen) mentionOpen = false
            },
        ) {
            SmileyIcon(tint = if (emojiOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
    }
    val mentionButton: @Composable () -> Unit = {
        // @ 提及入口：点击弹出候选列表（首条固定 Livid + 当前加载到的人员）
        IconButton(
            onClick = {
                mentionOpen = !mentionOpen
                if (mentionOpen) emojiOpen = false
            },
        ) {
            Text(
                "@",
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color =
                    if (mentionOpen) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    val sendButton: @Composable () -> Unit = {
        // 不立即清空输入：发送成功后面板随 onSend 成功收起（输入态重置）；
        // 失败时保留内容便于修改重发
        PrimaryPillButton(
            text = if (replying) "发送中" else "发送",
            enabled = !replying && canSend,
            onClick = { onSend(plainOf(editText.editableText).trim()) },
        )
    }

    fun insertEmoticon(code: String, resId: Int) {
        val at = caretAt()
        // 本地资产（随应用打包）：立即插真图，不下载不等待
        val drawable = context.getDrawable(resId)
        // 内联图标按字号缩放（与渲染层同倍数），与输入框文字协调
        val iconSide =
            (COMPOSER_FONT_SP * EMOTICON_INLINE_SCALE * context.resources.displayMetrics.density)
                .toInt()
                .coerceAtLeast(12)
        drawable?.setBounds(0, 0, iconSide, iconSide)
        val side = (16 * context.resources.displayMetrics.density).toInt()
        val piece = SpannableStringBuilder(EMOTICON_PLACEHOLDER.toString())
        piece.setSpan(
            ImageSpan(drawable ?: LoadingPlaceholderDrawable(side, side), code),
            0,
            1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        editText.editableText.replace(at, at, piece)
        editText.setSelection(at + 1)
    }

    // 预填引用（@用户 #楼层）：框内未带该引用才前置（已带不重复）；
    // 普通回复（空前缀）保持原内容——未发送文字跨开合保留
    LaunchedEffect(prefixText) {
        val current = editText.text.toString()
        if (prefixText.isNotEmpty() && !current.startsWith(prefixText)) {
            editText.setText(prefixText + current)
            editText.setSelection(editText.length())
        }
    }
    // 自动聚焦弹键盘（对齐原 OutlinedTextField 行为）
    LaunchedEffect(Unit) {
        editText.requestFocus()
        editText.post {
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.showSoftInput(editText, InputMethodManager.SHOW_FORCED)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(onClick = onDismiss)
        )
        Column(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    // 面板内触摸就地消费：输入框/内边距/按钮行的点击不再穿透到底层遮罩
                    // （遮罩 clickable 会收起面板）；点面板外遮罩仍收起
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(16.dp),
        ) {
            if (emojiOpen) {
                // 表情插入光标处（经典码插图标、Unicode 插字符）；面板置于输入框上方、
                // weight 占满输入框之上的剩余空间：高度随设备屏高/键盘开合动态计算，不写死
                EmojiPickerPanel(
                    onInsert = { code ->
                        val classic = classicEmoticons.firstOrNull { it.code == code }
                        if (classic != null) insertEmoticon(code, classic.resId)
                        else insertPlain(code)
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
                )
            }
            if (mentionOpen) {
                // 提及候选列表：首条固定 Livid，其后为当前加载到的人员；
                // 点选行在输入框末尾追加 @用户名 并收起列表
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .weight(1f)
                            .padding(bottom = 8.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    mentionList.forEachIndexed { index, (name, avatar) ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        appendMention(name)
                                        mentionOpen = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = name,
                                placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                                error = painterResource(R.drawable.ic_avatar_placeholder),
                                modifier = Modifier.size(24.dp).clip(CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(name, fontSize = 15.sp)
                        }
                        if (index < mentionList.lastIndex) HorizontalDivider()
                    }
                }
            }
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .border(
                            width = if (focused) 2.dp else 1.dp,
                            color =
                                if (focused) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        )
                        // 输入框整块可点：文字带由 EditText 原生处理聚焦弹键盘，内边距/空白区
                        // （非 EditText 布局范围）由本 clickable 兜底聚焦弹键盘；无指示不闪动
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            editText.requestFocus()
                            editText.post {
                                (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                                    ?.showSoftInput(editText, InputMethodManager.SHOW_FORCED)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                AndroidView(factory = { editText }, modifier = Modifier.fillMaxWidth())
            }
            // 按钮行单行纯图标：Base64/图片/表情/@ 四图标 + 发送右锚；
            // 图标宽 48dp 整行约 276dp，手机窄屏也放得下，不再拆两行留大间距
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                base64Button()
                imageButton()
                emojiButton()
                mentionButton()
                Spacer(Modifier.weight(1f))
                sendButton()
            }
        }
    }
}

/** 富编辑纯文本：占位符字符换回对应 ImageSpan 的码（发送形态） */
private fun plainOf(edit: Editable?): String {
    if (edit == null) return ""
    val sb = StringBuilder()
    for (i in 0 until edit.length) {
        val c = edit[i]
        if (c == EMOTICON_PLACEHOLDER) {
            sb.append(edit.getSpans(i, i + 1, ImageSpan::class.java).firstOrNull()?.source ?: "")
        } else {
            sb.append(c)
        }
    }
    return sb.toString()
}

/** 选区纯文本（Base64 语义）：占位符字符同样换回码 */
private fun plainOf(edit: Editable, start: Int, end: Int): String {
    val sb = StringBuilder()
    for (i in start until end) {
        val c = edit[i]
        if (c == EMOTICON_PLACEHOLDER) {
            sb.append(edit.getSpans(i, i + 1, ImageSpan::class.java).firstOrNull()?.source ?: "")
        } else {
            sb.append(c)
        }
    }
    return sb.toString()
}

/** 富编辑占位符字符：一个字符对应一个经典表情 ImageSpan（发送时纯文本保持码形态） */
private const val EMOTICON_PLACEHOLDER = '\uFFFC'

/** 输入富编辑字号（sp）：内联表情图标按同倍数随字号缩放 */
private const val COMPOSER_FONT_SP = 15f

/** Compose 颜色转 Android color int（避免依赖 toColorInt 扩展） */
private fun Color.toAndroidColor(): Int =
    android.graphics.Color.rgb(
        (red * 255f).toInt().coerceIn(0, 255),
        (green * 255f).toInt().coerceIn(0, 255),
        (blue * 255f).toInt().coerceIn(0, 255),
    )

@Composable
private fun ReplyItem(
    reply: Reply,
    depth: Int = 0,
    hasParentReply: Boolean,
    highlight: Boolean = false,
    onThank: () -> Unit,
    onReplyFloor: () -> Unit,
    onMemberClick: () -> Unit,
    onInternalLinkClick: (String) -> Unit,
    onShowParent: () -> Unit,
    onRowPosition: (Long, Rect?) -> Unit,
) {
    val reading by V2ex.readingStore.config.collectAsState()
    val indent = (16 + depth.coerceAtMost(3) * 14).dp
    // 定位闪烁提示：primary 色背景脉冲三次渐隐（未读提醒跳转定位时）
    val pulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(highlight) {
        if (highlight) {
            repeat(3) {
                pulseAlpha.animateTo(0.28f, tween(160))
                pulseAlpha.animateTo(0f, tween(260))
            }
        }
    }
    var confirmThank by remember { mutableStateOf(false) }
    // 行根位置：覆盖画布按各回复行位置画连接线
    var rowRoot by remember { mutableStateOf(IntOffset.Zero) }
    // 行位置上报给覆盖画布画连接线；回收离屏时清除记录，避免按旧位置绘制
    DisposableEffect(reply.id) { onDispose { onRowPosition(reply.id, null) } }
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
                .background(MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha.value))
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    rowRoot = IntOffset(bounds.left.toInt(), bounds.top.toInt())
                    onRowPosition(reply.id, bounds)
                }
                .padding(start = indent, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = reply.member.avatar,
            contentDescription = reply.member.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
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
                // 用户标签与用户名同行：回复行仅展示；点用户名进用户页增删
                UserTagChips(username = reply.member.username, showAdd = false, canEdit = false)
            }

            if (depth > 0) {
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
                fontSize = reading.replyFontSize.sp,
                lineSpacingDp = reading.replyLineSpacing.toFloat(),
                letterSpacing = reading.replyLetterSpacing,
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
                // 回复该楼：打开评论面板并预填 @提及引用
                Icon(
                    Icons.AutoMirrored.Filled.Reply,
                    contentDescription = "回复该楼",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).clickable(onClick = onReplyFloor),
                )
                // 回复感谢与底栏一致：未感谢红边框空心、已感谢红色实心，计数在右侧
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    // 感谢前确认花费 10 铜币（与站点一致）；已感谢不再弹
                    modifier = Modifier.clickable { if (!reply.thanked) confirmThank = true },
                ) {
                    Icon(
                        if (reply.thanked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "感谢",
                        tint = LocalV2exColors.current.heart,
                        modifier = Modifier.size(16.dp),
                    )
                    if (reply.thanks > 0) {
                        Text(
                            text = "${reply.thanks}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // 气泡入口：点按展示被回复的那条回复（树父楼层）内容，固定居中弹出
                if (hasParentReply) {
                    Icon(
                        Icons.Filled.Forum,
                        contentDescription = "被回复的内容",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).clickable(onClick = onShowParent),
                    )
                }
            }
        }
    }
    if (confirmThank) {
        AlertDialog(
            onDismissRequest = { confirmThank = false },
            title = { Text("感谢") },
            text = {
                Text("确认花费 10 个铜币向 @${reply.member.username} 的这条回复发送感谢？")
            },
            confirmButton = {
                TextButton(onClick = { confirmThank = false; onThank() }) { Text("感谢") }
            },
            dismissButton = {
                TextButton(onClick = { confirmThank = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BadgeChip(label: String) {
    val context = LocalContext.current
    // 系统字号补偿：徽章按固定 10dp/12dp 渲染（不随字号放大），chip 紧贴文字不再撑到头像高度
    val scale = context.resources.configuration.fontScale.coerceAtLeast(0.5f)
    Text(
        text = label,
        fontSize = 10.sp * (1f / scale),
        lineHeight = 12.sp * (1f / scale),
        color = MaterialTheme.colorScheme.onPrimary,
        modifier =
            Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun ReferenceQuote(
    quote: ReplyQuote,
    modifier: Modifier = Modifier,
    depth: Int,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                .padding(8.dp)
    ) {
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

/** 回复气泡状态：被回复的那条回复（固定居中展示，不锚定按钮） */
private data class ReplyBubble(
    val target: Reply,
)

/**
 * 回复气泡：回复行内按钮触发，展示被回复的那条回复（树父楼层）内容，固定屏幕居中弹出、
 * 点气泡外收起（不跟随按钮位置）；内容与列表一致富文本渲染（表情/图片显示为图，点图放大、
 * 站内链接应用内跳转）。
 */
@Composable
private fun ReplyParentBubble(
    target: Reply,
    onInternalLinkClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val reading by V2ex.readingStore.config.collectAsState()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
            Column(
                modifier =
                    Modifier.fillMaxWidth(0.8f)
                        .widthIn(max = 480.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            // 气泡内触摸就地消费：不穿透到收起遮罩
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {}
                            .padding(12.dp),
                ) {
                    Text(
                        text =
                            buildString {
                                append("被回复 #").append(target.no).append(" 的内容")
                            },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val scrollState = rememberScrollState()
                    var viewportHeightPx by remember { mutableIntStateOf(0) }
                    val density = LocalDensity.current
                    Box(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth()
                                // 高度上限在外、滚动在内：上限只约束视口，内容自然高度才可滚动
                                // （此前 verticalScroll 在外会把可滚内容一并截断，maxValue 恒 0 滚不动）
                                .heightIn(max = 360.dp)
                                .onSizeChanged { viewportHeightPx = it.height }
                                .verticalScroll(scrollState)
                                .padding(end = 6.dp),
                        ) {
                            Text(
                                text = target.member.username,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            HtmlText(
                                html = target.parsedContent ?: target.content,
                                modifier = Modifier.padding(top = 2.dp),
                                fontSize = reading.replyFontSize.sp,
                                lineSpacingDp = reading.replyLineSpacing.toFloat(),
                                letterSpacing = reading.replyLetterSpacing,
                                textColor = MaterialTheme.colorScheme.onSurface,
                                onInternalLinkClick = onInternalLinkClick,
                            )
                        }
                        // 滚动指示条：verticalScroll 默认无滚动条，内容超高时右侧画细条跟随滚动位置
                        if (scrollState.maxValue > 0 && viewportHeightPx > 0) {
                            val thumbPx =
                                (viewportHeightPx.toFloat() * viewportHeightPx.toFloat() /
                                        (viewportHeightPx + scrollState.maxValue))
                                    .toInt()
                                    .coerceAtLeast(16)
                            val offsetY =
                                (scrollState.value.toFloat() / scrollState.maxValue *
                                        (viewportHeightPx - thumbPx))
                                    .toInt()
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .width(3.dp)
                                    .height(with(density) { thumbPx.toDp() })
                                    .offset { IntOffset(0, offsetY) }
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }

/**
 * 字号行距设置弹窗：帖子正文与评论两类，字号（sp）与行距（每行额外前导 dp）各自滑调；
 * 改动实时生效并持久化本地。
 */
@Composable
private fun ReadingSettingsDialog(onDismiss: () -> Unit) {
    val reading by V2ex.readingStore.config.collectAsState()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier.fillMaxWidth(0.85f)
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "字号行距",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("完成", fontSize = 14.sp) }
            }
            ReadingSliderSection(
                title = "帖子正文",
                fontValue = reading.topicFontSize,
                spacingValue = reading.topicLineSpacing,
                letterValue = reading.topicLetterSpacing,
                onFontChange = {
                    V2ex.readingStore.setTopic(it, reading.topicLineSpacing, reading.topicLetterSpacing)
                },
                onSpacingChange = {
                    V2ex.readingStore.setTopic(reading.topicFontSize, it, reading.topicLetterSpacing)
                },
                onLetterChange = {
                    V2ex.readingStore.setTopic(reading.topicFontSize, reading.topicLineSpacing, it)
                },
            )
            ReadingSliderSection(
                title = "评论",
                fontValue = reading.replyFontSize,
                spacingValue = reading.replyLineSpacing,
                letterValue = reading.replyLetterSpacing,
                onFontChange = {
                    V2ex.readingStore.setReply(it, reading.replyLineSpacing, reading.replyLetterSpacing)
                },
                onSpacingChange = {
                    V2ex.readingStore.setReply(reading.replyFontSize, it, reading.replyLetterSpacing)
                },
                onLetterChange = {
                    V2ex.readingStore.setReply(reading.replyFontSize, reading.replyLineSpacing, it)
                },
            )
        }
    }
}

@Composable
private fun ReadingSliderSection(
    title: String,
    fontValue: Int,
    spacingValue: Int,
    letterValue: Float,
    onFontChange: (Int) -> Unit,
    onSpacingChange: (Int) -> Unit,
    onLetterChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
        ReadingSliderRow(
            label = "字号",
            valueText = "${fontValue}sp",
            value = fontValue.toFloat(),
            from = 12f,
            to = 22f,
            steps = 9,
            onChange = { onFontChange(it.toInt()) },
        )
        ReadingSliderRow(
            label = "行间距",
            valueText = "${spacingValue}dp",
            value = spacingValue.toFloat(),
            from = 0f,
            to = 12f,
            steps = 11,
            onChange = { onSpacingChange(it.toInt()) },
        )
        ReadingSliderRow(
            label = "字间距",
            valueText = "${"%.1f".format(letterValue)}sp",
            value = letterValue,
            from = 0f,
            to = 2f,
            steps = 19,
            onChange = { onLetterChange((it * 10).roundToInt() / 10f) },
        )
    }
}

/** 单条滑杆行：标签行展示名称与当前值，下方滑杆整数档位；点按或拖动调节 */
@Composable
private fun ReadingSliderRow(
    label: String,
    valueText: String,
    value: Float,
    from: Float,
    to: Float,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(
                text = valueText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = from..to,
            steps = steps,
        )
    }
}
