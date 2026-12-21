package com.v2exnative.app.ui.common

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.launch

/**
 * 用户名旁的标签（V2Next 约定，数据存站点记事本 "--用户标签--" 条目）：
 * 红色标签 chip 点击删除（带确认），"+ 标签" 弹窗输入新建；写回失败回滚并提示。
 * 仅登录后可见；[showAdd] 为 false 且无标签时不占位（回复行用）；
 * [canEdit] 为 false 时 chip 纯展示不可点（回复行：增删走用户主页）。
 * chip 尺寸与详情页 OP 徽章统一：固定物理大小（10sp/12sp lineHeight + fontScale 补偿），
 * 不随系统字号放大。
 * 标签与用户名同行：作为用户名所在 Row 的子项插入（间距由调用方/外层 Arrangement 控制）。
 */
@Composable
fun UserTagChips(
    username: String,
    showAdd: Boolean = true,
    canEdit: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val profile by V2ex.client.profileStore.profile.collectAsState()
    val tags by V2ex.tagRepository.tags.collectAsState()
    if (profile == null) return
    val userTags = tags[username].orEmpty()
    if (userTags.isEmpty() && !showAdd) return

    val context = LocalContext.current
    // 系统字号补偿：标签 chip 按固定 10sp/12sp lineHeight 渲染（不随字号放大），
    // 与详情页 OP 徽章同规格统一尺寸
    val scale = context.resources.configuration.fontScale.coerceAtLeast(0.5f)
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        userTags.forEach { tag ->
            Text(
                text = tag,
                fontSize = 10.sp * (1f / scale),
                lineHeight = 12.sp * (1f / scale),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.error,
                modifier =
                    Modifier.background(
                        MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                        RoundedCornerShape(4.dp),
                    )
                        .then(if (canEdit) Modifier.clickable { deleting = tag } else Modifier)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        if (showAdd) {
            Text(
                text = "+ 标签",
                fontSize = 10.sp * (1f / scale),
                lineHeight = 12.sp * (1f / scale),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(4.dp),
                    )
                        .clickable { adding = true }
                        .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }

    if (adding) {
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("添加标签") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "用户：$username",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("标签内容") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val tag = value.trim()
                        adding = false
                        when {
                            tag.isEmpty() ->
                                Toast.makeText(context, "请输入标签", Toast.LENGTH_SHORT).show()
                            tag in userTags ->
                                Toast.makeText(context, "标签已存在！", Toast.LENGTH_SHORT).show()
                            else ->
                                scope.launch {
                                    if (!V2ex.tagRepository.addTag(username, tag)) {
                                        Toast.makeText(context, "标签添加失败！", Toast.LENGTH_SHORT)
                                            .show()
                                    }
                                }
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { adding = false }) { Text("取消") }
            },
        )
    }

    deleting?.let { tag ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除标签") },
            text = { Text("确定删除「$tag」？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        scope.launch {
                            if (!V2ex.tagRepository.removeTag(username, tag)) {
                                Toast.makeText(context, "标签删除失败！", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}
