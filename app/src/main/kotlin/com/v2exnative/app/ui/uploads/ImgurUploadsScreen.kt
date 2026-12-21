package com.v2exnative.app.ui.uploads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.ImageViewState
import com.v2exnative.app.ui.common.ImageViewer
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.ImgurUpload

/** 图片上传记录：imgur 匿名上传无账号列表，本机记录每次成功上传（时间 + 直链）；点条目应用内放大查看该图（可左右滑动切换记录）；单条删除带确认框 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImgurUploadsScreen(navController: NavController) {
    val items by V2ex.imgurUploadStore.items.collectAsState()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    // 单条删除二次确认：弹窗确认后才移除
    var confirmDelete by remember { mutableStateOf<ImgurUpload?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("图片上传记录") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "还没有上传记录",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(items.size) { index ->
                    val item = items[index]
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { viewerIndex = index }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.link,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.time,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        IconButton(onClick = { confirmDelete = item }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除记录") },
            text = { Text("删除上传记录「${item.link}」？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        V2ex.imgurUploadStore.remove(item)
                        confirmDelete = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("取消")
                }
            },
        )
    }

    viewerIndex?.let { index ->
        ImageViewer(
            state = ImageViewState(items.map { it.link }, index),
            onIndexChange = { next -> viewerIndex = next.coerceIn(items.indices) },
            onDismiss = { viewerIndex = null },
        )
    }
}
