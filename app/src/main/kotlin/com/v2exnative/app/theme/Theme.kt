package com.v2exnative.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 设计令牌补充项（Material3 色板之外）：见 doc/ui.md §1.1。
 * primarySoft = primary 10% 透明（投票胶囊底）。
 */
data class V2exColors(
    val heart: Color,
    val starActive: Color,
    val primarySoft: Color,
)

private val LightExtra =
    V2exColors(
        heart = Color(0xFFF91880),
        starActive = Color(0xFFFADB14),
        primarySoft = Color(0x1A1D9BF0),
    )

private val DarkExtra =
    V2exColors(
        heart = Color(0xFFF91880),
        starActive = Color(0xFFFADB14),
        primarySoft = Color(0x1A1D9BF0),
    )

val LocalV2exColors = staticCompositionLocalOf { LightExtra }

/** V2Fun 默认配色：白底黑字 + 蓝色强调（亮）/ 深灰底（暗） */
private val LightColors =
    lightColorScheme(
        primary = Color(0xFF1D9BF0),
        onPrimary = Color.White,
        secondary = Color(0xFF1D9BF0),
        onSecondary = Color.White,
        background = Color.White,
        onBackground = Color(0xFF0F1419),
        surface = Color.White,
        onSurface = Color(0xFF0F1419),
        surfaceVariant = Color(0xFFEFF3F4),
        onSurfaceVariant = Color(0xFF536471),
        outline = Color(0xFFEFF3F4),
        outlineVariant = Color(0xFFEFF3F4),
        error = Color(0xFFFF4D4F),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF1D9BF0),
        onPrimary = Color.White,
        secondary = Color(0xFF1D9BF0),
        onSecondary = Color.White,
        background = Color(0xFF262626),
        onBackground = Color(0xFFDBDBDB),
        surface = Color(0xFF262626),
        onSurface = Color(0xFFDBDBDB),
        surfaceVariant = Color(0xFF202327),
        onSurfaceVariant = Color(0xFF808080),
        outline = Color(0xFF2F3336),
        outlineVariant = Color(0xFF2F3336),
        error = Color(0xFFFF4D4F),
    )

@Composable
fun V2exNativeTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalV2exColors provides if (darkTheme) DarkExtra else LightExtra
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}