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
import android.text.style.URLSpan
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.text.HtmlCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import com.v2exnative.core.data.net.V2exClient
import com.v2exnative.core.data.V2ex
import com.v2exnative.core.data.parse.ContentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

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

/** HTML 正文渲染：后台线程解析（含图片加载），主线程只负责显示 */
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
    var spanned by remember(html) { mutableStateOf<CharSequence?>(null) }

    LaunchedEffect(html) {
        spanned =
            withContext(Dispatchers.Default) {
                HtmlRenderer.render(context, html, linkColor.toAndroidColor(), onInternalLinkClick)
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
            spanned?.let { textView.text = it }
        },
    )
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
    ): CharSequence {
        val sanitized = ContentParser.sanitize(html)
        val imageGetter = WebImageGetter(context)
        val spanned =
            HtmlCompat.fromHtml(sanitized, HtmlCompat.FROM_HTML_MODE_LEGACY, imageGetter, null)

        val builder = SpannableStringBuilder(spanned)
        val spans = builder.getSpans(0, builder.length, URLSpan::class.java)
        for (span in spans) {
            val url = span.url
            if (!url.startsWith("/")) continue // 外链保留 URLSpan，由浏览器打开
            val start = builder.getSpanStart(span)
            val end = builder.getSpanEnd(span)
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
        return builder
    }
}

/** 正文图片加载（渲染在后台线程执行，阻塞式网络可接受） */
class WebImageGetter(private val context: Context) : Html.ImageGetter {

    private val cache = LruCache<String, Drawable>(64)

    private val okHttp by lazy {
        OkHttpClient.Builder()
            .proxySelector(V2ex.client.proxySelector)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    override fun getDrawable(source: String): Drawable? {
        val url =
            when {
                source.startsWith("http") -> source
                source.startsWith("//") -> "https:$source"
                else -> V2ex.client.resolveUrl(source)
            }
        cache.get(url)?.let { return it }
        return try {
            val request =
                Request.Builder().url(url).header("User-Agent", V2exClient.USER_AGENT).get().build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val drawable = BitmapDrawable(context.resources, scaleToWidth(bitmap, MAX_WIDTH_PX))
                cache.put(url, drawable)
                drawable
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleToWidth(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val height = (bitmap.height * maxWidth.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, height, true)
    }

    private companion object {
        const val MAX_WIDTH_PX = 720
    }
}
