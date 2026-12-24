package com.branchbase.editor

/**
 * 编辑器配色（**纯数据**，不依赖 Android 运行时）。
 *
 * ## 为什么要有这一层
 *
 * 配色写错（浅色给白字、深色给黑字、底色与正文同向）编译不报、跑起来不崩，只有真机上肉眼才能发现。
 * 所以「选哪套颜色」抽成这里的纯数据：单测直接断言契约（`EditorPaletteTest`），
 * [BranchbaseEditorView] 只负责把值塞进控件。
 *
 * ## 契约（与换内核前一致）
 *
 * - 正文与行号在浅色下**纯黑**、深色下**纯白** —— 换内核前的 Sora 默认正文色是 `#333333` 且不分深浅，
 *   浅色下发灰、深色下几乎看不见，行号当时也是「发灰」的来源之一；
 * - 画布底色不透明，且与正文分属明暗两端；
 * - 行号栏**不单独给底色**：它与画布是同一块背景（[BranchbaseEditorView] 一次画完），不会出现色带；
 * - 当前行高亮是**浅黄**（深色下是压暗的黄）：它压在底色上、正文下面，不能盖住字；
 * - 只读预览与编辑态共用同一份配色：模块**不提供**「只读专用色板」。
 */
internal data class EditorPalette(
    /** 正文。 */
    val text: Int,
    /** 行号文字（算正文：只读预览里它就是内容的一部分）。 */
    val lineNumber: Int,
    /** 整块画布底色（调用方可以用页面的表面色覆盖它）。 */
    val background: Int,
    /** 当前行高亮：浅黄，铺满整行宽。 */
    val currentLine: Int,
    /** 选中文字的背景。 */
    val selection: Int,
    /** 括号配对命中的背景。 */
    val bracketPair: Int,
    /** 光标。 */
    val cursor: Int,
    /** 选区手柄。 */
    val handle: Int,
    /** 纵向滚动条滑块。 */
    val scrollBar: Int,
) {
    companion object {

        /** 纯黑（浅色模式正文类的值）。 */
        const val PURE_BLACK: Int = 0xFF000000.toInt()

        /** 纯白（深色模式正文类的值）。 */
        const val PURE_WHITE: Int = 0xFFFFFFFF.toInt()

        /** 浅色：正文与行号纯黑、底纯白。 */
        val Light: EditorPalette = EditorPalette(
            text = PURE_BLACK,
            lineNumber = PURE_BLACK,
            background = 0xFFFFFFFF.toInt(),
            currentLine = 0xFFFFF8C5.toInt(),
            selection = 0x330969DA,
            bracketPair = 0x260969DA,
            cursor = 0xFF0969DA.toInt(),
            handle = 0xFF0969DA.toInt(),
            scrollBar = 0x66808080,
        )

        /** 深色：正文与行号纯白、底近黑（Primer `canvas.default`）。 */
        val Dark: EditorPalette = EditorPalette(
            text = PURE_WHITE,
            lineNumber = PURE_WHITE,
            background = 0xFF0D1117.toInt(),
            currentLine = 0x26FFD33D,
            selection = 0x4D58A6FF,
            bracketPair = 0x3358A6FF,
            cursor = 0xFF58A6FF.toInt(),
            handle = 0xFF58A6FF.toInt(),
            scrollBar = 0x668B949E,
        )

        fun forDark(dark: Boolean): EditorPalette = if (dark) Dark else Light
    }
}
