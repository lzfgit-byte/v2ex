package com.v2exnative.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.ui.home.HomeScreen
import com.v2exnative.app.ui.login.LoginScreen
import com.v2exnative.app.ui.node.NodeScreen
import com.v2exnative.app.ui.profile.ProfileScreen
import com.v2exnative.app.ui.search.SearchScreen
import com.v2exnative.app.ui.topic.TopicDetailScreen

private val TAB_ROUTES = setOf("home", "search", "profile")

fun NavController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun V2exNativeApp(settingsRepository: SettingsRepository) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute in TAB_ROUTES) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == "home",
                        onClick = { navController.switchTab("home") },
                        icon = { Icon(Icons.Default.Home, contentDescription = "首页") },
                        label = { Text("首页") },
                    )
                    NavigationBarItem(
                        selected = currentRoute == "search",
                        onClick = { navController.switchTab("search") },
                        icon = { Icon(Icons.Default.Search, contentDescription = "搜索") },
                        label = { Text("搜索") },
                    )
                    NavigationBarItem(
                        selected = currentRoute == "profile",
                        onClick = { navController.switchTab("profile") },
                        icon = { Icon(Icons.Default.Person, contentDescription = "我的") },
                        label = { Text("我的") },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") { HomeScreen(navController) }
            composable("search") { SearchScreen(navController) }
            composable("profile") { ProfileScreen(navController, settingsRepository) }
            composable("topic/{topicId}") { entry ->
                val topicId = entry.arguments?.getString("topicId")?.toLongOrNull() ?: 0L
                TopicDetailScreen(topicId, navController)
            }
            composable("node/{nodeName}") { entry ->
                val nodeName = entry.arguments?.getString("nodeName").orEmpty()
                NodeScreen(nodeName, navController)
            }
            composable("login") { LoginScreen(navController) }
        }
    }
}