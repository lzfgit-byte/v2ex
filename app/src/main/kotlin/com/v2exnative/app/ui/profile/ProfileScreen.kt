package com.v2exnative.app.ui.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.BuildConfig
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.ui.common.CoinBalance
import com.v2exnative.app.ui.common.HtmlText
import com.v2exnative.app.ui.common.RedDot
import com.v2exnative.app.ui.common.UnreadRed
import com.v2exnative.app.ui.common.openExternal
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.net.AccountStore
import com.v2exnative.core.model.ActivityBar
import com.v2exnative.core.model.Profile

/**
 * 「我的」页（对齐 V2Fun Profile）：用户信息卡 + 图标菜单列表。
 * 登录态入口：主题收藏 / 特别关注 / 未读提醒（带未读红点与计数）；
 * 通用入口：账号管理 / 检查更新 / 最近浏览 / 节点导航 / 网络审计；
 * 「更多」页（列表逐条）收敛低频入口：节点收藏（仅登录态）/ 社区排行 / 屏蔽规则 / 网络代理。
 * 登录态下长按用户卡头像弹出已登录账号下拉，点击列表项切换账号（切换中显示 loading）。
 * 整页下拉刷新：重新探测登录态刷新用户资料/未读数/活跃度，并刷新余额与签到状态。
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
    val accounts by viewModel.accounts.collectAsState()
    val activeUsername by viewModel.activeUsername.collectAsState()
    val switchingUsername by viewModel.switchingUsername.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val checkingIn by viewModel.checkingIn.collectAsState()
    val checkedIn by viewModel.checkedIn.collectAsState()
    val message by viewModel.message.collectAsState()
    val updateMessage by viewModel.updateMessage.collectAsState()
    val updateUrl by viewModel.updateUrl.collectAsState()
    val updateInfo by viewModel.updateInfo.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    // 启动后台检查检出的新版本（红点标识）与手动检查 loading
    val updateAvailable by viewModel.updateAvailable.collectAsState()
    val checkingUpdate by viewModel.checkingUpdate.collectAsState()
    val checkinActivity by viewModel.checkinActivity.collectAsState()
    val refreshing by viewModel.refreshing.collectAsState()
    val context = LocalContext.current
    var confirmSignout by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    // 登录态探测今日签到状态（已签到则按钮显示「已签到」）
    LaunchedEffect(profile != null) {
        if (profile != null) viewModel.probeCheckin()
    }

    // 细顶栏（标注：高度缩掉三分之二）：64dp → 21dp，标题文字同步缩小
    Scaffold(topBar = { SlimTopBar() }) { padding ->
        updateMessage?.let { updateText ->
            // 自定义弹窗：日志区独立限高滚动，按钮行固定在滚动区外永不被挤出
            Dialog(
                onDismissRequest = viewModel::clearUpdate,
                properties = DialogProperties(),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(24.dp),
                ) {
                    Column {
                        Text(
                            "检查更新",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(updateText, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                        updateInfo?.let { release ->
                            Spacer(Modifier.height(8.dp))
                            if (release.notesHtml.isNotBlank()) {
                                // 更新日志：错过版本合并展示（版本标题 + 正文），
                                // 与正文/回复同一解析链渲染，限高独立滚动
                                Box(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .heightIn(max = 320.dp)
                                            .verticalScroll(rememberScrollState()),
                                ) {
                                    HtmlText(
                                        html = release.notesHtml,
                                        fontSize = 13.sp,
                                        textColor = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            } else {
                                Text(
                                    "该版本没有更新日志",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        downloadProgress?.let { percent ->
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "下载中 $percent%",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            // 应用内下载：流式下载 APK 后调系统安装器；下载中禁用防重复点击
                            if (updateInfo != null) {
                                TextButton(
                                    onClick = { viewModel.downloadUpdate(context) },
                                    enabled = downloadProgress == null,
                                ) {
                                    Text("应用内下载")
                                }
                            }
                            TextButton(
                                onClick = {
                                    updateUrl?.let { openExternal(context, it) }
                                    viewModel.clearUpdate()
                                }
                            ) {
                                Text(if (updateUrl != null) "浏览器打开" else "知道了")
                            }
                        }
                    }
                }
            }
        }
        // 整页下拉刷新：用户卡与功能区同列滚动，下拉即重新探测登录态刷新相关数据
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .verticalScroll(rememberScrollState()),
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
                        // 已保存账号时提供切换入口（免重输密码换回账号）
                        if (accounts.isNotEmpty()) {
                            TextButton(onClick = { navController.navigate("accounts") }) {
                                Text("账号管理")
                            }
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
                    activity = checkinActivity,
                    accounts = accounts,
                    activeUsername = activeUsername,
                    switchingUsername = switchingUsername,
                    onSwitchAccount = viewModel::switchTo,
                )
                Spacer(Modifier.height(8.dp))
            }

            // 图标菜单（登录态专属入口在前）：双列紧凑网格，单列长列表太空太长
            val menuItems =
                buildList {
                    if (currentProfile != null) {
                        add(MenuSpec(Icons.Default.Bookmark, "主题收藏", null, "myTopics"))
                        add(MenuSpec(Icons.Default.FavoriteBorder, "特别关注", null, "myFollowing"))
                        add(MenuSpec(Icons.Default.Notifications, "未读提醒", currentProfile.myNotification, "notifications"))
                    }
                    add(MenuSpec(Icons.Default.People, "账号管理", null, "accounts"))
                    add(
                        MenuSpec(
                            Icons.Default.SystemUpdate,
                            "检查更新",
                            null,
                            null,
                            viewModel::checkUpdate,
                            dot = updateAvailable != null,
                            checking = checkingUpdate,
                        )
                    )
                    add(MenuSpec(Icons.Default.History, "最近浏览", null, "recentTopics"))
                    add(MenuSpec(Icons.Default.Navigation, "节点导航", null, "navNodes"))
                    add(MenuSpec(Icons.Default.EditNote, "记事本", null, "notes"))
                    add(MenuSpec(Icons.Default.Drafts, "草稿", null, "drafts"))
                    add(MenuSpec(Icons.Default.Image, "图片上传记录", null, "imgurUploads"))
                    add(MenuSpec(Icons.Default.Analytics, "网络审计", null, "audit"))
                    // 低频入口收敛进「更多」页（列表逐条展示）
                    add(MenuSpec(Icons.Default.MoreHoriz, "更多", null, "more"))
                }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                menuItems.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { spec ->
                            MenuTile(
                                spec,
                                onClick = {
                                    spec.action?.invoke()
                                        ?: spec.route?.let { navController.navigate(it) }
                                },
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (currentProfile != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { confirmSignout = true },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                ) {
                    Text("退出登录")
                }

                if (confirmSignout) {
                    AlertDialog(
                        onDismissRequest = { confirmSignout = false },
                        title = { Text("退出登录") },
                        text = { Text("确认退出当前账号？") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    confirmSignout = false
                                    viewModel.signout()
                                }
                            ) {
                                Text("退出")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmSignout = false }) {
                                Text("取消")
                            }
                        },
                    )
                }

                // 版本页脚居中（对齐标注）
                Text(
                    text = "V2EX Native · ${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            }
        }
    }
}

/** 细顶栏：高度缩掉 Material3 TopAppBar 的三分之二（64dp → 21dp），标题 13sp 中等字重左对齐 */
@Composable
private fun SlimTopBar() {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(21.dp)
                .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "我的",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

/** 用户信息卡：头像（长按弹出账号切换下拉）+ 用户名/格言 + 「个人主页 ›」链接 + 余额 + 侧栏活跃度进度条 */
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
    activity: ActivityBar?,
    accounts: List<AccountStore.Account>,
    activeUsername: String?,
    switchingUsername: String?,
    onSwitchAccount: (String) -> Unit,
) {
    // 长按头像弹开的账号切换下拉（仅登录态可见）
    var accountMenuExpanded by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 6.dp))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 长按头像弹出已登录账号下拉：点击列表项切换账号（切换中显示 loading）
                Box(
                    modifier =
                        Modifier.size(40.dp)
                            .clip(CircleShape)
                            .pointerInput(Unit) {
                                detectTapGestures(onLongPress = { accountMenuExpanded = true })
                            },
                ) {
                    AsyncImage(
                        model = profile.avatar,
                        contentDescription = profile.username,
                        placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                        error = painterResource(R.drawable.ic_avatar_placeholder),
                        modifier = Modifier.fillMaxSize(),
                    )
                    DropdownMenu(
                        expanded = accountMenuExpanded,
                        onDismissRequest = { accountMenuExpanded = false },
                    ) {
                        accounts.forEach { account ->
                            val isCurrent = account.username == activeUsername
                            val switching = switchingUsername == account.username
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = account.username,
                                        fontSize = 15.sp,
                                        fontWeight =
                                            if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    accountMenuExpanded = false
                                    onSwitchAccount(account.username)
                                },
                                enabled = switchingUsername == null,
                                leadingIcon = {
                                    AsyncImage(
                                        model = account.avatarUrl,
                                        contentDescription = null,
                                        placeholder = painterResource(
                                            R.drawable.ic_avatar_placeholder
                                        ),
                                        error = painterResource(R.drawable.ic_avatar_placeholder),
                                        modifier = Modifier.size(24.dp).clip(CircleShape),
                                    )
                                },
                                trailingIcon = {
                                    when {
                                        switching ->
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        isCurrent ->
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                    }
                                },
                            )
                        }
                    }
                }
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
            // 金币 + 主题切换合并为一行：金币在左（点击进余额页），主题切换靠右
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 金币图标 + 数量（对应 /balance 页余额区样式）；点击进余额获取历史页
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.clickable(onClick = onOpenBalance),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoinBalance("/static/img/gold@2x.png", profile.gold)
                    CoinBalance("/static/img/silver@2x.png", profile.silver)
                    CoinBalance("/static/img/bronze@2x.png", profile.bronze)
                }
                Spacer(Modifier.weight(1f))
                // 主题切换：单个按钮点击循环（浅色→深色→跟随系统），显示当前模式
                OutlinedButton(
                    onClick = { onThemeModeChange(themeMode.next()) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Default.BrightnessMedium,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(themeMode.label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(4.dp))
            // 侧栏活跃度进度条（#member-activity，与签到无关）：轨道浅灰、填充档位色从页面样式表解析，旁标百分比
            activity?.let { bar ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFFF0F0F0)),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            Modifier.fillMaxWidth(bar.percent / 100f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    // 颜色自页面样式表解析：异常兜底深色，避免简写/非法值崩溃
                                    runCatching { Color(android.graphics.Color.parseColor(bar.colorHex)) }
                                        .getOrDefault(Color(0xFF333333))
                                )
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${bar.percent}%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 菜单瓦片规格：图标 + 标题 + 未读角标（null 无）+ 路由；dot 仅红点标识（无计数）、checking 检查中 loading */
private data class MenuSpec(
    val icon: ImageVector,
    val title: String,
    val badge: Int?,
    val route: String?,
    /** 非路由入口（如检查更新）直接回调 */
    val action: (() -> Unit)? = null,
    /** 仅红点标识（如检查更新有新版本，无计数） */
    val dot: Boolean = false,
    /** 进行中（如手动检查更新）：图标位显示 loading 并禁止重复点击 */
    val checking: Boolean = false,
)

/** 菜单瓦片：双列紧凑样式（base200 底、12dp 圆角、48dp 高），图标 + 标题居中；未读红点 + 计数、仅红点标识、检查中 loading */
@Composable
private fun RowScope.MenuTile(spec: MenuSpec, onClick: () -> Unit) {
    Row(
        modifier =
            Modifier.weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = !spec.checking, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (spec.checking) {
            // 手动检查更新进行中：图标位换 loading 指示器
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = spec.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val badge = spec.badge
        if (badge != null && badge > 0) {
            Spacer(Modifier.width(4.dp))
            RedDot()
            Spacer(Modifier.width(2.dp))
            Text(
                text = badge.toString(),
                fontSize = 12.sp,
                color = UnreadRed,
                fontWeight = FontWeight.Medium,
            )
        } else if (spec.dot) {
            // 有新版本红点标识（无计数）
            Spacer(Modifier.width(4.dp))
            RedDot()
        }
    }
}
