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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.v2exnative.core.data.net.AuditEntry
import com.v2exnative.core.data.net.NetworkAudit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 网络审计：倒序列出最近 100 条请求记录（时间 / 方法·状态 / 地址），点按展开看请求体与响应体；右上图标一键清理 */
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
                    AuditItem(entries[index])
                    HorizontalDivider()
                }
            }
        }
    }
}

private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

@Composable
private fun AuditItem(entry: AuditEntry) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { expanded = !expanded }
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
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.url,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            BodyBlock("请求体", entry.requestBody)
            Spacer(Modifier.height(8.dp))
            if (entry.error != null) {
                Text(
                    text = "错误：${entry.error}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                BodyBlock("响应体", entry.responseBody)
            }
        }
    }
}

@Composable
private fun BodyBlock(label: String, body: String?) {
    Text(
        text = label,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
    )
    Spacer(Modifier.height(2.dp))
    Text(
        text = body ?: "（无）",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                .padding(8.dp),
    )
}
