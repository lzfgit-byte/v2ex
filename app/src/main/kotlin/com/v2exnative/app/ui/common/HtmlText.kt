package com.v2exnative.app.ui.common

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.Html
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.text.style.URLSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.text.HtmlCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.parse.ContentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.min

/** Compose 颜色转 Android color int（避免依赖 toColorInt 扩展） */
private fun Color.toAndroidColor(): Int =
    android.graphics.Color.rgb(
        (red * 255f).toInt().coerceIn(0, 255),
        (green * 255f).toInt().coerceIn(0, 255),
        (blue * 255f).toInt().coerceIn(0, 255),
    )

/** 轻量 ViewModel 工厂：把带参 ViewModel 交给 compose 的 viewModel() */
inline fun <reified T : ViewModel> vmFactory(noinline create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <V : ViewModel> create(modelClass: Class<V>): V = create() as V
    }

/**
 * HTML 正文渲染。
 *
 * 首帧同步渲染保证内容立即可见；图片不阻塞 UI 线程（[WebImageGetter.getDrawable]
 * 只返回已缓存图片），后台预取完成后 bump 版本号重渲染一次补上图片。
 */
@Composable
fun HtmlText(
    html: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    textColor: Color = Color.Unspecified,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    onInternalLinkClick: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val imageGetter = remember(context) { WebImageGetter(context) }
    var imageVersion by remember(html) { mutableStateOf(0) }
    // 点击图片全屏放大（对应 V2Fun 的全局看图器）：图组限当前 HTML 块内的图片
    var viewer by remember { mutableStateOf<ImageViewState?>(null) }

    val shown =
        remember(html, imageVersion) {
            runCatching {
                    HtmlRenderer.render(
                        context,
                        html,
                        linkColor.toAndroidColor(),
                        onInternalLinkClick,
                        onImageClick = { url ->
                            val resolved = imageGetter.resolveSource(url)
                            val urls = imageGetter.extractUrls(html).map(imageGetter::resolveSource)
                            viewer = ImageViewState(urls, urls.indexOf(resolved).coerceAtLeast(0))
                        },
                        imageGetter,
                    )
                }
                .getOrNull()
        }

    LaunchedEffect(html) {
        val urls = imageGetter.extractUrls(html)
        if (urls.isNotEmpty()) {
            withContext(Dispatchers.IO) { urls.forEach { imageGetter.prefetch(it) } }
            imageVersion++
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize.value)
                if (textColor != Color.Unspecified) {
                    setTextColor(textColor.toAndroidColor())
                }
                setLinkTextColor(linkColor.toAndroidColor())
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { textView ->
            shown?.let {
                textView.text = it
            }
        },
    )

    viewer?.let { state ->
        ImageViewer(
            state = state,
            onIndexChange = { index -> viewer = state.copy(index = index.coerceIn(state.urls.indices)) },
            onDismiss = { viewer = null },
        )
    }
}

/** 看图器状态：当前 HTML 块解析出的图片地址列表与打开位置 */
private data class ImageViewState(val urls: List<String>, val index: Int)

/**
 * 全屏看图：双指缩放、双击 1x/2.5x 切换、未缩放时左右滑动切换同组图片、单击关闭。
 * 未缩放时等比占满屏幕且不裁剪（contain-fit）；图片按屏宽采样拉取（走应用代理设置），加载中转圈。
 */
@Composable
private fun ImageViewer(
    state: ImageViewState,
    onIndexChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val url = state.urls.getOrNull(state.index).orEmpty()
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) { bitmap = ImageLoader.load(context, url) }
    var scale by remember(state.index) { mutableFloatStateOf(1f) }
    var offset by remember(state.index) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(state.index) {
                        // PointerInputScope（1.7.x）不是 CoroutineScope，并发手势需 coroutineScope 包裹
                        var swipeAccum = 0f
                        coroutineScope {
                            launch {
                                detectTapGestures(
                                    onTap = { onDismiss() },
                                    onDoubleTap = {
                                        if (scale > 1.05f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = 2.5f
                                        }
                                    },
                                )
                            }
                            launch {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(1f, 5f)
                                    scale = next
                                    if (next > 1.01f) {
                                        offset += pan
                                        swipeAccum = 0f
                                    } else {
                                        // 未缩放时横向拖动切换图片
                                        swipeAccum += pan.x
                                        if (kotlin.math.abs(swipeAccum) > 120f) {
                                            onIndexChange(state.index + if (swipeAccum < 0) 1 else -1)
                                            swipeAccum = 0f
                                        }
                                    }
                                }
                            }
                        }
                    },
            contentAlignment = Alignment.Center,
        ) {
            val bmp = bitmap
            if (bmp != null) {
                // 未缩放时等比占满屏幕且不裁剪（contain-fit）：取宽/高两方向缩放比的较小者，
                // 缩放倍数（1x–5x、双击 2.5x）在此基础上叠加
                val metrics = context.resources.displayMetrics
                val density = metrics.density
                val fit =
                    min(
                        metrics.widthPixels.toFloat() / bmp.width.toFloat(),
                        metrics.heightPixels.toFloat() / bmp.height.toFloat(),
                    )
                val boxWidth = (bmp.width * fit / density).dp
                val boxHeight = (bmp.height * fit / density).dp
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier.size(boxWidth, boxHeight)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                )
            } else {
                androidx.compose.material3.CircularProgressIndicator(color = Color.White)
            }
        }
    }
}

/** 看图加载：按屏宽采样拉取原图（走应用代理设置） */
private object ImageLoader {
    private val client by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun load(context: Context, url: String): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                    client
                        .newCall(
                            Request.Builder()
                                .url(url)
                                .header("User-Agent", V2exClient.USER_AGENT)
                                .get()
                                .build()
                        )
                        .execute()
                        .use { response ->
                            if (!response.isSuccessful) return@use null
                            val bytes = response.body?.bytes() ?: return@use null
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            val target = context.resources.displayMetrics.widthPixels
                            var sample = 1
                            while (bounds.outWidth > target * 2) sample *= 2
                            BitmapFactory.Options()
                                .apply { inSampleSize = sample }
                                .let { opts -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }
                        }
                }
                .getOrNull()
        }
}

/** 把站内相对链接转成应用内导航，其余交给浏览器 */
fun handleInternalLink(href: String, navController: NavController, context: Context) {
    when {
        href.startsWith("/t/") -> {
            val id = Regex("/t/(\\d+)").find(href)?.groupValues?.get(1)?.toLongOrNull()
            if (id != null) navController.navigate("topic/$id")
        }
        href.startsWith("/go/") -> {
            val name = href.removePrefix("/go/").trim()
            if (name.isNotEmpty()) navController.navigate("node/$name")
        }
        else -> openExternal(context, href)
    }
}

fun openExternal(context: Context, url: String) {
    val resolved = if (url.startsWith("/")) V2ex.client.resolveUrl(url) else url
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(resolved))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

object HtmlRenderer {

    fun render(
        context: Context,
        html: String,
        linkColor: Int,
        onInternalLinkClick: (String) -> Unit,
        onImageClick: (String) -> Unit = {},
        imageGetter: Html.ImageGetter = WebImageGetter(context),
    ): CharSequence {
        val sanitized = ContentParser.sanitize(html)
        val spanned =
            HtmlCompat.fromHtml(sanitized, HtmlCompat.FROM_HTML_MODE_LEGACY, imageGetter, null)

        val builder = SpannableStringBuilder(spanned)
        val imageSpans = builder.getSpans(0, builder.length, ImageSpan::class.java)
        val wrappedImages = mutableListOf<ImageSpan>()
        val spans = builder.getSpans(0, builder.length, URLSpan::class.java)
        for (span in spans) {
            val start = builder.getSpanStart(span)
            val end = builder.getSpanEnd(span)
            val wrapped = builder.getSpans(start, end, ImageSpan::class.java).firstOrNull()
            if (wrapped != null) {
                // 回复里的图是 <a><img></a> 包裹：点击放大查看，不跳浏览器
                wrappedImages += wrapped
                builder.removeSpan(span)
                val source = wrapped.source.orEmpty()
                builder.setSpan(
                    object : ClickableSpan() {
                        override fun onClick(widget: View) = onImageClick(source)

                        override fun updateDrawState(ds: TextPaint) {
                            ds.isUnderlineText = false
                        }
                    },
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
                continue
            }
            val url = span.url
            if (!url.startsWith("/")) continue // 外链保留 URLSpan，由浏览器打开
            val clickable =
                object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        onInternalLinkClick(url)
                    }

                    override fun updateDrawState(ds: TextPaint) {
                        ds.color = linkColor
                        ds.isUnderlineText = false
                    }
                }
            builder.removeSpan(span)
            builder.setSpan(clickable, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        // 正文裸图（无 <a> 包裹）同样可点放大
        for (img in imageSpans) {
            if (wrappedImages.contains(img)) continue
            val start = builder.getSpanStart(img)
            val end = builder.getSpanEnd(img)
            val source = img.source.orEmpty()
            builder.setSpan(
                object : ClickableSpan() {
                    override fun onClick(widget: View) = onImageClick(source)

                    override fun updateDrawState(ds: TextPaint) {
                        ds.isUnderlineText = false
                    }
                },
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }

        // 去掉尾部换行：V2EX 的 HTML 在 </p> 后带裸换行，TextView 会原样渲染出空行
        var tail = builder.length
        while (tail > 0 && (builder[tail - 1] == '\n' || builder[tail - 1] == '\r' || builder[tail - 1] == ' ')) tail--
        if (tail < builder.length) builder.delete(tail, builder.length)

        return builder
    }
}

/**
 * 正文图片加载：[getDrawable] 只返回缓存（同步渲染不阻塞 UI 线程）；
 * [prefetch] 在 IO 线程拉取并写入缓存，供重渲染使用。
 */
class WebImageGetter(private val context: Context) : Html.ImageGetter {

    private val cache = LruCache<String, Drawable>(64)

    private val okHttp by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun getDrawable(source: String): Drawable? = cache.get(resolve(source))

    /** 后台预取图片并写入缓存（IO 线程调用） */
    fun prefetch(source: String) {
        val url = resolve(source)
        if (cache.get(url) != null) return
        try {
            val request =
                Request.Builder().url(url).header("User-Agent", V2exClient.USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return
                val bytes = response.body?.bytes() ?: return
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
                val scaled = scaleToWidth(bitmap, MAX_WIDTH_PX)
                // 展示限高：内联图高度不超过 1/3 屏（等比缩，避免长截图撑满整屏）
                val capped = capHeight(scaled, context.resources.displayMetrics.heightPixels / 3)
                val drawable = BitmapDrawable(context.resources, capped)
                // ImageSpan 的高度测量依赖 drawable 的 bounds（默认首绘才设置，
                // 且绘制后不触发重排会导致图高恒为 0）；入缓存时立即设好 bounds
                drawable.setBounds(0, 0, capped.width, capped.height)
                cache.put(url, drawable)
            }
        } catch (_: Exception) {
            // 预取失败保持无图显示
        }
    }

    /** 提取 HTML 中所有 <img> 的 src，用于预取 */
    fun extractUrls(html: String): List<String> =
        Regex("<img[^>]*src=\"([^\"]+)\"").findAll(html).map { it.groupValues[1] }.toList()

    /** 对外暴露地址解析（看图器图组用） */
    fun resolveSource(source: String): String = resolve(source)

    private fun resolve(source: String): String =
        when {
            source.startsWith("http") -> source
            source.startsWith("//") -> "https:$source"
            else -> V2ex.client.resolveUrl(source)
        }

    private fun scaleToWidth(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val height = (bitmap.height * maxWidth.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, height, true)
    }

    private fun capHeight(bitmap: Bitmap, maxHeight: Int): Bitmap {
        if (maxHeight <= 0 || bitmap.height <= maxHeight) return bitmap
        val width =
            (bitmap.width * maxHeight.toFloat() / bitmap.height).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, maxHeight, true)
    }

    private companion object {
        const val MAX_WIDTH_PX = 720
    }
}
