package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.branchbase.R
import com.branchbase.editor.SymbolBarCodec
import com.branchbase.editor.SymbolBarLayout
import com.branchbase.ui.settings.SettingsKeys

/**
 * 读写「符号栏的标签页与键位」的唯一入口（versionCode 837；清单 §7.5 / §7.7）。
 *
 * 落盘在 `ui_settings` 的 [SettingsKeys.EDITOR_SYMBOL_BAR] 里，带 `schema` 的 JSON；
 * 读失败、schema 不认识、字段越界都整份回落出厂默认（[SymbolBarCodec.parse] 返回 null）。
 * [revision] 是进程级修订号（同 [EditorToolMenuStore]）：页面把布局读进自己的 `remember` 之后，
 * 别处改了它不知道 —— 按修订号重读一次。
 */
internal object EditorSymbolBarStore {
    var revision by mutableIntStateOf(0)
        private set

    /** 出厂布局：只有一个叫「默认」的页。 */
    fun default(context: Context): SymbolBarLayout = SymbolBarLayout.default(context.getString(R.string.label_default))

    fun load(context: Context): SymbolBarLayout =
        SymbolBarCodec.parse(SettingsKeys.prefs(context).getString(SettingsKeys.EDITOR_SYMBOL_BAR, null)) ?: default(context)

    fun save(context: Context, layout: SymbolBarLayout) {
        SettingsKeys.prefs(context).edit().putString(SettingsKeys.EDITOR_SYMBOL_BAR, SymbolBarCodec.toJson(layout)).apply()
        revision++
    }

    /** 恢复默认（§7.5）：整套布局回到出厂「默认」页。 */
    fun reset(context: Context) {
        save(context, default(context))
    }
}
