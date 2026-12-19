package com.v2exnative.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 未读红点色（对齐 V2Fun Badge 默认红） */
val UnreadRed = Color(0xFFFF411C)

/** 未读红点：8dp 全圆红点（底栏「我的」图标 / 未读提醒行） */
@Composable
fun RedDot(modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(8.dp).clip(CircleShape).background(UnreadRed))
}