package com.v2exnative.app.ui.audit

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.openExternal
import com.v2exnative.core.data.net.AuditEntry
import com.v2exnative.core.data.net.NetworkAudit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 选中审计条目经内存 holder 传递：避免新请求插入列表后索引漂移取错条目 */
object AuditHolder {
    private val _selected = MutableStateFlow<AuditEntry?>(null)
    val selected: StateFlow<AuditEntry?> = _selected.asStateFlow()
    fun open(entry: AuditEntry) {
        _selected.value = entry
    }
}

/** 网络审计：倒序列出最近 100 条请求记录（时间 / 方法·状态 / 地址）；点条目进详情页（Tab 分请求体/响应体）；右上图标一键清理 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditScreen(navController: NavController) {
    val entries by NetworkAudit.entries.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("网络审计") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { NetworkAudit.clear() }) {
                        Icon(Icons.Default.Delete, contentDescription = "一键清理")
                    }
                },
            )
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "还没有请求记录",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(entries.size) { index ->
                    AuditItem(entries[index]) {
                        AuditHolder.open(entries[index])
                        navController.navigate("auditDetail")
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

@Composable
private fun AuditItem(entry: AuditEntry, onClick: () -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = TIME_FORMAT.format(Date(entry.time)),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (entry.status > 0) "${entry.method} · ${entry.status}" else "${entry.method} · 失败",
                fontSize = 12.sp,
                color =
                    if (entry.status in 200..399) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.weight(1f))
            ProxyChip(entry.viaProxy)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.url,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 是否经代理标识 chip：经代理 primary 色「代理」，直连次要色「直连」 */
@Composable
private fun ProxyChip(viaProxy: Boolean) {
    Text(
        text = if (viaProxy) "代理" else "直连",
        fontSize = 11.sp,
        color =
            if (viaProxy) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
        modifier =
            Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 审计详情：头部时间·方法·状态与完整地址，Tab 分请求体 / 响应体；顶栏「用浏览器打开」交浏览器；返回键（或顶栏箭头）回列表 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditDetailScreen(navController: NavController) {
    val entry by AuditHolder.selected.collectAsState()
    LaunchedEffect(Unit) { if (entry == null) navController.popBackStack() }
    val current = entry ?: return
    var tabIndex by remember { mutableStateOf(0) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("请求详情") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { openExternal(context, current.url) }) {
                        Icon(Icons.Default.OpenInNew, contentDescription = "用浏览器打开")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = TIME_FORMAT.format(Date(current.time)),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text =
                            if (current.status > 0) "${current.method} · ${current.status}"
                            else "${current.method} · 失败",
                        fontSize = 12.sp,
                        color =
                            if (current.status in 200..399) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current.url,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text =
                        if (current.viaProxy) "经代理 ${current.proxyAddress.orEmpty()}"
                        else "直连（未走代理）",
                    fontSize = 12.sp,
                    color =
                        if (current.viaProxy) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("请求体", fontSize = 13.sp) },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("响应体", fontSize = 13.sp) },
                )
            }
            Box(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                when (tabIndex) {
                    0 -> Text(
                        text = current.requestBody ?: "（无请求体）",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    else ->
                        if (current.error != null) {
                            Text(
                                text = "错误：${current.error}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Text(
                                text = current.responseBody ?: "（无响应体）",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                }
            }
        }
    }
}
