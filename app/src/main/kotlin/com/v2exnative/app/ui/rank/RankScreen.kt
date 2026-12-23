package com.v2exnative.app.ui.rank

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.v2exnative.app.ui.common.ErrorState
import com.v2exnative.app.ui.common.FullScreenLoading
import com.v2exnative.app.ui.common.openExternal
import com.v2exnative.core.model.RankEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankScreen(
    navController: NavController,
    viewModel: RankViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("社区排行") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = state.tab, edgePadding = 12.dp) {
                Tab(selected = state.tab == 0, onClick = { viewModel.selectTab(0) }) {
                    Text("财富排行", modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
                Tab(selected = state.tab == 1, onClick = { viewModel.selectTab(1) }) {
                    Text("消费排行", modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }

            val list = if (state.tab == 0) state.rich else state.player
            val loading = if (state.tab == 0) state.richLoading else state.playerLoading
            val errorMessage = state.error

            when {
                errorMessage != null && list.isEmpty() -> {
                    Box(Modifier.fillMaxSize()) {
                        ErrorState(message = errorMessage, onRetry = viewModel::refresh)
                    }
                }

                loading && list.isEmpty() -> {
                    Box(Modifier.fillMaxSize()) {
                        FullScreenLoading()
                    }
                }

                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(list.size) { index ->
                            RankRow(
                                entry = list[index],
                                showMoney = state.tab == 0,
                                onMemberClick = { navController.navigate("member/${list[index].username}") },
                                onWebsiteClick = {
                                    list[index].website?.let { openExternal(context, it) }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankRow(
    entry: RankEntry,
    showMoney: Boolean,
    onMemberClick: () -> Unit,
    onWebsiteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = entry.avatar,
            contentDescription = entry.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onMemberClick),
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = entry.username,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onMemberClick),
                )
                if (showMoney) {
                    Text(
                        text = "金 ${entry.gold ?: 0} · 银 ${entry.silver ?: 0} · 铜 ${entry.bronze ?: 0}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    entry.costText?.let {
                        Text(text = it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            entry.motto?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            entry.website?.let { website ->
                Text(
                    text = website.removePrefix("https://").removePrefix("http://"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp).clickable(onClick = onWebsiteClick),
                )
            }
            entry.id?.let {
                Text(
                    text = "第 $it 号会员",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
