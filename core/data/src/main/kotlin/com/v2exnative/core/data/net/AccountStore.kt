package com.v2exnative.core.data.net

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 多账号存储：每个账号保存一份 cookie 快照与会话主机，切换账号即把目标账号的
 * 快照整体换回 [PersistentCookieJar]（登录态完全依赖 cookie，无 token）。
 *
 * 持久化在 SharedPreferences 文件 `accounts`：版本前缀 `a1` + 每行一个账号，
 * 字段以竖线分隔（用户名/头像/会话主机/cookie 快照均 Base64 编码，最近活跃时间为纯数字）；
 * 当前账号用户名单独存一键。格式变化时升前缀并整体丢弃旧数据。
 */
class AccountStore(context: Context) {

    data class Account(
        val username: String,
        val avatarUrl: String?,
        val cookieBlob: String,
        val sessionOrigin: String?,
        val lastActiveAt: Long,
    )

    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)

    /** 账号列表：按最近活跃时间降序（当前使用的账号在前） */
    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    /** 当前账号用户名（退出登录后为 null：条目保留、无当前账号） */
    private val _activeUsername = MutableStateFlow(prefs.getString(KEY_ACTIVE, null))
    val activeUsername: StateFlow<String?> = _activeUsername.asStateFlow()

    /** 新增或更新账号（以用户名唯一）并刷新最近活跃时间 */
    fun upsert(username: String, avatarUrl: String?, cookieBlob: String, sessionOrigin: String?) {
        val account =
            Account(username, avatarUrl, cookieBlob, sessionOrigin, System.currentTimeMillis())
        val list = _accounts.value.filter { it.username != username } + account
        _accounts.value = list.sortedByDescending { it.lastActiveAt }
        persist()
    }

    /** 设当前账号（null = 清除当前标记）；同时刷新该账号的最近活跃时间 */
    fun setActive(username: String?) {
        _activeUsername.value = username
        val edit = prefs.edit()
        if (username == null) edit.remove(KEY_ACTIVE) else edit.putString(KEY_ACTIVE, username)
        edit.apply()
        if (username != null) {
            _accounts.value =
                _accounts.value
                    .map {
                        if (it.username == username) it.copy(lastActiveAt = System.currentTimeMillis())
                        else it
                    }
                    .sortedByDescending { it.lastActiveAt }
            persist()
        }
    }

    /** 移除账号条目（仅本机记录，不注销服务端会话） */
    fun remove(username: String) {
        _accounts.value = _accounts.value.filter { it.username != username }
        persist()
    }

    fun get(username: String): Account? = _accounts.value.firstOrNull { it.username == username }

    private fun persist() {
        val lines = _accounts.value.map(::serialize)
        prefs.edit()
            .putString(KEY_LIST, VERSION_PREFIX + lines.joinToString("\n"))
            .apply()
    }

    private fun load(): List<Account> {
        val serialized = prefs.getString(KEY_LIST, "").orEmpty()
        if (serialized.isEmpty()) return emptyList()
        // 旧格式（无版本前缀）无法可靠区分，整体丢弃
        if (!serialized.startsWith(VERSION_PREFIX)) {
            prefs.edit().remove(KEY_LIST).apply()
            return emptyList()
        }
        return serialized
            .removePrefix(VERSION_PREFIX)
            .split("\n")
            .mapNotNull(::deserialize)
            .sortedByDescending { it.lastActiveAt }
    }

    /** cookie 快照、用户名等字段可能含分隔符，统一 Base64 编码 */
    private fun serialize(account: Account): String =
        listOf(
            encode(account.username),
            encode(account.avatarUrl.orEmpty()),
            encode(account.sessionOrigin.orEmpty()),
            encode(account.cookieBlob),
            account.lastActiveAt.toString(),
        ).joinToString("|")

    private fun deserialize(line: String): Account? {
        val parts = line.split("|")
        if (parts.size != 5) return null
        return try {
            val username = decode(parts[0])
            if (username.isEmpty()) return null
            Account(
                username = username,
                avatarUrl = decode(parts[1]).ifEmpty { null },
                cookieBlob = decode(parts[3]),
                sessionOrigin = decode(parts[2]).ifEmpty { null },
                lastActiveAt = parts[4].toLong(),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(value: String): String =
        Base64.encodeToString(value.toByteArray(), Base64.NO_WRAP)

    private fun decode(value: String): String =
        String(Base64.decode(value, Base64.NO_WRAP), Charsets.UTF_8)

    private companion object {
        const val VERSION_PREFIX = "a1\n"
        const val KEY_LIST = "list"
        const val KEY_ACTIVE = "active"
    }
}