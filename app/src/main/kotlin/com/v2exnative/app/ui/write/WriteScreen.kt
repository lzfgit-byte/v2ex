package com.v2exnative.app.ui.write

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.HtmlText
import com.v2exnative.app.ui.common.ImageUploadButton
import com.v2exnative.app.ui.common.NodePickerOverlay
import com.v2exnative.app.ui.common.PrimaryPillButton
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.parse.ContentPreview
import java.util.Base64
import kotlin.math.max
import kotlin.math.min

/** 创作新主题：节点选择 + 标题 + 正文（格式切换）+ 发布 + 存为草稿；
 *  带 topicId 为编辑模式（预填原帖、保存编辑）；带 draftId 为草稿二次编辑（改动自动续存） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteScreen(
    navController: NavController,
    topicId: Long? = null,
    draftId: Long? = null,
) {
    val context = LocalContext.current
    val viewModel: WriteViewModel =
        viewModel(factory = vmFactory { WriteViewModel(context, topicId, draftId) })
    val state by viewModel.uiState.collectAsState()
    var showNodePicker by remember { mutableStateOf(false) }
    // 正文预览开关：顶栏「预览/编辑」切换，预览按所选语法渲染正文（与正文/回复同一解析链）
    var previewMode by remember { mutableStateOf(false) }
    // 发布主题二次确认：弹窗确认后才真正提交
    var confirmPublish by remember { mutableStateOf(false) }
    // 正文用 TextFieldValue 承载选区（+ Base64 需要）
    var contentValue by remember { mutableStateOf(TextFieldValue()) }
    var prefilled by remember { mutableStateOf(false) }

    // 编辑预填 / 新帖草稿：正文注入输入框一次（输入框承载选区，不随 state 回流覆盖输入）
    LaunchedEffect(state.content) {
        if (!prefilled && state.content.isNotEmpty()) {
            contentValue = TextFieldValue(state.content)
            prefilled = true
        }
    }

    // 发布成功：回到首页并打开新帖
    LaunchedEffect(Unit) {
        viewModel.published.collect { topicId ->
            navController.navigate("topic/$topicId") {
                // 草稿二次编辑的路由带参数，按对应路由回退
                popUpTo(if (draftId != null) "write/{draftId}" else "write") { inclusive = true }
            }
        }
    }

    // 编辑保存成功：回详情页重拉（替换旧详情条目，返回栈保持原路）
    LaunchedEffect(Unit) {
        viewModel.edited.collect { id ->
            navController.navigate("topic/$id") {
                popUpTo("topic/$id") { inclusive = true }
            }
        }
    }

    // 草稿同步结果提示（新建/更新记事本草稿、失败）
    LaunchedEffect(Unit) {
        viewModel.notice.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val pendingDup by viewModel.pendingDup.collectAsState()

    // 图片上传回写：正文承载于 contentValue（选区），上传成功在光标处插入 markdown 图片语法
    // 并同步 VM 内容（仅改 uiState.content 不回流输入框，表现为退出重进才显示）
    val insertUploadedImage: (String) -> Unit = { link ->
        val text = contentValue.text
        val at = contentValue.selection.end.coerceIn(0, text.length)
        val inserted = " ![img](" + link + ") "
        val next = text.substring(0, at) + inserted + text.substring(at)
        contentValue = TextFieldValue(text = next, selection = TextRange(at + inserted.length))
        viewModel.onContentChange(next)
    }

    // 存为草稿标题重复确认：更新既有记事本草稿 / 另新建一条
    pendingDup?.let { dup ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("草稿已存在") },
            text = { Text("记事本中已有同标题草稿「${dup.title}」，是否更新该条目？选「新建」则另建一条。") },
            confirmButton = {
                TextButton(onClick = { viewModel.resolveDuplicate(true) }) { Text("更新") }
            },
            dismissButton = { TextButton(onClick = { viewModel.resolveDuplicate(false) }) { Text("新建") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.editing) "编辑主题" else "创作新主题") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { previewMode = !previewMode }) {
                        Text(if (previewMode) "编辑" else "预览")
                    }
                    // 显式存为草稿：首次新建条目；二次编辑更新该条目（后续改动自动续存）
                    if (!viewModel.editing) {
                        Text(
                            text = "存为草稿",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier =
                                Modifier.padding(horizontal = 12.dp)
                                    .clickable { viewModel.saveDraft() },
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (viewModel.editing && state.loading) {
            Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                FullScreenLoading()
            }
            return@Scaffold
        }
        Column(
            modifier =
                Modifier.padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        ) {
            Text(
                text = "节点",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            // 只读字段框：点击打开节点选择器（输入框会吞点击，故自绘）
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                        .clickable { showNodePicker = true }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                Text(
                    text = state.nodeDisplay.ifEmpty { "请选择主题节点" },
                    fontSize = 16.sp,
                    color =
                        if (state.nodeDisplay.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "标题",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(text = "请输入标题", color = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                singleLine = true,
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "正文",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                // 编辑页：站点编辑表单无语法字段，不提供语法切换（保存不送 syntax）
                if (!viewModel.editing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SyntaxOption(
                            label = "V2EX 原生格式",
                            selected = state.syntax == "default",
                            onClick = { viewModel.onSyntaxChange("default") },
                        )
                        SyntaxOption(
                            label = "Markdown",
                            selected = state.syntax == "markdown",
                            onClick = { viewModel.onSyntaxChange("markdown") },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (previewMode) {
                // 预览面板：与正文/回复同一解析链（markdown 转换、图片/base64 处理、表情与链接点击）
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                ) {
                    if (contentValue.text.isBlank()) {
                        Text(
                            text = "预览：正文为空",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        HtmlText(
                            html = ContentPreview.render(contentValue.text, state.syntax),
                            fontSize = 14.sp,
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = contentValue,
                    onValueChange = {
                        contentValue = it
                        viewModel.onContentChange(it.text)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    placeholder = {
                        Text(
                            text = "标题如果能够表达完整内容，则正文可以为空",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                PrimaryPillButton(
                    text = "+ Base64",
                    onClick = {
                        val selection = contentValue.selection
                        val start = min(selection.start, selection.end)
                        val end = max(selection.start, selection.end)
                        if (start == end) {
                            Toast.makeText(context, "请选择文字后再点击", Toast.LENGTH_SHORT).show()
                        } else {
                            val encoded =
                                Base64.getEncoder()
                                    .encodeToString(
                                        contentValue.text.substring(start, end).toByteArray()
                                    )
                            val next =
                                contentValue.text.substring(0, start) +
                                    encoded +
                                    contentValue.text.substring(end)
                            contentValue = TextFieldValue(text = next)
                            viewModel.onContentChange(next)
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                ImageUploadButton(onUploaded = insertUploadedImage, onError = viewModel::reportError)
            }

            state.error?.let {
                Spacer(Modifier.height(8.dp))
                Text(text = it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(16.dp))
            // 发布主题：foreground 色全圆大按钮
            androidx.compose.foundation.layout.Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.onSurface)
                        .clickable(enabled = !state.submitting) {
                            // 编辑模式为保存编辑，直接提交；发布主题才二次确认
                            if (viewModel.editing) viewModel.submit() else confirmPublish = true
                        }
                        .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text =
                        when {
                            state.submitting -> if (viewModel.editing) "保存中..." else "发布中..."
                            viewModel.editing -> "保存"
                            else -> "发布主题"
                        },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.background,
                )
            }
        }
    }

    // 发布前二次确认：询问是否确认发送
    if (confirmPublish) {
        AlertDialog(
            onDismissRequest = { confirmPublish = false },
            title = { Text("确认发送") },
            text = {
                Text(
                    text =
                        if (state.title.isBlank()) "是否确认发送该主题？"
                        else "是否确认发送主题「${state.title.trim()}」？",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmPublish = false
                        viewModel.submit()
                    }
                ) {
                    Text("发送")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPublish = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showNodePicker) {
        NodePickerOverlay(
            onSelect = { node ->
                viewModel.onNodeSelected(node)
                showNodePicker = false
            },
            onDismiss = { showNodePicker = false },
        )
    }
}

@Composable
private fun SyntaxOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        color =
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick),
    )
}
