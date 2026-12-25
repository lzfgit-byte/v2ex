package com.v2exnative.app

import android.content.Intent
import android.os.Bundle
import android.os.StrictMode
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsControllerCompat
import com.v2exnative.app.checkin.AutoCheckin
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.theme.V2exNativeTheme
import com.v2exnative.app.update.UpdateChecker
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 主线程网络误用兜底检测：只记 logcat 不崩溃，线程问题尽早暴露
        // （节点导航加载失败即主线程阻塞网络被平台拦截所致，见 doc/rules.md）
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyLog().build()
        )

        V2ex.init(this)
        val settingsRepository = SettingsRepository(this)
        handleDeepLink(intent)
        // 启动即恢复登录态（cookie 绑定边缘主机，需探测续用）；不阻塞 UI，
        // 恢复完成后 baseUrl 切到会话主机，后续请求保持登录会话；
        // 恢复完成后补启动自动签到（今日未签到才签到，静默不打扰）
        lifecycleScope.launch {
            V2ex.client.resumeSession()
            // 登录态恢复同样拉取用户标签（标签仅登录/恢复时拉取、增删写回成功后再同步）
            if (V2ex.client.profileStore.profile.value != null) {
                // 会话同步记入多账号列表并标为当前账号（老版本单会话首次升级即迁移、刷新 cookie 快照）
                V2ex.authRepository.captureAccount()
                runCatching { V2ex.tagRepository.refresh() }
                // 登录态恢复同样拉取首页板块配置（板块经记事本条目多设备同步）
                runCatching { V2ex.homeTabsStore.refreshFromNotes() }
            }
            AutoCheckin.runOnLaunch(this@MainActivity)
        }
        // 启动后台静默检查更新：不弹窗，有新版本时「我的」检查更新入口标红点
        lifecycleScope.launch { UpdateChecker.checkSilently() }

        setContent {
            val themeMode by settingsRepository.themeMode.collectAsState()
            val darkTheme =
                when (themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
            V2exNativeTheme(darkTheme = darkTheme) {
                // 状态栏颜色跟随主题背景（亮白/暗 #262626）：主题未设 statusBarColor
                // 时继承系统 Material Light 默认灰，与白色内容不齐
                val backgroundColor = MaterialTheme.colorScheme.background
                LaunchedEffect(darkTheme) {
                    window.statusBarColor = backgroundColor.toArgb()
                    // 状态栏图标颜色随主题底：亮底深图标、暗底浅图标（否则白底白字时钟日期看不见）；
                    // minSdk 26 走 Compat（API 30 以下回退系统标志位）
                    WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !darkTheme
                }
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
