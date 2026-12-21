package com.v2exnative.app.ui.drafts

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
 * 行外只留删除（同步删除记事条目）；发布只走点条目进创作页（改动自动续存；
 * 记事本独有草稿先落本机再进编辑）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftsScreen(navController: NavController) {
    val items by V2ex.draftStore.items.collectAsState()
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
                        // 行外只留删除；发布走点条目进创作页
                        IconButton(onClick = { confirmDelete = draft }) {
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

}
