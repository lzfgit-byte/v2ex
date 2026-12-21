package com.v2exnative.core.data.net

import android.content.Context
import com.v2exnative.core.model.ImgurUpload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Imgur 上传记录（本机持久化）：应用匿名上传到 imgur（无账号），网站没有
 * 「我的上传」列表；每次上传成功记录时间 + 直链，供「图片上传记录」页查看
 * （点条目应用内放大查看该图）。
 */
class ImgurUploadStore(context: Context) {

    private val prefs = context.getSharedPreferences("imgur_uploads", Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(load())

    /** 上传记录列表（新在前） */
    val items: StateFlow<List<ImgurUpload>> = _items.asStateFlow()

    private fun load(): List<ImgurUpload> {
        val raw = prefs.getString("uploads", null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                (0 until array.length())
                    .map { index ->
                        val obj = array.getJSONObject(index)
                        ImgurUpload(time = obj.optString("time"), link = obj.optString("link"))
                    }
                    .filter { it.link.isNotEmpty() }
            }
            .getOrNull()
            .orEmpty()
    }

    /** 记录一次成功上传（新在前，超出上限丢最旧） */
    fun record(link: String) {
        if (link.isBlank()) return
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val updated = (listOf(ImgurUpload(time, link)) + _items.value).take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
    }

    /** 删除单条记录（直链 + 时间匹配），即时持久化 */
    fun remove(target: ImgurUpload) {
        val updated = _items.value.filterNot { it.link == target.link && it.time == target.time }
        if (updated.size == _items.value.size) return
        _items.value = updated
        persist(updated)
    }

    fun clear() {
        _items.value = emptyList()
        prefs.edit().remove("uploads").apply()
    }

    private fun persist(updated: List<ImgurUpload>) {
        val array = JSONArray()
        updated.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("time", item.time)
                    put("link", item.link)
                }
            )
        }
        prefs.edit().putString("uploads", array.toString()).apply()
    }

    private companion object {
        const val MAX_ITEMS = 200
    }
}
