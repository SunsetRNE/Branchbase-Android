package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.branchbase.R
import com.branchbase.editor.LineOp
import com.branchbase.ui.settings.SettingsKeys
import com.branchbase.uikit.icons.BranchbaseIcons
import org.json.JSONObject

/**
 * 工具弹窗的功能注册表与「哪些功能上弹窗」的落盘（versionCode 836；清单 §7.2 / §7.3 / §7.4 / §7.7）。
 *
 * 自定义项 = 自定义**哪些功能上工具弹窗**（用户 2026-12-24 裁决）：每一项都是这里已有的功能，
 * 同一功能只出现一次；从弹窗移除只是不显示，功能本身不删。
 * 条件项（切换注释）在弹窗里按语法条件出现，在「编辑工具菜单」页里常驻显示、名称后带「?」。
 */
internal enum class ToolMenuFunction(
    /** 稳定标识（落盘用；改名不改它）。 */
    val id: String,
    val labelRes: Int,
    val icon: ImageVector,
    /** 条件项：语法支持时才出现在弹窗里。 */
    val conditional: Boolean = false,
    /** 出厂默认：行操作与条件项全开，搜索 / 转到指定行默认关，由用户自己加（§7.4）。 */
    val defaultOnMenu: Boolean = true,
) {
    COPY_LINE("line.copy", R.string.editor_op_copy_line, BranchbaseIcons.Filled.ContentCopy),
    CUT_LINE("line.cut", R.string.editor_op_cut_line, BranchbaseIcons.Filled.Remove),
    DELETE_LINE("line.delete", R.string.editor_op_delete_line, BranchbaseIcons.Filled.Delete),
    CLEAR_LINE("line.clear", R.string.editor_op_clear_line, BranchbaseIcons.Filled.Clear),
    REPLACE_LINE("line.replace", R.string.editor_op_replace_line, BranchbaseIcons.Filled.SwapHoriz),
    DUPLICATE_LINE("line.duplicate", R.string.editor_op_duplicate_line, BranchbaseIcons.Filled.Add),
    UPPERCASE("line.uppercase", R.string.editor_op_uppercase, BranchbaseIcons.Filled.KeyboardArrowUp),
    LOWERCASE("line.lowercase", R.string.editor_op_lowercase, BranchbaseIcons.Filled.KeyboardArrowDown),
    INDENT("line.indent", R.string.editor_op_indent, BranchbaseIcons.Filled.CallSplit),
    OUTDENT("line.outdent", R.string.editor_op_outdent, BranchbaseIcons.Filled.Merge),
    TOGGLE_COMMENT("comment.toggle", R.string.editor_op_toggle_comment, BranchbaseIcons.AutoMirrored.Filled.Comment, conditional = true),
    SEARCH("action.search", R.string.action_search, BranchbaseIcons.Filled.Search, defaultOnMenu = false),
    GO_TO_LINE("goto.line", R.string.editor_go_to_line, BranchbaseIcons.Filled.Bookmark, defaultOnMenu = false),
    ;

    /** 这一项对应的行操作；搜索 / 转到指定行不是行操作（由文件页自己开搜索条 / 跳转弹窗）。 */
    val lineOp: LineOp?
        get() = when (this) {
            COPY_LINE -> LineOp.COPY_LINE
            CUT_LINE -> LineOp.CUT_LINE
            DELETE_LINE -> LineOp.DELETE_LINE
            CLEAR_LINE -> LineOp.CLEAR_LINE
            REPLACE_LINE -> LineOp.REPLACE_LINE
            DUPLICATE_LINE -> LineOp.DUPLICATE_LINE
            UPPERCASE -> LineOp.UPPERCASE
            LOWERCASE -> LineOp.LOWERCASE
            INDENT -> LineOp.INDENT
            OUTDENT -> LineOp.OUTDENT
            TOGGLE_COMMENT -> LineOp.TOGGLE_COMMENT
            SEARCH, GO_TO_LINE -> null
        }

    companion object {
        /** 出厂默认：每个功能按 [defaultOnMenu]。 */
        fun defaults(): Map<ToolMenuFunction, Boolean> = entries.associateWith { it.defaultOnMenu }
    }
}

/** 落盘格式的版本：读到的号不是这个就整份回落默认。 */
private const val TOOL_MENU_SCHEMA = 1

/**
 * 读一段「哪些功能上弹窗」的 JSON（纯函数，有单测）：`{"schema":1,"onMenu":{"line.copy":true,…}}`。
 *
 * 读不到、不是 JSON、schema 不认识 → 整份默认；单个功能缺失或类型不对 → 那个功能取默认；认不出的 id 丢掉。
 */
internal fun parseToolMenu(json: String?): Map<ToolMenuFunction, Boolean> {
    val defaults = ToolMenuFunction.defaults()
    if (json.isNullOrBlank()) return defaults
    return runCatching {
        val root = JSONObject(json)
        if (root.optInt("schema", 0) != TOOL_MENU_SCHEMA) return defaults
        val stored = root.optJSONObject("onMenu") ?: return defaults
        defaults.mapValues { (function, default) -> stored.optBoolean(function.id, default) }
    }.getOrDefault(defaults)
}

/** 写成落盘的那段 JSON（纯函数，有单测）。 */
internal fun Map<ToolMenuFunction, Boolean>.toToolMenuJson(): String = JSONObject().apply {
    put("schema", TOOL_MENU_SCHEMA)
    put("onMenu", JSONObject().apply { this@toToolMenuJson.forEach { (function, on) -> put(function.id, on) } })
}.toString()

/**
 * 读写「哪些功能上工具弹窗」的唯一入口。
 *
 * 落盘在 `ui_settings` 的 [SettingsKeys.EDITOR_TOOL_MENU] 里（§7.7：不另开 prefs 文件，备份白名单只放行这一个）。
 * [revision] 是进程级修订号（同 [EditorSettingsStore]）：页面把值读进自己的 `remember` 之后，
 * 别处改了它不知道 —— 按修订号重读一次。
 */
internal object EditorToolMenuStore {
    var revision by mutableIntStateOf(0)
        private set

    fun load(context: Context): Map<ToolMenuFunction, Boolean> =
        parseToolMenu(SettingsKeys.prefs(context).getString(SettingsKeys.EDITOR_TOOL_MENU, null))

    fun save(context: Context, onMenu: Map<ToolMenuFunction, Boolean>) {
        SettingsKeys.prefs(context).edit().putString(SettingsKeys.EDITOR_TOOL_MENU, onMenu.toToolMenuJson()).apply()
        revision++
    }

    /** 读出来、改一处、写回去。 */
    fun update(context: Context, transform: (Map<ToolMenuFunction, Boolean>) -> Map<ToolMenuFunction, Boolean>) {
        save(context, transform(load(context)))
    }

    /** 恢复默认（§7.4）：全部回到出厂默认。 */
    fun reset(context: Context) {
        save(context, ToolMenuFunction.defaults())
    }
}
