package com.v2exnative.app.ui.node

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.TopicItem
import com.v2exnative.app.ui.common.vmFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeScreen(
    nodeName: String,
    navController: NavController,
) {
    val viewModel: NodeViewModel =
        viewModel(
            key = "node_$nodeName",
            factory = vmFactory { NodeViewModel(nodeName) },
        )
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to viewModel.uiState.value.topics.size
        }
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 3) {
                    viewModel.loadMore()
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = nodeName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        val errorMessage = state.error
        when {
            errorMessage != null && state.topics.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    ErrorState(message = errorMessage, onRetry = viewModel::load)
                }
            }

            state.loading && state.topics.isEmpty() -> {
                Box(Modifier.padding(padding)) {
                    FullScreenLoading()
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                ) {
                    items(state.topics.size) { index ->
                        val topic = state.topics[index]
                        TopicItem(
                            topic = topic,
                            onClick = { navController.navigate("topic/${topic.id}") },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
