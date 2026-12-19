package com.v2exnative.app.ui.proxy

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.vmFactory

/** 网络代理二级页面：从「我的」菜单进入，保存后对新连接立即生效 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyScreen(
    navController: NavController,
    viewModel: ProxyViewModel = viewModel(factory = vmFactory { ProxyViewModel() }),
) {
    val config by viewModel.proxyConfig.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current

    var enabled by remember(config.enabled) { mutableStateOf(config.enabled) }
    var host by remember(config.host) { mutableStateOf(config.host) }
    var port by remember(config.port) {
        mutableStateOf(if (config.port > 0) config.port.toString() else "")
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("网络代理") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "启用代理", fontSize = 14.sp, modifier = Modifier.weight(1f))
                        // 开关即生效：拨动后立即保存，避免「拨了开关但没点保存」时设置不生效
                        Switch(
                            checked = enabled,
                            onCheckedChange = { if (viewModel.saveProxy(it, host, port)) enabled = it },
                        )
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
                    // 保存按钮始终可点：关闭开关后也要能保存「关闭」状态
                    Button(
                        onClick = { viewModel.saveProxy(enabled, host, port) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("保存代理")
                    }
                }
            }
        }
    }
}
