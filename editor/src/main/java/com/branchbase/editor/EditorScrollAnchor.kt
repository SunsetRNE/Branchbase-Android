package com.branchbase.editor

/**
 * 编辑器的滚动位置（按**逻辑行**）读写口（versionCode 606）。
 *
 * 文件页有三段视图（Markdown / 代码 / 纯文本），切走再切回来要落在同一处：页面在切换时读
 * 「当前最上面一行」，再让另一段把那一行放到最上面。滚动是 EditText 自己的，没有「滚到第 N 行」
 * 的公开方法，这层把按行对齐这件事收在模块里 —— 页面不必拿到 EditText 实例。
 *
 * 只在主线程用（[attach] 由 AndroidView 的工厂 / 释放回调调用，读写由页面的事件回调调用）。
 */
class EditorScrollAnchor {

    private var view: BranchbaseEditorView? = null

    /** AndroidView 工厂 / 释放时接上或断开。 */
    internal fun attach(view: BranchbaseEditorView?) {
        this.view = view
    }

    /** 当前最上面那一行（0 起）；编辑器还没布局或已释放时是 0。 */
    val firstVisibleLine: Int
        get() = view?.firstVisibleLine() ?: 0

    /**
     * 把第 [line] 行放到最上面。
     *
     * 编辑器是 AndroidView：刚组合出来还没量过，布局要到这一帧的 measure 才有 ——
     * 所以 post 出去等它量完；量不出来（还没布局）就再等一小会儿试一次。
     */
    fun scrollToLine(line: Int) {
        val view = view ?: return
        view.post { if (!view.scrollToLineNow(line)) view.postDelayed({ view.scrollToLineNow(line) }, RETRY_DELAY_MS) }
    }

    private companion object {
        const val RETRY_DELAY_MS = 120L
    }
}
