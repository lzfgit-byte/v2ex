package com.v2exnative.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * 记事本文件夹（本机持久化）：站点 /notes 为平铺列表，文件夹是本地分组概念。
 * 「草稿」为内置固定文件夹（解析得出草稿的条目自动归入，不可新建/删除/移动）；
 * 用户文件夹可新建，普通条目可手动归入（未归类为默认）。
 */
class NoteFolderStore(context: Context) {

    private val prefs = context.getSharedPreferences("note_folders", Context.MODE_PRIVATE)

    private val _folders = MutableStateFlow(loadFolders())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    private val _assignments = MutableStateFlow(loadAssignments())

    private fun loadFolders(): List<String> =
        runCatching {
                val array = org.json.JSONArray(prefs.getString("folders", "[]"))
                (0 until array.length()).map { array.getString(it) }
            }
            .getOrNull()
            .orEmpty()

    private fun loadAssignments(): Map<Long, String> =
        runCatching {
                val obj = JSONObject(prefs.getString("assignments", "{}"))
                val map = mutableMapOf<Long, String>()
                obj.keys().forEach { key ->
                    key.toLongOrNull()?.let { id -> map[id] = obj.getString(key) }
                }
                map
            }
            .getOrNull()
            .orEmpty()

    /** 新建文件夹：去空、去与内置「草稿」重名、去重；成功返回 true */
    fun createFolder(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == DRAFT_FOLDER) return false
        if (_folders.value.contains(trimmed)) return false
        val updated = _folders.value + trimmed
        _folders.value = updated
        prefs.edit().putString("folders", org.json.JSONArray(updated).toString()).apply()
        return true
    }

    /** 删除用户文件夹：归入该文件夹的条目回到未归类 */
    fun removeFolder(name: String) {
        val updated = _folders.value.filter { it != name }
        _folders.value = updated
        val assignments = _assignments.value.toMutableMap()
        assignments.entries.removeAll { it.value == name }
        _assignments.value = assignments.toMap()
        persistAssignments(assignments)
        prefs.edit().putString("folders", org.json.JSONArray(updated).toString()).apply()
    }

    /** 条目归属文件夹；null=未归类（草稿条目不走这里，恒为「草稿」） */
    fun folderOf(noteId: Long): String? = _assignments.value[noteId]

    fun assign(noteId: Long, folder: String?) {
        val updated = _assignments.value.toMutableMap()
        if (folder == null) updated.remove(noteId) else updated[noteId] = folder
        persistAssignments(updated)
    }

    private fun persistAssignments(map: Map<Long, String>) {
        _assignments.value = map.toMap()
        val obj = JSONObject()
        map.forEach { (id, folder) -> obj.put(id.toString(), folder) }
        prefs.edit().putString("assignments", obj.toString()).apply()
    }

    companion object {
        /** 内置草稿文件夹：草稿条目固定归入 */
        const val DRAFT_FOLDER = "草稿"
    }
}