package com.v2exnative.app.ui.common

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.v2exnative.app.R
import com.v2exnative.app.ReadTopicsStore
import com.v2exnative.core.model.Topic
import com.v2exnative.core.model.Xna

/** 节点标签 chip（base200 底、点击进节点）；尺寸与 OP 徽章/用户标签 chip 统一：
 *  固定物理大小（10sp/12sp lineHeight + fontScale 补偿），不随系统字号放大 */
@Composable
fun NodeTagChip(
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scale = context.resources.configuration.fontScale.coerceAtLeast(0.5f)
    Text(
        text = title,
        fontSize = 10.sp * (1f / scale),
        lineHeight = 12.sp * (1f / scale),
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 首页/节点页的帖子列表项：标题 / 元信息一行（节点 chip 置元信息行首），头像垂直居中 */
@Composable
fun TopicItem(
    topic: Topic,
    onClick: () -> Unit,
    onNodeClick: (() -> Unit)? = null,
    onMemberClick: (() -> Unit)? = null,
    /** 被屏蔽规则命中时置灰显示 */
    dimmed: Boolean = false,
    /** 置灰项下方的原因说明 */
    subtitle: String? = null,
    /** 隐藏左侧头像（特别关注的成员主题页，V2Fun 的 hideAvatar） */
    hideAvatar: Boolean = false,
) {
    val titleColor =
        if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.onSurface
    // 已读背景色：本次运行内打开过的帖子（内存态标记）整行淡色底，未读保持原样
    val read = ReadTopicsStore.readIds.value.contains(topic.id)

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .then(
                    if (read) {
                        Modifier.background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
                        )
                    } else Modifier
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!hideAvatar) {
            AsyncImage(
                model = topic.member?.avatar,
                contentDescription = topic.member?.username,
                placeholder = painterResource(R.drawable.ic_avatar_placeholder),
                error = painterResource(R.drawable.ic_avatar_placeholder),
                modifier =
                    Modifier.size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(
                            if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                            else Modifier
                        ),
            )
        }
        Column(modifier = Modifier.padding(start = if (hideAvatar) 0.dp else 10.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (topic.pinToTop) {
                    Text(
                        text = "置顶",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier =
                            Modifier.padding(end = 6.dp),
                    )
                }
                Text(
                    text = topic.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = titleColor,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 节点 chip 不占独立列：置元信息行首，标题行占满列宽
                topic.node?.let { node ->
                    NodeTagChip(title = node.title, onClick = onNodeClick)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = metaLine(topic),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** 元信息一行：赞同 / 回复 / 相对时间 / 最后回复于（`·` 分隔） */
private fun metaLine(topic: Topic): String =
    listOfNotNull(
        topic.votes.takeIf { it > 0 }?.let { "$it 赞同" },
        topic.replyCount.takeIf { it > 0 }?.let { "$it 回复" },
        topic.lastTouched,
        topic.lastReplyBy?.let { "最后回复于$it" },
    )
        .joinToString(" · ")

/** VXNA 活动列表项：用户名 + 节点 chip / 标题 / 时间 */
@Composable
fun XnaItem(
    xna: Xna,
    onClick: () -> Unit,
    onNodeClick: (() -> Unit)? = null,
    onMemberClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        AsyncImage(
            model = xna.member?.avatar,
            contentDescription = xna.member?.username,
            placeholder = painterResource(R.drawable.ic_avatar_placeholder),
            error = painterResource(R.drawable.ic_avatar_placeholder),
            modifier =
                Modifier.size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                        else Modifier
                    ),
        )
        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                xna.member?.username?.let { username ->
                    Text(
                        text = username,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            if (onMemberClick != null) Modifier.clickable(onClick = onMemberClick)
                            else Modifier,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                xna.node?.let { node ->
                    NodeTagChip(title = node.title, onClick = onNodeClick)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = xna.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            xna.lastTouched?.let { touched ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = touched,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 加载失败态 */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onRetry) {
            Text("重试")
        }
    }
}

/** 全屏加载指示 */
@Composable
fun FullScreenLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
