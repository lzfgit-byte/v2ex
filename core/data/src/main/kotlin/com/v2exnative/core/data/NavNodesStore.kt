package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.NavNodeGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 节点导航分组持久化（对应 V2Fun 的 navNodesAtom）。
 * SharedPreferences 文件：nav_nodes。
 * 来源：首页「Curated Nodes」区块解析（V2exClient 响应钩子），非空才覆盖；
 * 无分组时「节点导航」页仅显示「全部节点」。
 */
class NavNodesStore(context: Context) {

    private val prefs = context.getSharedPreferences("nav_nodes", Context.MODE_PRIVATE)

    private val _groups = MutableStateFlow(load())
    val groups: StateFlow<List<NavNodeGroup>> = _groups.asStateFlow()

    private fun load(): List<NavNodeGroup> {
        val raw = prefs.getString("groups", null) ?: return emptyList()
        return runCatching {
                val array = JSONArray(raw)
                (0 until array.length())
                    .map { index ->
                        val obj = array.getJSONObject(index)
                        val namesArray = obj.optJSONArray("nodeNames")
                        NavNodeGroup(
                            title = obj.optString("title"),
                            nodeNames =
                                (0 until (namesArray?.length() ?: 0))
                                    .map { nameIndex -> namesArray!!.optString(nameIndex) }
                                    .filter { it.isNotEmpty() },
                        )
                    }
                    .filter { it.title.isNotEmpty() }
            }
                .getOrNull()
                .orEmpty()
    }

    /** 覆盖保存（与 V2Fun 一致：解析结果非空才更新） */
    fun save(groups: List<NavNodeGroup>) {
        if (groups.isEmpty()) return
        val array = JSONArray()
        groups.forEach { group ->
            val namesArray = JSONArray()
            group.nodeNames.forEach { namesArray.put(it) }
            array.put(
                JSONObject()
                    .put("title", group.title)
                    .put("nodeNames", namesArray)
            )
        }
        prefs.edit().putString("groups", array.toString()).apply()
        _groups.value = groups
    }
}