package com.v2exnative.core.data

import android.content.Context
import com.v2exnative.core.model.DefaultHomeTabs
import com.v2exnative.core.model.HomeTabConfig
import com.v2exnative.core.model.HomeTabType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 首页板块（用户自定义 Tab 集合与选中项）持久化，对应 V2Fun 的 homeTabsAtom。
 * SharedPreferences 文件：home_tabs（tabs=JSON 数组、selectedKey=选中板块 key）。
 */
class HomeTabsStore(context: Context) {

    private val prefs = context.getSharedPreferences("home_tabs", Context.MODE_PRIVATE)

    private val _tabs = MutableStateFlow(loadTabs())
    val tabs: StateFlow<List<HomeTabConfig>> = _tabs.asStateFlow()

    private val _selectedKey = MutableStateFlow(loadSelectedKey())
    val selectedKey: StateFlow<String> = _selectedKey.asStateFlow()

    private fun loadTabs(): List<HomeTabConfig> {
        val raw = prefs.getString("tabs", null) ?: return DefaultHomeTabs.list
        val parsed =
            runCatching {
                    val array = JSONArray(raw)
                    (0 until array.length())
                        .map { index ->
                            val obj = array.getJSONObject(index)
                            HomeTabConfig(
                                title = obj.optString("title"),
                                key = obj.optString("key"),
                                type =
                                    runCatching {
                                        HomeTabType.valueOf(obj.optString("type", "TAB"))
                                    }
                                        .getOrDefault(HomeTabType.TAB),
                            )
                        }
                        .filter { it.key.isNotEmpty() }
                }
                .getOrNull()
        return if (parsed.isNullOrEmpty()) DefaultHomeTabs.list else parsed
    }

    private fun loadSelectedKey(): String =
        prefs.getString("selectedKey", null) ?: _tabs.value.firstOrNull()?.key.orEmpty()

    fun saveTabs(list: List<HomeTabConfig>) {
        val array = JSONArray()
        list.forEach { tab ->
            array.put(
                JSONObject()
                    .put("title", tab.title)
                    .put("key", tab.key)
                    .put("type", tab.type.name)
            )
        }
        prefs.edit().putString("tabs", array.toString()).apply()
        _tabs.value = list
    }

    fun setSelectedKey(key: String) {
        prefs.edit().putString("selectedKey", key).apply()
        _selectedKey.value = key
    }

    /** 恢复默认板块并回到第一个 */
    fun reset() {
        saveTabs(DefaultHomeTabs.list)
        setSelectedKey(DefaultHomeTabs.list.first().key)
    }
}