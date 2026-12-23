package com.v2exnative.app.ui.hometabs

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.NodePickerOverlay
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.DefaultHomeTabs
import com.v2exnative.core.model.HomeTabConfig
import com.v2exnative.core.model.HomeTabType
import kotlinx.coroutines.launch

/** 首页板块编辑页：我的板块（点击切换/编辑删除排序）+ 更多板块（点击添加） */
@Composable
fun SortTabsScreen(navController: NavController) {
    val store = V2ex.homeTabsStore
    val tabs by store.tabs.collectAsState()
    var editMode by remember { mutableStateOf(false) }
    var showNodePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 板块写回：失败提示（回滚已在 store 内完成）
    fun saveTabs(list: List<HomeTabConfig>) {
        scope.launch {
            if (!store.saveTabs(list)) {
                Toast.makeText(context, "板块保存失败！", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp)
    ) {
        // 头部：标题 + 关闭
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "首页板块",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Default.Close,
                contentDescription = "关闭",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.size(22.dp)
                        .clickable { navController.popBackStack() },
            )
        }

        // 我的板块行：标题 + 提示 + 添加节点/编辑
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "我的板块",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (editMode) "长按拖拽排序" else "点击进入板块",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "添加节点",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { showNodePicker = true },
            )
            if (editMode) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "重置",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier.clickable {
                            scope.launch {
                                if (!store.reset()) {
                                    Toast.makeText(context, "板块保存失败！", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (editMode) "完成" else "编辑",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { editMode = !editMode },
            )
        }

        Spacer(Modifier.height(6.dp))

        BoardGrid(
            tabs = tabs,
            editMode = editMode,
            onSelect = { tab ->
                store.setSelectedKey(tab.key)
                navController.popBackStack()
            },
            onRemove = { tab -> saveTabs(tabs.filterNot { it.key == tab.key }) },
            onReorder = { list -> saveTabs(list) },
        )

        Spacer(Modifier.height(16.dp))

        // 更多板块行：未添加的默认板块，点击追加
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "更多板块",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "点击添加板块",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val myKeys = tabs.map { it.key }.toSet()
        val unselected = DefaultHomeTabs.list.filter { it.key !in myKeys }

        if (unselected.isEmpty()) {
            Box(
                modifier =
                    Modifier.padding(top = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "已全部添加至我的板块",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Spacer(Modifier.height(6.dp))
            BoardGrid(
                tabs = unselected,
                editMode = false,
                onSelect = { tab -> saveTabs(tabs + tab) },
                onRemove = {},
                onReorder = {},
            )
        }
    }

    if (showNodePicker) {
        NodePickerOverlay(
            onSelect = { node ->
                saveTabs(tabs + HomeTabConfig(title = node.title, key = node.name, type = HomeTabType.NODE))
                showNodePicker = false
            },
            onDismiss = { showNodePicker = false },
        )
    }
}

/** 四列网格 chip；编辑态支持拖拽排序与删除角标 */
@Composable
private fun BoardGrid(
    tabs: List<HomeTabConfig>,
    editMode: Boolean,
    onSelect: (HomeTabConfig) -> Unit,
    onRemove: (HomeTabConfig) -> Unit,
    onReorder: (List<HomeTabConfig>) -> Unit,
) {
    val columns = 4
    val density = LocalDensity.current
    val cellHeightPx = with(density) { 46.dp.toPx() }
    var gridWidthPx by remember { mutableStateOf(0) }

    fun indexAt(offset: Offset): Int {
        if (gridWidthPx == 0) return -1
        val cellWidth = gridWidthPx / columns.toFloat()
        val col = (offset.x / cellWidth).toInt().coerceIn(0, columns - 1)
        val row = (offset.y / cellHeightPx).toInt().coerceAtLeast(0)
        val index = row * columns + col
        return if (index < tabs.size) index else -1
    }

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .onGloballyPositioned { gridWidthPx = it.size.width }
                .pointerInput(editMode, tabs) {
                    if (!editMode) return@pointerInput
                    var dragged = -1
                    detectDragGestures(
                        onDragStart = { offset -> dragged = indexAt(offset) },
                        onDragEnd = { dragged = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            val target = indexAt(change.position)
                            if (dragged >= 0 && target >= 0 && target != dragged && target < tabs.size) {
                                val list = tabs.toMutableList()
                                val item = list.removeAt(dragged)
                                list.add(target.coerceIn(0, list.size), item)
                                dragged = target
                                onReorder(list)
                            }
                        },
                    )
                }
    ) {
        tabs.chunked(columns).forEachIndexed { rowIndex, rowItems ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                rowItems.forEach { tab ->
                    Box(
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp).height(36.dp),
                    ) {
                        BoardChip(
                            tab = tab,
                            editMode = editMode,
                            onClick = { if (!editMode) onSelect(tab) },
                            onRemove = { onRemove(tab) },
                        )
                    }
                }
                // 补齐空位保持列宽一致
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
            if (rowIndex == 0) {
                // 首行顶部间距由容器处理
            }
        }
    }
}

@Composable
private fun BoardChip(
    tab: HomeTabConfig,
    editMode: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (!editMode) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tab.title,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (editMode) {
            Icon(
                Icons.Default.Close,
                contentDescription = "移除",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(14.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShapeSmall)
                        .clip(CircleShapeSmall)
                        .clickable(onClick = onRemove)
                        .padding(1.dp),
            )
        }
    }
}

private val CircleShapeSmall = RoundedCornerShape(50)
