package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.branchbase.ui.settings.SettingsKeys
import org.json.JSONObject

/**
 * 编辑器设置（versionCode 761 起）。
 *
 * 落盘在 `ui_settings` 的 [SettingsKeys.EDITOR_SETTINGS] 里，一段带 `schema` 的 JSON ——
 * 不另开 prefs 文件：备份白名单只放行 `ui_settings.xml`（见 `AppPrefs.kt`）。
 *
 * 「参考应用」里这几项的当前值是：字体大小 15、行距 1 倍、行号开、缩进参考线开、不断词开、快捷功能栏开。
 * 这里只有缩进参考线默认**关**：Branchbase 现状不画它，改观感的事不默认替用户做。
 * 字体大小默认 12（代码排版的现状）而不是参考应用的 15 —— 没动过设置的用户不该看到字号变化。
 */
internal data class EditorSettings(
    /** 字体大小（sp）：代码排版的字号，纯文本按 14 : 12 跟着变（见 `EditorTypography`）。 */
    val fontSize: Float = DEFAULT_FONT_SIZE,
    /** 行距倍数：1 = 排版自带（代码 1.15、纯文本 1.35）。 */
    val lineSpacing: Float = DEFAULT_LINE_SPACING,
    /** 显示行号。 */
    val showLineNumbers: Boolean = true,
    /** 显示缩进参考线（每级缩进一条竖线）。 */
    val indentGuides: Boolean = false,
    /** 自动换行时不断词（单词不被折到下一行）。 */
    val wrapWholeWords: Boolean = true,
    /** 显示快捷功能栏（底部符号栏）。 */
    val symbolBar: Boolean = true,
    /** 显示空白符号（832）：空格画成一个点，制表符画成一条横线。 */
    val showWhitespace: Boolean = false,
    /** 隐藏单个空格（832）：依赖上一项；不画前后都没有别的空白符的空格。 */
    val hideSingleSpaces: Boolean = false,
    /** 显示 ASCII 控制字符（833）：NUL、ESC 等显示为缩写标记。 */
    val showAsciiControls: Boolean = false,
    /** 显示 Unicode 特殊字符（833）：零宽空格、不换行空格、方向控制符等显示为 ZWSP、NBSP、LRM 等缩写标记。 */
    val showUnicodeSpecials: Boolean = true,
) {
    companion object {
        /** 落盘格式的版本：读到的号不是这个就整份回落默认。 */
        const val SCHEMA = 1

        const val DEFAULT_FONT_SIZE = 12f
        const val MIN_FONT_SIZE = 10f
        const val MAX_FONT_SIZE = 24f

        const val DEFAULT_LINE_SPACING = 1f
        const val MIN_LINE_SPACING = 1f
        const val MAX_LINE_SPACING = 2f
    }
}

/**
 * 读一段设置 JSON（纯函数，有单测）。
 *
 * 读不到、不是 JSON、schema 不认识 → 整份默认；单个字段缺失、类型不对或越界 → 那个字段取默认。
 */
internal fun parseEditorSettings(json: String?): EditorSettings {
    val fallback = EditorSettings()
    if (json.isNullOrBlank()) return fallback
    return runCatching {
        val o = JSONObject(json)
        if (o.optInt("schema", 0) != EditorSettings.SCHEMA) return fallback
        EditorSettings(
            fontSize = o.finiteInRange("fontSize", EditorSettings.MIN_FONT_SIZE, EditorSettings.MAX_FONT_SIZE)
                ?: fallback.fontSize,
            lineSpacing = o.finiteInRange("lineSpacing", EditorSettings.MIN_LINE_SPACING, EditorSettings.MAX_LINE_SPACING)
                ?: fallback.lineSpacing,
            showLineNumbers = o.optBoolean("showLineNumbers", fallback.showLineNumbers),
            indentGuides = o.optBoolean("indentGuides", fallback.indentGuides),
            wrapWholeWords = o.optBoolean("wrapWholeWords", fallback.wrapWholeWords),
            symbolBar = o.optBoolean("symbolBar", fallback.symbolBar),
            showWhitespace = o.optBoolean("showWhitespace", fallback.showWhitespace),
            hideSingleSpaces = o.optBoolean("hideSingleSpaces", fallback.hideSingleSpaces),
            showAsciiControls = o.optBoolean("showAsciiControls", fallback.showAsciiControls),
            showUnicodeSpecials = o.optBoolean("showUnicodeSpecials", fallback.showUnicodeSpecials),
        )
    }.getOrDefault(fallback)
}

/** 这个字段在 [min]..[max] 之内才要；缺失、不是数、NaN、越界都返回 null。 */
private fun JSONObject.finiteInRange(name: String, min: Float, max: Float): Float? {
    if (!has(name)) return null
    val value = optDouble(name, Double.NaN).toFloat()
    return if (value.isFinite() && value in min..max) value else null
}

/** 写成落盘的那段 JSON（纯函数，有单测）。 */
internal fun EditorSettings.toJson(): String = JSONObject().apply {
    put("schema", EditorSettings.SCHEMA)
    put("fontSize", fontSize.toDouble())
    put("lineSpacing", lineSpacing.toDouble())
    put("showLineNumbers", showLineNumbers)
    put("indentGuides", indentGuides)
    put("wrapWholeWords", wrapWholeWords)
    put("symbolBar", symbolBar)
    put("showWhitespace", showWhitespace)
    put("hideSingleSpaces", hideSingleSpaces)
    put("showAsciiControls", showAsciiControls)
    put("showUnicodeSpecials", showUnicodeSpecials)
}.toString()

/**
 * 读写编辑器设置的唯一入口。
 *
 * [revision] 是进程级修订号（同 `CommitModeStore`）：页面把设置读进自己的 `remember` 之后，
 * 别处改了它不知道 —— 按修订号重读一次。
 */
internal object EditorSettingsStore {
    var revision by mutableIntStateOf(0)
        private set

    fun load(context: Context): EditorSettings =
        parseEditorSettings(SettingsKeys.prefs(context).getString(SettingsKeys.EDITOR_SETTINGS, null))

    fun save(context: Context, settings: EditorSettings) {
        SettingsKeys.prefs(context).edit().putString(SettingsKeys.EDITOR_SETTINGS, settings.toJson()).apply()
        revision++
    }

    /** 读出来、改一处、写回去。 */
    fun update(context: Context, transform: (EditorSettings) -> EditorSettings) {
        save(context, transform(load(context)))
    }
}
