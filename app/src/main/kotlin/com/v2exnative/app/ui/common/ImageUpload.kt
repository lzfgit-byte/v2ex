package com.v2exnative.app.ui.common

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.launch

/**
 * 「图片」上传主色圆钮（对应 V2Fun 的 UploadImageButton）：
 * 系统图片选择器 → 读字节 → 上传 Imgur → 回调返回图片直链。
 * 上传期间禁用并显示状态，失败回调错误文案。
 * [iconOnly] 纯图标态（回复框按钮行）：无底色 IconButton，上传中主色示忙。
 */
@Composable
fun ImageUploadButton(
    onUploaded: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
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
                    onError(ErrorText.describe(error, "图片上传失败"))
                }
                uploading = false
            }
        }

    if (iconOnly) {
        IconButton(
            modifier = modifier,
            enabled = !uploading,
            onClick = {
                launcher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
        ) {
            Icon(
                Icons.Default.Image,
                contentDescription = if (uploading) "上传中" else "图片",
                tint =
                    if (uploading) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        return
    }

    Row(
        modifier =
            modifier.clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primary)
                .clickable(enabled = !uploading) {
                    launcher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            Icons.Default.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = if (uploading) "上传中..." else "图片",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
