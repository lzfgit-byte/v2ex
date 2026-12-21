package com.v2exnative.app.ui.notes

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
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
import com.v2exnative.core.model.Note

/** 站点条目文件夹图标色（对齐 /notes 列表样式） */
private val FolderIconColor = Color(0xFFE8B84B)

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

/**
 * 记事本列表（服务端 /notes）：站点原生文件夹——根列表文件夹行 + 条目行，
 * 文件夹视图（/notes/list/{name}）该文件夹条目；点击进编辑；右下角新建；顶栏新建文件夹。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    navController: NavController,
    viewModel: NotesViewModel = viewModel(factory = vmFactory { NotesViewModel() }),
) {
    val notes by viewModel.notes.collectAsState()
    val folder by viewModel.folder.collectAsState()
    val folderTitle by viewModel.folderTitle.collectAsState()
    val draftNotes by viewModel.draftNotes.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current

    var newFolderOpen by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderTitle by remember { mutableStateOf("") }

    // 每次进入/返回本页都刷新（编辑返回后自动反映改动）
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    // 新建条目带当前文件夹归属（根视图为根）
    val newEntryRoute =
        if (folder == null) "noteEdit/0" else "noteEdit/0?folder=${folder}"
    val editRoute = { noteId: Long ->
        if (folder == null) "noteEdit/$noteId" else "noteEdit/$noteId?folder=$folder"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (folder == null) "记事本" else folderTitle ?: folder.orEmpty()) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (folder != null) viewModel.leaveFolder() else navController.popBackStack()
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (folder == null) {
                        IconButton(onClick = { newFolderOpen = true }) {
                            Icon(
                                Icons.Default.CreateNewFolder,
                                contentDescription = "新建文件夹",
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { navController.navigate(newEntryRoute) }) {
                Icon(Icons.Default.Add, contentDescription = "新建笔记")
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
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
                            text = if (folder == null) "还没有记事" else "这个文件夹是空的",
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (folder == null) "点右下角按钮新建；点空白处重试" else "点右下角按钮新建",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                else ->
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(notes, key = { note -> "${note.isFolder}:${note.id}:${note.folderName}" }) { note ->
                            val draft = draftNotes[note.id]
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (note.isFolder) viewModel.enterFolder(note.folderName, note.title)
                                            else navController.navigate(editRoute(note.id))
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 与站点一致：条目前带文件夹图标（草稿条目红色区分）
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint =
                                        when {
                                            note.isFolder -> FolderIconColor
                                            draft != null -> MaterialTheme.colorScheme.error
                                            else -> FolderIconColor
                                        },
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text =
                                                draft?.title?.ifEmpty { null }
                                                    ?: note.title.ifEmpty { "（无标题）" },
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
                                }
                            }
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        }
                    }
            }
        }
    }

    // 新建文件夹：URL 名（半角 a-Z0-9.-_）+ 标题（可中文）
    if (newFolderOpen) {
        AlertDialog(
            onDismissRequest = { newFolderOpen = false },
            title = { Text("新建文件夹") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("文件夹 URL 名（半角 a-Z 0-9 . - _）") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newFolderTitle,
                        onValueChange = { newFolderTitle = it },
                        label = { Text("文件夹标题（可中文）") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createFolder(newFolderName, newFolderTitle)
                        newFolderOpen = false
                        newFolderName = ""
                        newFolderTitle = ""
                    }
                ) { Text("新建") }
            },
            dismissButton = { TextButton(onClick = { newFolderOpen = false }) { Text("取消") } },
        )
    }
}