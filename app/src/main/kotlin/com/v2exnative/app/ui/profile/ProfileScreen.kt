package com.v2exnative.app.ui.profile

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.BuildConfig
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.ui.common.CoinBalance
import com.v2exnative.app.ui.common.RedDot
import com.v2exnative.app.ui.common.UnreadRed
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.model.Profile

/**
 * 「我的」页（对齐 V2Fun Profile）：用户信息卡 + 图标菜单列表。
 * 登录态入口：节点收藏 / 主题收藏 / 特别关注 / 未读提醒（带未读红点与计数）；
 * 通用入口：历史最热 / 最近浏览 / 节点导航 / 社区排行 / 屏蔽规则 / 网络代理 / 网络审计。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    navController: NavController,
    settingsRepository: SettingsRepository,
    viewModel: ProfileViewModel =
        viewModel(factory = vmFactory { ProfileViewModel(settingsRepository) }),
) {
    val profile by viewModel.profile.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val checkingIn by viewModel.checkingIn.collectAsState()
    val checkedIn by viewModel.checkedIn.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    // 登录态探测今日签到状态（已签到则按钮显示「已签到」）
    LaunchedEffect(profile != null) {
        if (profile != null) viewModel.probeCheckin()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("我的") }) }) { padding ->
        Column(
            modifier =
                Modifier.padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val currentProfile = profile
            if (currentProfile == null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("未登录", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "登录后可签到、回复、收藏帖子",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { navController.navigate("login") }) {
                            Text("登录")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else {
                ProfileCard(
                    currentProfile,
                    onOpenMember = {
                        navController.navigate("member/${currentProfile.username}")
                    },
                    onOpenBalance = { navController.navigate("balance") },
                    checkingIn = checkingIn,
                    checkedIn = checkedIn,
                    onCheckin = viewModel::checkin,
                    themeMode = themeMode,
                    onThemeModeChange = viewModel::setThemeMode,
                )
                Spacer(Modifier.height(8.dp))
            }

            // 图标菜单（登录态专属入口在前）
            Column {
                if (currentProfile != null) {
                    MenuRow(
                        icon = Icons.Default.AccountTree,
                        title = "节点收藏",
                        onClick = { navController.navigate("myNodes") },
                    )
                    MenuRow(
                        icon = Icons.Default.Bookmark,
                        title = "主题收藏",
                        onClick = { navController.navigate("myTopics") },
                    )
                    MenuRow(
                        icon = Icons.Default.FavoriteBorder,
                        title = "特别关注",
                        onClick = { navController.navigate("myFollowing") },
                    )
                    MenuRow(
                        icon = Icons.Default.Notifications,
                        title = "未读提醒",
                        badge = currentProfile.myNotification,
                        onClick = { navController.navigate("notifications") },
                    )
                }
                MenuRow(
                    icon = Icons.Default.Whatshot,
                    title = "历史最热",
                    onClick = { navController.navigate("hotest") },
                )
                MenuRow(
                    icon = Icons.Default.History,
                    title = "最近浏览",
                    onClick = { navController.navigate("recentTopics") },
                )
                MenuRow(
                    icon = Icons.Default.Navigation,
                    title = "节点导航",
                    onClick = { navController.navigate("navNodes") },
                )
                MenuRow(
                    icon = Icons.Default.Star,
                    title = "社区排行",
                    onClick = { navController.navigate("rank") },
                )
                MenuRow(
                    icon = Icons.Default.Block,
                    title = "屏蔽规则",
                    onClick = { navController.navigate("blocks") },
                )
                MenuRow(
                    icon = Icons.Default.EditNote,
                    title = "记事本",
                    onClick = { navController.navigate("notes") },
                )
                MenuRow(
                    icon = Icons.Default.Drafts,
                    title = "草稿",
                    onClick = { navController.navigate("drafts") },
                )
                MenuRow(
                    icon = Icons.Default.Image,
                    title = "图片上传记录",
                    onClick = { navController.navigate("imgurUploads") },
                )
                MenuRow(
                    icon = Icons.Default.Public,
                    title = "网络代理",
                    onClick = { navController.navigate("proxy") },
                )
                MenuRow(
                    icon = Icons.Default.Analytics,
                    title = "网络审计",
                    onClick = { navController.navigate("audit") },
                )
            }

            if (currentProfile != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = viewModel::signout,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("退出登录")
                }

                Text(
                    text = "V2EX Native · ${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

/** 用户信息卡：头像 + 用户名/格言 + 「个人主页 ›」链接 + 余额 */
@Composable
private fun ProfileCard(
    profile: Profile,
    onOpenMember: () -> Unit,
    onOpenBalance: () -> Unit,
    checkingIn: Boolean,
    checkedIn: Boolean,
    onCheckin: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = profile.avatar,
                    contentDescription = profile.username,
                    modifier = Modifier.size(40.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = profile.username,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    profile.motto?.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            text = it,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                // 签到小按钮紧跟头像/名字；今日已签到显示「已签到」并禁用
                Button(
                    onClick = onCheckin,
                    enabled = !checkingIn && !checkedIn,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text(
                        text =
                            when {
                                checkingIn -> "签到中..."
                                checkedIn -> "已签到"
                                else -> "签到"
                            },
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.clickable(onClick = onOpenMember),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "个人主页",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // 金币图标 + 数量（对应 /balance 页余额区样式）；点击进余额获取历史页
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.clickable(onClick = onOpenBalance),
            ) {
                CoinBalance("/static/img/gold@2x.png", profile.gold)
                CoinBalance("/static/img/silver@2x.png", profile.silver)
                CoinBalance("/static/img/bronze@2x.png", profile.bronze)
            }
            Spacer(Modifier.height(10.dp))
            // 主题模式：三个内联按钮（跟随系统 / 浅色 / 深色），选中项 primary 高亮
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = themeMode == mode
                    OutlinedButton(
                        onClick = { onThemeModeChange(mode) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp),
                        border =
                            BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                contentColor =
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                    ) {
                        Text(
                            mode.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/** 菜单行（V2Fun ListItem 样式）：56dp 高、24dp 图标、17sp 中等字重标签、右侧角标 */
@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    badge: Int? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .height(56.dp)
                .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(24.dp))
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (badge != null && badge > 0) {
            // 未读红点 + 未读数（红色）：红点提醒、数字供查看数量
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 8.dp),
            ) {
                RedDot()
                Spacer(Modifier.width(4.dp))
                Text(
                    text = badge.toString(),
                    fontSize = 12.sp,
                    color = UnreadRed,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
