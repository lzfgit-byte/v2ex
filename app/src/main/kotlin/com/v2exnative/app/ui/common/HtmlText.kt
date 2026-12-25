package com.v2exnative.app.ui.common

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import com.v2exnative.core.data.net.NetworkAuditInterceptor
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
import kotlin.math.max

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
 * 只读缓存，未就绪时返回 loading 占位图），后台逐张预取、每成功一张 bump 版本号
 * 重渲染补上图片。图片缓存全局共享（[SharedImageCache]）：滚出视窗再滑回、
 * 退出帖子再进都直接命中缓存，不重新下载。
 */
@Composable
fun HtmlText(
    html: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    lineSpacingDp: Float = 0f,
    letterSpacing: Float = 0f,
    textColor: Color = Color.Unspecified,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    onInternalLinkClick: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    // 缺省站内路由：同名地址进对应屏、外链交浏览器；调用方可覆盖
    val linkClick: (String) -> Unit =
        onInternalLinkClick
            ?: { href -> NavHostHolder.current?.let { handleInternalLink(href, it, context) } }
    // 占位图跟字一样大（随字号缩放）：加载完成前不再占整块空白
    val imageGetter =
        remember(context, fontSize) {
            WebImageGetter(context, fontSize.value * 1.2f, fontSize.value * EMOTICON_INLINE_SCALE)
        }
    var imageVersion by remember(html) { mutableStateOf(0) }
    // 经典表情文本码替换为 img（站点 HTML 只输出文本码，渲染层补图）
    val renderedHtml = remember(html) { renderEmoticons(html) }
    // 点击图片全屏放大（对应 V2Fun 的全局看图器）：图组限当前 HTML 块内的图片
    var viewer by remember { mutableStateOf<ImageViewState?>(null) }

    val shown =
        // 字号入 key：滑调字号重渲染，内联表情占位/图标随新字号缩放
        remember(renderedHtml, imageVersion, fontSize) {
            runCatching {
                    HtmlRenderer.render(
                        context,
                        renderedHtml,
                        linkColor.toAndroidColor(),
                        linkClick,
                        onImageClick = { url ->
                            val resolved = imageGetter.resolveSource(url)
                            val urls = imageGetter.extractUrls(renderedHtml).map(imageGetter::resolveSource)
                            viewer = ImageViewState(urls, urls.indexOf(resolved).coerceAtLeast(0))
                        },
                        imageGetter,
                    )
                }
                .getOrNull()
        }
    LaunchedEffect(renderedHtml) {
        val urls = imageGetter.extractUrls(renderedHtml)
        // 逐张预取：每成功一张 bump 一次版本重渲染，先好的先显示；
        // 已在全局缓存的直接跳过（滚回/重进帖子不重复下载）
        urls.forEach { url ->
            if (imageGetter.cached(url)) return@forEach
            val loaded = withContext(Dispatchers.IO) { imageGetter.prefetch(url) }
            if (loaded) imageVersion++
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextView(ctx).apply {
                if (textColor != Color.Unspecified) {
                    setTextColor(textColor.toAndroidColor())
                }
                setLinkTextColor(linkColor.toAndroidColor())
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { textView ->
            // 字号与行距每次重组施加：设置弹窗滑调实时生效（factory 只建一次实例）
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize.value)
            // 行距：每行额外加 lineSpacingDp 高度的前导（dp 转 px），疏排密排正文
            textView.setLineSpacing(textView.resources.displayMetrics.density * lineSpacingDp, 1f)
            // 字间距：字符间跟踪（sp），0 为默认不跟踪
            textView.setLetterSpacing(letterSpacing)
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

/** 看图器状态：图片地址列表与打开位置（正文图组、上传记录等复用） */
data class ImageViewState(val urls: List<String>, val index: Int)

/**
 * 全屏看图：双指缩放、双击 1x/2.5x 切换、未缩放时左右滑动切换同组图片（滑入动画）、单击关闭。
 * 未缩放时等比占满屏幕且不裁剪（contain-fit）；图片按屏宽采样拉取（走应用代理设置），加载中转圈。
 */
@Composable
fun ImageViewer(
    state: ImageViewState,
    onIndexChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val urls = state.urls
    val context = LocalContext.current
    // 当前展示位置与待滑入目标位置：横滑先加载目标图、加载完成再滑入（切换不闪空）
    var shownIndex by remember { mutableStateOf(state.index.coerceIn(urls.indices)) }
    var pendingIndex by remember { mutableStateOf<Int?>(null) }
    var pendingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var shownBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadedUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(shownIndex) {
        val url = urls.getOrNull(shownIndex).orEmpty()
        if (url.isEmpty() || url == loadedUrl) return@LaunchedEffect
        shownBitmap = ImageLoader.load(context, url)
        loadedUrl = url
    }
    LaunchedEffect(pendingIndex) {
        val target = pendingIndex ?: return@LaunchedEffect
        pendingBitmap = ImageLoader.load(context, urls.getOrNull(target).orEmpty())
    }
    // 滑入动画进度：0 屏外 → 1 到位；完成后提交目标位置（已加载图直接带入，不重载闪空）
    val slideProgress = remember { Animatable(0f) }
    LaunchedEffect(pendingIndex, pendingBitmap) {
        if (pendingIndex == null || pendingBitmap == null) return@LaunchedEffect
        slideProgress.snapTo(0f)
        slideProgress.animateTo(1f, tween(SLIDE_DURATION_MS))
        val target = pendingIndex
        if (target != null) {
            shownBitmap = pendingBitmap
            loadedUrl = urls.getOrNull(target).orEmpty()
            shownIndex = target
            onIndexChange(target)
        }
        pendingIndex = null
        pendingBitmap = null
    }
    var scale by remember(shownIndex) { mutableFloatStateOf(1f) }
    var offset by remember(shownIndex) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(shownIndex) {
                        // PointerInputScope（1.7.x）不是 CoroutineScope，并发手势需 coroutineScope 包裹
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
                                    // 未缩放时横向拖动交给下方滑动检测切换图片，这里只负责缩放后平移
                                    if (next > 1.01f) offset += pan
                                }
                            }
                            launch {
                                // 未缩放时横向滑动切换同组图片：抬手一次只切一张
                                // （长拖动若边拖边切会连跳多张）；目标图就绪后滑入
                                var accum = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { accum = 0f },
                                    onDragEnd = {
                                        if (scale <= 1.01f && kotlin.math.abs(accum) > 120f) {
                                            val target =
                                                (shownIndex + if (accum < 0) 1 else -1)
                                                    .coerceIn(urls.indices)
                                            if (pendingIndex == null && target != shownIndex) {
                                                pendingIndex = target
                                            }
                                        }
                                        accum = 0f
                                    },
                                    onDragCancel = { accum = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        if (scale <= 1.01f) accum += dragAmount
                                    },
                                )
                            }
                        }
                    },
            contentAlignment = Alignment.Center,
        ) {
            val metrics = context.resources.displayMetrics
            val density = metrics.density
            val bmp = shownBitmap
            if (bmp != null) {
                // 未缩放时等比占满屏幕且不裁剪（contain-fit）：取宽/高两方向缩放比的较小者，
                // 缩放倍数（1x–5x、双击 2.5x）在此基础上叠加
                val fit =
                    min(
                        metrics.widthPixels.toFloat() / bmp.width.toFloat(),
                        metrics.heightPixels.toFloat() / bmp.height.toFloat(),
                    )
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier.size(
                            (bmp.width * fit / density).dp,
                            (bmp.height * fit / density).dp,
                        )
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
            // 目标图滑入层：下一张从右滑入、上一张从左滑入（进度 0→1），过程不缩放
            val pending = pendingBitmap
            val target = pendingIndex
            if (pending != null && target != null && target != shownIndex) {
                val fit =
                    min(
                        metrics.widthPixels.toFloat() / pending.width.toFloat(),
                        metrics.heightPixels.toFloat() / pending.height.toFloat(),
                    )
                val direction = if (target > shownIndex) 1f else -1f
                Image(
                    bitmap = pending.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier.size(
                            (pending.width * fit / density).dp,
                            (pending.height * fit / density).dp,
                        )
                            .graphicsLayer {
                                translationX =
                                    (1f - slideProgress.value) * direction * metrics.widthPixels
                            },
                )
            }
        }
    }
}

private const val SLIDE_DURATION_MS = 260

/** 看图加载：按屏宽采样拉取原图（走应用代理设置）；命中缓存（看图器自拉过或内联已成功加载）直接复用不走网络 */
private object ImageLoader {
    /** 看图器自拉图缓存键后缀（内联缓存存限高小图，看图器缓存存按屏宽采样图） */
    private const val VIEW_KEY_SUFFIX = "#view"

    private val client by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            // 网络审计：图片请求也入审计（可对照放大是否产生新请求）
            .addInterceptor(NetworkAuditInterceptor(V2ex.proxyStore))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun load(context: Context, url: String): Bitmap? =
        withContext(Dispatchers.IO) {
            if (url.startsWith("drawable://")) return@withContext localBitmap(context, url)
            // 命中缓存直接复用不再请求网络：#view 键为看图器自拉过；原键为正文/回复内联已成功加载的图
            (cachedBitmap(url + VIEW_KEY_SUFFIX) ?: cachedBitmap(url))?.let { return@withContext it }
            val fetched =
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
            // 入看图器缓存：再开或切回同张不再请求网络
            if (fetched != null) {
                SharedImageCache.put(url + VIEW_KEY_SUFFIX, BitmapDrawable(context.resources, fetched))
            }
            fetched
        }

    /** 全局缓存取 Bitmap（内联图以 BitmapDrawable 入缓存） */
    private fun cachedBitmap(url: String): Bitmap? = (SharedImageCache.get(url) as? BitmapDrawable)?.bitmap

    /** 本地 drawable → Bitmap（看图器显示本地表情） */
    private fun localBitmap(context: Context, url: String): Bitmap? {
        val id =
            context.resources.getIdentifier(
                url.removePrefix("drawable://"), "drawable", context.packageName
            )
        val d = if (id == 0) null else context.getDrawable(id)
        if (d == null || d.intrinsicWidth <= 0) return null
        return Bitmap.createBitmap(
            d.intrinsicWidth, d.intrinsicHeight, Bitmap.Config.ARGB_8888
        ).also { bmp ->
            d.setBounds(0, 0, d.intrinsicWidth, d.intrinsicHeight)
            Canvas(bmp).also { c -> d.draw(c) }
        }
    }
}

/** 当前导航控制器：V2exNativeApp 组合时赋值（同 DeepLinkHolder 模式），供公共组件缺省应用内路由 */
object NavHostHolder {
    var current: NavController? = null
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
        href.startsWith("/member/") -> {
            val name = href.removePrefix("/member/").trim()
            if (name.isNotEmpty()) navController.navigate("member/$name")
        }
        else -> openExternal(context, href)
    }
}

/** 站点域名变体（www/edge/hk 等任意 *.v2ex.com 子域）与自定义域名的绝对地址取站内路径；其余返回 null 交浏览器 */
fun sitePathOf(url: String): String? =
    runCatching {
        val uri = java.net.URI(url)
        if (uri.scheme != "http" && uri.scheme != "https") return@runCatching null
        val host = uri.host.orEmpty().lowercase()
        val configured = java.net.URI(V2ex.client.baseUrl).host.orEmpty().lowercase()
        val isSite = host == "v2ex.com" || host.endsWith(".v2ex.com") || host == configured
        if (!isSite) return@runCatching null
        val path = uri.path.orEmpty()
        if (path.length <= 1) return@runCatching null // 站点首页等无对应屏的地址仍交浏览器
        path
    }.getOrNull()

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
            // 相对路径直接站内；同名绝对地址（www/edge/自定义域名）归一为站内路径；其余外链保留 URLSpan 交浏览器
            val internal = if (url.startsWith("/")) url else sitePathOf(url)
            if (internal == null) continue
            val clickable =
                object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        onInternalLinkClick(internal)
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
 * 全局图片缓存：正文/回复所有 HtmlText 共享同一份（按内存上限 LRU 淘汰）。
 * 回复滚出视窗再滑回、退出帖子再进都直接命中缓存，不再重新下载；
 * 被淘汰的图重新进入时重拉（加载中显示 loading 占位图）。
 */
object SharedImageCache {
    private val maxBytes =
        (Runtime.getRuntime().maxMemory() / 8).toInt().coerceIn(8 * 1024 * 1024, 64 * 1024 * 1024)

    private val cache =
        object : LruCache<String, Drawable>(maxBytes) {
            override fun sizeOf(key: String, value: Drawable): Int {
                val w = value.bounds.width()
                val h = value.bounds.height()
                return if (w > 0 && h > 0) w * h * 4 else 1
            }
        }

    fun get(url: String): Drawable? = cache.get(url)

    fun put(url: String, drawable: Drawable) {
        cache.put(url, drawable)
    }
}

/**
 * 正文图片加载：[getDrawable] 只读缓存（同步渲染不阻塞 UI 线程），未就绪返回
 * loading 占位图；[prefetch] 在 IO 线程拉取并写入全局缓存 [SharedImageCache]，供重渲染使用。
 */
class WebImageGetter(
    private val context: Context,
    private val placeholderDp: Float = 20f,
    private val emoticonDp: Float = 20f,
) : Html.ImageGetter {

    private val okHttp by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            // 网络审计：内联图请求也入审计
            .addInterceptor(NetworkAuditInterceptor(V2ex.proxyStore))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun getDrawable(source: String): Drawable? =
        localDrawable(source) ?: SharedImageCache.get(resolve(source)) ?: placeholder()

    /** 是否已就绪（本地 drawable 直接就绪；网络图看全局缓存） */
    fun cached(source: String): Boolean =
        localDrawable(source) != null || SharedImageCache.get(resolve(source)) != null

    /** 后台预取图片并写入全局缓存（IO 线程调用）；成功入库返回 true */
    fun prefetch(source: String): Boolean {
        if (localDrawable(source) != null) return true
        val url = resolve(source)
        if (SharedImageCache.get(url) != null) return true
        return try {
            val request =
                Request.Builder().url(url).header("User-Agent", V2exClient.USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val bytes = response.body?.bytes() ?: return@use false
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use false
                // 小尺寸内嵌图（如 20px 表情图）按物理像素直显在高密屏上比正文还小；
                // 放大到内联表情尺寸（字号×倍数）与文字保持比例
                val sized = scaleInlineEmoticon(bitmap)
                val scaled = scaleToWidth(sized, MAX_WIDTH_PX)
                // 展示限高：内联图高度不超过 1/3 屏（等比缩，避免长截图撑满整屏）
                val capped = capHeight(scaled, context.resources.displayMetrics.heightPixels / 3)
                val drawable = BitmapDrawable(context.resources, capped)
                // ImageSpan 的高度测量依赖 drawable 的 bounds（默认首绘才设置，
                // 且绘制后不触发重排会导致图高恒为 0）；入缓存时立即设好 bounds
                drawable.setBounds(0, 0, capped.width, capped.height)
                SharedImageCache.put(url, drawable)
                true
            }
        } catch (_: Exception) {
            // 预取失败保持占位图显示
            false
        }
    }

    /** 本地 drawable（drawable:// 名称，随应用打包）：直接返回、不下载 */
    private fun localDrawable(source: String): Drawable? {
        if (!source.startsWith("drawable://")) return null
        val id =
            context.resources.getIdentifier(
                source.removePrefix("drawable://"), "drawable", context.packageName
            )
        if (id == 0) return null
        val drawable = context.getDrawable(id) ?: return null
        // 内联按字号缩放（随字号、方形 bounds）：不再用原生 64px 撑高行
        val side =
            (emoticonDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(12)
        drawable.setBounds(0, 0, side, side)
        return drawable
    }

    /** loading 占位图：跟字一样大的小方块（随字号缩放），加载完成替换为真实图 */
    private fun placeholder(): Drawable {
        val side =
            (placeholderDp * context.resources.displayMetrics.density)
                .toInt()
                .coerceAtLeast(12)
        return LoadingPlaceholderDrawable(side, side)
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

    /** 小图放大到内联表情尺寸：宽高均小于目标才放大（保持比例），大图不受影响 */
    private fun scaleInlineEmoticon(bitmap: Bitmap): Bitmap {
        val target =
            (emoticonDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        if (bitmap.width >= target || bitmap.height >= target) return bitmap
        val scale = target.toFloat() / min(bitmap.width, bitmap.height)
        return Bitmap.createScaledBitmap(
            bitmap,
            max(1, (bitmap.width * scale).toInt()),
            max(1, (bitmap.height * scale).toInt()),
            true,
        )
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

/**
 * 图片 loading 占位图：半透明灰底圆角矩形 + 居中弧线（转圈样式）。
 * 图片未就绪时顶替显示，拉取完成后重渲染替换为真实图片。
 */
internal class LoadingPlaceholderDrawable(
    private val widthPx: Int,
    private val heightPx: Int,
) : Drawable() {

    private val fillPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x2E808080.toInt() // 半透明灰底：深浅主题下都可辨
            style = Paint.Style.FILL
        }
    private val arcPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xA678828C.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

    init {
        setBounds(0, 0, widthPx, heightPx)
    }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), 16f, 16f, fillPaint)
        val r = min(w, h) * 0.16f
        val cx = w / 2f
        val cy = h / 2f
        arcPaint.strokeWidth = min(w, h) * 0.045f
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 280f, false, arcPaint)
    }

    override fun getIntrinsicWidth(): Int = widthPx

    override fun getIntrinsicHeight(): Int = heightPx

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setAlpha(alpha: Int) {
        // 占位图不做透明度调整
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        // 占位图不做颜色过滤
    }
}
