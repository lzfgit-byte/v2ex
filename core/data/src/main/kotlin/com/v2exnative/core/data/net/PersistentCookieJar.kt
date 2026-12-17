package com.v2exnative.core.data.net

import android.content.Context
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
        val domainMap = store[url.host] ?: return emptyList()
        val now = System.currentTimeMillis()
        return domainMap.values.filter { it.expiresAt > now }
    }

    fun clear() {
        store.clear()
        prefs.edit().clear().apply()
    }

    private fun load() {
        val serialized = prefs.getString("cookies", "").orEmpty()
        if (serialized.isEmpty()) return
        for (line in serialized.split("\n")) {
            val cookie = deserialize(line) ?: continue
            val host = cookie.domain.removePrefix(".")
            store.getOrPut(host) { ConcurrentHashMap() }[cookie.name] = cookie
        }
    }

    private fun persist() {
        val lines = store.values.flatMap { map -> map.values.map(::serialize) }
        prefs.edit().putString("cookies", lines.joinToString("\n")).apply()
    }

    private fun serialize(cookie: Cookie): String =
        listOf(
            cookie.name,
            cookie.value,
            cookie.domain,
            cookie.path,
            cookie.expiresAt.toString(),
            cookie.secure.toString(),
            cookie.hostOnly.toString(),
            cookie.httpOnly.toString(),
        ).joinToString("|")

    private fun deserialize(line: String): Cookie? {
        val parts = line.split("|")
        if (parts.size < 8) return null
        return try {
            val builder =
                Cookie.Builder()
                    .name(parts[0])
                    .value(parts[1])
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
