package com.v2exnative.app

import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.ui.accounts.AccountScreen
import com.v2exnative.app.ui.audit.AuditDetailScreen
import com.v2exnative.app.ui.audit.AuditScreen
import com.v2exnative.app.ui.common.NavHostHolder
import com.v2exnative.app.ui.common.RedDot
import com.v2exnative.app.ui.home.HomeScreen
import com.v2exnative.app.ui.hometabs.SortTabsScreen
import com.v2exnative.app.ui.login.LoginScreen
import com.v2exnative.app.ui.member.MemberScreen
import com.v2exnative.app.ui.more.MoreScreen
import com.v2exnative.app.ui.mynodes.MyNodesScreen
import com.v2exnative.app.ui.myfollowing.MyFollowingScreen
import com.v2exnative.app.ui.mytopics.MyTopicsScreen
import com.v2exnative.app.ui.navnodes.NavNodesScreen
import com.v2exnative.app.ui.node.NodeScreen
import com.v2exnative.app.ui.notification.NotificationsScreen
import com.v2exnative.app.ui.profile.ProfileScreen
import com.v2exnative.app.ui.balance.BalanceScreen
import com.v2exnative.app.ui.notes.NoteEditScreen
import com.v2exnative.app.ui.notes.NotesScreen
import com.v2exnative.app.ui.drafts.DraftsScreen
import com.v2exnative.app.ui.uploads.ImgurUploadsScreen
import com.v2exnative.app.ui.proxy.ProxyScreen
import com.v2exnative.app.ui.recent.RecentTopicsScreen
import com.v2exnative.app.ui.rank.RankScreen
import com.v2exnative.app.ui.search.SearchScreen
import com.v2exnative.app.ui.topic.TopicDetailScreen
import com.v2exnative.app.ui.write.WriteScreen
import com.v2exnative.app.ui.block.BlockListScreen
import com.v2exnative.core.data.V2ex
import kotlinx.coroutines.flow.MutableStateFlow

/** 深链待处理路由：MainActivity 写入，导航层消费后清空 */
object DeepLinkHolder {
    val pendingRoute = MutableStateFlow<String?>(null)
}

/** 底部导航仅保留「首页 / 我的」；搜索移到首页标题栏 */
private val TAB_ROUTES = setOf("home", "profile")

/** 帖子进入/退出动画时长（毫秒） */
private const val TOPIC_TRANSITION_MS = 250

fun NavController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * 底部悬浮标签栏（对齐参考样式）：纯白全圆胶囊 + 投影悬浮于内容之上，仅图标、无文字、
 * 均布两半宽；切换时选中图标 spring 弹回原大、取 primary 色（替代 Material3 平直全宽样式）。
 * 胶囊四周留边透明：首页列表从胶囊下方穿过，留边处可见滚动内容（真悬浮投影感）。
 */
@Composable
private fun FloatingTabBar(
    selectedRoute: String?,
    hasUnread: Boolean,
    onSwitch: (String) -> Unit,
) {
    val capsuleShape = RoundedCornerShape(percent = 50)

    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 2.dp, bottom = 10.dp)
            .shadow(8.dp, capsuleShape)
            .clip(capsuleShape)
            .background(MaterialTheme.colorScheme.surface)
            .height(52.dp)
    ) {
        Row(Modifier.fillMaxSize()) {
            TabItem(
                selected = selectedRoute == "home",
                onClick = { onSwitch("home") },
                icon = { tint ->
                    Icon(
                        Icons.Default.Home,
                        contentDescription = "首页",
                        tint = tint,
                        modifier = Modifier.size(28.dp),
                    )
                },
            )
            TabItem(
                selected = selectedRoute == "profile",
                onClick = { onSwitch("profile") },
                icon = { tint ->
                    Box {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "我的",
                            tint = tint,
                            modifier = Modifier.size(28.dp),
                        )
                        if (hasUnread) {
                            RedDot(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = 1.dp))
                        }
                    }
                },
            )
        }
    }
}

/** 单个标签项：图标居中、均布占半宽；选中取 primary 色、spring 弹回原大，未选中缩小为次要色 */
@Composable
private fun RowScope.TabItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val color =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    // 切换特效：选中图标 spring 弹回原大、未选中缩小
    val scale by animateFloatAsState(
        if (selected) 1f else 0.85f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tabScale",
    )
    Box(
        modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.scale(scale)) {
            icon(color)
        }
    }
}

/** 解析 v2exnative:// 深链为应用内路由（对应 V2Fun 的 LinkingConfiguration） */
fun deepLinkRoute(uri: Uri): String? {
    val segments = uri.pathSegments.filter { it.isNotEmpty() }
    return when (uri.host?.lowercase()) {
        "topic" -> segments.firstOrNull()?.let { "topic/$it" }
        "member" -> segments.firstOrNull()?.let { "member/${Uri.decode(it)}" }
        "node" -> segments.firstOrNull()?.let { "node/${Uri.decode(it)}" }
        "search" ->
            uri.getQueryParameter("q")?.let { "search/${Uri.encode(it)}" }
                ?: segments.firstOrNull()?.let { "search/${Uri.encode(it)}" }
        else ->
            when (segments.firstOrNull()) {
                "t" -> segments.getOrNull(1)?.let { "topic/$it" }
                "go" -> segments.getOrNull(1)?.let { "node/${Uri.decode(it)}" }
                "member" -> segments.getOrNull(1)?.let { "member/${Uri.decode(it)}" }
                "search" -> segments.getOrNull(1)?.let { "search/${Uri.encode(it)}" }
                else -> null
            }
    }
}

@Composable
fun V2exNativeApp(settingsRepository: SettingsRepository) {
    val navController = rememberNavController()
    // 供公共组件（HtmlText 等）缺省应用内路由
    NavHostHolder.current = navController
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // 未读提醒红点：profileStore 随响应解析实时刷新，底栏「我的」图标右上提示
    val profile by V2ex.client.profileStore.profile.collectAsState()
    val hasUnreadNotification = (profile?.myNotification ?: 0) > 0

    // 消费深链：启动或运行中收到 v2exnative:// 链接时跳转
    LaunchedEffect(navController) {
        DeepLinkHolder.pendingRoute.collect { route ->
            if (route != null) {
                DeepLinkHolder.pendingRoute.value = null
                navController.navigate(route)
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (currentRoute in TAB_ROUTES) {
                FloatingTabBar(
                    selectedRoute = currentRoute,
                    hasUnread = hasUnreadNotification,
                    onSwitch = { route -> navController.switchTab(route) },
                )
            }
        },
    ) { padding ->
        // 首页列表从胶囊下方穿过（真悬浮）：底部留边置 0，避免列表在胶囊上沿被裁出
        // 一条不透明白带；列表末尾 clearance 由 HomeScreen 的 contentPadding 承担。
        // 其余路由保留底栏留边（详情页操作条等需停在胶囊上方）
        val contentPadding =
            object : PaddingValues {
                override fun calculateTopPadding(): Dp = padding.calculateTopPadding()
                override fun calculateBottomPadding(): Dp =
                    if (currentRoute == "home") 0.dp else padding.calculateBottomPadding()
                override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                    padding.calculateLeftPadding(layoutDirection)
                override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                    padding.calculateRightPadding(layoutDirection)
            }
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(contentPadding),
        ) {
            composable("home") { HomeScreen(navController) }
            composable("search") { SearchScreen(navController) }
            composable("search/{query}") { entry ->
                val query = entry.arguments?.getString("query")?.let { Uri.decode(it) }
                SearchScreen(navController, initialQuery = query)
            }
            composable("profile") { ProfileScreen(navController, settingsRepository) }
            // 帖子进入/退出动画：推入从右滑入、返回从右滑出（原生层级感），前进离开向左滑出
            // reply/hint 可选参数：未读提醒跳转定位到对应回复（hint 为通知载荷纯文本，优先按文本匹配）
            composable(
                "topic/{topicId}?reply={replyId}&hint={hint}",
                enterTransition = {
                    slideInHorizontally(initialOffsetX = { it }) + fadeIn(tween(TOPIC_TRANSITION_MS))
                },
                exitTransition = {
                    slideOutHorizontally(targetOffsetX = { -it / 3 }) + fadeOut(tween(TOPIC_TRANSITION_MS))
                },
                popExitTransition = {
                    slideOutHorizontally(targetOffsetX = { it }) + fadeOut(tween(TOPIC_TRANSITION_MS))
                },
                popEnterTransition = {
                    slideInHorizontally(initialOffsetX = { -it / 4 }) + fadeIn(tween(TOPIC_TRANSITION_MS))
                },
            ) { entry ->
                val topicId = entry.arguments?.getString("topicId")?.toLongOrNull() ?: 0L
                val replyId = entry.arguments?.getString("replyId")?.toLongOrNull()
                val hint = entry.arguments?.getString("hint")?.let { Uri.decode(it) }
                TopicDetailScreen(topicId, navController, replyId, hint)
            }
            composable("node/{nodeName}") { entry ->
                val nodeName = entry.arguments?.getString("nodeName").orEmpty()
                NodeScreen(nodeName, navController)
            }
            composable("member/{username}") { entry ->
                val username = entry.arguments?.getString("username").orEmpty()
                MemberScreen(username, navController)
            }
            composable("notifications") { NotificationsScreen(navController) }
            composable("rank") { RankScreen(navController) }
            composable("blocks") { BlockListScreen(navController) }
            composable("proxy") { ProxyScreen(navController) }
            composable("audit") { AuditScreen(navController) }
            composable("auditDetail") { AuditDetailScreen(navController) }
            composable("balance") { BalanceScreen(navController) }
            composable("notes") { NotesScreen(navController) }
            composable("drafts") { DraftsScreen(navController) }
            composable("imgurUploads") { ImgurUploadsScreen(navController) }
            composable("noteEdit/{noteId}?folder={folder}") { entry ->
                NoteEditScreen(
                    navController,
                    entry.arguments?.getString("noteId")?.toLongOrNull() ?: 0L,
                    entry.arguments?.getString("folder")?.takeIf { it.isNotEmpty() },
                )
            }
            composable("write") { WriteScreen(navController) }
            // 草稿二次编辑：带 draftId 进创作页（预填草稿、改动自动续存）
            composable("write/{draftId}") { entry ->
                val draftId = entry.arguments?.getString("draftId")?.toLongOrNull()
                WriteScreen(navController, draftId = draftId)
            }
            composable("edit/{topicId}") { entry ->
                val topicId = entry.arguments?.getString("topicId")?.toLongOrNull() ?: 0L
                WriteScreen(navController, topicId)
            }
            // edit 可选参数：首页 Tab 行长按 chip 直接以编辑态进入板块编辑页
            composable("sortTabs?edit={edit}") { entry ->
                SortTabsScreen(navController, initialEdit = entry.arguments?.getString("edit") == "1")
            }
            composable("myNodes") { MyNodesScreen(navController) }
            composable("myTopics") { MyTopicsScreen(navController) }
            composable("myFollowing") { MyFollowingScreen(navController) }
            composable("accounts") { AccountScreen(navController) }
            composable("recentTopics") { RecentTopicsScreen(navController) }
            composable("navNodes") { NavNodesScreen(navController) }
            composable("more") { MoreScreen(navController) }
            composable("login") { LoginScreen(navController) }
        }
    }
}
