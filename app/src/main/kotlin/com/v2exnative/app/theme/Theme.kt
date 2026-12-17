package com.v2exnative.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF00796B),
        onPrimary = Color.White,
        secondary = Color(0xFF00897B),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF4DB6AC),
        onPrimary = Color(0xFF00382E),
        secondary = Color(0xFF80CBC4),
    )

@Composable
fun V2exNativeTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}