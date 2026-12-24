package com.branchbase.editor

/**
 * 撤销 / 重做的编辑栈 —— **纯逻辑**，不碰 Android 运行时（`EditorHistoryTest` 直接钉）。
 *
 * EditText 自带的撤销没有对外接口，所以自建：一条记录 = 起点 + 删掉的一段 + 插入的一段 + 编辑前后的光标。
 * 撤销 = 把插入的那段换回删掉的那段，重做反过来。
 *
 * 连续打字与连续删除并成一条（[record] 的 `merge`），否则撤销一次只退一个字符。
 * 输入法合成（`n` → `ni` → `你`）在视图那一层先攒成一串事件，合成结束时并成一条交进来。
 */
internal class EditorHistory {

    /**
     * 一次可撤销的编辑。
     *
     * @param typing 这一条是不是「一次敲一个字符」攒出来的 —— 决定下一条打字能不能并进来
     *   （粘贴、替换选区、换行都不算）。
     */
    data class Edit(
        val start: Int,
        val removed: String,
        val inserted: String,
        val selectionBefore: Int,
        val selectionAfter: Int,
        val typing: Boolean = false,
    )

    private val undoStack = ArrayDeque<Edit>()
    private val redoStack = ArrayDeque<Edit>()

    /** 有没有可撤销的（也就是「文件改过没有」：撤销到头就回到没改过的样子）。 */
    val canUndo: Boolean get() = undoStack.isNotEmpty()

    /** 有没有可重做的。 */
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /**
     * 记一次编辑。
     *
     * [merge] 为 true 且上一条能接上时并进上一条（不新增一条）。任何新编辑都会清空重做栈 ——
     * 撤销之后又改了，重做那条路就断了。
     */
    fun record(edit: Edit, merge: Boolean) {
        if (edit.removed.isEmpty() && edit.inserted.isEmpty()) return
        redoStack.clear()
        val last = undoStack.lastOrNull()
        if (merge && last != null) {
            val merged = mergeInto(last, edit)
            if (merged != null) {
                undoStack[undoStack.size - 1] = merged
                return
            }
        }
        undoStack.addLast(edit)
        // 栈有上限：超长的编辑会话里，最早那些步骤早就用不上了
        while (undoStack.size > MAX_ENTRIES) undoStack.removeFirst()
    }

    /** 取出要撤销的那一条（并把它挪进重做栈）；没有可撤销的返回 null。 */
    fun undo(): Edit? = undoStack.removeLastOrNull()?.also { redoStack.addLast(it) }

    /** 取出要重做的那一条（并把它挪回撤销栈）；没有可重做的返回 null。 */
    fun redo(): Edit? = redoStack.removeLastOrNull()?.also { undoStack.addLast(it) }

    /** 清空（调用方整段换了文本：旧的历史对新文本没有意义）。 */
    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    private fun mergeInto(last: Edit, next: Edit): Edit? = when {
        // 连续打字：两条都是「只插入一个字符」，且紧接着上一条的末尾
        last.typing && next.typing && last.start + last.inserted.length == next.start ->
            last.copy(inserted = last.inserted + next.inserted, selectionAfter = next.selectionAfter)
        // 连续退格：这次删掉的一段紧挨在上一条的前面。光标保留整串开始前的那一个（撤销时回到那里）
        last.inserted.isEmpty() && next.inserted.isEmpty() && next.start + next.removed.length == last.start ->
            last.copy(start = next.start, removed = next.removed + last.removed, selectionAfter = next.selectionAfter)
        // 连续向后删除（Delete 键）：位置没动，删掉的一段接在上一条后面
        last.inserted.isEmpty() && next.inserted.isEmpty() && next.start == last.start ->
            last.copy(removed = last.removed + next.removed, selectionAfter = next.selectionAfter)
        else -> null
    }

    companion object {
        /** 撤销栈最多留几条。 */
        const val MAX_ENTRIES: Int = 500

        /** 只插入一个字符（换行除外）才算「打字」：粘贴进来的一长串不与后面的打字并成一条。 */
        fun isTyping(removed: String, inserted: String): Boolean =
            removed.isEmpty() && inserted.length == 1 && inserted != "\n"
    }
}
