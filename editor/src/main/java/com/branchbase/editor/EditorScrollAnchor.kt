package com.branchbase.editor

import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 编辑器的滚动位置（按**行**）读写口（versionCode 606）。
 *
 * 文件页有三段视图（Markdown / 代码 / 纯文本），切走再切回来要落在同一处：页面在切换时读
 * 「当前最上面一行」，再让另一段把那一行放到最上面。Sora 的滚动是它自己的 scroller，
 * 没有「滚到第 N 行」的公开方法，这层把按行对齐这件事收在模块里 —— 页面不必拿到 CodeEditor 实例。
 *
 * 只在主线程用（[attach] 由 AndroidView 的工厂 / 释放回调调用，读写由页面的事件回调调用）。
 */
class EditorScrollAnchor {

    private var editor: CodeEditor? = null

    /** AndroidView 工厂 / 释放时接上或断开。 */
    internal fun attach(editor: CodeEditor?) {
        this.editor = editor
    }

    /** 当前最上面那一行（0 起）；编辑器还没布局或已释放时是 0。 */
    val firstVisibleLine: Int
        get() = editor?.takeIf { !it.isReleased }?.firstVisibleLine ?: 0

    /**
     * 把第 [line] 行放到最上面。
     *
     * 编辑器是 AndroidView：刚组合出来还没量过，布局要到这一帧的 measure 才有 ——
     * 所以 post 出去等它量完；量不出来（还没布局）就再等一小会儿试一次。
     */
    fun scrollToLine(line: Int) {
        val editor = editor ?: return
        if (editor.isReleased) return
        editor.post { if (!apply(editor, line)) editor.postDelayed({ apply(editor, line) }, RETRY_DELAY_MS) }
    }

    /** 试一次；返回 false = 布局还没就绪，值得再试。 */
    private fun apply(editor: CodeEditor, line: Int): Boolean = runCatching {
        if (editor.isReleased) return@runCatching true
        if (editor.lineCount > 0 && editor.layout.rowCount == 0) return@runCatching false
        val first = editor.firstVisibleLine
        // 视口里能放下几行（按行算；自动换行时一行可能占好几排，这里只取个大概）
        val visible = (editor.lastVisibleLine - first).coerceAtLeast(1)
        val lastLine = (editor.lineCount - 1).coerceAtLeast(0)
        val target = line.coerceIn(0, lastLine)
        when {
            // 目标在视口上面：滚到顶
            target < first -> editor.ensurePositionVisible(target, 0, true)
            // 目标在视口下面：让「目标往下数一屏」的那一行落在底边，目标就落在顶边
            target > first -> editor.ensurePositionVisible((target + visible - 1).coerceAtMost(lastLine), 0, true)
            // 已经在顶边：不动
            else -> Unit
        }
        true
    }.getOrDefault(true)

    private companion object {
        const val RETRY_DELAY_MS = 120L
    }
}
