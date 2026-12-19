package com.v2exnative.app.ui.hotest

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.NodeTagChip
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.BlockRules
import com.v2exnative.core.data.TopicFilter
import com.v2exnative.core.model.Topic
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 历史最热：顶栏「‹ 日期 ›」（日期可点按弹选择器），内容区三页翻页器
 * （昨天/今天/明天），左右滑动换日；列表项为「节点 chip + 作者 / 标题」两行。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotestScreen(
    navController: NavController,
    viewModel: HotestViewModel = viewModel(factory = vmFactory { HotestViewModel() }),
) {
    val uiState by viewModel.uiState.collectAsState()
    val blockRules by viewModel.blockRules.collectAsState()
    var pickerVisible by remember { mutableStateOf(false) }

    val pagerState =
        rememberPagerState(initialPage = 1, pageCount = { 3 })

    // 滑到左/右相邻页 → 换日并回到中间页；drop(1) 跳过启动初值
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .drop(1)
            .distinctUntilChanged()
            .collect { page ->
                when (page) {
                    0 -> {
                        viewModel.shiftDays(-1)
                        pagerState.scrollToPage(1)
                    }
                    2 -> {
                        viewModel.shiftDays(1)
                        pagerState.scrollToPage(1)
                    }
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("历史最热") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.shiftDays(-1) },
                        enabled = viewModel.isSelectable(uiState.date.minusDays(1)),
                    ) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "前一天")
                    }
                    TextButton(onClick = { pickerVisible = true }) {
                        Text(
                            text = uiState.date.toString(),
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.shiftDays(1) },
                        enabled = viewModel.isSelectable(uiState.date.plusDays(1)),
                    ) {
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = "后一天")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val date = uiState.date.minusDays((1 - page).toLong())
                if (viewModel.isSelectable(date)) {
                    HotestDayPage(
                        date = date,
                        blockRules = blockRules,
                        viewModel = viewModel,
                        navController = navController,
                    )
                }
            }
        }
    }

    if (pickerVisible) {
        val pickerState =
            rememberDatePickerState(initialSelectedDateMillis = toUtcMillis(uiState.date))
        DatePickerDialog(
            onDismissRequest = { pickerVisible = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            viewModel.setDate(fromUtcMillis(millis))
                        }
                        pickerVisible = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { pickerVisible = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** 单日列表：屏蔽过滤 + 「节点 chip + 作者 / 标题」两行列表项 */
@Composable
private fun HotestDayPage(
    date: LocalDate,
    blockRules: BlockRules,
    viewModel: HotestViewModel,
    navController: NavController,
) {
    val uiState by viewModel.uiState.collectAsState()
    val state = uiState.dayStates[date] ?: HotestViewModel.DayState()
    val listState = rememberLazyListState()

    val (visibleTopics, blockedTopics) =
        remember(state.topics, blockRules) {
            TopicFilter.split(state.topics, blockRules)
        }

    when {
        state.error != null && state.topics.isEmpty() -> {
            ErrorState(message = state.error!!, onRetry = { viewModel.retry(date) })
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
                    HotestItem(
                        topic = visibleTopics[index],
                        onClick = { navController.navigate("topic/${visibleTopics[index].id}") },
                        onNodeClick =
                            visibleTopics[index].node?.let { node ->
                                { navController.navigate("node/${node.name}") }
                            },
                        onMemberClick =
                            visibleTopics[index].member?.username?.let {
                                { navController.navigate("member/$it") }
                            },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

/** 历史最热列表项：节点 chip + 作者（加粗）/ 标题（无头像、无元信息行） */
@Composable
private fun HotestItem(
    topic: Topic,
    onClick: () -> Unit,
    onNodeClick: (() -> Unit)? = null,
    onMemberClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                topic.node?.let { node ->
                    NodeTagChip(title = node.title, onClick = onNodeClick)
                    Spacer(Modifier.width(6.dp))
                }
                topic.member?.username?.let { username ->
                    Text(
                        text = username,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier =
                            if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                            else Modifier,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = topic.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun toUtcMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun fromUtcMillis(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()