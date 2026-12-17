package com.v2exnative.app.ui.profile

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.settings.SettingsRepository
import com.v2exnative.app.settings.ThemeMode
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.data.net.ProxyStore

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
    val proxyConfig by viewModel.proxyConfig.collectAsState()
    val domain by viewModel.domain.collectAsState()
    val notificationCount by viewModel.notificationCount.collectAsState()
    val checkingIn by viewModel.checkingIn.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("我的") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
            } else {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = currentProfile.avatar,
                            contentDescription = currentProfile.username,
                            modifier = Modifier.size(56.dp).clip(CircleShape),
                        )
                        Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(
                                text = currentProfile.username,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            currentProfile.motto?.let {
                                Text(
                                    text = it,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                BalanceLabel("金", currentProfile.gold)
                                BalanceLabel("银", currentProfile.silver)
                                BalanceLabel("铜", currentProfile.bronze)
                            }
                        }
                    }
                }

                Button(
                    onClick = viewModel::checkin,
                    enabled = !checkingIn,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (checkingIn) "签到中..." else "每日签到")
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("主题", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                OutlinedButton(
                    onClick = viewModel::signout,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("退出登录")
                }

                Text(
                    text = "V2EX Native · 0.1.0",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HorizontalDivider()
                MenuRow(
                    title = "消息通知",
                    badge = currentProfile?.myNotification,
                    onClick = { navController.navigate("notifications") },
                )
                MenuRow(title = "社区排行", badge = null, onClick = { navController.navigate("rank") })
                MenuRow(title = "屏蔽规则", badge = null, onClick = { navController.navigate("blocks") })
                HorizontalDivider()
            }

            ProxyCard(config = proxyConfig, onSave = viewModel::saveProxy)

            DomainCard(domain = domain, onSave = viewModel::saveDomain)
        }
    }
}

/** 「更多」入口行：消息通知 / 社区排行 / 屏蔽规则 */
@Composable
private fun MenuRow(title: String, badge: Int?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (badge != null && badge > 0) {
            Text(
                text = badge.toString(),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        Text(text = "›", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 自定义域名设置（对应 V2Fun 的 ConfigureDomainScreen） */
@Composable
private fun DomainCard(domain: String?, onSave: (String) -> Unit) {
    var input by remember(domain) { mutableStateOf(domain.orEmpty()) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "自定义域名",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("站点域名") },
                placeholder = { Text("留空使用 www.v2ex.com") },
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(input) }, modifier = Modifier.weight(1f)) {
                    Text("保存")
                }
                OutlinedButton(
                    onClick = { onSave("") },
                    enabled = domain != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("恢复默认")
                }
            }
        }
    }
}

@Composable
private fun BalanceLabel(label: String, value: Int?) {
    Text(
        text = "$label ${value ?: 0}",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ProxyCard(
    config: ProxyStore.ProxyConfig,
    onSave: (Boolean, String, String) -> Unit,
) {
    var enabled by remember(config.enabled) { mutableStateOf(config.enabled) }
    var host by remember(config.host) { mutableStateOf(config.host) }
    var port by remember(config.port) {
        mutableStateOf(if (config.port > 0) config.port.toString() else "")
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "网络代理",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "启用代理", fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("代理地址") },
                placeholder = { Text("127.0.0.1") },
                enabled = enabled,
                singleLine = true,
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("端口") },
                placeholder = { Text("10808") },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Text(
                text = "提示：配合 adb reverse 使用时，地址填 127.0.0.1",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { onSave(enabled, host, port) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存代理")
            }
        }
    }
}
