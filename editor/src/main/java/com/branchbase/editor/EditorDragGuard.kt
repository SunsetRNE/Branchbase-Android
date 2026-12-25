package com.branchbase.editor

/**
 * 拖动期间的「光标锁」—— **纯状态机**，不碰 Android 运行时（[EditorDragGuardTest] 直接钉）。
 *
 * 背景（774 真机）：手指在输入框里拖着滚内容，光标会跟着手指跑到别处去（录屏里三次都落在视口底部
 * 那一行的行尾），外层「横向滚动条跟着光标走」再把整篇正文往右带偏。框架里哪一条路把光标带走的
 * 随系统版本与厂商实现而变，这里不去猜它，只守一条规矩：**手指拖动只滚内容，光标一步不动**。
 *
 * 一次手势的走向：
 *
 * 1. **按下**：记下起点与当时的光标位置。
 * 2. **挪动**：手指离起点超过触摸容差就上锁（[isLocked]），之后的挪动一律由输入框自己滚
 *    （[Move.Scroll]，纵向跟手）；没超过容差之前照常交给框架（[Move.Forward]）。
 * 3. **抬手 / 取消**：光标要是被什么带跑了，给出上锁时的位置让输入框摆回去（[Finish]）。
 *
 * 三种情况不上锁，整段手势都交给框架：
 *
 * - 长按、双击拖出来的**选区**（按下之后才出现、或按下之后变过）：那是选区拖动；
 * - 鼠标、触控笔：它们各有各的规矩（鼠标拖动、触控笔手写）；
 * - 按着 Shift 拖：框架拿来扩选。
 */
internal class EditorDragGuard(private val touchSlop: Float) {

    /** 一次挪动的结论。 */
    sealed interface Move {
        /** 照常交给框架。 */
        object Forward : Move

        /**
         * 输入框自己滚：[dy] 是这一下手指往下走了多少像素（内容跟着手指走）。
         * [first] = 这一下刚上锁。
         */
        data class Scroll(val dy: Float, val first: Boolean) : Move
    }

    /**
     * 抬手 / 取消的结论：[wasLocked] = 这段手势上过上锁；光标被带跑了就给出上锁时的位置
     * （`restoreStart >= 0`），否则两个都是 -1。
     */
    data class Finish(val wasLocked: Boolean, val restoreStart: Int, val restoreEnd: Int)

    /** 这段手势已经上锁（之后的挪动都自己滚）。 */
    var isLocked: Boolean = false
        private set

    private var active = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var downSelStart = -1
    private var downSelEnd = -1
    private var lockedSelStart = -1
    private var lockedSelEnd = -1

    /** 手指按下：[x] / [y] 是输入框内坐标，[selectionStart] / [selectionEnd] 是此刻的光标 / 选区。 */
    fun onDown(x: Float, y: Float, selectionStart: Int, selectionEnd: Int) {
        active = true
        isLocked = false
        downX = x
        downY = y
        lastY = y
        downSelStart = selectionStart
        downSelEnd = selectionEnd
        lockedSelStart = -1
        lockedSelEnd = -1
    }

    /**
     * 手指挪动。[isFinger] = 这一下是手指（鼠标 / 触控笔不算），[shiftPressed] = 按着 Shift。
     * [selectionStart] / [selectionEnd] 是此刻的光标 / 选区（长按、双击会在这段手势里造出选区）。
     */
    fun onMove(
        x: Float,
        y: Float,
        isFinger: Boolean,
        shiftPressed: Boolean,
        selectionStart: Int,
        selectionEnd: Int,
    ): Move {
        if (!active) return Move.Forward
        if (!isLocked) {
            val dx = x - downX
            val dy = y - downY
            // 与框架「算不算拖动」同一把尺子：直线距离超过容差
            if (dx * dx + dy * dy <= touchSlop * touchSlop) return Move.Forward
            if (!isFinger || shiftPressed) return Move.Forward
            // 选区是按下之后才有的、或者按下之后变过：长按 / 双击拖出来的选区，整段手势都归框架。
            // （按下时就有、到现在一个字符没变的选区不算：那是普通拖动，照锁。）
            val rangeChanged = selectionStart != selectionEnd &&
                (selectionStart != downSelStart || selectionEnd != downSelEnd)
            if (rangeChanged) return Move.Forward
            isLocked = true
            lockedSelStart = selectionStart
            lockedSelEnd = selectionEnd
            // 第一下从按下算起（与框架「一过容差就把按下的位移一次滚完」同一套），之后各算各的
            val first = downY - y
            lastY = y
            return Move.Scroll(first, first = true)
        }
        val dy = lastY - y
        lastY = y
        return Move.Scroll(dy, first = false)
    }

    /** 抬手或手势被收走：复位，并给出要不要把光标摆回上锁时的位置。 */
    fun onFinish(selectionStart: Int, selectionEnd: Int): Finish {
        val moved = isLocked && lockedSelStart >= 0 && lockedSelEnd >= 0 &&
            (selectionStart != lockedSelStart || selectionEnd != lockedSelEnd)
        val finish = Finish(
            wasLocked = isLocked,
            restoreStart = if (moved) lockedSelStart else -1,
            restoreEnd = if (moved) lockedSelEnd else -1,
        )
        active = false
        isLocked = false
        return finish
    }
}
