package com.v2exnative.app.ui.drafts

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.Draft
import kotlinx.coroutines.launch

/**
 * 草稿列表：创作页显式保存的草稿存于此（新在前、上限 50）；
 * 点条目二次编辑（带 draftId 进创作页、改动自动续存）、「发送」一键发布（成功后移除草稿跳新帖详情）、删除带确认框。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftsScreen(navController: NavController) {
    val items by V2ex.draftStore.items.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<Draft?>(null) }
    var publishing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("草稿") },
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
                    text = "还没有草稿",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(items) { draft ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { navController.navigate("write/${draft.id}") }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = draft.title.ifBlank { "（无标题）" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (draft.content.isNotBlank()) {
                                Text(
                                    text = draft.content,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Text(
                                text = listOf(draft.nodeName, draft.savedAt)
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" · "),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "发送",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier.clickable(enabled = !publishing) {
                                        scope.launch {
                                            val title = draft.title.trim()
                                            val nodeName = draft.nodeName.trim()
                                            if (title.isEmpty() || nodeName.isEmpty()) {
                                                Toast.makeText(
                                                    context,
                                                    "标题或节点缺失，点条目重新编辑",
                                                    Toast.LENGTH_SHORT,
                                                )
                                                    .show()
                                            } else {
                                                val once =
                                                    V2ex.client.profileStore.profile.value?.once
                                                if (once.isNullOrEmpty()) {
                                                    Toast.makeText(
                                                        context,
                                                        "登录态缺失，请重新登录",
                                                        Toast.LENGTH_SHORT,
                                                    )
                                                        .show()
                                                } else {
                                                    publishing = true
                                                    try {
                                                        val topicId =
                                                            V2ex.topicRepository.write(
                                                                title = title,
                                                                content = draft.content.ifBlank { null },
                                                                nodeName = nodeName,
                                                                syntax = draft.syntax,
                                                                once = once,
                                                            )
                                                        V2ex.draftStore.remove(draft.id)
                                                        Toast.makeText(
                                                            context,
                                                            "已发布",
                                                            Toast.LENGTH_SHORT,
                                                        )
                                                            .show()
                                                        navController.navigate("topic/$topicId")
                                                    } catch (error: Exception) {
                                                        Toast.makeText(
                                                            context,
                                                            error.message ?: "发布失败",
                                                            Toast.LENGTH_SHORT,
                                                        )
                                                            .show()
                                                    }
                                                    publishing = false
                                                }
                                            }
                                        }
                                    },
                            )
                            IconButton(onClick = { confirmDelete = draft }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    confirmDelete?.let { draft ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除草稿") },
            text = { Text("删除草稿「${draft.title.ifBlank { "（无标题）" }}」？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        V2ex.draftStore.remove(draft.id)
                        confirmDelete = null
                    }
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}