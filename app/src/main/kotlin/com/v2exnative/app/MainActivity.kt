package com.v2exnative.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.theme.V2exNativeTheme
import com.v2exnative.core.data.V2ex

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        V2ex.init(this)
        val settingsRepository = SettingsRepository(this)
        handleDeepLink(intent)

        setContent {
            val themeMode by settingsRepository.themeMode.collectAsState()
            val darkTheme =
                when (themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
            V2exNativeTheme(darkTheme = darkTheme) {
                V2exNativeApp(settingsRepository)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return
        deepLinkRoute(uri)?.let { DeepLinkHolder.pendingRoute.value = it }
    }
}