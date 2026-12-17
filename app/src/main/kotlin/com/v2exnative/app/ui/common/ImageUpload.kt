package com.v2exnative.app.ui.common

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.launch

/**
 * 「上传图片」按钮（对应 V2Next 脚本发帖/回复的传图功能）：
 * 系统图片选择器 → 读字节 → 上传 Imgur → 回调返回图片直链。
 * 上传期间按钮禁用并显示状态，失败回调错误文案。
 */
@Composable
fun ImageUploadButton(
    onUploaded: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploading by remember { mutableStateOf(false) }

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null || uploading) return@rememberLauncherForActivityResult
            uploading = true
            scope.launch {
                try {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes == null) throw IllegalStateException("读取图片失败")
                    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                    onUploaded(V2ex.client.uploadImageToImgur(bytes, mimeType))
                } catch (error: Exception) {
                    onError(error.message ?: "图片上传失败")
                }
                uploading = false
            }
        }

    OutlinedButton(
        onClick = {
            launcher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        enabled = !uploading,
        modifier = modifier,
    ) {
        Text(
            text = if (uploading) "上传中..." else "上传图片",
            fontSize = 13.sp,
            color =
                if (uploading) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary,
        )
    }
}