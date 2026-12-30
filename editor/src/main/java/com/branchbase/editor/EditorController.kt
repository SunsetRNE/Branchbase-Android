package com.branchbase.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 页面拿在手里的编辑器句柄。
 *
 * 顶栏的撤销 / 重做在页面里画，却要驱动编辑器里的编辑栈 —— 页面不能伸手进编辑器的 View。
 * 页面 `remember` 一个句柄传给 [BranchbaseCodeEditor]，之后读它的状态、调它的方法。
 *
 * 状态是 Compose 的 `State`：编辑器每记一条就改写一次，顶栏那两枚图标据此置灰 / 亮起。
 * 句柄没接上编辑器时（还没组合出来 / 已释放）调用是空操作，状态是「没有可撤销 / 可重做」。
 */
class EditorController internal constructor() {

    internal var view: BranchbaseEditorView? = null
        private set

    /** 有没有可撤销的（文件没改过就是 false）。 */
    var canUndo by mutableStateOf(false)
        private set

    /** 有没有可重做的。 */
    var canRedo by mutableStateOf(false)
        private set

    /** 光标所在行（从 1 起）。 */
    var cursorLine by mutableIntStateOf(1)
        private set

    /** 光标所在列（从 1 起，按字符数）。 */
    var cursorColumn by mutableIntStateOf(1)
        private set

    /** 正文一共有多少行（换行符个数 + 1，末尾的空行也算一行）。 */
    var lineCount by mutableIntStateOf(1)
        private set

    /** 当前查找命中了多少处（versionCode 753）；没有查找、查询为空或正则写错时是 0。 */
    var matchCount by mutableIntStateOf(0)
        private set

    /** 当前选中的是第几处命中（从 1 起）；没有选中时是 0。 */
    var currentMatch by mutableIntStateOf(0)
        private set

    /** 查询按正则解析不了（只在开了正则时会出现）。 */
    var searchInvalid by mutableStateOf(false)
        private set

    /** 有没有可回退的位置（versionCode 831）：转到行、搜索跳走过才为 true。 */
    var canGoBack by mutableStateOf(false)
        private set

    /** 有没有可前进的位置（versionCode 831）：回退过才为 true。 */
    var canGoForward by mutableStateOf(false)
        private set

    /** 撤销一步；没有可撤销的或编辑器没接上时什么都不做。 */
    fun undo() {
        view?.undo()
    }

    /** 重做一步；没有可重做的或编辑器没接上时什么都不做。 */
    fun redo() {
        view?.redo()
    }

    /** 执行一次行操作：作用于选中的各行，没有选区时是当前行。 */
    fun runLineOp(op: LineOp) {
        view?.applyLineOp(op)
    }

    /**
     * 按下符号栏上的一个键（versionCode 734）：把内容插进光标处；成对键插一对、光标落中间，有选区时把选区包起来。
     * 编辑器只读（预览中）时什么都不做。
     */
    fun insertSymbol(key: SymbolKey) {
        view?.insertSymbol(key)
    }

    /**
     * 跳到第 [line] 行（从 1 起）的行首，并把它滚进视口（versionCode 752）；越界夹到第一行 / 最后一行。
     * 只读态（预览中）也能跳 —— 它只挪光标与滚动位置，不改文本。
     */
    fun goToLine(line: Int) {
        view?.goToLine(line)
    }

    /**
     * 设一次查找（versionCode 753）：全文找出命中，起点往后最近的一处设为当前、选中并滚过去。
     * 查询为空 = 没有查找；开了正则但写错了不抛异常，[searchInvalid] 为 true、命中数 0。
     */
    fun search(query: String, options: EditorSearchOptions = EditorSearchOptions()) {
        view?.setSearch(query, options)
    }

    /** 跳到下一处命中（到头绕回第一处）。 */
    fun findNext() {
        view?.findNext()
    }

    /** 跳到上一处命中（到头绕回最后一处）。 */
    fun findPrevious() {
        view?.findPrevious()
    }

    /** 关掉查找：摘掉命中底色，命中数归零。 */
    fun clearSearch() {
        view?.clearSearch()
    }

    /** 把当前那一处命中换成 [replacement]（versionCode 755）；没有当前命中、或只读态（预览中）时什么都不做。 */
    fun replaceCurrent(replacement: String) {
        view?.replaceCurrent(replacement)
    }

    /** 把全部命中换成 [replacement]，返回换了几处；没有命中或只读态时是 0。 */
    fun replaceAll(replacement: String): Int = view?.replaceAll(replacement) ?: 0

    /**
     * 页面被别的整屏页盖住时调用（840）：收掉选中的浮动工具条与手柄 —— 它们是框架另开的弹窗，
     * 编辑器只是被盖在下面，它们会漏到上面那一页。选区收成光标（落在选区靠前的那一端）、焦点交出；不改正文。
     */
    fun dismissSelectionUi() {
        view?.dismissSelectionUi()
    }

    /** 回到上一个位置（831）：转到行、搜索跳走之前的那里；没有可回退的或编辑器没接上时什么都不做。 */
    fun goBack() {
        view?.goBack()
    }

    /** 前往下一个位置（831）：回退之前的那里；没有可前进的或编辑器没接上时什么都不做。 */
    fun goForward() {
        view?.goForward()
    }

    internal fun attach(view: BranchbaseEditorView) {
        this.view = view
        view.controller = this
        view.publishHistoryState()
        view.publishCursor()
        view.publishLineCount()
        view.publishSearch()
        view.publishJumpState()
    }

    internal fun detach(view: BranchbaseEditorView) {
        if (this.view !== view) return
        this.view = null
        canUndo = false
        canRedo = false
        lineCount = 1
        matchCount = 0
        currentMatch = 0
        searchInvalid = false
        canGoBack = false
        canGoForward = false
    }

    internal fun publish(canUndo: Boolean, canRedo: Boolean) {
        this.canUndo = canUndo
        this.canRedo = canRedo
    }

    internal fun publishCursor(line: Int, column: Int) {
        cursorLine = line
        cursorColumn = column
    }

    internal fun publishLineCount(count: Int) {
        lineCount = count
    }

    internal fun publishSearch(count: Int, current: Int, invalid: Boolean) {
        matchCount = count
        currentMatch = current
        searchInvalid = invalid
    }

    internal fun publishJump(canGoBack: Boolean, canGoForward: Boolean) {
        this.canGoBack = canGoBack
        this.canGoForward = canGoForward
    }
}

/** 记住一个 [EditorController]。页面在自己的组合里创建，传给 [BranchbaseCodeEditor]。 */
@Composable
fun rememberEditorController(): EditorController = remember { EditorController() }
