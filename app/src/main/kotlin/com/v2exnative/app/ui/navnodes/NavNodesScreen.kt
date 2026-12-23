package com.v2exnative.app.ui.navnodes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.vmFactory
import com.v2exnative.core.model.NodeOption

/** 全部节点分组 key */
private const val ALL_KEY = "__all__"

/**
 * 节点导航：左侧分组栏 + 右侧三列节点网格（48dp 头像 + 标题），点击进节点页。
 * 无自定义分组时仅显示「全部节点」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavNodesScreen(
    navController: NavController,
    viewModel: NavNodesViewModel = viewModel(factory = vmFactory { NavNodesViewModel() }),
) {
    val state by viewModel.uiState.collectAsState()
    val groups by viewModel.groups.collectAsState()
    var selectedKey by remember { mutableStateOf(ALL_KEY) }

    val nodeMap = remember(state.nodes) { state.nodes.associateBy { it.name } }

    // 当前分组的节点列表：全部节点 → 全量；分组 → 按名称对齐（缺失丢弃）
    val selectedGroup = groups.firstOrNull { it.title == selectedKey }
    val visibleNodes =
        remember(selectedKey, state.nodes, groups) {
            if (selectedKey == ALL_KEY || selectedGroup == null) {
                state.nodes
            } else {
                selectedGroup.nodeNames.mapNotNull { nodeMap[it] }
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("节点导航") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {
            // 左侧分组栏
            LazyColumn(
                modifier = Modifier.width(100.dp).fillMaxSize(),
            ) {
                items(groups.size) { index ->
                    val group = groups[index]
                    GroupRow(
                        title = group.title,
                        active = selectedKey == group.title,
                        onClick = { selectedKey = group.title },
                    )
                }
                item {
                    GroupRow(
                        title = "全部节点",
                        active = selectedKey == ALL_KEY,
                        onClick = { selectedKey = ALL_KEY },
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.width(1.dp).fillMaxSize(),
                color = MaterialTheme.colorScheme.outline,
            )

            // 右侧节点网格
            when {
                state.error != null && state.nodes.isEmpty() -> {
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        ErrorState(message = state.error!!, onRetry = viewModel::load)
                    }
                }

                state.loading && state.nodes.isEmpty() -> {
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        FullScreenLoading()
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 8.dp,
                            vertical = 8.dp,
                        ),
                    ) {
                        items(visibleNodes.size) { index ->
                            NodeGridItem(
                                node = visibleNodes[index],
                                onClick = {
                                    navController.navigate("node/${visibleNodes[index].name}")
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 左侧分组行：选中加粗前景色，未选中次要色 */
@Composable
private fun GroupRow(title: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color =
                if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 网格单元：48dp 节点头像 + 11sp 标题，高 88dp */
@Composable
private fun NodeGridItem(node: NodeOption, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).height(88.dp).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        AsyncImage(
            model = node.avatar,
            contentDescription = node.title,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = node.title,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
