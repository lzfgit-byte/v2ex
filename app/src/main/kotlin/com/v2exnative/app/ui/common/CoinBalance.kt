package com.v2exnative.app.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.v2exnative.core.data.V2ex

/** 金币图标 + 数量（金/银/铜币），对应 /balance 页余额区的图标样式 */
@Composable
fun CoinBalance(
    iconPath: String,
    value: Int?,
    iconSize: Dp = 20.dp,
    valueFontSize: TextUnit = 18.sp,
) {
    val url = V2ex.client.resolveUrl(iconPath)
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "${value ?: 0}",
            fontSize = valueFontSize,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
