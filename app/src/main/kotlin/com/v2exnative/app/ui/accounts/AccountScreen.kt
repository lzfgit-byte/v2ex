package com.v2exnative.app.ui.accounts

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.core.data.net.AccountStore

/**
 * 账号管理页：已保存账号列表（头像 + 用户名 + 当前账号标记 + 今日签到状态），点行切换账号
 * （切换中该行显示 loading），行尾签到按钮（当前账号直接签到、其他账号临时换回会话签到后
 * 恢复原会话；签到中显示 loading，今日已签到显示「已签到」）与删除入口（确认框、仅移除本机记录）；
 * 进入页面自动逐个探测各账号今日签到状态（探测中锁定行交互，结束后恢复原会话）；
 * 底部「添加账号」：当前会话先记入列表再清本地会话，跳登录页添加新账号。
 * 空态引导登录第一个账号。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    navController: NavController,
    viewModel: AccountViewModel = viewModel(),
) {
    val accounts by viewModel.accounts.collectAsState()
    val activeUsername by viewModel.activeUsername.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val switchingUsername by viewModel.switchingUsername.collectAsState()
    val checkingUsername by viewModel.checkingUsername.collectAsState()
    val checkinStates by viewModel.checkinStates.collectAsState()
    val probing by viewModel.probing.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current
    var removingUsername by remember { mutableStateOf<String?>(null) }

    // 进入页面自动探测各账号今日签到状态
    LaunchedEffect(Unit) {
        viewModel.probeCheckinStates()
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("账号管理") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier.padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (accounts.isEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("还没有账号", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "登录添加第一个账号后，可在登录多个账号之间随时切换",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { navController.navigate("login") }) {
                                Text("登录")
                            }
                        }
                    }
                } else {
                    accounts.forEach { account ->
                        val isCurrent = account.username == activeUsername && profile != null
                        AccountRow(
                            account = account,
                            isCurrent = isCurrent,
                            switching = switchingUsername == account.username,
                            checking = checkingUsername == account.username,
                            checkinState = checkinStates[account.username],
                            // 探测/切换/签到进行中锁定行交互，避免全局会话被并发换回
                            rowsLocked =
                                probing || switchingUsername != null || checkingUsername != null,
                            onClick = { viewModel.switchTo(account.username) },
                            onCheckin = { viewModel.checkin(account.username) },
                            onRemove = { removingUsername = account.username },
                        )
                    }
                }
            }

            if (accounts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.beginAddAccount()
                        navController.navigate("login")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("添加账号")
                }
            }
        }
    }

    // 删除确认：仅移除本机记录（不注销服务端会话）；移除当前账号时同时清本地会话
    removingUsername?.let { username ->
        AlertDialog(
            onDismissRequest = { removingUsername = null },
            title = { Text("移除账号") },
            text = { Text("确认移除账号「$username」？仅移除本机记录，不会在站点退出登录。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.forget(username)
                        removingUsername = null
                    }
                ) {
                    Text("移除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { removingUsername = null }) {
                    Text("取消")
                }
            },
        )
    }
}

/** 账号行：头像 40dp 圆形 + 用户名（下标当前账号标记与今日签到状态小字）；
 *  切换/签到中图标位换 loading；行尾签到按钮（今日已签到显示「已签到」）与删除入口 */
@Composable
private fun AccountRow(
    account: AccountStore.Account,
    isCurrent: Boolean,
    switching: Boolean,
    checking: Boolean,
    checkinState: AccountCheckinState?,
    rowsLocked: Boolean,
    onClick: () -> Unit,
    onCheckin: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier =
            Modifier.fillMaxWidth().clickable(enabled = !rowsLocked && !isCurrent, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = account.avatarUrl,
                contentDescription = account.username,
                placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                error = painterResource(R.drawable.ic_avatar_placeholder),
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.username,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val stateLabel =
                    when (checkinState) {
                        AccountCheckinState.PROBING -> "检测中…"
                        AccountCheckinState.CHECKED_IN -> "今日已签到"
                        AccountCheckinState.NOT_CHECKED_IN -> "今日未签到"
                        AccountCheckinState.EXPIRED -> "登录态已失效"
                        null -> null
                    }
                val subtitle =
                    when {
                        isCurrent && stateLabel != null -> "当前账号 · $stateLabel"
                        isCurrent -> "当前账号"
                        else -> stateLabel
                    }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color =
                            when {
                                checkinState == AccountCheckinState.EXPIRED ->
                                    MaterialTheme.colorScheme.error
                                isCurrent -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (switching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                when {
                    checking -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    checkinState == AccountCheckinState.CHECKED_IN ->
                        Text(
                            text = "已签到",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    else ->
                        OutlinedButton(
                            onClick = onCheckin,
                            enabled = !rowsLocked,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("签到", fontSize = 12.sp)
                        }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "移除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}