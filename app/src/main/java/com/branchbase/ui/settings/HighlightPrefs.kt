package com.branchbase.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.branchbase.editor.EditorLanguage
import com.branchbase.editor.EditorSyntaxCache

/**
 * 语法高亮的落盘状态（versionCode 603；728 换内核时删掉，782 按新内核接回）。
 *
 * 三枚开关（预缓存 / 崩溃后自动关闭 / 崩溃警告弹窗，默认全开）、勾选的语种（默认 24 个全勾）、
 * 最近打开过的语种（预缓存按它取前 [EditorSyntaxCache.MAX_ENTRIES] 个）、待提示的崩溃与已看过的崩溃。
 *
 * 语种存**枚举名**（不存 ordinal）。独立的 prefs 文件（名字沿用 603 的 `syntax_highlight`）：
 * 不与别的设置互相拖累，老用户换内核前勾掉过的语种接着生效。
 */
internal object HighlightPrefs {

    private const val PREFS = "syntax_highlight"
    private const val KEY_PRE_CACHE = "pre_cache"
    private const val KEY_AUTO_CLOSE = "auto_close_on_crash"
    private const val KEY_CRASH_DIALOG = "crash_dialog"
    private const val KEY_ENABLED = "enabled_languages"
    private const val KEY_RECENT = "recent_languages"
    private const val KEY_PENDING = "pending_notices"
    private const val KEY_SEEN = "seen_notices"

    /** 最近打开过的语种最多记这么多个（预缓存只取前几个，多的留给「按需补进来」）。 */
    private const val RECENT_LIMIT = 12

    /** 进程级版本号：谁写完 +1，读它的组合函数重组（套路同 `CommitModeStore.revision`）。 */
    var revision by mutableIntStateOf(0)
        private set

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun edit(context: Context, commit: Boolean = false, block: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs(context).edit()
        editor.block()
        // 崩溃路径上必须落盘才生效（进程可能马上就没了）：那种调用传 commit = true
        if (commit) editor.commit() else editor.apply()
        revision++
    }

    // ───────────────── 三枚开关（默认全开） ─────────────────

    fun preCache(context: Context): Boolean = prefs(context).getBoolean(KEY_PRE_CACHE, true)

    fun setPreCache(context: Context, value: Boolean, commit: Boolean = false) =
        edit(context, commit) { putBoolean(KEY_PRE_CACHE, value) }

    fun autoCloseOnCrash(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_CLOSE, true)

    fun setAutoCloseOnCrash(context: Context, value: Boolean) =
        edit(context) { putBoolean(KEY_AUTO_CLOSE, value) }

    fun crashDialog(context: Context): Boolean = prefs(context).getBoolean(KEY_CRASH_DIALOG, true)

    fun setCrashDialog(context: Context, value: Boolean) =
        edit(context) { putBoolean(KEY_CRASH_DIALOG, value) }

    // ───────────────── 勾选的语种（默认全勾） ─────────────────

    fun enabledLanguages(context: Context): Set<EditorLanguage> {
        val stored = prefs(context).getStringSet(KEY_ENABLED, null) ?: return EditorLanguage.entries.toSet()
        return stored.mapNotNullTo(LinkedHashSet()) { name -> EditorLanguage.entries.firstOrNull { it.name == name } }
    }

    /** 能不能高亮：自己勾着，且前置语种全都勾着（必然校验，630）。 */
    fun isEnabled(context: Context, language: EditorLanguage?): Boolean =
        language != null && EditorLanguage.isUsable(language, enabledLanguages(context))

    /**
     * 路径 → 实际要高亮的语种（冲突校验，629）：`.h` 这种两个语种都认的扩展名，取第一个能高亮的候选
     * （两个都能高亮还是 C —— 与 629 之前一致；只有 C++ 能高亮就是 C++）。认不出来或一个都不能高亮返回 null。
     */
    fun languageFor(context: Context, path: String): EditorLanguage? =
        EditorLanguage.resolve(path, enabledLanguages(context))

    /**
     * 勾一个语种 = 连它前置的语种一起勾上；取消一个 = 连靠它的语种一起取消（必然校验，630）。
     *
     * 崩溃后的自动关闭也走这里：出事的语种关掉后，靠它的语种跟着关。
     */
    fun setLanguageEnabled(context: Context, language: EditorLanguage, enabled: Boolean, commit: Boolean = false) {
        val current = enabledLanguages(context)
        val next = if (enabled) {
            EditorLanguage.withPrerequisites(current, language)
        } else {
            EditorLanguage.withoutDependents(current, language)
        }
        edit(context, commit) { putStringSet(KEY_ENABLED, next.mapTo(LinkedHashSet()) { it.name }) }
    }

    /**
     * 启动时把旧的勾选集合收拾成自洽的（630）：关掉「自己勾着、但前置没勾」的语种。
     * 幂等，自洽的集合不写盘。
     */
    fun settleEnabled(context: Context) {
        val current = enabledLanguages(context)
        val settled = EditorLanguage.settle(current)
        if (settled == current) return
        edit(context) { putStringSet(KEY_ENABLED, settled.mapTo(LinkedHashSet()) { it.name }) }
    }

    // ───────────────── 最近打开过的语种 ─────────────────

    fun recentLanguages(context: Context): List<EditorLanguage> =
        prefs(context).getString(KEY_RECENT, null)
            ?.split(',')
            ?.mapNotNull { name -> EditorLanguage.entries.firstOrNull { it.name == name } }
            .orEmpty()

    fun markRecent(context: Context, language: EditorLanguage) {
        val next = (listOf(language) + recentLanguages(context).filterNot { it == language }).take(RECENT_LIMIT)
        edit(context) { putString(KEY_RECENT, next.joinToString(",") { it.name }) }
    }

    // ───────────────── 崩溃提示：待提示的 / 已看过的 ─────────────────

    fun pendingNotices(context: Context): List<HighlightNotice> =
        prefs(context).getStringSet(KEY_PENDING, null)
            ?.mapNotNull { HighlightNotice.decode(it) }
            .orEmpty()

    /** 入队一条提示。同一类（[HighlightNotice.key]）已看过或已在队列里 → 不重复入队。 */
    fun queueNotice(context: Context, notice: HighlightNotice): Boolean {
        val pending = pendingNotices(context)
        if (pending.any { it.key == notice.key }) return false
        if (notice.key in seenKeys(context)) return false
        edit(context, commit = true) {
            putStringSet(KEY_PENDING, (pending + notice).mapTo(LinkedHashSet()) { it.encode() })
        }
        return true
    }

    /** 取走一条该类提示并记入「已看过」—— 同一类崩溃只弹一次（用户裁决）。 */
    fun takeNotice(context: Context, kind: HighlightCrashKind): HighlightNotice? {
        val pending = pendingNotices(context)
        val notice = pending.firstOrNull { it.kind == kind } ?: return null
        edit(context, commit = true) {
            putStringSet(KEY_PENDING, pending.filterNot { it.key == notice.key }.mapTo(LinkedHashSet()) { it.encode() })
            putStringSet(KEY_SEEN, (seenKeys(context) + notice.key).toSet())
        }
        return notice
    }

    private fun seenKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_SEEN, null).orEmpty()
}
