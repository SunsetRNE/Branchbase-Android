package com.branchbase.terminal

import android.graphics.Typeface

/**
 * 终端的等宽字体。
 *
 * ## 为什么不直接用 `Typeface.MONOSPACE`
 *
 * 系统字体被厂商的「字体」功能换掉之后，这台机器上 `Typeface.MONOSPACE` 量 `iiii` / `mmmm` / `W`
 * 的宽度一模一样（2026-12-28 真机探针：64 / 212 / 66）——「等宽」已经不存在了。终端按单元格网格
 * 逐格画字，字体不等宽整个网格就错位。按文件加载 AOSP 的等宽字体拿到的才是真正的等宽
 * （同一次探针：152 / 152 / 38）；文件不在的机器（极少见）回落系统等宽。
 *
 * 与 `:editor` 的 `EditorTypefaces` 是同一份事实、同一套取值；两个模块各留一份，
 * 终端模块不依赖编辑器模块。
 */
internal object TerminalTypeface {

    /** AOSP 的等宽字体文件。 */
    private const val MONOSPACE_FILE = "/system/fonts/DroidSansMono.ttf"

    /** 等宽字体（进程内只解析一次）。 */
    val monospace: Typeface by lazy {
        runCatching { Typeface.createFromFile(MONOSPACE_FILE) }.getOrNull()
            ?: runCatching { Typeface.create("monospace", Typeface.NORMAL) }.getOrNull()
            ?: Typeface.MONOSPACE
    }
}
