package com.v2exnative.app.ui.recent

import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.model.RecentTopic

/**
 * 最近浏览：搜索胶囊 + 清除按钮（带确认），列表项「头像 + 用户名 / 标题」。
 * 数据来自本机记录（首页区块解析 + 应用内浏览），空态「目前还没有最近浏览主题」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentTopicsScreen(
    navController: NavController,
    viewModel: RecentTopicsViewModel = viewModel(factory = vmFactory { RecentTopicsViewModel() }),
) {
    val items by viewModel.items.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var confirmVisible by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    val filtered =
        items.filter { topic ->
            query.isBlank() || topic.title.contains(query.trim(), ignoreCase = true)
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("最近浏览") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { confirmVisible = true }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "清除")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        visualTransformation = VisualTransformation.None,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        modifier = Modifier.fillMaxWidth(),
                    ) { inner ->
                        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxWidth()) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "搜索最近浏览主题",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "目前还没有最近浏览主题",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            items(filtered.size) { index ->
                RecentTopicItem(
                    topic = filtered[index],
                    onClick = { navController.navigate("topic/${filtered[index].id}") },
                    onMemberClick =
                        filtered[index].username.takeIf { it.isNotEmpty() }?.let {
                            { navController.navigate("member/$it") }
                        },
                )
            }
        }
    }

    if (confirmVisible) {
        AlertDialog(
            onDismissRequest = { confirmVisible = false },
            title = { Text("清除最近浏览") },
            text = { Text("确认清除最近浏览主题吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clear()
                        confirmVisible = false
                    }
                ) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmVisible = false }) { Text("取消") }
            },
        )
    }
}

/** 最近浏览列表项：头像 24dp + 用户名（加粗）/ 标题（最多两行） */
@Composable
private fun RecentTopicItem(
    topic: RecentTopic,
    onClick: () -> Unit,
    onMemberClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        AsyncImage(
            model = topic.avatar,
            contentDescription = topic.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier =
                Modifier.size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                        else Modifier
                    ),
        )
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = topic.username,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                    else Modifier,
            )
            Text(
                text = topic.title,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
