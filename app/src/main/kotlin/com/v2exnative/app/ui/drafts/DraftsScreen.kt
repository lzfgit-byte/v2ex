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
import androidx.compose.runtime.LaunchedEffect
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
 * 草稿列表：本机草稿 + 记事本内草稿条目合并展示（同 id 以本机为准）；
 * 点条目二次编辑（带 draftId 进创作页、改动自动续存；记事本独有草稿先落本机再进编辑）、
 * 「发送」一键发布（成功后移除草稿与对应记事条目跳新帖详情）、删除带确认框（同步删除记事条目）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftsScreen(navController: NavController) {
    val items by V2ex.draftStore.items.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 记事本内草稿条目（根 + 各文件夹视图解析）：与本机草稿合并展示
    var notepadDrafts by remember { mutableStateOf<List<Draft>>(emptyList()) }
    val refreshNotepadDrafts: () -> Unit = {
        scope.launch {
            notepadDrafts =
                runCatching { V2ex.notesRepository.listDraftNotes() }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(Unit) { refreshNotepadDrafts() }
    // 合并列表：本机草稿在前，记事本独有草稿补后（同 id 以本机为准）
    val shown =
        items + notepadDrafts.filterNot { note -> items.any { local -> local.id == note.id } }
    var confirmDelete by remember { mutableStateOf<Draft?>(null) }
    // 一键发送二次确认：弹窗确认后才真正发布
    var confirmSend by remember { mutableStateOf<Draft?>(null) }
    var publishing by remember { mutableStateOf(false) }

    /** 一键发布草稿：成功移除草稿、提示已发布、跳新帖详情 */
    val publishDraft: (Draft) -> Unit = { draft ->
        scope.launch {
            val title = draft.title.trim()
            val nodeName = draft.nodeName.trim()
            if (title.isEmpty() || nodeName.isEmpty()) {
                Toast.makeText(context, "标题或节点缺失，点条目重新编辑", Toast.LENGTH_SHORT)
                    .show()
                return@launch
            }
            val once = V2ex.client.profileStore.profile.value?.once
            if (once.isNullOrEmpty()) {
                Toast.makeText(context, "登录态缺失，请重新登录", Toast.LENGTH_SHORT).show()
                return@launch
            }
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
                refreshNotepadDrafts()
                Toast.makeText(context, "已发布", Toast.LENGTH_SHORT).show()
                navController.navigate("topic/$topicId")
            } catch (error: Exception) {
                Toast.makeText(context, error.message ?: "发布失败", Toast.LENGTH_SHORT).show()
            }
            publishing = false
        }
    }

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
        if (shown.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "还没有草稿",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(shown) { draft ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    // 记事本独有草稿先落本机（否则创作页预填读不到）
                                    if (items.none { it.id == draft.id }) {
                                        V2ex.draftStore.save(draft)
                                    }
                                    navController.navigate("write/${draft.id}")
                                }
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
                                        confirmSend = draft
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
                        scope.launch {
                            // 等记事本上行删除完成再刷新合并列表（避免残留行）
                            V2ex.draftStore.remove(draft.id)?.join()
                            refreshNotepadDrafts()
                        }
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

    confirmSend?.let { draft ->
        AlertDialog(
            onDismissRequest = { confirmSend = null },
            title = { Text("确认发送") },
            text = { Text("是否确认发送主题「${draft.title.ifBlank { "（无标题）" }}」？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSend = null
                        publishDraft(draft)
                    }
                ) {
                    Text("发送")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSend = null }) {
                    Text("取消")
                }
            },
        )
    }
}
