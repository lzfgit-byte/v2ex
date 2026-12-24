package com.v2exnative.app.ui.hometabs

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import com.v2exnative.app.ui.common.NodePickerOverlay
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.model.DefaultHomeTabs
import com.v2exnative.core.model.HomeTabConfig
import com.v2exnative.core.model.HomeTabType
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** 首页板块编辑页：我的板块（点击切换/编辑删除排序）+ 更多板块（点击添加） */
@Composable
fun SortTabsScreen(navController: NavController, initialEdit: Boolean = false) {
    val store = V2ex.homeTabsStore
    val tabs by store.tabs.collectAsState()
    // 首页 Tab 行长按 chip 直接以编辑态进入（initialEdit）；行尾 ≡ 入口仍为浏览态
    var editMode by remember { mutableStateOf(initialEdit) }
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
            onEnterEdit = { editMode = true },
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
                onEnterEdit = { editMode = true },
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

/** 四列网格 chip；编辑态支持拖拽排序与删除角标。
 * 拖拽体验：拖中工作序持在本地（跨格不逐次写回 store，抬手一次性提交）；
 * chip 位置经弹簧动画滑动（重排时其余 chip 滑向新槽位），被拖 chip 跟手并微放大，
 * 抬手后弹簧滑入目标槽位；手势订阅仅随编辑态切换重挂（顺序变化不再中断拖拽）。
 */
@Composable
private fun BoardGrid(
    tabs: List<HomeTabConfig>,
    editMode: Boolean,
    onSelect: (HomeTabConfig) -> Unit,
    onRemove: (HomeTabConfig) -> Unit,
    onReorder: (List<HomeTabConfig>) -> Unit,
    onEnterEdit: () -> Unit,
) {
    val columns = 4
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val topPadPx = with(density) { 10.dp.toPx() }
    val cellHpx = with(density) { 46.dp.toPx() }
    val chipHPadPx = with(density) { 4.dp.toPx() }
    var gridWidthPx by remember { mutableStateOf(0f) }
    val cellWpx = if (gridWidthPx == 0f) 0f else gridWidthPx / columns

    // 拖中工作序（跨格不写回）；非拖动态与 store 同步
    var working by remember { mutableStateOf(tabs) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var grabOffset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(tabs) { if (dragKey == null) working = tabs }
    // 编辑态退出时清拖拽态，避免 chip 粘在手指上
    LaunchedEffect(editMode) { if (!editMode) dragKey = null }

    fun slotOrigin(index: Int): Offset {
        val row = index / columns
        val col = index % columns
        return Offset(col * cellWpx + chipHPadPx, topPadPx + row * cellHpx)
    }

    fun indexAt(offset: Offset): Int {
        if (gridWidthPx == 0f) return -1
        val col = (offset.x / cellWpx).toInt().coerceIn(0, columns - 1)
        val row = (offset.y / cellHpx).toInt().coerceAtLeast(0)
        val index = row * columns + col
        return if (index < working.size) index else -1
    }

    val rows = (working.size + columns - 1) / columns
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(with(density) { (topPadPx + rows * cellHpx).toDp() })
                .onGloballyPositioned { gridWidthPx = it.size.width.toFloat() }
                .pointerInput(editMode) {
                    if (!editMode) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val index = indexAt(offset)
                            val key = working.getOrNull(index)?.key
                            if (key != null) {
                                dragKey = key
                                dragPos = offset
                                grabOffset = offset - slotOrigin(index)
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            val key = dragKey
                            if (key != null) {
                                dragPos += amount
                                val from = working.indexOfFirst { it.key == key }
                                val target = indexAt(dragPos)
                                if (from >= 0 && target in working.indices && target != from) {
                                    working =
                                        working.toMutableList().apply { add(target, removeAt(from)) }
                                }
                            }
                        },
                        onDragEnd = {
                            val list = working
                            dragKey = null
                            // 抬手一次性提交（顺序确有变化才写回）
                            if (list != tabs) scope.launch { onReorder(list) }
                        },
                        onDragCancel = { dragKey = null },
                    )
                }
    ) {
        // key(tab.key) 固定 chip 身份：重排时同一 chip 弹簧滑向新槽位
        working.forEachIndexed { index, tab ->
            key(tab.key) {
                val dragging = dragKey == tab.key
                val slot = slotOrigin(index)
                BoardChipSlot(
                    tab = tab,
                    editMode = editMode,
                    dragging = dragging,
                    targetX = if (dragging) dragPos.x - grabOffset.x else slot.x,
                    targetY = if (dragging) dragPos.y - grabOffset.y else slot.y,
                    chipWidthPx = cellWpx - chipHPadPx * 2,
                    onClick = { if (!editMode) onSelect(tab) },
                    onRemove = { onRemove(tab) },
                    onLongClick = onEnterEdit,
                )
            }
        }
    }
}

/** 单个 chip：位置由弹簧动画驱动（拖中跟手/重排与抬手滑向槽位），拖中微放大置顶 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardChipSlot(
    tab: HomeTabConfig,
    editMode: Boolean,
    dragging: Boolean,
    targetX: Float,
    targetY: Float,
    chipWidthPx: Float,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onLongClick: () -> Unit,
) {
    val density = LocalDensity.current
    // 拖中近零延迟跟手；非拖动态（重排/抬手）弹簧滑入槽位
    val spec: AnimationSpec<Float> =
        if (dragging) spring(dampingRatio = 1f, stiffness = 20000f)
        else spring(dampingRatio = 0.85f, stiffness = 600f)
    val x by animateFloatAsState(targetX, spec, label = "chipX")
    val y by animateFloatAsState(targetY, spec, label = "chipY")
    val scale by animateFloatAsState(if (dragging) 1.06f else 1f, tween(120), label = "chipScale")
    Box(
        modifier =
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .width(with(density) { chipWidthPx.toDp() })
                .height(36.dp)
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    // 浏览态长按 chip 直接进编辑态（免点「编辑」文字）；点击仍切换板块
                    .then(
                        if (!editMode) {
                            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                        } else Modifier
                    ),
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
}

private val CircleShapeSmall = RoundedCornerShape(50)
