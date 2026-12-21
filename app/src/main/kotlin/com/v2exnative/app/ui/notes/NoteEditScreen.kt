package com.v2exnative.app.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.vmFactory
import kotlinx.coroutines.launch

/**
 * 记事编辑：正文整块文本（标题由站点取首行）；文件夹归属选择（站点原生 parent_id）；
 * 顶栏保存 / 删除（带确认）。folder 为进入时所在文件夹（null=根）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditScreen(
    navController: NavController,
    noteId: Long,
    folder: String? = null,
    viewModel: NotesViewModel = viewModel(factory = vmFactory { NotesViewModel() }),
) {
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf(false) }
    var parentFolder by remember { mutableStateOf(folder) }
    var folderPickerOpen by remember { mutableStateOf(false) }
    val folders by viewModel.folders.collectAsState()

    LaunchedEffect(noteId) { content = viewModel.editorContent(noteId) }
    LaunchedEffect(Unit) { viewModel.loadFolders() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (noteId > 0) "编辑记事" else "新建记事") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val parentId = folders.firstOrNull { it.name == parentFolder }?.id
                                if (viewModel.save(noteId, content.orEmpty(), parentId)) {
                                    navController.popBackStack()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "保存")
                    }
                    if (noteId > 0) {
                        IconButton(onClick = { pendingDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val text = content
        if (text == null) {
            Column(
                modifier = Modifier.padding(padding).fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
                // 文件夹归属：站点原生 parent_id（根 / 各文件夹），弹窗选择
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "文件夹",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (parentFolder == null) "/（根）" else "/$parentFolder",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier.clickable { folderPickerOpen = true }
                                .padding(vertical = 6.dp),
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
                )
            }
        }
    }

    // 文件夹归属选择
    if (folderPickerOpen) {
        AlertDialog(
            onDismissRequest = { folderPickerOpen = false },
            title = { Text("选择文件夹") },
            text = {
                Column {
                    val options = listOf<String?>(null) + folders.map { it.name }
                    options.forEach { name ->
                        val label = if (name == null) "/（根）" else "/$name"
                        Text(
                            text = label + if (parentFolder == name) "（当前）" else "",
                            fontSize = 15.sp,
                            color =
                                if (parentFolder == name) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        parentFolder = name
                                        folderPickerOpen = false
                                    }
                                    .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { folderPickerOpen = false }) { Text("取消") } },
        )
    }

    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (viewModel.delete(noteId)) navController.popBackStack()
                        }
                    }
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = false }) {
                    Text("取消")
                }
            },
            title = { Text("删除记事？") },
            text = { Text("将彻底删除该条目") },
        )
    }
}