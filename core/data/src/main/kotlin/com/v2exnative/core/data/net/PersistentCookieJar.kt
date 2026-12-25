package com.v2exnative.core.data.net

import android.content.Context
import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * 持久化 CookieJar：V2EX 是 Cookie 会话（登录态完全依赖 Cookie），
 * 应用重启后必须恢复 Cookie 才能保持登录。
 */
class PersistentCookieJar(context: Context) : CookieJar {

    private val prefs = context.getSharedPreferences("v2ex_cookies", Context.MODE_PRIVATE)

    companion object {
        private const val VERSION_PREFIX = "v2\n"
    }

    /** host -> (cookieName -> cookie) */
    private val store = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    init {
        load()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val domainMap = store.getOrPut(url.host) { ConcurrentHashMap() }
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            if (cookie.expiresAt <= now) {
                domainMap.remove(cookie.name)
            } else {
                domainMap[cookie.name] = cookie
            }
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val host = url.host
        // 精确主机匹配 + 域级 cookie（key 为去前导点的域，如 v2ex.com 匹配 www.v2ex.com）
        val result = mutableListOf<Cookie>()
        for ((key, map) in store) {
            if (host == key || host.endsWith(".$key")) {
                result.addAll(map.values.filter { it.expiresAt > now })
            }
        }
        return result
    }

    fun clear() {
        store.clear()
        prefs.edit().clear().apply()
    }

    /** 导出当前 cookie 集为快照 blob（每行一个 cookie、字段竖线分隔、值 Base64 编码）：多账号存储用 */
    fun snapshot(): String =
        store.values.flatMap { map -> map.values.map(::serialize) }.joinToString("\n")

    /** 从快照 blob 恢复 cookie 集（整体替换旧集合）并持久化：多账号切换用 */
    fun restore(blob: String) {
        store.clear()
        for (line in blob.split("\n")) {
            if (line.isEmpty()) continue
            val cookie = deserialize(line) ?: continue
            val host = cookie.domain.removePrefix(".")
            store.getOrPut(host) { ConcurrentHashMap() }[cookie.name] = cookie
        }
        persist()
    }

    private fun load() {
        val serialized = prefs.getString("cookies", "").orEmpty()
        if (serialized.isEmpty()) return
        // 旧格式（值未 Base64 编码）无法可靠区分，整体丢弃要求重新登录
        if (!serialized.startsWith(VERSION_PREFIX)) {
            prefs.edit().remove("cookies").apply()
            return
        }
        for (line in serialized.removePrefix(VERSION_PREFIX).split("\n")) {
            val cookie = deserialize(line) ?: continue
            val host = cookie.domain.removePrefix(".")
            store.getOrPut(host) { ConcurrentHashMap() }[cookie.name] = cookie
        }
    }

    private fun persist() {
        val lines = store.values.flatMap { map -> map.values.map(::serialize) }
        prefs.edit()
            .putString("cookies", VERSION_PREFIX + lines.joinToString("\n"))
            .apply()
    }

    /** cookie 值本身可能含分隔符（如 V2EX 的 `2|1:0|…`），故值做 Base64 编码 */
    private fun serialize(cookie: Cookie): String =
        listOf(
            cookie.name,
            Base64.encodeToString(cookie.value.toByteArray(), Base64.NO_WRAP),
            cookie.domain,
            cookie.path,
            cookie.expiresAt.toString(),
            cookie.secure.toString(),
            cookie.hostOnly.toString(),
            cookie.httpOnly.toString(),
        ).joinToString("|")

    private fun deserialize(line: String): Cookie? {
        val parts = line.split("|")
        // 旧格式（值未编码、含 |）字段数会多于 8，直接丢弃
        if (parts.size != 8) return null
        return try {
            val value = String(Base64.decode(parts[1], Base64.NO_WRAP), Charsets.UTF_8)
            val builder =
                Cookie.Builder()
                    .name(parts[0])
                    .value(value)
                    .expiresAt(parts[4].toLong())
                    .path(parts[3])
            if (parts[5].toBoolean()) builder.secure()
            if (parts[6].toBoolean()) builder.hostOnlyDomain(parts[2]) else builder.domain(parts[2])
            if (parts[7].toBoolean()) builder.httpOnly()
            builder.build()
        } catch (_: Exception) {
            null
        }
    }
}
