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
import com.v2exnative.app.R

/**
 * 表情面板：分类网格（经典表情图 + Unicode 表情分组），点按插入光标处。
 * 表情定义对齐 V2Next 脚本（classicsEmoticons / emojiEmoticons）：
 * 经典表情插入文本码（[狗头] 等）；Unicode 表情直接插入字符。
 * 经典表情图随应用打包（res/drawable-nodpi 本地资产，不再逐次下载）；站点正文/回复
 * HTML 只输出文本码，渲染层用 [renderEmoticons] 把码替换为本地 drawable 的 img 标签；
 * 发送形态保持文本码（站点 content_rendered 原样保留码、不渲染为图）。
 */
/** 内联经典表情高度相对字号的倍数：渲染层与输入框内联图标按此缩放（替代原生 64px，与文字协调） */
const val EMOTICON_INLINE_SCALE = 1.3f

/** 经典表情：文本码 + 本地 drawable（随应用打包，内联按字号缩放清晰） */
data class ClassicEmoticon(val code: String, val resId: Int, val name: String)

val classicEmoticons =
    listOf(
        ClassicEmoticon("[狗头]", R.drawable.emoticon_gou, "emoticon_gou"),
        ClassicEmoticon("[doge]", R.drawable.emoticon_doge, "emoticon_doge"),
        ClassicEmoticon("[受虐滑稽]", R.drawable.emoticon_shounu, "emoticon_shounu"),
        ClassicEmoticon("[马]", R.drawable.emoticon_ma, "emoticon_ma"),
        ClassicEmoticon("[二哈]", R.drawable.emoticon_erha, "emoticon_erha"),
        ClassicEmoticon("[舔屏]", R.drawable.emoticon_tianping, "emoticon_tianping"),
        ClassicEmoticon("[辣眼睛]", R.drawable.emoticon_layanjing, "emoticon_layanjing"),
        ClassicEmoticon("[吃瓜]", R.drawable.emoticon_chigua, "emoticon_chigua"),
        ClassicEmoticon("[不高兴]", R.drawable.emoticon_bugaoxing, "emoticon_bugaoxing"),
        ClassicEmoticon("[真棒]", R.drawable.emoticon_zhenbang, "emoticon_zhenbang"),
        ClassicEmoticon("[鄙视]", R.drawable.emoticon_bishi, "emoticon_bishi"),
        ClassicEmoticon("[疑问]", R.drawable.emoticon_yiwen, "emoticon_yiwen"),
        ClassicEmoticon("[吐舌]", R.drawable.emoticon_tushe, "emoticon_tushe"),
        ClassicEmoticon("[笑眼]", R.drawable.emoticon_xiaoyan, "emoticon_xiaoyan"),
        ClassicEmoticon("[大哭]", R.drawable.emoticon_daku, "emoticon_daku"),
        ClassicEmoticon("[喷]", R.drawable.emoticon_pen, "emoticon_pen"),
        ClassicEmoticon("[苦笑]", R.drawable.emoticon_kurao, "emoticon_kurao"),
        ClassicEmoticon("[喝酒]", R.drawable.emoticon_hejiu, "emoticon_hejiu"),
        ClassicEmoticon("[捂脸]", R.drawable.emoticon_wulian, "emoticon_wulian"),
        ClassicEmoticon("[阴险]", R.drawable.emoticon_yinxian, "emoticon_yinxian"),
        ClassicEmoticon("[怒]", R.drawable.emoticon_nu, "emoticon_nu"),
    )

/** HTML 中经典表情文本码替换为本地 drawable 的 img 标签（渲染补图） */
fun renderEmoticons(html: String): String {
    var out = html
    classicEmoticons.forEach { emoticon ->
        out = out.replace(
            emoticon.code,
            "<img src=\"drawable://${emoticon.name}\" alt=\"${emoticon.code}\"/>",
        )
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
                    row.forEach { emoticon ->
                        AsyncImage(
                            model = emoticon.resId,
                            contentDescription = emoticon.code,
                            modifier =
                                Modifier.size(30.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onInsert(emoticon.code) },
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
