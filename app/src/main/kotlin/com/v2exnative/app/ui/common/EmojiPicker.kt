package com.v2exnative.app.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * 表情面板：分类网格（经典表情图 + Unicode 表情分组），点按插入光标处。
 * 表情定义对齐 V2Next 脚本（classicsEmoticons / emojiEmoticons）：
 * 经典表情插入文本码（[狗头] 等）；Unicode 表情直接插入字符。
 * 经典表情图为高分辨率版（64px，内联展示约 24dp 清晰）；站点正文/回复 HTML 只输出
 * 文本码，渲染层用 [renderEmoticons] 把码替换为 img 标签补图。
 */
val classicEmoticons =
    listOf(
        "[狗头]" to "https://i.imgur.com/0icl60r.png",
        "[doge]" to "https://i.imgur.com/HyphI6d.png",
        "[受虐滑稽]" to "https://i.imgur.com/PS1pxd9.png",
        "[马]" to "https://i.imgur.com/ANFUX52.png",
        "[二哈]" to "https://i.imgur.com/dOeP4XD.png",
        "[舔屏]" to "https://i.imgur.com/LmETy9N.png",
        "[辣眼睛]" to "https://i.imgur.com/3fSUmi8.png",
        "[吃瓜]" to "https://i.imgur.com/0L26og9.png",
        "[不高兴]" to "https://i.imgur.com/N7JEuvc.png",
        "[真棒]" to "https://i.imgur.com/w8YEw9Q.png",
        "[鄙视]" to "https://i.imgur.com/8JFNANq.png",
        "[疑问]" to "https://i.imgur.com/EbbTQAR.png",
        "[吐舌]" to "https://i.imgur.com/Ovj56Cd.png",
        "[笑眼]" to "https://i.imgur.com/PI1CfEr.png",
        "[大哭]" to "https://i.imgur.com/b4X9XLE.png",
        "[喷]" to "https://i.imgur.com/wnZL13L.png",
        "[苦笑]" to "https://i.imgur.com/NAfspZ1.png",
        "[喝酒]" to "https://i.imgur.com/rVbSVak.png",
        "[捂脸]" to "https://i.imgur.com/qqBqgVm.png",
        "[阴险]" to "https://i.imgur.com/e94jbaT.png",
        "[怒]" to "https://i.imgur.com/iMXxNxh.png",
    )

/** HTML 中经典表情文本码替换为 img 标签（正文/回复渲染补图） */
fun renderEmoticons(html: String): String {
    var out = html
    classicEmoticons.forEach { (name, url) ->
        out = out.replace(name, "<img src=\"$url\" alt=\"$name\"/>")
    }
    return out
}

val emojiGroups =
    listOf(
        "常用" to
            listOf(
                "😅", "😭", "😂", "🥰", "😰", "🤡", "👀", "🐴", "🐶", "❓", "❤️", "💔",
                "⭐", "🔥", "💩", "🔞", "⚠️", "🎁", "🎉",
            ),
        "小黄脸" to
            listOf(
                "😀", "😁", "😂", "🤣", "😅", "😊", "😋", "😘", "🥰", "😗", "🤩", "🤔", "🤨", "😐", "😑", "🙄", "😏", "😪",
                "😫", "🥱", "😜", "😒", "😔", "😨", "😰", "😱", "🥵", "😡", "🥳", "🥺", "🤭", "🧐", "😎", "🤓", "😭", "🤑", "🤮",
            ),
        "手势" to listOf("🤏", "👉", "✌️", "👌", "👍", "👎", "🤝", "🙏", "👏"),
        "其他" to listOf("🔞", "👻", "🤡", "🐔", "👀", "💩", "🐴", "🦄", "🐶"),
    )

/** 圆框笑脸符号（对齐站点头像回复框表情按钮的符号）：圆轮廓 + 点眼 + 笑弧 */
@Composable
fun SmileyIcon(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Canvas(modifier = modifier.size(24.dp)) {
        val stroke = 1.6.dp.toPx()
        val r = size.width / 2f - stroke
        val c = center
        drawCircle(color = tint, radius = r, center = c, style = Stroke(stroke))
        val eyeR = 1.3.dp.toPx()
        drawCircle(color = tint, radius = eyeR, center = Offset(c.x - r * 0.38f, c.y - r * 0.28f))
        drawCircle(color = tint, radius = eyeR, center = Offset(c.x + r * 0.38f, c.y - r * 0.28f))
        drawArc(
            color = tint,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(c.x - r * 0.55f, c.y - r * 0.35f),
            size = Size(r * 1.1f, r * 1.0f),
            style = Stroke(stroke),
        )
    }
}

/** 表情面板：纵向滚动分类网格（按实测宽度算列数逐行铺满）；调用方约束高度 */
@Composable
fun EmojiPickerPanel(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    // 实测面板宽度（px）：换算 dp 后按单元格占宽算每行列数，网格逐行铺满不裁切
    var widthPx by remember { mutableStateOf(0f) }
    val cols =
        if (widthPx > 0f) (widthPx / density.density / 40f).toInt().coerceAtLeast(1) else 1

    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .onGloballyPositioned { widthPx = it.size.width.toFloat() },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SectionTitle("经典")
        classicEmoticons.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (name, url) ->
                    AsyncImage(
                        model = url,
                        contentDescription = name,
                        modifier =
                            Modifier.size(30.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onInsert(name) },
                    )
                }
            }
        }
        emojiGroups.forEach { (title, emojis) ->
            SectionTitle(title)
            // 表情单元格 30dp 宽（24sp 字符居中）+ 间距 10dp：与经典格同占宽，同列数分块
            emojis.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { emoji ->
                        Box(
                            modifier = Modifier.size(30.dp, 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier.clickable { onInsert(emoji) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
    )
}
