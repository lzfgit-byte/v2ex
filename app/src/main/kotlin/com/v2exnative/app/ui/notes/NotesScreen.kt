package com.v2exnative.app.ui.notes

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.NoteFolderStore
import com.v2exnative.core.model.Note

/** 站点条目文件夹图标色（对齐 /notes 列表样式） */
private val FolderIconColor = Color(0xFFE8B84B)

/** 文件夹 chip：选中 primary 底+边，未选 surface 底+描边（横向滚动条内） */
@Composable
private fun FolderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier.clip(RoundedCornerShape(14.dp))
                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
                .border(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(14.dp),
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 草稿条目徽标（红心色细边 chip，与感谢色系统一致） */
@Composable
private fun DraftBadge() {
    Box(
        modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            text = "草稿",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** 记事本列表（服务端 /notes）：文件夹分组 + 草稿解析入口；点击进编辑；右下角新建 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    navController: NavController,
    viewModel: NotesViewModel = viewModel(factory = vmFactory { NotesViewModel() }),
) {
    val notes by viewModel.notes.collectAsState()
    val draftNotes by viewModel.draftNotes.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current

    // 当前文件夹：null=全部；草稿为内置固定文件夹
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var moveNote by remember { mutableStateOf<Note?>(null) }

    // 每次进入/返回本页都刷新（编辑返回后自动反映改动）
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    val filtered =
        notes.filter { note ->
            when (selectedFolder) {
                null -> true
                NoteFolderStore.DRAFT_FOLDER -> draftNotes.containsKey(note.id)
                else -> viewModel.folderOf(note) == selectedFolder
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("记事本") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { navController.navigate("noteEdit/0") }) {
                Icon(Icons.Default.Add, contentDescription = "新建笔记")
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // 文件夹栏：全部 / 草稿 / 用户文件夹 / 新建
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FolderChip(
                    label = "全部",
                    selected = selectedFolder == null,
                    onClick = { selectedFolder = null },
                )
                FolderChip(
                    label = NoteFolderStore.DRAFT_FOLDER,
                    selected = selectedFolder == NoteFolderStore.DRAFT_FOLDER,
                    onClick = { selectedFolder = NoteFolderStore.DRAFT_FOLDER },
                )
                folders.forEach { folder ->
                    FolderChip(
                        label = folder,
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                    )
                }
                IconButton(onClick = { newFolderOpen = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新建文件夹", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                loading && notes.isEmpty() ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                notes.isEmpty() ->
                    // 空态可点重试（网络瞬断时不至于一直空白）
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clickable { viewModel.load() },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "还没有记事",
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "点右下角按钮新建；点空白处重试",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                else ->
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.id }) { note ->
                            val draft = draftNotes[note.id]
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { navController.navigate("noteEdit/${note.id}") }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 与站点一致：条目前带文件夹图标
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = if (draft != null) MaterialTheme.colorScheme.error else FolderIconColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = draft?.title?.ifEmpty { null } ?: note.title.ifEmpty { "（无标题）" },
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (draft != null) {
                                            Spacer(Modifier.width(6.dp))
                                            DraftBadge()
                                        }
                                    }
                                    Text(
                                        text = note.info,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                                if (draft != null) {
                                    // 解析为草稿：存入本机草稿列表（草稿id 沿用条目内嵌id）
                                    IconButton(onClick = { viewModel.importDraft(note.id) }) {
                                        Icon(
                                            Icons.Default.NoteAdd,
                                            contentDescription = "解析为草稿",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    // 普通条目移动到本机文件夹
                                    IconButton(onClick = { moveNote = note }) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = "移动到文件夹",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
            }
        }
    }

    // 新建文件夹
    if (newFolderOpen) {
        AlertDialog(
            onDismissRequest = { newFolderOpen = false },
            title = { Text("新建文件夹") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("文件夹名") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!viewModel.createFolder(newFolderName)) {
                            Toast.makeText(context, "名称为空或与已有文件夹重名", Toast.LENGTH_SHORT).show()
                        }
                        newFolderOpen = false
                        newFolderName = ""
                    }
                ) { Text("新建") }
            },
            dismissButton = { TextButton(onClick = { newFolderOpen = false }) { Text("取消") } },
        )
    }

    // 移动条目到文件夹（草稿条目固定「草稿」，不提供移动）
    moveNote?.let { note ->
        AlertDialog(
            onDismissRequest = { moveNote = null },
            title = { Text("移动到文件夹") },
            text = {
                Column {
                    val options = listOf<String?>(null) + folders
                    options.forEach { folder ->
                        val label = folder ?: "未归类"
                        val current = viewModel.folderOf(note)
                        Text(
                            text = label + if (current == folder) "（当前）" else "",
                            fontSize = 15.sp,
                            color =
                                if (current == folder) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.assignFolder(note.id, folder)
                                        moveNote = null
                                    }
                                    .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveNote = null }) { Text("取消") } },
        )
    }
}