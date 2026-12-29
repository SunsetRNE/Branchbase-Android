package com.branchbase.editor

import org.json.JSONArray
import org.json.JSONObject

/**
 * 符号栏的整套布局：有顺序的标签页列表（versionCode 837；清单 §7.5 / §7.7）。
 *
 * 每个标签页 = 名字 + 最多 [SymbolBarLayout.MAX_KEYS]（3 排 × 7 列）个键；出厂只有一个「默认」页。
 * 上限是产品裁决（§7.5）：标签页 1–6 个、名字不超过 4 个字、每页不超过 21 个键。
 */
data class SymbolBarTab(val name: String, val keys: List<SymbolKey>)

data class SymbolBarLayout(val tabs: List<SymbolBarTab>) {
    companion object {
        /** 标签页最多几个。 */
        const val MAX_TABS = 6

        /** 一个标签页最多几个键（3 排 × 7 列）。 */
        const val MAX_KEYS = 21

        /** 标签页名字最多几个字。 */
        const val MAX_NAME_LENGTH = 4

        /** 一排几个键。 */
        const val COLUMNS = 7

        /** 一个标签页最多几排键。 */
        const val ROWS = 3

        /** 出厂布局：只有一个叫 [defaultName] 的页，键位是 [SymbolKeys.DefaultKeys]。 */
        fun default(defaultName: String): SymbolBarLayout =
            SymbolBarLayout(listOf(SymbolBarTab(defaultName, SymbolKeys.DefaultKeys)))
    }
}

/**
 * 布局与落盘 JSON 之间的转换（纯函数，有单测）。
 *
 * 落盘的样子：`{"schema":1,"tabs":[{"name":"默认","keys":[{"label":"→","insert":"\t","paired":false},…]},…]}`
 *
 * 读不到、不是 JSON、schema 不认识、字段越界（超过 6 页 / 21 键、名字为空或超过 4 字、
 * 键的显示文本或插入内容为空）→ 返回 null，调用方整份回落出厂默认（§7.7）。
 */
object SymbolBarCodec {

    /** 落盘格式的版本：读到的号不是这个就整份回落默认。 */
    const val SCHEMA = 1

    fun parse(json: String?): SymbolBarLayout? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(json)
            if (root.optInt("schema", 0) != SCHEMA) return null
            val tabsJson = root.optJSONArray("tabs") ?: return null
            if (tabsJson.length() !in 1..SymbolBarLayout.MAX_TABS) return null
            val tabs = ArrayList<SymbolBarTab>(tabsJson.length())
            for (index in 0 until tabsJson.length()) {
                val tabJson = tabsJson.optJSONObject(index) ?: return null
                val name = tabJson.optString("name", "")
                if (name.isBlank() || name.length > SymbolBarLayout.MAX_NAME_LENGTH) return null
                val keysJson = tabJson.optJSONArray("keys") ?: return null
                if (keysJson.length() > SymbolBarLayout.MAX_KEYS) return null
                val keys = ArrayList<SymbolKey>(keysJson.length())
                for (keyIndex in 0 until keysJson.length()) {
                    val keyJson = keysJson.optJSONObject(keyIndex) ?: return null
                    val label = keyJson.optString("label", "")
                    val insert = keyJson.optString("insert", "")
                    if (label.isEmpty() || insert.isEmpty()) return null
                    keys.add(SymbolKey(label, insert, keyJson.optBoolean("paired", false)))
                }
                tabs.add(SymbolBarTab(name, keys))
            }
            SymbolBarLayout(tabs)
        }.getOrNull()
    }

    fun toJson(layout: SymbolBarLayout): String = JSONObject().apply {
        put("schema", SCHEMA)
        put("tabs", JSONArray().apply {
            layout.tabs.forEach { tab ->
                put(JSONObject().apply {
                    put("name", tab.name)
                    put("keys", JSONArray().apply {
                        tab.keys.forEach { key ->
                            put(JSONObject().apply {
                                put("label", key.label)
                                put("insert", key.insert)
                                put("paired", key.paired)
                            })
                        }
                    })
                })
            }
        })
    }.toString()
}
