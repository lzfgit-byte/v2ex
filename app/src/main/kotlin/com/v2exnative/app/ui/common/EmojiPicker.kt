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
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
 * 经典表情插入文本码（[狗头] 等，站点渲染为图）；Unicode 表情直接插入字符。
 */
val classicEmoticons =
    listOf(
        "[狗头]" to "https://i.imgur.com/io2SM1h.png",
        "[doge]" to "https://i.imgur.com/duWRpIu.png",
        "[受虐滑稽]" to "https://i.imgur.com/Iy0taMy.png",
        "[马]" to "https://i.imgur.com/8EKZv7I.png",
        "[二哈]" to "https://i.imgur.com/XKj1Tkx.png",
        "[舔屏]" to "https://i.imgur.com/Cvl7dyN.png",
        "[辣眼睛]" to "https://i.imgur.com/cPNPYD5.png",
        "[吃瓜]" to "https://i.imgur.com/ee8Lq7H.png",
        "[不高兴]" to "https://i.imgur.com/huX6coX.png",
        "[真棒]" to "https://i.imgur.com/xr1UOz1.png",
        "[鄙视]" to "https://i.imgur.com/u6jlqVq.png",
        "[疑问]" to "https://i.imgur.com/F29pmQ6.png",
        "[吐舌]" to "https://i.imgur.com/InmIzl9.png",
        "[笑眼]" to "https://i.imgur.com/ZveiiGy.png",
        "[大哭]" to "https://i.imgur.com/hu4oR6C.png",
        "[喷]" to "https://i.imgur.com/bkw3VRr.png",
        "[苦笑]" to "https://i.imgur.com/VUWFktU.png",
        "[喝酒]" to "https://i.imgur.com/2ZZSapE.png",
        "[捂脸]" to "https://i.imgur.com/krir4IG.png",
        "[阴险]" to "https://i.imgur.com/MA8YqTP.png",
        "[怒]" to "https://i.imgur.com/n4kWfGB.png",
    )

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

/** 表情面板：纵向滚动分类网格；调用方约束高度（verticalScroll 需有界） */
@Composable
fun EmojiPickerPanel(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SectionTitle("经典")
        classicEmoticons.chunked(7).forEach { row ->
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
            emojis.chunked(7).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 24.sp,
                            modifier =
                                Modifier.padding(4.dp)
                                    .clickable { onInsert(emoji) },
                        )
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
