package com.branchbase.editor

import android.content.Context
import android.graphics.Rect
import android.text.Spannable
import android.text.Spanned
import android.text.method.ArrowKeyMovementMethod
import android.text.style.BackgroundColorSpan
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View.MeasureSpec
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.widget.EditText
import android.widget.OverScroller
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max

/**
 * 打底的 [EditText]：只加七件 `TextView` 自己没有对外接口的事。
 *
 * 1. **把变化告诉外层**：滚动 / 文本 / 选区 / 布局变了就回调，[BranchbaseEditorView] 据此重画行号栏；
 *    光标动了另外回调一次，外层把横向滚动条带到光标处。
 * 2. **括号配对高亮**：光标紧挨括号时给这一对挂背景色（[BracketMatcher] 算位置）。
 * 3. **纵向甩动**：EditText 只能拖动滚动、没有惯性；这里补一个最朴素的 `OverScroller`。
 * 4. **回车与 Tab**：交给外层换行并补缩进 / 加减缩进，不让 Tab 把焦点带出编辑器；软键盘直接递进来的
 *    换行符与制表符在输入连接上换成同一个结果（versionCode 735）。
 * 5. **拖动光标锁**：手指拖动只滚内容、光标一步不动（[EditorDragGuard]，versionCode 774）。
 * 6. **诊断钩子**：触摸 / 选区 / 滚动 / 预绘制各留一个口子给调试包的探针（[EditorProbe]，versionCode 775），
 *    正式包里全是空操作。
 * 7. **上锁的拖动抬手不挪光标**：框架的 movement method 在抬手时会把光标挪到「视口里看得见的偏移」，
 *    上锁的拖动不走那个分支（[DragAwareMovementMethod]，versionCode 777）。
 * 8. **滚离光标之后不跟着光标回去**：框架在预绘制 / 布局里会把视口外的光标滚进视口；手指拖动上锁之后
 *    这条路关掉，光标或文本一变再打开（[caretFollowOpen]，versionCode 779）。
 * 9. **点按落在哪（versionCode 807）**：实时预览里光标所在的行要露出源码，点按那一下要按手指的位置落光标 ——
 *    框架在「刚拿回焦点」时把光标摆回原处的那一下不算用户挪的光标（[onCaretMoved] 的参数），
 *    抬手后再报一次并带上手指的位置（[tapX] / [tapY]）。
 *
 * 选区手柄、放大镜、输入法（含合成）、剪贴板、滚动全是 EditText 自带的，这里不碰。
 */
internal class CodeEditText(context: Context) : EditText(context) {

    /** 内容 / 选区 / 滚动 / 布局变了：外层要重画行号栏。 */
    var onContentInvalidated: (() -> Unit)? = null

    /** 重新布局了（尺寸 / 内边距 / 字体变了）：外层据此作废按排版算出来的缓存（行号续数、折行箭头位置）。 */
    var onLayoutChanged: (() -> Unit)? = null

    /**
     * 光标移动了：外层据此把横向滚动条带到光标处（不换行排版用）。
     *
     * 参数为真 = 这次是框架在「刚拿回焦点」时把光标摆回原处（不是用户挪的）：实时预览那一下不跟着露出源码，
     * 否则点一下别处，上一行会先闪一下源码（versionCode 807）。
     */
    var onCaretMoved: ((Boolean) -> Unit)? = null

    /** Tab 键（true = 按着 Shift）：实体键盘或输入法发来的都行。外层据此加 / 减一档缩进。 */
    var onTabKey: ((Boolean) -> Unit)? = null

    /** 回车键（没有组合键）：外层据此换行并补上这一行行首的缩进。 */
    var onEnterKey: (() -> Unit)? = null

    /** 括号配对高亮是否开启（代码排版开、纯文本排版关）。 */
    var bracketHighlightEnabled: Boolean = false

    /** 括号配对的背景色（ARGB）。 */
    var bracketColor: Int = 0

    /**
     * 换行档的折行宽度（像素）；0 = 不换行，父层给多宽就排多宽。
     *
     * 为什么要在输入框自己量：外层是横向滚动容器（`HorizontalScrollView`），它量孩子时宽度**不设上限**，
     * `MATCH_PARENT` 在那种规格下等于「想多宽就多宽」，正文一行排到底、根本不折
     * （743 真机：自动换行开着，行尾却被裁掉）。所以换行档由外层把视口宽度交下来，这里把宽度规格钉成它。
     */
    var wrapWidth: Int = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = wrapWidth
        if (width > 0 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.EXACTLY) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /**
     * 挂在正文上的配对背景色（最多两个）。
     *
     * 声明成可空是因为**父类构造期间就会用到它**：`TextView` 的构造函数里 `setText("")` 会触发一次
     * 选区变化，[onSelectionChanged] → [updateBracketHighlight] 那时就被调到了，而 Kotlin 的字段初始化
     * 排在父类构造之后 —— 不可空的字段那时还是 null，一用就崩（735 真机：一点「编辑」就闪退）。
     */
    private var bracketSpans: ArrayList<BackgroundColorSpan>? = null

    private val flingScroller = OverScroller(context)
    private var velocityTracker: VelocityTracker? = null
    private var trackingTouch = false

    /** 甩动期间攒下的滚动补偿（像素）：见 [shiftScrollBy]。 */
    private var flingShift: Int = 0

    /** 拖动光标锁：手指拖动越过触摸容差之后，挪动由输入框自己滚、光标不许动（versionCode 774）。 */
    private val dragGuard = EditorDragGuard(ViewConfiguration.get(context).scaledTouchSlop.toFloat())

    /**
     * 抬手 / 取消那一下正在交给框架：上锁过的拖动要让 [DragAwareMovementMethod] 别走框架那个挪光标的分支
     * （versionCode 777）。只在 [onTouchEvent] 的抬手 / 取消那一支里、框架收尾前后为真。
     */
    internal var suppressFrameworkCaretMove: Boolean = false

    /**
     * 框架「把视口外的光标滚进视口」现在该不该生效（versionCode 779）。
     *
     * 手指拖动上锁的那一刻起关掉：用户已经亲手把内容滚离了光标，框架不该再把视口拉回光标那一行。
     * 光标或文本一变（点按、输入、撤销、跳到某一行……）就重新打开。
     *
     * 声明成基本类型：父类构造期间 [onSelectionChanged] / [onTextChanged] 就会被调到，
     * 那时引用类型的字段还是 null。
     */
    private var caretFollowOpen = true

    /** 上锁的拖动正在进行（上锁那一下到抬手 / 取消之间）：这期间框架自己挪的光标不算「光标动了」。 */
    private var lockedGesture = false

    /** 正在把光标摆回上锁时的位置：这次选区变化是输入框自己做的，不算「光标动了」。 */
    private var restoringLockedSelection = false

    /** 正在 [onFocusChanged] 里：这段时间的选区变化是框架把光标摆回原处（versionCode 807）。 */
    private var inFocusChange = false

    /** 这一下抬手是不是点按（没上锁的拖动）：只在框架收尾前后为真，外层据此按手指位置重摆光标（807）。 */
    internal var tapActive: Boolean = false
        private set

    /** 点按抬手时手指在输入框里的位置（[tapActive] 为真时有效）。 */
    internal var tapX: Float = 0f
        private set
    internal var tapY: Float = 0f
        private set

    init {
        // 抬手那一下由它决定要不要走框架「把光标挪到视口里」的分支（versionCode 777）
        setMovementMethod(DragAwareMovementMethod())
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        EditorProbes.active?.scrolled(t, oldt, Thread.currentThread().stackTrace)
        onContentInvalidated?.invoke()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        // 光标动了：框架可以再把视口带到光标处（779）。上锁的拖动期间框架自己挪的光标、
        // 以及抬手时把它摆回去的那一下，都不算
        if (!lockedGesture && !restoringLockedSelection) caretFollowOpen = true
        EditorProbes.active?.let { probe ->
            val (line, column) = lineAndColumnAt(selEnd)
            probe.selection(selStart, selEnd, line, column, scrollY, Thread.currentThread().stackTrace)
        }
        updateBracketHighlight()
        onCaretMoved?.invoke(inFocusChange)
        onContentInvalidated?.invoke()
    }

    /**
     * 焦点变了（versionCode 807）：框架会把光标摆回失去焦点前的位置 —— 那一下选区变化要认得出来，
     * 实时预览不跟着它露出源码（点一下别处时，上一行不该先闪一下）。
     */
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        inFocusChange = true
        try {
            super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        } finally {
            inFocusChange = false
        }
    }

    /**
     * 框架在预绘制里把视口外的光标滚进来（`TextView.onPreDraw` → `bringPointIntoView`）。
     *
     * - [caretFollowOpen] 为假时整步跳过：用户已经亲手把内容滚离了光标，框架不该把视口拉回光标那一行
     *   （779 真机：甩动停下约半秒后整篇弹回第一行）。跳过时框架那边「已登记预绘制」的标记还留着，
     *   等闸门重新打开后的下一帧照常走。
     * - 正式包里与不覆写一样；调试包里给探针留一个口子：框架那一步走完前后的滚动位置都记下来。
     */
    override fun onPreDraw(): Boolean {
        if (!caretFollowOpen && layout != null) {
            EditorProbes.active?.preDraw(scrollY, selectionStart, selectionEnd, scrollY, true, Thread.currentThread().stackTrace)
            return true
        }
        val probe = EditorProbes.active ?: return super.onPreDraw()
        val before = scrollY
        val result = super.onPreDraw()
        probe.preDraw(before, selectionStart, selectionEnd, scrollY, false, Thread.currentThread().stackTrace)
        return result
    }

    /** 偏移对应的行列（都从 1 起）；文本还没准备好或偏移越界时是 -1。 */
    private fun lineAndColumnAt(offset: Int): Pair<Int, Int> {
        val current = text ?: return -1 to -1
        if (offset < 0 || offset > current.length) return -1 to -1
        return EditorLines.lineAndColumnAt(current, offset)
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        // 文本变了（输入、撤销、回灌）：框架可以再把视口带到光标处（779）
        caretFollowOpen = true
        updateBracketHighlight()
        onContentInvalidated?.invoke()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // 框架可能在这里补一次「把光标滚进视口」（预绘制时排版还定不下来，框架把它记下来留到布局时做）：
        // 闸门关着就按回原位
        val beforeX = scrollX
        val beforeY = scrollY
        super.onLayout(changed, left, top, right, bottom)
        if (!caretFollowOpen && (scrollX != beforeX || scrollY != beforeY)) scrollTo(beforeX, beforeY)
        // 只通知重画行号栏。这里**不**报「光标动了」：键盘弹出 / 收起也会重新布局，
        // 每次都把横向滚动条拉回光标处，会把用户手动滚到别处看的那一段弹回去。
        onContentInvalidated?.invoke()
        onLayoutChanged?.invoke()
    }

    // ───────────────────── 回车与 Tab（versionCode 735）─────────────────────

    /**
     * Tab / 回车交给外层（加 / 减一档缩进、换行并补上缩进），不让 Tab 把焦点带出编辑器。
     *
     * `TextView` 自己不认 Tab：它落到 `View.onKeyDown` 上是「焦点移到下一个控件」。
     * 带着 Ctrl / Alt / Meta 的组合键不拦（那是别的快捷键）。输入法用 `sendKeyEvent` 发来的按键
     * 也走这里。
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            val tab = onTabKey
            if (keyCode == KeyEvent.KEYCODE_TAB && tab != null) {
                tab(event.isShiftPressed)
                return true
            }
            val enter = onEnterKey
            val isEnter = keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (isEnter && !event.isShiftPressed && enter != null) {
                enter()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    /**
     * 输入连接外包一层：软键盘**直接递进来**的换行符 / 制表符在这里换成补好缩进的版本。
     *
     * 为什么不在文本落地之后再补：框架在 `commitText` 之后按「递进来的那段文字」摆光标，
     * 落地后补的缩进会被光标甩在前面。换成「一次递进更长的文字」，光标与撤销记录都只算一次。
     *
     * - 换行符 → 换行符 + 这一行行首的缩进；
     * - 制表符 → 当作 Tab 键交给外层（与实体键盘的 Tab 同一套规矩）；
     * - 其余原样递进去。
     */
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val base = super.onCreateInputConnection(outAttrs) ?: return null
        return object : InputConnectionWrapper(base, true) {

            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val tab = onTabKey
                if (tab != null && isTab(text)) {
                    tab(false)
                    return true
                }
                val expanded = expandedNewline(text) ?: return super.commitText(text, newCursorPosition)
                return super.commitText(expanded, newCursorPosition)
            }

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val tab = onTabKey
                if (tab != null && isTab(text)) {
                    tab(false)
                    return true
                }
                val expanded = expandedNewline(text) ?: return super.setComposingText(text, newCursorPosition)
                return super.setComposingText(expanded, newCursorPosition)
            }
        }
    }

    private fun isTab(text: CharSequence?): Boolean = text != null && text.length == 1 && text[0] == '\t'

    /** 递进来的正好是一个换行符时，返回「换行符 + 这一行行首的缩进」；否则返回 null（原样递进去）。 */
    private fun expandedNewline(text: CharSequence?): String? {
        if (text == null || text.length != 1 || text[0] != '\n') return null
        val current = this.text ?: return null
        val offset = minOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        return "\n" + EditorIndent.leadingIndent(current, offset)
    }

    // ───────────────────── 括号配对 ─────────────────────

    /**
     * 重新算一次配对并挂上背景色。
     *
     * 每次都先把上一对摘掉再挂新的：文本一变，旧 span 的位置会被 `Spannable` 跟着挪，
     * 留着就是「高亮停在错的地方」。选区不是光标（有选区）时不画。
     *
     * 父类构造期间（字段还没初始化）也会被调到：那时没有可摘的 span，直接返回。
     */
    private fun updateBracketHighlight() {
        val spans = bracketSpans ?: return
        val editable = text ?: return
        if (editable !is Spannable) return
        spans.forEach { editable.removeSpan(it) }
        spans.clear()
        if (!bracketHighlightEnabled) return
        if (selectionStart != selectionEnd) return
        val pair = BracketMatcher.match(editable, selectionEnd) ?: return
        pair.forEach { position ->
            val span = BackgroundColorSpan(bracketColor)
            editable.setSpan(span, position, position + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spans.add(span)
        }
    }

    // ───────────────────── 纵向甩动 ─────────────────────

    /**
     * 触摸事件：记速度（抬手起甩用）、守住「横向只归外层」这条线，并给手指拖动上光标锁。
     *
     * 框架的拖动滚动会顺手把输入框横向也带着走；不换行档正文比视口宽，横向滚动只该由外层的
     * 横向滚动容器管（光标跟随、跳到某一行都按它的位置算），所以每次处理完把输入框的横向滚动按回 0。
     *
     * 手指拖动越过触摸容差之后，挪动改由 [dragScroll] 自己滚（光标不动）；抬手 / 取消时先让框架收尾，
     * 再看光标有没有被动过，被动过就摆回上锁时的位置（775：摆回排在框架后面 —— 框架要是在抬手
     * 那一下里把光标挪了，排在它前面的摆回会被盖掉；777：上锁的拖动抬手时先让 [DragAwareMovementMethod]
     * 别走框架那个挪光标的分支，摆回只是兜底）。摆回不算「光标动了」：框架跟着光标滚视口那条路
     * 仍然关着（[caretFollowOpen]，779）。
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val probe = EditorProbes.active
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopFling()
                trackingTouch = true
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                dragGuard.onDown(event.x, event.y, selectionStart, selectionEnd)
                lockedGesture = false
                probe?.attach(context, width, height, paddingLeft, paddingTop)
            }
            MotionEvent.ACTION_MOVE -> if (trackingTouch) velocityTracker?.addMovement(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (trackingTouch) {
                    trackingTouch = false
                    velocityTracker?.let { tracker ->
                        tracker.addMovement(event)
                        tracker.computeCurrentVelocity(VELOCITY_UNITS_PX_PER_SECOND)
                        startFling(tracker.yVelocity)
                        tracker.recycle()
                    }
                    velocityTracker = null
                }
            }
        }
        val handled = when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (trackingTouch) dragScroll(event) else super.onTouchEvent(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // 点按（没上锁的拖动）：记下手指的位置，实时预览露出源码后按它把光标摆回手指下面（807）
                val isTap = event.actionMasked == MotionEvent.ACTION_UP && !dragGuard.isLocked
                tapX = event.x
                tapY = event.y
                tapActive = isTap
                // 上锁过的拖动：框架的抬手分支会把光标挪到「视口里看得见的偏移」，先告诉 movement method 别走那一支（777）
                suppressFrameworkCaretMove = dragGuard.isLocked
                try {
                    super.onTouchEvent(event)
                } finally {
                    suppressFrameworkCaretMove = false
                    tapActive = false
                }
                val finish = dragGuard.onFinish(selectionStart, selectionEnd)
                lockedGesture = false
                if (finish.restoreStart >= 0) {
                    // 摆回上锁时的位置是我们自己做的选区变化：别因此把闸门打开（779）
                    restoringLockedSelection = true
                    try {
                        setSelection(finish.restoreStart, finish.restoreEnd)
                    } finally {
                        restoringLockedSelection = false
                    }
                }
                // 点按：框架在抬手时已经摆过光标；这里带着手指的位置再报一次（光标没变时也报），实时预览据此重摆（807）
                if (isTap) onCaretMoved?.invoke(false)
                true
            }
            else -> super.onTouchEvent(event)
        }
        if (probe != null) {
            val decision = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> "down"
                MotionEvent.ACTION_MOVE -> if (trackingTouch) null else "forward-untracked"
                MotionEvent.ACTION_UP -> "up"
                MotionEvent.ACTION_CANCEL -> "cancel"
                else -> "other"
            }
            if (decision != null) {
                val atTouch = if (event.actionMasked == MotionEvent.ACTION_UP) {
                    lineAndColumnAt(getOffsetForPosition(event.x, event.y))
                } else {
                    -1 to -1
                }
                probe.touch(
                    event.actionMasked, event.x, event.y, event.rawX, event.rawY, event.eventTime,
                    decision, selectionStart, selectionEnd, scrollY, atTouch.first, atTouch.second,
                )
            }
        }
        if (scrollX != 0) scrollTo(0, scrollY)
        return handled
    }

    /**
     * 手指挪动：上锁之后自己滚（纵向跟手），没上锁照常交给框架。
     *
     * 上锁的那一下要 [cancelLongPress]：之后的挪动框架收不到了，长按得取消。它顺带让 `Editor.onTouchUpEvent`
     * 在抬手时不走，但抬手挪光标的其实是 movement method 的抬手分支 —— 那一支在 777 里拦。
     * 上锁的同时关掉框架「把光标滚进视口」那条路（[caretFollowOpen]，779）。
     */
    private fun dragScroll(event: MotionEvent): Boolean {
        val move = dragGuard.onMove(
            event.x,
            event.y,
            isFinger(event),
            (event.metaState and KeyEvent.META_SHIFT_ON) != 0,
            selectionStart,
            selectionEnd,
        )
        EditorProbes.active?.touch(
            event.actionMasked, event.x, event.y, event.rawX, event.rawY, event.eventTime,
            when (move) {
                is EditorDragGuard.Move.Forward -> "forward"
                is EditorDragGuard.Move.Scroll -> if (move.first) "scroll-first" else "scroll"
            },
            selectionStart, selectionEnd, scrollY, -1, -1,
        )
        return when (move) {
            is EditorDragGuard.Move.Forward -> super.onTouchEvent(event)
            is EditorDragGuard.Move.Scroll -> {
                if (move.first) {
                    cancelLongPress()
                    // 上锁：用户亲手把内容滚离了光标，从这一刻起框架别再把视口拉回光标那一行（779）
                    lockedGesture = true
                    caretFollowOpen = false
                }
                scrollTo(0, (scrollY + move.dy.toInt()).coerceIn(0, maxScrollY()))
                true
            }
        }
    }

    /** 这一下是不是手指（鼠标、触控笔各有各的规矩，不上锁）。 */
    private fun isFinger(event: MotionEvent): Boolean {
        if (event.pointerCount <= 0) return false
        return when (event.getToolType(0)) {
            MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_UNKNOWN -> true
            else -> false
        }
    }

    /**
     * 抬手时按纵向速度起甩。
     *
     * 有选区时不甩：那一下拖的多半是选区手柄（手柄拖到边缘时框架自己在滚），给惯性只会失控。
     */
    private fun startFling(velocityY: Float) {
        if (abs(velocityY) <= ViewConfiguration.get(context).scaledMinimumFlingVelocity) return
        if (selectionStart != selectionEnd) return
        val maxScroll = maxScrollY()
        if (maxScroll <= 0) return
        flingShift = 0
        flingScroller.fling(0, scrollY.coerceIn(0, maxScroll), 0, -velocityY.toInt(), 0, 0, 0, maxScroll)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (flingScroller.computeScrollOffset()) {
            scrollTo(scrollX, (flingScroller.currY + flingShift).coerceIn(0, maxScrollY()))
            postInvalidateOnAnimation()
        } else if (flingShift != 0) {
            // 甩完了：最后一帧已经把补偿并进滚动位置里
            flingShift = 0
        }
    }

    /** 停掉正在进行的甩动（跳到某一行、搜索跳转之前调用：否则下一帧又被甩回去）。 */
    fun stopFling() {
        flingScroller.forceFinished(true)
        flingShift = 0
    }

    /**
     * 视口上方的排版变了高度（高亮窗口摘 / 挂了样式）时调用：滚动位置跟着挪 [dy] 像素，视口里的内容原地不动
     * （versionCode 817）。
     *
     * 甩动中滚动器记的是绝对位置，直接改滚动位置会被下一帧盖回去 —— 改成把补偿攒进 [flingShift]，
     * 甩动的每一帧都带上。
     */
    fun shiftScrollBy(dy: Int) {
        if (dy == 0) return
        val target = (scrollY + dy).coerceIn(0, maxScrollY())
        if (flingScroller.isFinished) {
            scrollTo(scrollX, target)
        } else {
            flingShift += target - scrollY
        }
    }

    /** 纵向最多能滚多远（像素）；内容不足一屏时是 0。 */
    private fun maxScrollY(): Int {
        val layout = layout ?: return 0
        return max(0, layout.height + paddingTop + paddingBottom - height)
    }

    private companion object {
        const val VELOCITY_UNITS_PX_PER_SECOND = 1000
    }
}

/**
 * [ArrowKeyMovementMethod] 的子类：上锁的拖动抬手时，不让框架把光标挪走（versionCode 777）。
 *
 * 框架的抬手分支（`ArrowKeyMovementMethod.onTouchEvent` 的 `ACTION_UP`）：只要这一下手势里滚动过
 * （按下时的 `scrollY` 与抬手时不一样），就调 `TextView.moveCursorToVisibleOffset()` —— 光标行不在视口里时
 * 把光标挪到「视口里看得见的偏移」（视口顶往下第 2 排 / 底往上倒数第 2 排）。774 的光标锁因此在真机上没守住；
 * 775 改成「框架收尾后再摆回」包住了，但摆回又触发框架的 `bringPointIntoView` 把视口滚回去、和甩动打架，
 * 抬手那一帧黄条与行号会闪一下。
 *
 * 这里从源头断掉：输入框把抬手交给框架之前把 [CodeEditText.suppressFrameworkCaretMove] 置真，本类就把这一下
 * 当作「手势被收走」递给框架，不进步骤方法自己的抬手分支。点按、长按、选区拖动照旧。
 */
private class DragAwareMovementMethod : ArrowKeyMovementMethod() {

    override fun onTouchEvent(widget: TextView, buffer: Spannable, event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return super.onTouchEvent(widget, buffer, event)
        if ((widget as? CodeEditText)?.suppressFrameworkCaretMove != true) {
            return super.onTouchEvent(widget, buffer, event)
        }
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        try {
            return super.onTouchEvent(widget, buffer, cancel)
        } finally {
            cancel.recycle()
        }
    }
}
