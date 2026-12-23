package com.v2exnative.app.ui.mynodes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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

/** 节点收藏：四列网格（节点头像 + 标题），点击进节点页；空态「目前还没有收藏节点」 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyNodesScreen(
    navController: NavController,
    viewModel: MyNodesViewModel = viewModel(factory = vmFactory { MyNodesViewModel() }),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("节点收藏") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.error != null && state.nodes.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = state.error!!, onRetry = viewModel::load)
                }
            }

            state.loading && state.nodes.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            state.nodes.isEmpty() -> {
                Box(
                    Modifier.padding(padding).fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "目前还没有收藏节点",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.padding(padding).fillMaxSize(),
                ) {
                    items(state.nodes.size) { index ->
                        NodeGridItem(
                            node = state.nodes[index],
                            onClick = { navController.navigate("node/${state.nodes[index].name}") },
                        )
                    }
                }
            }
        }
    }
}

/** 网格单元：48dp 节点头像 + 11sp 标题（超一行省略），高 88dp */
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
