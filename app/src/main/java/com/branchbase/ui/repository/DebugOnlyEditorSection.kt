package com.branchbase.ui.repository

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.branchbase.BuildConfig

/**
 * 「只在调试包出现」的编辑器设置段（versionCode 771）。
 *
 * 实现放在调试源集（`app/src/debug`）里，正式包的源集里没有那个类 —— 主源集只留这个接口和一个按类名取实现的
 * [rememberDebugOnlyEditorSection]：调试包里反射拿到实现，设置页才画得出那一行；正式包（以及没带调试源集的
 * 其它可调试构建类型）取不到，恒为 null。
 */
internal interface DebugOnlyEditorSection {

    /** 画在编辑器设置页里的那一行。 */
    @Composable
    fun Row(onClick: () -> Unit)

    /** 整页的调试页；返回键先回到设置页。 */
    @Composable
    fun Page(onBack: () -> Unit)
}

private const val DEBUG_SECTION_CLASS = "com.branchbase.ui.debug.HighlightSelfCheckSection"

/** 调试包里的编辑器设置段；正式包恒为 null。 */
@Composable
internal fun rememberDebugOnlyEditorSection(): DebugOnlyEditorSection? {
    if (!BuildConfig.DEBUG) return null
    return remember {
        runCatching {
            Class.forName(DEBUG_SECTION_CLASS).getDeclaredConstructor().newInstance() as DebugOnlyEditorSection
        }.getOrNull()
    }
}
