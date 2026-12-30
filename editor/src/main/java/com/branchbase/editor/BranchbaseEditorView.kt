package com.branchbase.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.Spannable
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineBackgroundSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.RelativeSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.StrikethroughSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import android.text.style.UpdateLayout
import android.util.SparseArray
import android.util.TypedValue
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.HorizontalScrollView
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 编辑器本体：**一个 [EditText] 打底**，外面套一层只负责「行号栏 + 滚动条」的 [ViewGroup]。
 *
 * ## 结构
 *
 * ```
 * BranchbaseEditorView            ← 画背景与行号栏（onDraw）、滚动条滑块（dispatchDraw）
 * └─ HorizontalScrollView         ← 只管横向滚动；纵向滚动是 EditText 自己的
 *    └─ CodeEditText              ← 文本、选区、输入法、光标
 * ```
 *
 * - **不换行**（代码排版）：EditText 的宽度是 `WRAP_CONTENT`，`HorizontalScrollView` 给它不设上限的
 *   宽度，于是每一行都排在一拍里，横向滚动交给外层。行号栏画在本层、**不跟着横向滚**，
 *   它的宽度就是 EditText 的左内边距。
 * - **换行**（纯文本排版，或代码排版开了自动换行）：EditText 的宽度是 `MATCH_PARENT`，按视口宽度折行
 *   （宽度由 [CodeEditText.wrapWidth] 钉住 —— 光靠 `MATCH_PARENT` 在横向滚动容器里折不了）；纯文本排版没有行号栏。
 *
 * 两种排版切换时只换字体、字号、行距与宽度，**不重建任何 View** —— 光标与滚动位置都留着。
 *
 * ## 手势归属
 *
 * 框架的横向滚动容器只看手指横向漂没漂过触摸容差：漂过了就把手势接走，输入框收到 `ACTION_CANCEL`。
 * 拇指划弧线横向总会漂一点，一抢纵向滚动就骤停（748 真机：不换行档斜着往下划会骤停）。
 * 这里按「手指先往哪边挪」定归属：第一次挪过触摸容差时纵向不小于横向，这一整下就归输入框；
 * 横向更多才归容器。自动换行档没有横向可滚，整段都归输入框。
 *
 * ## 行号栏
 *
 * 右对齐、左侧留白 8dp、**不画竖线**（与换内核前一致）。只给每个逻辑行的第一拍画号：
 * 自动换行折出来的续拍留空。行号栏与画布是同一块背景（本层一次画完），不会出现色带。
 */
internal class BranchbaseEditorView(context: Context) : ViewGroup(context) {

    /** 打底的输入框（包内可见：滚动锚点与后续功能直接操作它）。 */
    val editText = CodeEditText(context)

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    /**
     * 只管横向滚动的容器，按「先往哪边挪」决定要不要接手手势（见类注释「手势归属」）。
     *
     * 竖向锁定之后 `onInterceptTouchEvent` 对 `ACTION_MOVE` 一律返回 false：框架每次移动都会来问，
     * 一直答「不拦」，这一下手势就整段留在输入框里。
     */
    private val horizontalScroller = object : HorizontalScrollView(context) {
        private var downX = 0f
        private var downY = 0f
        private var verticalLock = false
        /** 起手落在哪张可滑的表里（换行档，839）；不在表里、或那张表不宽于页宽，就是 null。 */
        private var panTable: TableScroll? = null
        /** 这一段手势已经归表格了（横向为主）：后面的移动由 [onTouchEvent] 吃掉。 */
        private var panning = false
        private var lastX = 0f

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    lastX = ev.x
                    panning = false
                    // 自动换行档没有横向可滚：整段手势都归输入框 —— 起手落在可滑的表里时，横向的那一半留给那张表
                    panTable = if (wrap) tableScrollAt(ev.x, ev.y) else null
                    verticalLock = wrap && panTable == null
                }
                MotionEvent.ACTION_MOVE -> if (!verticalLock && !panning) {
                    val dx = abs(ev.x - downX)
                    val dy = abs(ev.y - downY)
                    if (max(dx, dy) > touchSlop) {
                        // 第一次挪过触摸容差：纵向不小于横向就归输入框（相等也算纵向）；
                        // 横向为主、且起手在表里，就归那张表；否则（非换行档）归横向滚动容器自己
                        when {
                            dy >= dx -> verticalLock = true
                            panTable != null -> {
                                panning = true
                                lastX = ev.x
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    verticalLock = false
                    panning = false
                    panTable = null
                }
            }
            if (panning) return true
            if (verticalLock && ev.actionMasked == MotionEvent.ACTION_MOVE) return false
            return super.onInterceptTouchEvent(ev)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val table = panTable
            if (!panning || table == null) return super.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.x - lastX).roundToInt()
                    lastX = ev.x
                    if (dx != 0) panTableBy(table, dx)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    panning = false
                    panTable = null
                }
            }
            return true
        }
    }

    /** 用户输入让文本变了（调用方主动换文本不会触发）。 */
    var onUserTextChanged: ((String) -> Unit)? = null

    /** 页面拿在手里的句柄（撤销 / 重做）；不接就没人能驱动编辑栈。 */
    internal var controller: EditorController? = null

    /** 当前落在这层上的明暗 / 表面色（Compose 的 update 据此判要不要重设配色）。 */
    var appliedDark: Boolean = false
        private set
    var appliedSurface: Int? = null
        private set

    private var appliedReadOnly: Boolean? = null
    private var palette = EditorPalette.Light
    private var showLineNumbers = true
    /** 当前排版与调用方给的三项（809：字体换了要按原样重落一遍）。 */
    private var lastAppearance = EditorAppearance.CODE
    private var lastWordWrap: Boolean? = null
    private var lastFontSize: Float? = null
    private var lastLineSpacing: Float? = null
    private var lastLineNumbers: Boolean? = null
    /** 正文字体（809）：纯文本 / 实时预览排版用；null = 系统默认。 */
    private var bodyTypeface: Typeface? = null
    /**
     * 排过的表（814；838 起多记几张）：同一张表的各行轮流来要排版，认得没变就直接给。
     * 之前只记一张，几张表挨着时每要一次都重排一遍；现在是一张小缓存，只清没人用的那几张
     * （还挂在行上的表被清掉的话，各行会拿到新对象、整张表重挂一遍）。
     */
    private val tableLayouts = LinkedHashMap<TableCacheKey, EditorLiveTableBlockLayout>()
    /** 这一趟里算过的表格块：行号 → 它在的那张表（null = 那一行不是表格行）。每趟开头清空。 */
    private val tableBlocks = HashMap<Int, EditorLiveTableBlock?>()
    /** 这一趟里的总行数（表格要，算一次）；-1 = 还没算。 */
    private var tableLineCount = -1
    /** 还在视野里的表各自的横向偏移（839）：按行范围认表（上面插了行、行号挪了也认得出来）。 */
    private val tableScrolls = ArrayList<TableScrollEntry>()
    private var indentGuides = false
    private var wrap = false
    private var wordWrap: Boolean? = null
    private var gutterWidth = 0
    private var gutterRight = 0
    /** 已经落到输入框上的左内边距（811：有行号栏时就是行号栏的宽度，没有时是正文留的边）。 */
    private var edgeLeft = 0
    private var indentSpan: WrapIndentSpan? = null
    private var suppressUserChange = false

    /** 用户真的挪过光标没有（821）：打开文件时先按渲染态显示，光标落到哪一行才露出那一行的源码。 */
    private var caretReveals = false

    /** 正在 [setTextFromCaller] 里换整段正文：这一下的选区变化不是用户挪的光标。 */
    private var settingText = false
    /** 已释放：后台分词线程也读它（versionCode 780），所以要跨线程可见。 */
    @Volatile private var released = false

    private val gutterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }
    private val scrollThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val currentLinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val indentGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = INDENT_GUIDE_STROKE_DP.dp
    }
    private val wrapArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    /** 空白标记（832）：点与横线共用一支圆头描边笔，点是零长度的一笔。 */
    private val whitespacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** 实时预览的行底纹（versionCode 805）：围栏块的底色、引用竖线与分隔线。 */
    private val liveCodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val liveRulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wrapArrowPath = Path()

    /** 折行箭头位置的缓存：拍号 → [拍头那枚的 x, 拍尾那枚的 x]（没有的那枚是 NaN）。文本或排版一变就清空。 */
    private val wrapArrowCache = SparseArray<FloatArray>()

    /** 缩进参考线的级数缓存：拍号 → 这一拍画几条（0 = 没有缩进，不画）。作废的时机同 [wrapArrowCache]。 */
    private val indentGuideCache = SparseArray<Int>()

    /** 空白符可视化（832）：空格画点、制表符画横线，叠在正文上面；只决定画不画，不动排版。 */
    private var showWhitespace = false

    /** 隐藏单个空格（832）：前后都没有别的空白符的空格不画点。 */
    private var hideSingleSpaces = false

    /** 空白标记位置的缓存：拍号 → `[左缘, 宽度, 种类] × 标记数`（空数组 = 这一排没有标记）。作废的时机同 [wrapArrowCache]。 */
    private val whitespaceCache = SparseArray<FloatArray>()

    /** 显示 ASCII 控制字符（833）：NUL、ESC 等画成缩写小牌。 */
    private var showAsciiControls = false

    /** 显示 Unicode 特殊字符（833）：ZWSP、NBSP、LRM 等画成缩写小牌。 */
    private var showUnicodeSpecials = true

    /** 已挂缩写小牌覆盖的偏移范围（`[from, to)`）；-1 = 没挂。 */
    private var abbrevFrom = -1
    private var abbrevTo = -1

    /** 缩写小牌共用的量字画笔（只在主线程用）。 */
    private val abbrevPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 行号栏的续数缓存：从第 0 排数到第一个可见排要扫过前面所有排，滚动时每一帧都重数一遍太浪费。
     * 记下「上一次画到第几排、那时是第几个逻辑行」，下一次同一份排版且第一排在它之后就从那里接着数。
     * 文本一变就作废（`DynamicLayout` 可能原地重排，对象还是同一个）。
     */
    private var gutterCacheLayout: Layout? = null
    private var gutterCacheRow = -1
    private var gutterCacheLine = 0

    // ── 撤销 / 重做（versionCode 729）──
    private val history = EditorHistory()

    /** 位置历史（831）：转到行、搜索定位跳走之前的光标位置，供「上个位置 / 下个位置」用。 */
    private val jumpHistory = EditorJumpHistory()

    /** 正在按位置历史挪光标：这一下不算用户自己挪的（往前那一摞不清）。 */
    private var navigatingHistory = false

    /** 正在把编辑栈里的记录写回文本（这时文本监听照常触发，但不能再记一条）。 */
    private var applyingHistory = false

    /** 攒着还没归并的文本变化事件（输入法合成的一串改动要等合成结束才并成一条）。 */
    private val pendingChanges = ArrayList<RawChange>()
    private var flushScheduled = false
    private var lastEditAt = 0L

    /** 刚做过一次程序化编辑（行操作）：下一次归并不许与前面的输入并成一条。 */
    private var programmaticEditPending = false

    /** 上一次报给句柄的光标偏移与当时的文本长度（都没变就不重算行列）。 */
    private var publishedOffset = -1
    private var publishedLength = -1

    // ── 查找（versionCode 753）──

    /** 正在查找的查询；空串 = 没有查找。 */
    private var searchQuery: String = ""
    private var searchOptions = EditorSearchOptions()

    /** 全文命中（`EditorSearch` 的扁平 `[起, 止, …]`）。 */
    private var searchMatches: IntArray = IntArray(0)

    /** 当前是第几处命中；-1 = 没有。 */
    private var searchCurrent = -1

    /** 查询按正则解析不了。 */
    private var searchInvalid = false

    /** 查找的起点：往后找第一处命中从这儿数（见 [setSearch]）。 */
    private var searchOrigin = 0

    /** 已经挂上命中底色的 span（只给可见行附近挂，不整篇挂）。 */
    private val searchSpans = ArrayList<BackgroundColorSpan>()

    /** 已挂底色覆盖的偏移范围（`[from, to)`）；-1 = 没挂。 */
    private var searchSpanFrom = -1
    private var searchSpanTo = -1

    /**
     * 文本正在变、命中还没重找：这段时间里 [updateSearchSpans] 什么都不做。
     *
     * 文本监听里 `onTextChanged` 先到、`afterTextChanged` 后到；中间那次「内容变了要重画」带着的是**旧命中**
     * 与**旧排版**，按它们往新正文上挂 span，轻则高亮错位、重则下标越界。
     */
    private var searchStale = false

    // ── 语法高亮（versionCode 773；780 起分词在后台）──

    /** 语法加载的线程：加载是阻塞的（读资产、解析 JSON），不能占主线程。 */
    private val highlightExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "branchbase-syntax").apply { isDaemon = true }
    }

    /** 分词的线程（versionCode 780）：分词是纯计算，挪到这里算，主线程只管攒批与挂 span。 */
    private val highlightTokenizeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "branchbase-highlight").apply { isDaemon = true }
    }

    /** 当前要高亮的语种；null = 不高亮。 */
    private var highlightLanguage: EditorLanguage? = null

    /** 切换注释按哪个语种认注释符（835）：由调用方给，与这个语种要不要高亮无关。 */
    private var commentLanguage: EditorLanguage? = null

    /** 当前用的五种令牌色；null = 不高亮。 */
    private var highlightColors: EditorHighlightColors? = null

    /** 高亮挂上了（语法就绪、这一页开始按它上色）：告诉调用方是哪个语种（782）。主线程。 */
    var onHighlightAttached: ((EditorLanguage) -> Unit)? = null

    /** 高亮在某一步失败（加载 / 渲染 / 卡死）：告诉调用方（782）。主线程。 */
    var onHighlightFailure: ((EditorHighlightFailure) -> Unit)? = null

    /** 第几次换语种：后台加载回来时对不上，就说明期间又换过，丢掉。 */
    private var highlightRequest = 0

    /** 语法就绪后的会话；null = 不高亮 / 还没加载好 / 加载失败。 */
    private var highlightSession: EditorHighlightSession? = null

    /** 后台分词器；与 [highlightSession] 一起换。 */
    private var highlightWorker: EditorHighlightWorker? = null

    /**
     * 取消（versionCode 780）：换语种、文本变了、整页退回无高亮、释放时加一。
     * 后台每算一行之前对一次，对不上就收手；算回来的结果也按它判是不是过期。
     */
    @Volatile private var highlightGeneration = 0L

    /** 有一批正在后台算：算完之前不再派新的（一次只飞一批）。 */
    private var highlightInFlight = false

    /** 后台分词卡死过（看门狗踩了）：这个编辑器实例往后不再高亮。 */
    private var highlightHung = false

    /** 看门狗心跳：后台每算一行打一次。 */
    private val highlightBeat = AtomicLong(0L)

    private var highlightWatchdogScheduled = false

    private val highlightWatchdog = Runnable {
        highlightWatchdogScheduled = false
        if (released || !highlightInFlight) return@Runnable
        if (System.nanoTime() - highlightBeat.get() > HIGHLIGHT_STALL_NANOS) {
            // 卡在某条正则里出不来了：这条线程停不下来（正则匹配不看中断），但不再接新活；这一页退回无高亮
            highlightHung = true
            highlightTokenizeExecutor.shutdownNow()
            disableHighlight()
            failHighlight(EditorHighlightStage.STALL, EditorHighlightStallException())
            return@Runnable
        }
        scheduleHighlightWatchdog()
    }

    /** 文本正在变（`onTextChanged` 与 `afterTextChanged` 之间）：这段时间里不碰高亮的 span（同 [searchStale]）。 */
    private var highlightStale = false

    /** 这一次文本变化：起点、删了几个字符、插了几个字符、删 / 插的文本里各有几个换行符。 */
    private var highlightChangeStart = 0
    private var highlightChangeRemoved = 0
    private var highlightChangeInserted = 0
    private var highlightRemovedNewlines = 0
    private var highlightInsertedNewlines = 0

    /** 已挂上前景色 / 字形的行：行号 → 那一行的 span 与当时算出来的 token。 */
    private val highlightGroups = HashMap<Int, HighlightGroup>()

    /** 正在 [updateHighlightSpans] 里：这一趟里补偿滚动位置触发的回调不再重算（817）。 */
    private var updatingHighlightSpans = false

    /**
     * 上一次挂 / 摘样式时视口顶上那一排的起点、它原来的位置、当时的正文长度；
     * 偏移为 -1 = 没有待补的（见 [settlePendingScrollShift]）。
     */
    private var pendingAnchorOffset = -1
    private var pendingAnchorTop = 0
    private var pendingAnchorLength = 0

    /**
     * 一行已挂的 span：[tokens] / [theme] 没变、[live] 与 [revealed] 也没变时不用重挂。
     * [decoration] 是实时预览给这一行画的底纹（没有就是 null）。
     * [tableLayout] / [tableOpen]：这一行是表格行时，它按哪一张表的排版画的、表头那一格有没有留出下边框
     * （838）。列宽按整张表算，别的行变了、可用宽度变了都要整张表一起重画，所以不能只看自己那行的 token。
     */
    private class HighlightGroup(
        val tokens: List<EditorToken>,
        val theme: EditorTheme,
        val live: Boolean,
        val revealed: Boolean,
        val spans: List<Any>,
        val decoration: EditorLiveDecoration?,
        val tableLayout: EditorLiveTableBlockLayout?,
        val tableOpen: Boolean,
    )

    /**
     * 实时预览（versionCode 805）：Markdown 的标记收起来、按渲染后的样子显示。
     * 只对 Markdown 语法生效；只加 span，**不改正文**。
     */
    private var livePreview = false

    /** 已经排了一条「露出光标所在的行」（还没跑）：同一帧里光标动几次只跑一次（807）。 */
    private var liveRevealScheduled = false

    /** 这一下点按要不要按手指位置重摆光标，以及手指的横向位置（807；纵向的 829 起不用了）。 */
    private var pendingTap = false
    private var pendingTapX = 0f

    /** 一次文本变化事件里量出来的五样东西（`beforeTextChanged` / `onTextChanged` / `afterTextChanged` 各填一部分）。 */
    private data class RawChange(
        val start: Int,
        val removed: String,
        val inserted: String,
        val selectionBefore: Int,
        val selectionAfter: Int,
    )

    private val textWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            highlightRemovedNewlines = countNewlines(s, start, count)
            if (suppressUserChange || applyingHistory) return
            pendingStart = start
            pendingRemoved = if (s != null && count > 0) s.subSequence(start, start + count).toString() else ""
            pendingSelectionBefore = editText.selectionEnd
        }

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            gutterCacheLayout = null
            wrapArrowCache.clear(); indentGuideCache.clear(); whitespaceCache.clear()
            searchStale = true
            highlightChangeStart = start
            highlightChangeRemoved = before
            highlightChangeInserted = count
            highlightInsertedNewlines = countNewlines(s, start, count)
            highlightStale = true
            if (suppressUserChange || applyingHistory) return
            pendingInserted = if (s != null && count > 0) s.subSequence(start, start + count).toString() else ""
        }

        override fun afterTextChanged(s: Editable?) {
            updateGutterWidth()
            publishCursor()
            publishLineCount()
            onHighlightTextChanged(s)
            // 正文变了：位置历史里记着的偏移跟着挪（831）
            jumpHistory.shift(highlightChangeStart, highlightChangeRemoved, highlightChangeInserted)
            // 缩写小牌（833）：整段回灌的不扫全文（等排版出来按可见范围挂），其余只给新插进来的那一段补挂
            if (settingText) {
                abbrevFrom = -1
                abbrevTo = -1
            } else {
                attachAbbrevSpans(highlightChangeStart, highlightChangeInserted, highlightChangeRemoved)
            }
            // 文本变了命中位置跟着变：重找一遍，但**不**动光标与滚动位置（用户可能正在别处打字）
            if (searchQuery.isNotEmpty()) rerunSearch(searchOrigin, select = false)
            // 撤销 / 重做也是文本变化：调用方的草稿必须跟着变，所以上报在「记不记栈」的判据之前
            if (!suppressUserChange) onUserTextChanged?.invoke(s?.toString().orEmpty())
            if (suppressUserChange || applyingHistory || s == null) return
            pendingChanges.add(RawChange(pendingStart, pendingRemoved, pendingInserted, pendingSelectionBefore, editText.selectionEnd))
            scheduleFlush()
        }
    }

    private var pendingStart = 0
    private var pendingRemoved = ""
    private var pendingInserted = ""
    private var pendingSelectionBefore = 0

    /** 框架给选区开的浮动工具条（840）：创建时记下，页面被盖住时由 [dismissSelectionUi] 结束它。 */
    private var selectionActionMode: ActionMode? = null

    init {
        setWillNotDraw(false)
        setBackgroundColor(palette.background)
        editText.apply {
            // 背景由本层画（行号栏要与画布同色）；输入框自身保持透明
            setBackgroundColor(Color.TRANSPARENT)
            gravity = Gravity.TOP or Gravity.START
            // 多行、不弹候选词（代码里拼写建议是噪音）；横屏不切成全屏输入框
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            // 纵向滚动条由本层画（不换行时输入框比视口宽，它自己的那条在视口外看不见）
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            // 选区的浮动工具条没有公开的「关掉」入口（TextView.stopTextActionMode 不是公开 API，编译不过）：
            // 创建时把句柄记下来，页面被盖住时由 dismissSelectionUi() 结束它。其余一概不拦，工具条照常。
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    selectionActionMode = mode
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

                override fun onDestroyActionMode(mode: ActionMode) {
                    if (selectionActionMode === mode) selectionActionMode = null
                }
            }
        }
        horizontalScroller.apply {
            isVerticalScrollBarEnabled = false
            addView(editText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
        addView(horizontalScroller, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        editText.addTextChangedListener(textWatcher)
        // 滚动 / 选区 / 文本 / 布局变了都要重画；滚动时还要给新露出来的行补挂命中底色与语法颜色
        editText.onContentInvalidated = { invalidate(); updateSearchSpans(); updateHighlightSpans(); updateAbbrevSpans() }
        // 重新布局了（尺寸 / 内边距 / 字体变了）：按排版算出来的两样缓存都作废
        editText.onLayoutChanged = {
            gutterCacheLayout = null; wrapArrowCache.clear(); indentGuideCache.clear(); whitespaceCache.clear(); invalidate()
        }
        // 光标挪走也会结束输入法合成（没有文本变化事件）：那时要把攒着的那一串归并掉
        // 实时预览里光标所在的行要露出源码：光标一动，重挂新旧两行的 span（805）。
        // 框架在「刚拿回焦点」时把光标摆回原处的那一下不算（807）：点一下别处，上一行不该先闪一下源码。
        editText.onCaretMoved = { fromFocusGain ->
            scheduleFlush(); ensureCaretVisible(); publishCursor()
            // 用户真的挪了光标（821）：此后光标所在的行才露出源码。打开文件时的那一下不算（整段回灌）
            if (!fromFocusGain && !settingText) caretReveals = true
            // 自己挪的光标（点按、打字）之后「下个位置」作废（831）；按位置历史挪的那一下不算
            if (!fromFocusGain && !settingText && !navigatingHistory) jumpHistory.branch()
            publishJumpState()
            if (livePreview && !fromFocusGain) scheduleLiveReveal()
        }
        // Tab / Shift+Tab 与回车（735）：实体键盘与输入法用 sendKeyEvent 发来的都走输入框的 onKeyDown
        editText.onTabKey = ::applyTab
        editText.onEnterKey = ::applyEnter
    }

    // ───────────────────── 对外：配色 / 排版 / 只读 / 文本 ─────────────────────

    /**
     * 落配色。[surfaceOverride] 非空时整块画布（含行号栏）刷成它 —— 调用方把它设成页面自己的表面色，
     * 编辑器就不会在页面里贴一块颜色不同的砖。
     */
    fun applyPalette(dark: Boolean, surfaceOverride: Int?) {
        appliedDark = dark
        appliedSurface = surfaceOverride
        palette = EditorPalette.forDark(dark)
        setBackgroundColor(surfaceOverride ?: palette.background)
        editText.setTextColor(palette.text)
        editText.setHighlightColor(palette.selection)
        editText.bracketColor = palette.bracketPair
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) applyCursorColor()
        gutterPaint.color = palette.lineNumber
        scrollThumbPaint.color = palette.scrollBar
        currentLinePaint.color = palette.currentLine
        wrapArrowPaint.color = palette.wrapArrow
        wrapArrowPaint.strokeWidth = WRAP_ARROW_STROKE_DP.dp
        indentGuidePaint.color = palette.indentGuide
        whitespacePaint.color = palette.wrapArrow
        liveCodePaint.color = palette.indentGuide
        liveRulePaint.color = palette.wrapArrow
        // 命中底色是烤进 span 里的：换了配色要把已挂的那些重挂一遍
        if (searchQuery.isNotEmpty()) {
            clearSearchSpans()
            updateSearchSpans()
        }
        // 缩写小牌的颜色是烤进 span 里的（833）：换了配色要把已挂的那些重挂一遍
        abbrevFrom = -1
        abbrevTo = -1
        updateAbbrevSpans()
        // 语法颜色不跟这一层走（主题只用调用方给的五种令牌色）：换没换由 applyHighlight 判
        editText.invalidate()
        invalidate()
    }

    /**
     * 语法高亮（versionCode 773）：[language] 或 [colors] 为空 = 不高亮。
     *
     * 语法在后台线程加载，就绪前显示无高亮的文本，就绪后原地变色；加载或分词出任何错都退回无高亮，不崩。
     * 只换颜色（明暗切换）不重新加载：主题重建，token 缓存照用。
     * 分词在另一条后台线程上算（780）：主线程只把可见行附近的 span 挂上。
     */
    fun applyHighlight(language: EditorLanguage?, colors: EditorHighlightColors?) {
        val wanted = if (language != null && colors != null) language else null
        val colorsChanged = colors != highlightColors
        highlightColors = colors
        if (wanted == highlightLanguage) {
            if (wanted != null && colorsChanged) rethemeHighlight()
            return
        }
        highlightLanguage = wanted
        highlightRequest++
        highlightGeneration++
        clearHighlightSpans()
        highlightSession = null
        highlightWorker = null
        highlightStale = false
        if (wanted == null || highlightHung) return
        val request = highlightRequest
        highlightExecutor.execute {
            val syntax = try {
                EditorSyntaxCache.load(context, wanted)
            } catch (t: Throwable) {
                // Error 级（内存不够 / 栈溢出）：按加载失败上报，这一页退回无高亮
                post { if (!released && request == highlightRequest) failHighlight(EditorHighlightStage.LOAD, t) }
                null
            }
            post {
                if (released || request != highlightRequest) return@post
                val theme = highlightColors?.let { EditorTheme(it) } ?: return@post
                val session = syntax?.let { EditorHighlightSession(theme) } ?: return@post
                try {
                    session.reset(editText.text ?: "")
                    highlightSession = session
                    highlightWorker = EditorHighlightWorker(syntax)
                } catch (t: Throwable) {
                    disableHighlight()
                    failHighlight(EditorHighlightStage.LOAD, t)
                    return@post
                }
                updateHighlightSpans()
                onHighlightAttached?.invoke(wanted)
            }
        }
    }

    /** 配色换了（明暗切换）：主题重建，已有的 token 直接重画。 */
    private fun rethemeHighlight() {
        val session = highlightSession ?: return
        val colors = highlightColors ?: return
        if (session.theme.colors == colors) return
        session.theme = EditorTheme(colors)
        clearHighlightSpans()
        updateHighlightSpans()
    }

    /**
     * 光标动了，实时预览要露出光标所在的行（versionCode 805；807 起挪到下一条消息里做）。
     *
     * 不在选区变化的回调里当场改 span：那是框架处理触摸 / 输入法的时候，当场改排版有风险；晚一帧做没有可见差别。
     * 点按的那一下带着手指的横向位置（[pendingTapX]），露完源码按它把光标摆回手指下面。
     */
    private fun scheduleLiveReveal() {
        if (editText.tapActive) {
            pendingTap = true
            pendingTapX = editText.tapX
        }
        if (liveRevealScheduled) return
        liveRevealScheduled = true
        post {
            liveRevealScheduled = false
            if (released || !livePreview) return@post
            updateHighlightSpans()
            rehitTap()
        }
    }

    /**
     * 点按落在收起标记的那一行（versionCode 807）：露出源码后正文会挪位置（标记符露出来了），
     * 框架按「收起时的排版」算出来的光标会偏到右边；这里按手指的位置在新排版里重摆一次。
     *
     * 只在点按（光标是 collapsed 的）时做：拖选区手柄、长按选词之后光标不是单点，不能按手指位置重摆。
     *
     * 只在光标所在的那一排里重摆（versionCode 829）：露出源码会让这一行**上面**的内容变高或变矮
     * （比如上面那行表格从 2 行源码变回 4 行的真表格），手指原来的位置就落到别的行上去了 ——
     * 按原样的坐标重摆会把光标挪到那一行，画面跟着来回翻一次。2026-12-30 录屏逐帧量过：
     * 点标题行（`## 🔧 构建（开发者）`）或它上下相邻的那几行，10 次里有 10 次先闪 33–45 毫秒
     * （被点的行露出源码、它上面的表格行变成 4 行高），然后光标落到别的行里（上面的表格行或标题行）。
     * 纵向改取光标这一排的中间（[rehitRowY]），落点夹回这一排（[rehitOffset]），横向还是手指的位置。
     */
    private fun rehitTap() {
        if (!pendingTap) return
        pendingTap = false
        if (!editText.isFocused || editText.selectionStart != editText.selectionEnd) return
        val layout = editText.layout ?: return
        val caret = editText.selectionEnd
        val row = layout.getLineForOffset(caret)
        val y = rehitRowY(layout.getLineTop(row), layout.getLineBottom(row), editText.scrollY, editText.totalPaddingTop)
        val offset = rehitOffset(editText.getOffsetForPosition(pendingTapX, y), layout.getLineStart(row), layout.getLineEnd(row))
        if (offset != caret) editText.setSelection(offset)
    }

    /**
     * 实时预览开关（versionCode 805）：[enabled] 为真时 Markdown 的标记收起来、按渲染后的样子显示。
     *
     * 只加 span、**不改正文**：标记原样留在文本里，光标所在的行整行露出源码。
     * 开着的时候不画折行箭头、续拍缩进与当前行高亮 —— 那是代码编辑器的东西，预览态里不要。
     * 切换时已挂的 span 全部重挂（同一份 token，换一套挂法）。
     */
    fun applyLivePreview(enabled: Boolean) {
        if (livePreview == enabled) return
        livePreview = enabled
        applyWrapIndent()
        clearHighlightSpans()
        updateHighlightSpans()
        editText.invalidate()
        invalidate()
    }

    /**
     * 光标颜色（API 29 起才有对外接口；更早的版本走系统主题的强调色）。
     *
     * 走 `Drawable` 那个重载：`setTextCursorDrawable(int)` 的 int 是**资源 id**、不是颜色 ——
     * 按颜色传进去真机上会 `Resources$NotFoundException`（736 真机：一点「编辑」就闪退）。
     *
     * 选区手柄**不着色**、走系统默认：`setTextSelectHandle(int)` 在这台机器上同样按资源 id 解析
     * （737 真机：同一处再闪退）。要着色得另走 `Drawable` 重载，留给后面的批次。
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun applyCursorColor() {
        editText.setTextCursorDrawable(
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.cursor)
                // 宽度是固有宽度（编辑器按它画），高度由编辑器按行高拉伸
                setSize(CURSOR_WIDTH_DP.dp.roundToInt(), 1)
            },
        )
    }

    /**
     * 落排版。代码：等宽 + 行号；纯文本：比例字体 + 无行号。
     * 换行是**独立的一档**（versionCode 732）：[wordWrap] 为 null 时跟着排版走（代码不换行、纯文本换行），
     * 非 null 时按调用方给的来（代码排版也能开自动换行，行号仍按逻辑行画）。
     * [fontSize] / [lineSpacing] / [lineNumbers] 是设置页里的三项（762）：null = 排版自带（现状）。
     * 只换外观，不重建任何 View。
     */
    fun applyAppearance(
        appearance: EditorAppearance,
        wordWrap: Boolean? = null,
        fontSize: Float? = null,
        lineSpacing: Float? = null,
        lineNumbers: Boolean? = null,
    ) {
        val code = appearance == EditorAppearance.CODE
        val anchor = firstVisibleLine()
        wrapArrowCache.clear(); indentGuideCache.clear(); whitespaceCache.clear()
        lastAppearance = appearance
        lastWordWrap = wordWrap
        lastFontSize = fontSize
        lastLineSpacing = lineSpacing
        lastLineNumbers = lineNumbers
        showLineNumbers = EditorTypography.showLineNumbers(appearance, lineNumbers)
        this.wordWrap = wordWrap
        wrap = wordWrap ?: !code
        editText.typeface = if (code) EditorTypefaces.monospace else bodyTypeface ?: Typeface.DEFAULT
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, EditorTypography.textSizeSp(appearance, fontSize))
        // 行距用倍数而不是固定 dp：不同 ROM 的字体上下行高不同，倍数跟着字体走
        editText.setLineSpacing(0f, EditorTypography.lineSpacingMultiplier(appearance, lineSpacing))
        editText.bracketHighlightEnabled = code
        gutterPaint.typeface = editText.typeface
        gutterPaint.textSize = editText.textSize
        applyWrap()
        updateGutterWidth()
        editText.invalidate()
        invalidate()
        // 排版或换行一变，旧的像素滚动位置不再对应同一行：把换之前最上面那一行留在顶上
        post { if (!scrollToLineNow(anchor)) postDelayed({ scrollToLineNow(anchor) }, SCROLL_RETRY_DELAY_MS) }
    }

    /**
     * 正文字体（versionCode 809）：纯文本 / 实时预览排版用调用方给的字体（App 的字体档位），`null` = 系统默认。
     * 代码排版始终等宽，不受它影响。
     *
     * 字体换了之后按当前排版重新落一遍：行高与折行位置都可能跟着变，旧的像素滚动位置也不再对应同一行。
     */
    fun applyBodyTypeface(typeface: Typeface?) {
        if (bodyTypeface === typeface) return
        bodyTypeface = typeface
        applyAppearance(lastAppearance, lastWordWrap, lastFontSize, lastLineSpacing, lastLineNumbers)
    }

    /**
     * 只读：不画光标、**不抢焦点**（拿不到焦点的输入框建不了输入连接，键盘不会弹回来）。
     * 编辑：恢复可聚焦与光标。只读态仍然可以拖动滚动。
     *
     * 不去摘按键监听器 —— 焦点一丢输入法自己就收摊，摘监听器反而要小心装回去时拿到的是哪一个。
     */
    fun applyReadOnly(readOnly: Boolean) {
        if (appliedReadOnly == readOnly) return
        appliedReadOnly = readOnly
        if (readOnly) {
            editText.isCursorVisible = false
            editText.isLongClickable = false
            if (editText.isFocused) editText.clearFocus()
            editText.isFocusable = false
            editText.isFocusableInTouchMode = false
        } else {
            editText.isFocusable = true
            editText.isFocusableInTouchMode = true
            editText.isLongClickable = true
            editText.isCursorVisible = true
        }
        // 实时预览里光标所在的行露出源码（805）：只读态没有光标，不该有哪一行还露着 —— 重挂一遍
        updateHighlightSpans()
        // 当前行高亮画在本层：只读态不该再有一条，要整层重画
        editText.invalidate()
        invalidate()
    }

    /**
     * 页面被别的整屏页盖住时调用（840）：收掉选中的浮动工具条与手柄。
     *
     * 它们是框架另开的弹窗，编辑器只是被盖在下面，它们不会跟着消失，会漏到上面那一页。
     * 结束选区的浮动工具条、把选区收成光标（落在选区靠前的那一端）、交出焦点（手柄随焦点消失）。
     * 不改正文：回来时选区不在了、光标还在，撤销历史不动。
     */
    fun dismissSelectionUi() {
        val start = editText.selectionStart
        val end = editText.selectionEnd
        selectionActionMode?.finish()
        selectionActionMode = null
        if (start >= 0 && end >= 0 && start != end) editText.setSelection(min(start, end))
        if (editText.isFocused) editText.clearFocus()
    }

    /** 调用方主动换整段文本：回灌、回到开头，并且**不**当作用户输入上报。 */
    fun setTextFromCaller(text: String) {
        // 整段换过之后是新的一段正文：旧正文上的语法颜色先摘掉（监听里那次变化会把会话从第 0 行起重算）
        clearHighlightSpans()
        // 旧正文里的表：横向偏移与排版都不带过来（839）
        tableScrolls.clear()
        tableLayouts.clear()
        // 新的一段正文：光标回到开头，「用户挪过光标」重新算（821）—— 头一行先按渲染态显示，不露 `#` 这样的标记
        caretReveals = false
        // 新的一段正文：上一段的位置历史不带过来（831）
        jumpHistory.clear()
        suppressUserChange = true
        settingText = true
        try {
            editText.setText(text)
            editText.setSelection(0)
        } finally {
            suppressUserChange = false
            settingText = false
        }
        publishJumpState()
        // 整段换过之后是新的一段正文：换行档的续拍缩进要重新挂
        applyWrapIndent()
        editText.scrollTo(0, 0)
        horizontalScroller.scrollTo(0, 0)
        // 旧文本的撤销历史对新文本没有意义
        pendingChanges.clear()
        history.clear()
        publishHistoryState()
        publishLineCount()
        updateGutterWidth()
        updateAbbrevSpans()
        invalidate()
    }

    /** 释放：摘掉监听与回调。AndroidView 卸载时调用。 */
    fun release() {
        if (released) return
        released = true
        editText.removeTextChangedListener(textWatcher)
        editText.onContentInvalidated = null
        editText.onLayoutChanged = null
        editText.onCaretMoved = null
        editText.onTabKey = null
        editText.onEnterKey = null
        onUserTextChanged = null
        pendingChanges.clear()
        searchQuery = ""
        searchMatches = IntArray(0)
        searchCurrent = -1
        searchSpans.clear()
        highlightExecutor.shutdownNow()
        highlightGeneration++
        highlightTokenizeExecutor.shutdownNow()
        removeCallbacks(highlightWatchdog)
        highlightSession = null
        highlightWorker = null
        highlightGroups.clear()
    }

    // ───────────────────── 对外：撤销 / 重做 ─────────────────────

    /** 撤销一步；没有可撤销的、或只读态（830）什么都不做。文本变了会照常上报给调用方（草稿要跟着变）。 */
    fun undo() {
        if (appliedReadOnly != false) return
        flushPendingEdits()
        val edit = history.undo() ?: return
        applyHistory(edit, undo = true)
    }

    /** 重做一步；没有可重做的、或只读态（830）什么都不做。 */
    fun redo() {
        if (appliedReadOnly != false) return
        flushPendingEdits()
        val edit = history.redo() ?: return
        applyHistory(edit, undo = false)
    }

    /**
     * 执行一次行操作（versionCode 733）：作用于选中的各行，没有选区时是当前行。
     *
     * 复制 / 剪切会把那些行写进剪贴板；改文本的那几项各记成**一条**可撤销的编辑
     * （不与前后的输入并在一起）。只读态（830）什么都不做。
     */
    fun applyLineOp(op: LineOp) {
        if (appliedReadOnly != false) return
        val editable = editText.text ?: return
        if (op == LineOp.TOGGLE_COMMENT) {
            // 切换注释（835）：按调用方给的语种认注释符；纯函数说不用改就不动正文
            val toggled = CommentToggle.toggle(commentLanguage, editable.toString(), editText.selectionStart, editText.selectionEnd)
            if (toggled.changed) {
                programmaticEditPending = true
                editable.replace(toggled.start, toggled.end, toggled.replacement)
            }
            editText.setSelection(toggled.selectionStart, toggled.selectionEnd)
            flushPendingEdits()
            return
        }
        val result = LineOps.apply(
            op,
            editable.toString(),
            editText.selectionStart,
            editText.selectionEnd,
            if (op == LineOp.REPLACE_LINE) readClipboard() else null,
        )
        result.clipboard?.let { copyToClipboard(it) }
        if (result.replaceStart != result.replaceEnd || result.replacement.isNotEmpty()) {
            programmaticEditPending = true
            editable.replace(result.replaceStart, result.replaceEnd, result.replacement)
        }
        editText.setSelection(result.selectionStart, result.selectionEnd)
        flushPendingEdits()
    }

    /** 切换注释按哪个语种认注释符（versionCode 835）；null = 认不出语种，工具弹窗里也就没有那一项。 */
    fun applyCommentLanguage(language: EditorLanguage?) {
        commentLanguage = language
    }

    private fun copyToClipboard(text: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        manager.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, text))
    }

    /** 剪贴板里的文本（没有文本时是 null）。「替换行」（834）用。 */
    @Suppress("DEPRECATION")
    private fun readClipboard(): String? {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()
    }

    /**
     * 按下符号栏上的一个键（versionCode 734）：把内容插进光标处。
     *
     * - 只读态（预览中）什么都不做；
     * - 输入框没焦点时先拿回焦点并请出键盘 —— 否则插进去之后看不到光标落在哪；
     * - 正在输入法合成（拼音还没上屏）时先把合成标记摘掉再插，合成的那串字母原样留在正文里；
     * - 每次按键各记成一条可撤销的编辑，不与前后的输入并在一起。
     */
    fun insertSymbol(key: SymbolKey) {
        if (appliedReadOnly != false) return
        val editable = editText.text ?: return
        if (!editText.isFocused) {
            editText.requestFocus()
            val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            manager?.showSoftInput(editText, 0)
        }
        BaseInputConnection.removeComposingSpans(editable)
        flushPendingEdits()
        val result = SymbolKeys.apply(key, editable.toString(), editText.selectionStart, editText.selectionEnd)
        programmaticEditPending = true
        editable.replace(result.replaceStart, result.replaceEnd, result.replacement)
        editText.setSelection(result.selectionStart, result.selectionEnd)
        flushPendingEdits()
    }

    /**
     * Tab / Shift+Tab（versionCode 735）：没有选区或选区在一行之内时，Tab 插一个缩进单位、Shift+Tab 减当前行一档；
     * 选区跨行时给选中的各行加 / 减一档。没有可减的缩进时什么都不做（不记一条空编辑）。
     */
    fun applyTab(outdent: Boolean) {
        if (appliedReadOnly != false) return
        val editable = editText.text ?: return
        BaseInputConnection.removeComposingSpans(editable)
        flushPendingEdits()
        val text = editable.toString()
        val result = EditorIndent.tab(text, editText.selectionStart, editText.selectionEnd, outdent)
        if (result.replacement == text.substring(result.replaceStart, result.replaceEnd)) return
        programmaticEditPending = true
        editable.replace(result.replaceStart, result.replaceEnd, result.replacement)
        editText.setSelection(result.selectionStart, result.selectionEnd)
        flushPendingEdits()
    }

    /**
     * 回车（versionCode 735）：换行，并补上这一行行首的缩进（清单 §3.7：自动缩进开）。
     *
     * 实体键盘与输入法用 `sendKeyEvent` 发来的回车走这里；软键盘直接 `commitText` / `setComposingText`
     * 递进来的换行符在 [CodeEditText.onCreateInputConnection] 里换成同一个字符串。
     * 两条路都是**一次替换**，所以回车连同它的缩进在编辑栈里只记一条，撤销一次就退回。
     */
    fun applyEnter() {
        if (appliedReadOnly != false) return
        val editable = editText.text ?: return
        val start = minOf(editText.selectionStart, editText.selectionEnd).coerceIn(0, editable.length)
        val end = maxOf(editText.selectionStart, editText.selectionEnd).coerceIn(start, editable.length)
        val replacement = "\n" + EditorIndent.leadingIndent(editable, start)
        BaseInputConnection.removeComposingSpans(editable)
        flushPendingEdits()
        editable.replace(start, end, replacement)
        editText.setSelection(start + replacement.length)
        flushPendingEdits()
    }

    /** 把编辑栈的「有没有可撤销 / 可重做」告诉句柄（顶栏那两枚图标据此置灰）。 */
    internal fun publishHistoryState() {
        controller?.publish(history.canUndo, history.canRedo)
    }

    /**
     * 把光标的行列（都从 1 起）告诉句柄，副栏据此显示。
     *
     * 偏移没变、文本长度也没变时不算：光标每动一下都从头数一遍换行符，大文件里没必要。
     */
    internal fun publishCursor() {
        val controller = controller ?: return
        val text = editText.text ?: return
        val offset = editText.selectionEnd.coerceIn(0, text.length)
        if (offset == publishedOffset && text.length == publishedLength) return
        publishedOffset = offset
        publishedLength = text.length
        val (line, column) = EditorLines.lineAndColumnAt(text, offset)
        controller.publishCursor(line, column)
    }

    /** 把正文一共有多少行告诉句柄（「转到指定行」的范围提示与夹取用）。 */
    internal fun publishLineCount() {
        val text = editText.text ?: return
        controller?.publishLineCount(EditorLines.lineCount(text))
    }

    // ───────────────────── 对外：查找（versionCode 753） ─────────────────────

    /**
     * 设一次查找：全文找出命中，把起点往后最近的一处设为当前、选中并滚过去。
     *
     * 查询为空 = 没有查找（命中底色摘掉）。开了正则但查询写错了不抛异常：[publishSearch] 报 `searchInvalid`、
     * 命中数 0，界面据此提示。
     *
     * 起点（[searchOrigin]）只在「刚开始查找」时取光标处；已经在查找中又改查询 / 改开关时沿用上一处命中的起点 ——
     * 否则每敲一个字符起点就跟着选区往后挪，`fo` 找到第一处、敲成 `foo` 就跳到第二处去了。
     */
    fun setSearch(query: String, options: EditorSearchOptions) {
        val wasSearching = searchQuery.isNotEmpty()
        searchQuery = query
        searchOptions = options
        if (!wasSearching) searchOrigin = editText.selectionEnd
        // 刚开始查找才算一次跳转（831）：之后每敲一个字重找一遍不再各记一笔
        rerunSearch(searchOrigin, select = true, jump = !wasSearching)
    }

    /** 跳到下一处命中（光标往后最近的一处；到头绕回第一处）。没有命中时什么都不做。 */
    fun findNext() {
        if (searchMatches.isEmpty()) return
        searchCurrent = EditorSearch.indexAtOrAfter(searchMatches, editText.selectionEnd)
        selectCurrentMatch(jump = true)
    }

    /** 跳到上一处命中（光标往前最近的一处；到头绕回最后一处）。没有命中时什么都不做。 */
    fun findPrevious() {
        if (searchMatches.isEmpty()) return
        searchCurrent = EditorSearch.indexAtOrBefore(searchMatches, editText.selectionStart)
        selectCurrentMatch(jump = true)
    }

    /** 关掉查找：摘掉命中底色，句柄上的命中数归零。 */
    fun clearSearch() {
        searchQuery = ""
        searchMatches = IntArray(0)
        searchCurrent = -1
        searchInvalid = false
        searchStale = false
        clearSearchSpans()
        publishSearch()
    }

    /**
     * 把当前那一处命中换成 [replacement]（versionCode 755）；没有当前命中、或只读态（预览中）时什么都不做。
     *
     * 换完光标落在替换串后面；查找随即重跑（文本变了），当前命中落到它后面最近的一处。
     * 记成一条可撤销的编辑，不与前后的输入并在一起。
     */
    fun replaceCurrent(replacement: String) {
        if (appliedReadOnly != false) return
        if (searchCurrent < 0 || searchMatches.isEmpty()) return
        val editable = editText.text ?: return
        val pattern = EditorSearch.compile(searchQuery, searchOptions) ?: return
        val current = editable.toString()
        val start = EditorSearch.start(searchMatches, searchCurrent).coerceIn(0, current.length)
        val end = EditorSearch.end(searchMatches, searchCurrent).coerceIn(start, current.length)
        val next = EditorSearch.replaceOne(current, pattern, start, replacement, literal = !searchOptions.regex)
        if (next == current) return
        // 替换串的长度 = 新正文比旧正文多出来的那些
        val caret = (start + next.length - (current.length - (end - start))).coerceIn(0, next.length)
        applyReplacement(editable, next, caret)
    }

    /**
     * 把全部命中换成 [replacement]，返回换了几处；只读态或没有命中时返回 0。
     *
     * 整篇一次替换，撤销一次退回。代价是撤销栈里那一条记着整篇的旧文与新文（各一份）。
     */
    fun replaceAll(replacement: String): Int {
        if (appliedReadOnly != false) return 0
        val count = EditorSearch.count(searchMatches)
        if (count == 0) return 0
        val editable = editText.text ?: return 0
        val pattern = EditorSearch.compile(searchQuery, searchOptions) ?: return 0
        val current = editable.toString()
        val next = EditorSearch.replaceAll(current, pattern, replacement, literal = !searchOptions.regex)
        if (next == current) return 0
        applyReplacement(editable, next, searchOrigin.coerceIn(0, next.length))
        return count
    }

    /** 整篇换成 [next]（一条可撤销的编辑），光标落在 [caret]。 */
    private fun applyReplacement(editable: Editable, next: String, caret: Int) {
        BaseInputConnection.removeComposingSpans(editable)
        flushPendingEdits()
        programmaticEditPending = true
        editable.replace(0, editable.length, next)
        editText.setSelection(caret)
        flushPendingEdits()
    }

    /** 把命中数、当前是第几处、正则是否写错告诉句柄（搜索条据此显示）。 */
    internal fun publishSearch() {
        controller?.publishSearch(EditorSearch.count(searchMatches), searchCurrent + 1, searchInvalid)
    }

    /**
     * 按当前的查询与开关把全文重找一遍。
     *
     * [select] 为 true 时把当前命中选中并滚进视口；文本变化引起的那次重找传 false ——
     * 用户可能正在别处打字，重找只更新高亮与计数，不抢光标。
     */
    private fun rerunSearch(anchor: Int, select: Boolean, jump: Boolean = false) {
        val text = editText.text ?: return
        val pattern = EditorSearch.compile(searchQuery, searchOptions)
        searchInvalid = searchQuery.isNotEmpty() && pattern == null
        searchMatches = pattern?.let { EditorSearch.findAll(text, it) } ?: IntArray(0)
        searchCurrent = EditorSearch.indexAtOrAfter(searchMatches, anchor)
        searchStale = false
        clearSearchSpans()
        if (select) {
            selectCurrentMatch(jump)
        } else {
            updateSearchSpans()
            publishSearch()
        }
    }

    /**
     * 把当前命中选中、滚进视口，并让它的底色换成「当前」那一档。
     *
     * [jump] 为真时这是一次跳转（831）：跳走之前的光标位置记进位置历史。
     */
    private fun selectCurrentMatch(jump: Boolean = false) {
        if (searchCurrent < 0) {
            updateSearchSpans()
            publishSearch()
            return
        }
        val text = editText.text ?: return
        // 还没布局：命中数照报，等布局出来（onLayout → onContentInvalidated）底色自己会挂上
        val layout = editText.layout ?: run { publishSearch(); return }
        val start = EditorSearch.start(searchMatches, searchCurrent).coerceIn(0, text.length)
        val end = EditorSearch.end(searchMatches, searchCurrent).coerceIn(start, text.length)
        searchOrigin = start
        if (jump) recordJump(start)
        editText.stopFling()
        editText.setSelection(start, end)
        revealRow(layout.getLineForOffset(start))
        ensureOffsetVisible(start)
        clearSearchSpans()
        updateSearchSpans()
        publishSearch()
    }

    /**
     * 给可见行附近的命中挂上底色 —— **只挂这一段，不整篇挂**（一个文件里搜 `e` 能有十万处）。
     *
     * 可见范围还在已挂的范围内就不动；滚出去了才摘掉重挂。上下各多挂半屏，免得每滚一帧都重挂。
     */
    private fun updateSearchSpans() {
        if (searchStale) return
        if (searchQuery.isEmpty() || searchMatches.isEmpty()) {
            if (searchSpans.isNotEmpty()) clearSearchSpans()
            return
        }
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        if (text !is Spannable) return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        // 排版可能比正文旧（不换行档要等下一次量尺才重排）：量出来的行边界一律夹在正文长度之内
        val length = text.length
        val visibleFrom = layout.getLineStart(layout.getLineForVertical(scrollY)).coerceIn(0, length)
        val visibleTo = layout.getLineEnd(layout.getLineForVertical(scrollY + viewport).coerceAtMost(layout.lineCount - 1))
            .coerceIn(visibleFrom, length)
        if (visibleFrom >= searchSpanFrom && visibleTo <= searchSpanTo) return
        clearSearchSpans()
        val pad = viewport / 2
        val from = layout.getLineStart(layout.getLineForVertical(max(0, scrollY - pad))).coerceIn(0, length)
        val to = layout.getLineEnd(layout.getLineForVertical(scrollY + viewport + pad).coerceAtMost(layout.lineCount - 1))
            .coerceIn(from, length)
        var index = EditorSearch.firstOverlapping(searchMatches, from, to)
        while (index >= 0 && EditorSearch.start(searchMatches, index) < to) {
            val start = max(EditorSearch.start(searchMatches, index), from)
            val end = min(EditorSearch.end(searchMatches, index), to)
            val span = BackgroundColorSpan(if (index == searchCurrent) palette.searchCurrent else palette.searchMatch)
            text.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            searchSpans.add(span)
            index++
        }
        searchSpanFrom = from
        searchSpanTo = to
        editText.invalidate()
    }

    /** 摘掉已挂的命中底色。 */
    private fun clearSearchSpans() {
        val text = editText.text
        if (text is Spannable) searchSpans.forEach { text.removeSpan(it) }
        searchSpans.clear()
        searchSpanFrom = -1
        searchSpanTo = -1
        editText.invalidate()
    }

    // ───────────────────── 语法高亮：可见行的 span（versionCode 773）─────────────────────

    /** [s] 的 [start] 起 [count] 个字符里有几个换行符。 */
    private fun countNewlines(s: CharSequence?, start: Int, count: Int): Int {
        if (s == null || count <= 0) return 0
        val end = min(s.length, start + count)
        var newlines = 0
        for (i in max(0, start) until end) if (s[i] == '\n') newlines++
        return newlines
    }

    /** 文本变完了：会话从改动所在的行起重算，已挂的 span 按行号记账。 */
    private fun onHighlightTextChanged(text: Editable?) {
        highlightStale = false
        val session = highlightSession ?: return
        if (text == null) return
        // 手上那批是按旧正文攒的：作废（后台下一行之前就会收手），等它回来再按新正文要一批
        highlightGeneration++
        try {
            val changedLine = session.lineAt(highlightChangeStart)
            val delta = highlightInsertedNewlines - highlightRemovedNewlines
            if (delta != 0) shiftHighlightGroups(text, changedLine, delta)
            session.onTextChanged(
                text,
                highlightChangeStart,
                highlightChangeRemoved,
                highlightChangeInserted,
                highlightRemovedNewlines,
                highlightInsertedNewlines,
            )
        } catch (t: Throwable) {
            disableHighlight()
            failHighlight(EditorHighlightStage.RENDER, t)
            return
        }
        updateHighlightSpans()
    }

    /** 改动点之后那些行的行号整体挪 [delta]（插了几行 / 删了几行）；撞到一起的那一组摘掉。 */
    private fun shiftHighlightGroups(text: Spannable, changedLine: Int, delta: Int) {
        val moved = HashMap<Int, HighlightGroup>(highlightGroups.size)
        for ((line, group) in highlightGroups) {
            val target = if (line >= changedLine) line + delta else line
            val previous = moved.put(target, group)
            if (previous != null) {
                if (previous.spans.any { it.affectsLineHeight() }) invalidateTextRenderCache()
                previous.spans.forEach { text.removeSpan(it) }
            }
        }
        highlightGroups.clear()
        highlightGroups.putAll(moved)
    }

    /**
     * 给可见行附近（上下各 [EditorHighlightNear.NEAR_LINES] 个逻辑行）的行挂上前景色 / 字形 ——
     * **只挂这一段，不整篇挂**。
     *
     * 手头已经算好的先挂上；不够就攒一批交给后台分词（[dispatchHighlightBatch]），算回来时再挂。
     * 主线程不碰分词：跳进大文件时颜色慢慢补上，滚动与输入都不等它。
     */
    private fun updateHighlightSpans() {
        val session = highlightSession ?: return
        if (highlightStale || released || highlightHung) return
        // 补偿滚动位置（817）会再触发一次滚动回调，那一趟不用重算 —— 窗口刚算过
        if (updatingHighlightSpans) return
        updatingHighlightSpans = true
        try {
            applyHighlightSpans(session)
        } finally {
            updatingHighlightSpans = false
        }
    }

    /** [updateHighlightSpans] 的正事：量窗口、挂 / 摘 span、要下一批。出错由这里兜。 */
    private fun applyHighlightSpans(session: EditorHighlightSession) {
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        if (text !is Spannable) return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val length = text.length
        // 排版可能比正文旧（不换行档要等下一次量尺才重排）：量出来的行边界一律夹在正文长度之内
        val topRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val bottomRow = layout.getLineForVertical(scrollY + viewport).coerceAtMost(layout.lineCount - 1)
        try {
            settlePendingScrollShift(length)
            val anchor = layout.getLineStart(topRow).coerceIn(0, length)
            val bottom = layout.getLineEnd(bottomRow).coerceIn(anchor, length)
            // 窗口按逻辑行算（817）：按像素算会跟「摘样式让行变高」互相触发，滑动时整篇上下跳
            val near = EditorHighlightNear.near(session.lineAt(anchor), session.lineAt(bottom))
            // 预取：挂 span 的范围之外再多算一些行的 token，滚过去时颜色已经备好
            val wideFirst = max(0, near.first - HIGHLIGHT_PREFETCH_LINES)
            val wideLast = near.last + HIGHLIGHT_PREFETCH_LINES
            applyHighlightWindow(session, text, session.window(wideFirst, wideLast), near.first, near.last, anchor)
            val batch = session.nextBatch(wideFirst, wideLast, HIGHLIGHT_BATCH_LINES) ?: return
            if (highlightInFlight) return
            dispatchHighlightBatch(session, batch)
        } catch (t: Throwable) {
            disableHighlight()
            failHighlight(EditorHighlightStage.RENDER, t)
        }
    }

    /** [offset]（某排文字的起点）在内容里的纵向位置（像素）。 */
    private fun anchorTop(layout: Layout, offset: Int): Int =
        layout.getLineTop(layout.getLineForOffset(offset.coerceIn(0, layout.text.length)))

    /**
     * 上一次挂 / 摘样式时高度没当场变、要等布局那一趟才变的（[pendingAnchorOffset]）：布局走完了现在补上。
     * 布局还没走完就先留着；正文长度变过了（中间有人改过字）就作废。
     */
    private fun settlePendingScrollShift(length: Int) {
        if (pendingAnchorOffset < 0 || editText.isLayoutRequested) return
        val offset = pendingAnchorOffset
        val before = pendingAnchorTop
        val expected = pendingAnchorLength
        pendingAnchorOffset = -1
        if (expected != length) return
        val after = editText.layout?.let { anchorTop(it, offset) } ?: return
        editText.shiftScrollBy(after - before)
    }

    /** 把一批行交给后台分词；算完（或被取消）在主线程上收结果。 */
    private fun dispatchHighlightBatch(session: EditorHighlightSession, batch: EditorHighlightBatch) {
        val worker = highlightWorker ?: return
        val generation = highlightGeneration
        highlightInFlight = true
        highlightBeat.set(System.nanoTime())
        scheduleHighlightWatchdog()
        val cancelled = { released || highlightGeneration != generation }
        val beat = { highlightBeat.set(System.nanoTime()) }
        try {
            highlightTokenizeExecutor.execute {
                val result = worker.run(batch, HIGHLIGHT_BATCH_BUDGET_NANOS, cancelled, beat)
                post { onHighlightBatch(session, generation, result) }
            }
        } catch (t: Throwable) {
            // 线程池已经关了（释放过 / 卡死过）：没有活可派
            highlightInFlight = false
        }
    }

    /** 后台一批的结果回来了。 */
    private fun onHighlightBatch(session: EditorHighlightSession, generation: Long, result: EditorHighlightBatchResult) {
        highlightInFlight = false
        removeCallbacks(highlightWatchdog)
        highlightWatchdogScheduled = false
        if (released) return
        if (generation == highlightGeneration && highlightSession === session) {
            if (result.error != null) {
                disableHighlight()
                failHighlight(EditorHighlightStage.RENDER, result.error)
                return
            }
            try {
                session.integrate(result)
            } catch (t: Throwable) {
                disableHighlight()
                failHighlight(EditorHighlightStage.RENDER, t)
                return
            }
        }
        // 不管这批有没有作废，都按眼下的窗口再要一次（作废的那批没并进去，得重算）
        updateHighlightSpans()
    }

    private fun scheduleHighlightWatchdog() {
        if (highlightWatchdogScheduled) return
        highlightWatchdogScheduled = true
        postDelayed(highlightWatchdog, HIGHLIGHT_WATCHDOG_MS)
    }

    /**
     * 按窗口结果挂 / 摘 span：只管 [nearFirst]..[nearLast] 这一段（可见行上下各 [EditorHighlightNear.NEAR_LINES] 行），
     * 窗口里更远的行只备着 token。
     *
     * 滚出这一段的行摘掉；算好的行里 token 列表变了的重挂，没变的（还是同一个列表对象）不动 ——
     * 打字时收敛之后下面那些行原样留着，span 跟着正文走，不用重挂。
     *
     * [anchor] 是视口顶上那一排的起点：它上面那些行的高度变了多少，它在内容里的位置就挪了多少，
     * 滚动位置跟着挪同样的像素，视口里的内容原地不动（817）。
     */
    private fun applyHighlightWindow(
        session: EditorHighlightSession,
        text: Spannable,
        window: EditorHighlightWindow,
        nearFirst: Int,
        nearLast: Int,
        anchor: Int,
    ) {
        val topBefore = editText.layout?.let { anchorTop(it, anchor) }
        // 这一趟有没有挂 / 摘过会改行高的样式（828）：有的话收尾时要把文字的绘制缓存作废，不然文字块还画在旧位置
        var heightTouched = false
        // 表格块与总行数每趟重算（838）：两趟之间 token 可能变了
        tableBlocks.clear()
        tableLineCount = -1
        // 滚出这一段的表，横向偏移不带回来（839）；排好的表里留着它的偏移对象的也一并作废
        if (tableScrolls.removeAll { it.lastLine < nearFirst || it.firstLine > nearLast }) tableLayouts.clear()
        try {
            val iterator = highlightGroups.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key in nearFirst..nearLast) continue
                if (!heightTouched && entry.value.spans.any { it.affectsLineHeight() }) heightTouched = true
                entry.value.spans.forEach { text.removeSpan(it) }
                iterator.remove()
            }
            val ready = window.ready ?: return
            // 实时预览只对 Markdown 语法有意义；光标所在的行与选区跨到的各行露出源码（805）
            val live = livePreview && highlightLanguage == EditorLanguage.MARKDOWN
            val length = text.length
            // 只读态没有光标（830）：哪一行都不露源码，整篇按渲染态显示
            val revealFirst = if (live && caretReveals && appliedReadOnly == false) session.lineAt(editText.selectionStart.coerceIn(0, length)) else -1
            val revealLast = if (live && caretReveals && appliedReadOnly == false) session.lineAt(editText.selectionEnd.coerceIn(0, length)) else -2
            val isRevealed = { other: Int -> live && other in revealFirst..revealLast }
            for (line in max(ready.first, nearFirst)..min(ready.last, nearLast)) {
                val tokens = window.tokensOf(line) ?: continue
                val revealed = live && line in revealFirst..revealLast
                // 表格行（814）：整行按格子挂 span，画成真表格；光标所在的行仍按源码显示。
                // 这一行的排版跟整张表有关（别的行的 token、可用宽度），所以跳过之前先把它算出来比一比（838）：
                // 只看自己那行的 token 的话，同一张表各行先后画好、列宽重算了，前面的行不跟着重画，竖线就上下对不齐。
                val tableRow = if (live && !revealed) tableRowLayout(session, text, line, tokens) { live && it in revealFirst..revealLast } else null
                val tableOpen = tableRow != null && tableRow.header && !isRevealed(line + 1)
                val current = highlightGroups[line]
                if (current != null && current.tokens === tokens && current.theme === session.theme &&
                    current.live == live && current.revealed == revealed &&
                    current.tableLayout === tableRow?.block && current.tableOpen == tableOpen
                ) {
                    continue
                }
                if (current != null) {
                    if (!heightTouched && current.spans.any { it.affectsLineHeight() }) heightTouched = true
                    current.spans.forEach { text.removeSpan(it) }
                }
                val spans = ArrayList<Any>()
                val base = window.startOf(line)
                val decoration = if (live) {
                    if (tableRow != null) {
                        addTableSpans(text, tableRow, tableOpen, spans)
                    } else {
                        for (range in EditorLivePreview.ranges(text, base, tokens, revealed, session.theme)) {
                            if (range.end > length) continue
                            addLiveSpans(text, range, spans)
                        }
                    }
                    EditorLivePreview.decoration(tokens, revealed)
                } else {
                    for (range in session.theme.styledRanges(tokens, base)) {
                        if (range.end > text.length) continue
                        val style = range.style
                        val first = spans.size
                        if (style.color != null) spans.add(ForegroundColorSpan(style.color))
                        if (style.bold || style.italic) spans.add(SyntheticStyleSpan(style.bold, style.italic))
                        for (i in first until spans.size) text.setSpan(spans[i], range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    null
                }
                // 悬挂缩进：引用行（818）让开竖线，列表项（820）对齐到标记后面的正文。整条逻辑行挂，不含换行符
                val lineEnd = text.indexOf('\n', base).let { if (it < 0) text.length else it }
                val hang = when {
                    decoration?.kind == EditorLiveLineKind.QUOTE -> QUOTE_MARK_WIDTH_DP.dp.roundToInt()
                    live && !revealed -> EditorLivePreview.listMarker(tokens)?.let { listIndentWidth(text, base, it) } ?: 0
                    else -> 0
                }
                if (hang > 0 && lineEnd > base) {
                    val indent = HangingIndentSpan(hang)
                    spans.add(indent)
                    text.setSpan(indent, base, lineEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (!heightTouched && spans.any { it.affectsLineHeight() }) heightTouched = true
                highlightGroups[line] = HighlightGroup(tokens, session.theme, live, revealed, spans, decoration, tableRow?.block, tableOpen)
            }
        } finally {
            if (heightTouched) invalidateTextRenderCache()
            // 视口上方变高 / 变矮了：滚动位置跟着挪同样的像素（817）。样式里的替换型 span 一挂上排版就当场重算，
            // 多数情况这里直接量得到；量不到又要等布局那一趟的，记下来下一趟开头补（settlePendingScrollShift）。
            // 放在 finally 里：中途 `return`（这一段一行都没算好）或抛异常时上面那些行也已经摘过了
            val topAfter = editText.layout?.let { anchorTop(it, anchor) }
            if (topBefore != null && topAfter != null && topAfter != topBefore) {
                editText.shiftScrollBy(topAfter - topBefore)
            } else if (topBefore != null && editText.isLayoutRequested) {
                pendingAnchorOffset = anchor
                pendingAnchorTop = topBefore
                pendingAnchorLength = text.length
            }
        }
    }

    // ───────────────────── 实时预览：表格（versionCode 814） ─────────────────────

    /**
     * 第 [line] 行是表格行时，返回它在的那张表的排版与这一行的格子；不是表格行返回 null。
     *
     * 列宽按整张表算：每列量「最宽的整格」，比页宽还宽的那一列在页宽处折行（839，[tableColumnWidths]）；
     * 对齐取分隔行里的 `:`。同一张表的各行轮流来要，认得 token、页宽与换行档没变就直接给缓存。
     *
     * 分隔行不占高度（825：挂一枚把行高压到 0 的 [CollapsedLineSpan]），表头的下边框由它落在表头的下沿上；
     * 表头那一行露出源码时它也跟着露出来（露出源码的那一行不压高度）。
     */
    private fun tableRowLayout(
        session: EditorHighlightSession,
        text: CharSequence,
        line: Int,
        tokens: List<EditorToken>,
        isRevealed: (Int) -> Boolean,
    ): EditorLiveTableRowLayout? {
        if (!EditorLivePreview.isTableLine(tokens)) return null
        val block = tableBlockAt(session, text, line) ?: return null
        val layout = tableBlockLayout(block)
        val row = layout.rows.getOrNull(line - block.firstLine) ?: return null
        if (row.continuation && isRevealed(line - 1)) return null
        return row
    }

    /** 第 [line] 行在的那张表：这一趟里每张表只算一次（[tableBlocks]），各行拿到同一个对象。 */
    private fun tableBlockAt(session: EditorHighlightSession, text: CharSequence, line: Int): EditorLiveTableBlock? {
        if (tableBlocks.containsKey(line)) return tableBlocks[line]
        if (tableLineCount < 0) tableLineCount = EditorLines.lineCount(text)
        val block = EditorLivePreview.tableBlock(
            text,
            line,
            { session.tokensOf(it) },
            { session.startOf(it) },
            tableLineCount,
        )
        if (block == null) {
            tableBlocks[line] = null
            return null
        }
        for (l in block.firstLine until block.firstLine + block.rows.size) tableBlocks[l] = block
        return block
    }

    private fun tableBlockLayout(block: EditorLiveTableBlock): EditorLiveTableBlockLayout {
        val paint = editText.paint
        val page = tablePageWidth()
        val key = TableCacheKey(block.tokens, paint.textSize, page, palette, wrap)
        tableLayouts[key]?.let { return it }
        val padH = (paint.textSize * TABLE_CELL_PAD_H).roundToInt()
        val padV = (paint.textSize * TABLE_CELL_PAD_V).roundToInt()
        val columns = block.rows.maxOf { it.cells.size }
        val bold = TextPaint(paint).apply { isFakeBoldText = true }
        // 每列按「最宽的整格」给（839）：不往页宽里挤，只有比页宽还宽的那一列在页宽处折行。表头是粗体，单独用粗体量
        val widest = IntArray(columns)
        for (row in block.rows) {
            if (row.role == EditorLiveTableRole.DELIMITER) continue
            val cellPaint = if (row.role == EditorLiveTableRole.HEADER) bold else paint
            row.cells.forEachIndexed { i, cell ->
                widest[i] = max(widest[i], cellPaint.measureText(cell.text).roundToInt() + padH * 2)
            }
        }
        val widths = tableColumnWidths(widest, page)
        val aligns = ArrayList<EditorLiveTableAlign>(columns)
        val delimiter = block.rows.firstOrNull { it.role == EditorLiveTableRole.DELIMITER }
        for (i in 0 until columns) {
            aligns.add(delimiter?.cells?.getOrNull(i)?.let { EditorLivePreview.tableAlign(it.text) } ?: EditorLiveTableAlign.LEFT)
        }
        val delimiterIndex = block.rows.indexOfFirst { it.role == EditorLiveTableRole.DELIMITER }
        val rows = block.rows.map { row ->
            val header = row.role == EditorLiveTableRole.HEADER
            // 分隔行接着表头往下画：上面没有表头就不画（整行收起）
            val continuation = row.role == EditorLiveTableRole.DELIMITER && delimiterIndex > 0
            val layouts = arrayOfNulls<StaticLayout>(row.cells.size)
            var height = 0
            if (continuation) return@map EditorLiveTableRowLayout(row, layouts, 0, header, true)
            row.cells.forEachIndexed { i, cell ->
                val source = cell.text.ifEmpty { " " }
                val cellPaint = TextPaint(paint).apply {
                    color = palette.text
                    isFakeBoldText = header
                }
                val layout = StaticLayout.Builder
                    .obtain(source, 0, source.length, cellPaint, max(1, widths[i] - padH * 2))
                    .setAlignment(
                        when (aligns[i]) {
                            EditorLiveTableAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                            EditorLiveTableAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                            EditorLiveTableAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                        },
                    )
                    .build()
                layouts[i] = layout
                height = max(height, layout.height)
            }
            EditorLiveTableRowLayout(row, layouts, height + padV * 2, header, continuation)
        }
        val total = widths.sum()
        // 换行档：这一行只占页宽，多出来的部分靠表格自己的横向偏移看；非换行档占整张表的宽度，整页横滚、表格跟着走
        val viewport = if (wrap) min(total, page) else total
        val scroll = tableScrollFor(block.firstLine, block.firstLine + block.rows.size - 1, max(0, total - viewport))
        val out = EditorLiveTableBlockLayout(widths, aligns, rows, padH, padV, viewport, scroll)
        rows.forEach { it.block = out }
        val lastRow = rows.indexOfLast { it.height > 0 }
        rows.forEachIndexed { i, row -> row.last = i == lastRow }
        tableLayouts[key] = out
        trimTableLayouts()
        return out
    }

    /** 缓存超过上限时清掉最老的一张没人用的；还挂在行上的表留着（清掉的话各行会拿到新对象、整张表重挂一遍）。 */
    private fun trimTableLayouts() {
        if (tableLayouts.size <= TABLE_LAYOUT_CACHE) return
        val used = HashSet<EditorLiveTableBlockLayout>(highlightGroups.size)
        for (group in highlightGroups.values) group.tableLayout?.let { used.add(it) }
        val stale = tableLayouts.entries.firstOrNull { it.value !in used } ?: return
        tableLayouts.remove(stale.key)
    }

    /**
     * 列表项的悬挂缩进宽度（versionCode 820）：行首到标记结束那一段。
     * 无序列表的标记换成了圆点，按圆点的占位算；有序列表的标记是源码里的字（「1.」），连后面的空格一起按粗体量。
     */
    private fun listIndentWidth(text: CharSequence, base: Int, marker: EditorLiveListMarker): Int {
        val paint = editText.paint
        val from = base.coerceIn(0, text.length)
        val markerStart = (base + marker.start).coerceIn(from, text.length)
        val markerEnd = (base + marker.end).coerceIn(markerStart, text.length)
        val lead = paint.measureText(text, from, markerStart)
        // 标记后面跟着的空格：有的语法文件把它算进标记里，有的没有
        var end = markerEnd
        while (end < text.length && text[end] == ' ') end++
        val afterMarker = paint.measureText(text, markerEnd, end)
        if (marker.unordered) return (lead + afterMarker + paint.textSize * BULLET_SLOT).roundToInt()
        val bold = TextPaint(paint).apply { isFakeBoldText = true }
        return (lead + bold.measureText(text, markerStart, end)).roundToInt()
    }

    /**
     * 页宽：输入框扣掉左右内边距（839）。换行档里这就是表格能用的全部宽度，整张表比它宽就横向滑；
     * 非换行档里输入框自己的宽度是内容宽度，这里只用来给单列封顶。还没布局时按屏幕宽度估。
     */
    private fun tablePageWidth(): Int {
        // 换行档取输入框自己的宽度（它就是视口宽，814 起一直这么算）；非换行档输入框是内容宽度，取横向滚动容器的
        val width = (if (wrap) editText.width else horizontalScroller.width) - editText.paddingLeft - editText.paddingRight
        if (width > 0) return width
        return (resources.displayMetrics.widthPixels - 2 * TEXT_EDGE_DP.dp).toInt().coerceAtLeast(1)
    }

    /** 这张表的横向偏移状态（839）：按行范围认表，上面插了行、行号挪了也认得出来；[max] 跟着表宽走。 */
    private fun tableScrollFor(firstLine: Int, lastLine: Int, max: Int): TableScroll {
        val entry = tableScrolls.firstOrNull { firstLine <= it.lastLine && it.firstLine <= lastLine }
            ?: TableScrollEntry(firstLine, lastLine, TableScroll()).also { tableScrolls.add(it) }
        entry.firstLine = firstLine
        entry.lastLine = lastLine
        entry.scroll.max = max
        entry.scroll.offset = entry.scroll.offset.coerceIn(0, max)
        return entry.scroll
    }

    /** 手指落在哪张可滑的表里（换行档，839）：按输入框的排版找到那一排，再看那一排是不是某张表的行。 */
    private fun tableScrollAt(x: Float, y: Float): TableScroll? {
        val layout = editText.layout ?: return null
        if (layout.lineCount == 0) return null
        val session = highlightSession ?: return null
        // 横向滚动容器里的坐标 → 输入框内容坐标
        val contentX = x - editText.left + horizontalScroller.scrollX - editText.totalPaddingLeft
        val contentY = y - editText.top - editText.totalPaddingTop + editText.scrollY
        if (contentX < 0 || contentY < 0 || contentY >= layout.height) return null
        val offset = layout.getLineStart(layout.getLineForVertical(contentY.toInt()))
        val block = highlightGroups[session.lineAt(offset)]?.tableLayout ?: return null
        if (contentX > block.viewport) return null
        return block.scroll.takeIf { it.max > 0 }
    }

    /**
     * 表格横向滑 [dx] 像素（839）：手指往右拖为正，内容跟着手指走。
     *
     * 偏移只改 span 画在哪、不改排版：框架按块缓存文字的绘制指令（828），单叫 `invalidate()` 不会重画这些块，
     * 画面就停在旧的偏移上（840：真机上滑不动）。所以每改一次偏移先作废文字绘制缓存。
     */
    private fun panTableBy(table: TableScroll, dx: Int) {
        val next = (table.offset - dx).coerceIn(0, table.max)
        if (next == table.offset) return
        table.offset = next
        invalidateTextRenderCache()
        editText.invalidate()
        invalidate()
    }

    /**
     * 一行表格 → span：整行一枚（839；之前每格一枚）。
     *
     * [openBottom]：表头那一格不画下边框 —— 它下面那行分隔行接着它往下画，两行合成一格。
     * 分隔行上面没有表头时整行收起。
     *
     * token 与正文对不上时（正文刚改、分词还没跟上）这一行先按源码显示，下一轮重排再变成表格。
     */
    private fun addTableSpans(text: Spannable, row: EditorLiveTableRowLayout, openBottom: Boolean, spans: ArrayList<Any>) {
        val source = row.row
        val fits = source.start >= 0 && source.end <= text.length && source.end > source.start &&
            source.cells.all { it.spanStart >= source.start && it.spanEnd <= source.end && it.spanEnd > it.spanStart }
        if (!fits) return
        if (source.role == EditorLiveTableRole.DELIMITER && row.continuation) {
            // 分隔行不占高度（825）：表头灰带只剩表头那一行，下边框由这行零高度的分隔行落在表头的下沿上。
            spans.add(CollapsedLineSpan())
            text.setSpan(spans.last(), source.start, source.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (source.role == EditorLiveTableRole.DELIMITER && !row.continuation) {
            spans.add(HiddenSpan())
            text.setSpan(spans.last(), source.start, source.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return
        }
        spans.add(TableRowSpan(row, openBottom, palette.wrapArrow, palette.symbolBar, palette.background))
        text.setSpan(spans.last(), source.start, source.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /**
     * 一行表格的排版：这一行的源码、各格的一份文字排版、行高、
     * 是不是表头、是不是「接着表头往下画」的分隔行。
     */
    private class EditorLiveTableRowLayout(
        val row: EditorLiveTableRow,
        val layouts: Array<StaticLayout?>,
        val height: Int,
        val header: Boolean,
        val continuation: Boolean,
    ) {
        /** 这一行按哪一张表的排版画的（838）：列宽、横向偏移都在那上面。 */
        lateinit var block: EditorLiveTableBlockLayout

        /** 这张表里最后一行有高度的行（839）：表格底下的横条画在它里面。 */
        var last: Boolean = false
    }

    /** 一张表的排版：列宽、各列对齐、每一行的排版、格子内边距、这一行占多宽（839）、表格自己的横向偏移（839）。 */
    private class EditorLiveTableBlockLayout(
        val widths: IntArray,
        val aligns: List<EditorLiveTableAlign>,
        val rows: List<EditorLiveTableRowLayout>,
        val padH: Int,
        val padV: Int,
        val viewport: Int,
        val scroll: TableScroll,
    )

    /** 一张表的横向偏移（839）：换行档里表格比页宽时左右滑；[max] 为 0 = 不必滑。 */
    private class TableScroll(var offset: Int = 0, var max: Int = 0)

    /** 视野里的一张表与它的横向偏移（839）。 */
    private class TableScrollEntry(var firstLine: Int, var lastLine: Int, val scroll: TableScroll)

    private data class TableCacheKey(
        val tokens: List<List<EditorToken>>,
        val textSize: Float,
        val page: Int,
        val palette: EditorPalette,
        val wrap: Boolean,
    )

    /**
     * 表格的一行（versionCode 839；814 起按格子挂，839 起整行一枚）。
     *
     * 占 [EditorLiveTableBlockLayout.viewport] 宽：换行档里就是页宽，格子的位置按「表格坐标 − 表格自己的横向偏移」画、
     * 裁到页宽；非换行档里是整张表的宽度，整页横滚、表格跟着走。
     * 行高跟着这一行最高的格子走；边框贴着这一行的上下沿（行距多出来的那截也算进去，行与行之间不留缝），
     * 表头再铺一层底色，格内文字另排一份、垂直居中。
     * [openBottom] 为真时不画下边框 —— 下面那行分隔行接着往下画（分隔行自己只画落在表头下沿的那条线）。
     */
    private class TableRowSpan(
        private val row: EditorLiveTableRowLayout,
        private val openBottom: Boolean,
        borderColor: Int,
        headerColor: Int,
        private val backgroundColor: Int,
    ) : ReplacementSpan() {
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
        }
        private val header = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerColor }
        // 横条的底轨：边框色压到三成不透明度（自己按位算，Color.setAlphaComponent 在本机的 SDK 里取不到）
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (borderColor and 0x00FFFFFF) or (0x50 shl 24) }
        private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderColor }
        private val fade = Paint(Paint.ANTI_ALIAS_FLAG)
        private var fadeRight: LinearGradient? = null
        private var fadeLeft: LinearGradient? = null

        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            if (fm != null && row.height > 0) {
                // 行高 = 这一行最高的格子：基线压在格子底边上，上面留出整格的高度
                val height = row.height
                fm.ascent = min(fm.ascent, -height)
                fm.top = min(fm.top, -height)
                fm.descent = max(fm.descent, 0)
                fm.bottom = max(fm.bottom, 0)
            }
            return row.block.viewport
        }

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val block = row.block
            val left = x
            val right = x + block.viewport
            val lineTop = top.toFloat()
            val lineBottom = bottom.toFloat()
            val offset = block.scroll.offset
            border.strokeWidth = paint.textSize * TABLE_BORDER
            val inset = border.strokeWidth / 2f
            canvas.save()
            // 整行裁在页宽里（换行档）：表格比页宽时，格子按横向偏移露出来。零高度的分隔行不裁 —— 它只画表头下沿那条线
            if (row.height > 0) canvas.clipRect(left, lineTop, right, lineBottom)
            canvas.translate(left - offset, 0f)
            var cellLeft = 0f
            for (i in row.layouts.indices) {
                val width = block.widths[i]
                val cellRight = cellLeft + width
                // 整个格子都在可见范围之外：不画
                if (cellRight >= offset && cellLeft <= offset + block.viewport) {
                    if (row.header || row.continuation) canvas.drawRect(cellLeft, lineTop, cellRight, lineBottom, header)
                    if (row.height > 0) canvas.drawLine(cellLeft + inset, lineTop + inset, cellRight - inset, lineTop + inset, border)
                    if (!openBottom) canvas.drawLine(cellLeft + inset, lineBottom - inset, cellRight - inset, lineBottom - inset, border)
                    canvas.drawLine(cellLeft + inset, lineTop, cellLeft + inset, lineBottom, border)
                    canvas.drawLine(cellRight - inset, lineTop, cellRight - inset, lineBottom, border)
                    val layout = row.layouts[i]
                    if (layout != null) {
                        canvas.save()
                        // 文字裁在格子里（819）：一列在页宽处折行时，不许溢到邻列
                        canvas.clipRect(cellLeft, lineTop, cellRight, lineBottom)
                        canvas.translate(cellLeft + block.padH, lineTop + (lineBottom - lineTop - layout.height) / 2f)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                }
                cellLeft = cellRight
            }
            canvas.restore()
            drawScrollHints(canvas, paint, block, left, right, lineTop, lineBottom)
        }

        /** 表格比页宽时（839）：没到头的那一侧渐隐；最后一行底下画一条横条显示位置。 */
        private fun drawScrollHints(
            canvas: Canvas,
            paint: Paint,
            block: EditorLiveTableBlockLayout,
            left: Float,
            right: Float,
            lineTop: Float,
            lineBottom: Float,
        ) {
            val scroll = block.scroll
            if (scroll.max <= 0 || row.height <= 0) return
            val fadeWidth = paint.textSize * TABLE_FADE_EM
            if (scroll.offset < scroll.max) {
                val shader = fadeRight
                    ?: LinearGradient(right - fadeWidth, 0f, right, 0f, Color.TRANSPARENT, backgroundColor, Shader.TileMode.CLAMP)
                        .also { fadeRight = it }
                fade.shader = shader
                canvas.drawRect(right - fadeWidth, lineTop, right, lineBottom, fade)
            }
            if (scroll.offset > 0) {
                val shader = fadeLeft
                    ?: LinearGradient(left, 0f, left + fadeWidth, 0f, backgroundColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                        .also { fadeLeft = it }
                fade.shader = shader
                canvas.drawRect(left, lineTop, left + fadeWidth, lineBottom, fade)
            }
            if (!row.last) return
            val barHeight = max(2f, paint.textSize * TABLE_BAR_EM)
            val barBottom = lineBottom - border.strokeWidth - paint.textSize * 0.05f
            val barTop = barBottom - barHeight
            canvas.drawRect(left, barTop, right, barBottom, track)
            val (thumbLeft, thumbWidth) = tableScrollThumb(scroll.offset, scroll.max, block.viewport, paint.textSize * 2f)
            canvas.drawRect(left + thumbLeft, barTop, left + thumbLeft + thumbWidth, barBottom, thumb)
        }
    }

    /**
     * 把这一行的行高压到 0（versionCode 825）：分隔行不占高度，表头灰带只剩表头那一行。
     *
     * `LineHeightSpan.chooseHeight` 里把上下沿都钉在这一行的行顶 —— 对着 AOSP `StaticLayout.out` 核过：
     * `chooseHeight` 之后 `above` / `below` / `top` / `bottom` 四个值原样采用，行距另按「(below − above) × (倍数 − 1) + 附加」算，
     * 编辑器设的附加值是 0，所以这一行的高度正好是 0。`LineHeightSpan.Standard(0)` 不行：它按比例缩放，比例是 0 时上下沿原样不动。
     *
     * 同时实现 `UpdateLayout`：框架只在挂上带这个标记的 span 时才重排；`LineHeightSpan` 不是 `MetricAffectingSpan`，单挂它不触发。
     */
    private class CollapsedLineSpan : LineHeightSpan, UpdateLayout {
        override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int, fm: Paint.FontMetricsInt) {
            fm.ascent = v
            fm.top = v
            fm.descent = v
            fm.bottom = v
        }
    }

    /** 实时预览的一段 → span（versionCode 805）：标记、颜色、字形、下划线、等宽、字号、行内代码底色。 */
    private fun addLiveSpans(text: Spannable, range: EditorLiveRange, spans: ArrayList<Any>) {
        val style = range.style
        val first = spans.size
        when (style.marker) {
            EditorLiveMarker.HIDDEN -> spans.add(HiddenSpan())
            EditorLiveMarker.BULLET -> spans.add(BulletSpan(palette.text))
            EditorLiveMarker.QUOTE -> spans.add(QuoteMarkSpan(QUOTE_MARK_WIDTH_DP.dp.roundToInt()))
            EditorLiveMarker.IMAGE -> spans.add(ImageChipSpan(style.label.orEmpty(), palette.text, palette.indentGuide))
            EditorLiveMarker.NONE -> Unit
        }
        if (style.color != null) spans.add(ForegroundColorSpan(style.color))
        if (style.bold || style.italic) spans.add(SyntheticStyleSpan(style.bold, style.italic))
        if (style.strike) spans.add(StrikethroughSpan())
        if (style.underline) spans.add(UnderlineSpan())
        if (style.monospace) spans.add(monospaceSpan())
        if (style.sizeScale != 1f) spans.add(RelativeSizeSpan(style.sizeScale))
        if (style.codeBackground) spans.add(InlineCodeBackgroundSpan(palette.indentGuide) { editText.layout })
        for (i in first until spans.size) text.setSpan(spans[i], range.start, range.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    @Suppress("DEPRECATION")
    private fun monospaceSpan(): TypefaceSpan =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) TypefaceSpan(EditorTypefaces.monospace) else TypefaceSpan("monospace")

    /** 摘掉全部语法颜色。 */
    private fun clearHighlightSpans() {
        val text = editText.text
        if (text is Spannable) {
            var heightTouched = false
            for (group in highlightGroups.values) {
                if (!heightTouched && group.spans.any { it.affectsLineHeight() }) heightTouched = true
                group.spans.forEach { text.removeSpan(it) }
            }
            if (heightTouched) invalidateTextRenderCache()
        }
        highlightGroups.clear()
    }

    /** 这个 span 挂上 / 摘掉会不会让某些行变高或变矮。 */
    private fun Any.affectsLineHeight(): Boolean = this is MetricAffectingSpan || this is UpdateLayout

    /**
     * 让框架把文字的绘制缓存整篇作废，下一帧按眼下的排版重画（828）。
     *
     * 框架把正文按块缓存成绘制指令，只在总行数变了时才给后面的块重新定位。行数没变、只是某些行变高 / 变矮时
     * （挂了 / 摘了会改行高的样式，比如表格分隔行折叠、标题行、单元格折行数变化），排版数据是对的，
     * 文字块却还画在旧位置：2026-12-30 真机量到表格后面那一段画偏 172 / 207px，叠进上面的表格行里。
     *
     * 公开方法里无条件作废全部文字块的只有少数几个（`setShadowLayer`、`setEnabled`，本机框架字节码里另有两处私有调用）；
     * `setEnabled` 会改可用状态，不能用；`setShadowLayer` 半径传 0 等于没有阴影，画面不变。
     */
    private fun invalidateTextRenderCache() {
        editText.setShadowLayer(0f, 0f, 0f, 0)
    }

    /** 高亮出过错（某个式子把分词器搞崩了）：这一页退回无高亮，不重试、不崩。 */
    private fun disableHighlight() {
        highlightGeneration++
        clearHighlightSpans()
        highlightSession = null
        highlightWorker = null
    }

    /** 把一次失败告诉调用方（782）：哪一步、哪个语种、什么错。只在主线程上调；页面已经释放就不报。 */
    private fun failHighlight(stage: EditorHighlightStage, error: Throwable) {
        val language = highlightLanguage ?: return
        if (released) return
        onHighlightFailure?.invoke(EditorHighlightFailure(stage, language, error))
    }

    /**
     * 跳到第 [line] 行（从 1 起）的行首，并把它滚进视口（versionCode 752）；越界夹到第一行 / 最后一行。
     *
     * 纵向自己算（[revealRow]）：框架「把光标滚进视口」走的是 `TextView` 自己的 `mScroller` 与
     * `computeScroll()`，而输入框的 `computeScroll()` 覆写了没调父类（见 [CodeEditText]），那条路走不动。
     * 横向由 [ensureCaretVisible] 跟着光标走（不换行档）。
     * 只挪光标与滚动位置，不改文本，所以只读态（预览中）也能跳。
     */
    fun goToLine(line: Int) {
        // 刚组合出来还没量过：布局要到这一帧的 measure 才有，过一会儿再试一次（同按行对齐那套）
        if (!goToLineNow(line)) postDelayed({ goToLineNow(line) }, SCROLL_RETRY_DELAY_MS)
    }

    /** [goToLine] 的同步那一半；返回 false = 还没布局好，调用方过一会儿再试。 */
    private fun goToLineNow(line: Int): Boolean {
        val text = editText.text ?: return false
        val layout = editText.layout ?: return false
        val target = line.coerceIn(1, EditorLines.lineCount(text))
        val offset = EditorLines.offsetOfLine(text, target - 1)
        recordJump(offset)
        editText.stopFling()
        editText.setSelection(offset)
        revealRow(layout.getLineForOffset(offset))
        ensureCaretVisible()
        return true
    }

    /** 跳走之前记一笔（831）：[to] 是跳过去之后的光标位置，与当前位置相同就不记。 */
    private fun recordJump(to: Int) {
        val from = editText.selectionStart
        if (from == to) return
        jumpHistory.record(from)
        publishJumpState()
    }

    /** 回到上一个位置（831）：没有可回退的什么都不做。 */
    fun goBack() = navigateHistory(back = true)

    /** 前往下一个位置（831）：没有可前进的什么都不做。 */
    fun goForward() = navigateHistory(back = false)

    private fun navigateHistory(back: Boolean) {
        val text = editText.text ?: return
        val layout = editText.layout ?: return
        val current = editText.selectionStart.coerceIn(0, text.length)
        val target = (if (back) jumpHistory.back(current) else jumpHistory.forward(current)) ?: run {
            publishJumpState()
            return
        }
        val offset = target.coerceIn(0, text.length)
        editText.stopFling()
        navigatingHistory = true
        try {
            editText.setSelection(offset)
        } finally {
            navigatingHistory = false
        }
        revealRow(layout.getLineForOffset(offset))
        ensureCaretVisible()
        publishJumpState()
    }

    /** 把「有没有可回退 / 可前进的位置」告诉句柄（「更多」列表里那两项据此置灰）。 */
    internal fun publishJumpState() {
        controller?.publishJump(jumpHistory.canGoBack, jumpHistory.canGoForward)
    }

    /**
     * 把第 [row] 排（`Layout` 的行）滚进视口，上下各留一排的边距；整排已经在里面就不动。
     *
     * 边距取一排的高度：跳过去的那一行不贴着屏幕边，前后各看得见一点上下文。
     */
    private fun revealRow(row: Int) {
        val layout = editText.layout ?: return
        val viewport = editText.height
        if (viewport <= 0) return
        val maxScroll = max(0, layout.height + editText.paddingTop + editText.paddingBottom - viewport)
        val target = EditorScroll.revealScrollY(
            top = layout.getLineTop(row),
            bottom = layout.getLineBottom(row),
            scrollY = editText.scrollY,
            viewport = viewport,
            margin = layout.getLineBottom(row) - layout.getLineTop(row),
            maxScroll = maxScroll,
        )
        if (target != null) editText.scrollTo(0, target)
    }

    private fun applyHistory(edit: EditorHistory.Edit, undo: Boolean) {
        applyingHistory = true
        try {
            val editable = editText.text ?: return
            if (undo) {
                editable.replace(edit.start, (edit.start + edit.inserted.length).coerceAtMost(editable.length), edit.removed)
                editText.setSelection(edit.selectionBefore.coerceIn(0, editable.length))
            } else {
                editable.replace(edit.start, (edit.start + edit.removed.length).coerceAtMost(editable.length), edit.inserted)
                editText.setSelection(edit.selectionAfter.coerceIn(0, editable.length))
            }
        } finally {
            applyingHistory = false
        }
        publishHistoryState()
    }

    /**
     * 把攒着的变化事件归并进编辑栈。
     *
     * 输入法合成要单独判：框架是「先改文本、后挂合成标记」，所以 `afterTextChanged` 里看不到合成标记，
     * 这里（`post` 出去、同一帧稍后）才看得准。合成还在进行就原样攒着；结束了就把同一处的一串改动
     * （`n` → `ni` → `你`）并成一条 —— 撤销一次退回合成之前，而不是退半个拼音。
     */
    private fun flushPendingEdits() {
        flushScheduled = false
        if (released || pendingChanges.isEmpty()) return
        val text = editText.text ?: run { pendingChanges.clear(); return }
        if (BaseInputConnection.getComposingSpanStart(text) != -1) return
        val changes = pendingChanges.toList()
        pendingChanges.clear()
        val now = SystemClock.uptimeMillis()
        val first = changes.first()
        if (changes.size > 1 && changes.all { it.start == first.start }) {
            val last = changes.last()
            history.record(
                EditorHistory.Edit(first.start, first.removed, last.inserted, first.selectionBefore, last.selectionAfter),
                merge = false,
            )
        } else {
            changes.forEachIndexed { index, change ->
                history.record(
                    EditorHistory.Edit(
                        change.start,
                        change.removed,
                        change.inserted,
                        change.selectionBefore,
                        change.selectionAfter,
                        // 程序化编辑（行操作、符号键）不算「打字」：后面的输入不能并进它这一条
                        typing = !programmaticEditPending && EditorHistory.isTyping(change.removed, change.inserted),
                    ),
                    merge = index == 0 && !programmaticEditPending && now - lastEditAt <= MERGE_WINDOW_MS,
                )
            }
        }
        programmaticEditPending = false
        lastEditAt = now
        publishHistoryState()
    }

    private fun scheduleFlush() {
        if (flushScheduled) return
        flushScheduled = true
        post { flushPendingEdits() }
    }

    // ───────────────────── 对外：按行滚动（EditorScrollAnchor 用） ─────────────────────

    /** 当前最上面那一行（逻辑行，0 起）；还没布局时是 0。 */
    fun firstVisibleLine(): Int {
        val layout = editText.layout ?: return 0
        val text = editText.text ?: return 0
        if (layout.lineCount == 0) return 0
        val row = layout.getLineForVertical(editText.scrollY).coerceIn(0, layout.lineCount - 1)
        return EditorLines.logicalLineAt(text, layout.getLineStart(row))
    }

    /**
     * 把第 [line] 个逻辑行摆到最上面。返回 false = 还没布局好，调用方过一会儿再试。
     * 那一行已经在最上面时不动。
     */
    fun scrollToLineNow(line: Int): Boolean {
        // 排版刚换（代码 ⇄ 纯文本）还没量过：现在按旧排版算出来的位置是错的，等它量完
        if (editText.isLayoutRequested) return false
        val layout = editText.layout ?: return false
        val text = editText.text ?: return false
        if (layout.lineCount == 0 || editText.height == 0) return false
        if (line == firstVisibleLine()) return true
        val offset = EditorLines.offsetOfLine(text, line)
        editText.scrollTo(0, layout.getLineTop(layout.getLineForOffset(offset)))
        return true
    }

    // ───────────────────── 测量与布局 ─────────────────────

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = resolveSize(MeasureSpec.getSize(widthMeasureSpec), widthMeasureSpec)
        val height = resolveSize(MeasureSpec.getSize(heightMeasureSpec), heightMeasureSpec)
        // 换行档：把视口宽度交给输入框。横向滚动容器量孩子时宽度不设上限，不钉的话正文一行排到底、根本不折
        editText.wrapWidth = if (wrap) width else 0
        horizontalScroller.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        horizontalScroller.layout(0, 0, r - l, b - t)
    }

    // ───────────────────── 绘制：行号栏与滚动条 ─────────────────────

    /**
     * 整层的绘制裁在本视图的边界里（versionCode 776）。
     *
     * 托管方是 Compose 的 `AndroidView`，它**不**按视图边界裁剪；本层在 `onDraw` / `dispatchDraw` 里
     * 画的黄条、行号、折行箭头、缩进参考线都按「排版坐标 − scrollY」算，行滚出视口上方时坐标为负。
     * 不裁的话：光标行滚出视口时整条黄条画到上面的副栏、工具顶栏、状态栏上；第一排滚掉一半时
     * 行号与折行箭头压在副栏那一排（775 的真机录屏：57 秒里黄条整条越界 6.1 秒，行号压副栏至少 220 帧）。
     *
     * 正文不受影响：子视图本来就由 `ViewGroup` 按本层边界裁住。
     */
    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipRect(0, 0, width, height)
        super.draw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // 输入框的甩动由它自己的 computeScroll() 推进，而那一步排在这次 onDraw 之后（父层先画自己、再画孩子）：
        // 不先推一步，下面读到的 scrollY 还是上一帧的，黄条与行号就比正文晚一帧（774 真机：甩动时差 2–6 排）。
        // 滚动条按时间算位置，同一帧里推两次不会多走（versionCode 778）。
        editText.computeScroll()
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        // 实时预览的行底纹画在最底下（805）：围栏块底色、引用竖线、分隔线，正文压在它上面
        drawLiveDecorations(canvas, layout, text)
        // 当前行高亮画在最底下：行号与正文都压在它上面（实时预览里不画）
        if (!livePreview) drawCurrentLine(canvas, layout, text)
        // 参考线压在当前行高亮上面、正文下面
        if (indentGuides) drawIndentGuides(canvas, layout, text)
        if (!showLineNumbers || gutterWidth <= 0) return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val firstRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val lastRow = layout.getLineForVertical(scrollY + viewport).coerceIn(firstRow, layout.lineCount - 1)
        // 缓存记的是「画到第 gutterCacheRow 排时是第 gutterCacheLine 个逻辑行」，所以接着数要从下一排开始
        val continueFromCache = gutterCacheLayout === layout && gutterCacheRow in 0..firstRow
        val fromRow = if (continueFromCache) gutterCacheRow + 1 else 0
        var line = if (continueFromCache) gutterCacheLine else 0
        val right = gutterWidth - GUTTER_GAP_DP.dp
        for (row in fromRow..lastRow) {
            val startsLine = EditorLines.startsLogicalLine(text, layout.getLineStart(row))
            if (row > 0 && startsLine) line++
            // 自动换行折出来的续拍不画号（745 真机：换行真的折下来之后，每个逻辑行的每一拍都画了号）
            if (row < firstRow || !startsLine) continue
            canvas.drawText((line + 1).toString(), right, (layout.getLineBaseline(row) - scrollY).toFloat(), gutterPaint)
        }
        gutterCacheLayout = layout
        gutterCacheRow = lastRow
        gutterCacheLine = line
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawWhitespaceMarks(canvas)
        drawWrapArrows(canvas)
        drawScrollThumb(canvas)
    }

    /**
     * 折行箭头（versionCode 745）：自动换行折出来的每一处，两端各一枚灰色 `↩` ——
     * 上一拍末尾紧跟着最后一枚字符，下一拍开头落在缩进里。
     */
    private fun drawWrapArrows(canvas: Canvas) {
        // 实时预览里不要折行箭头（805）
        if (!wrap || livePreview) return
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val firstRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val lastRow = layout.getLineForVertical(scrollY + viewport).coerceIn(firstRow, layout.lineCount - 1)
        val left = editText.paddingLeft.toFloat()
        for (row in firstRow..lastRow) {
            val arrows = wrapArrowCache.get(row) ?: computeWrapArrows(layout, text, row).also { wrapArrowCache.put(row, it) }
            val baseline = (layout.getLineBaseline(row) - scrollY).toFloat()
            if (!arrows[0].isNaN()) drawWrapArrow(canvas, left + arrows[0], baseline)
            if (!arrows[1].isNaN()) drawWrapArrow(canvas, left + arrows[1], baseline)
        }
    }

    /**
     * 量出第 [row] 拍两枚箭头相对正文左缘的 x（没有的那枚是 NaN）。
     *
     * 排版不变时每一拍只量一次、之后查 [wrapArrowCache]：量文字比查表贵得多 ——
     * `Layout` 在 `DynamicLayout` 里取不到 `TextLine`，`getPrimaryHorizontal` 退回按段量文字，
     * 正文又带着续拍缩进的整段 span，每一帧给可见的几十拍各量两三遍，滚动就卡（746 真机）。
     */
    private fun computeWrapArrows(layout: Layout, text: CharSequence, row: Int): FloatArray {
        val arrows = floatArrayOf(Float.NaN, Float.NaN)
        // 续拍的开头：这一拍的起点前面不是换行符。位置让 [WrapIndentSpan] 缩出来，
        // 量出来确实有这么宽才画，免得压到字上
        if (row > 0 && !EditorLines.startsLogicalLine(text, layout.getLineStart(row))) {
            val rowLeft = layout.getPrimaryHorizontal(layout.getLineStart(row))
            if (rowLeft >= WRAP_ARROW_GAP_DP.dp + WRAP_ARROW_WIDTH_DP.dp) {
                arrows[0] = rowLeft - WRAP_ARROW_GAP_DP.dp - WRAP_ARROW_WIDTH_DP.dp
            }
        }
        // 这一拍被折断：下一拍的起点前面也不是换行符
        if (row < layout.lineCount - 1 && !EditorLines.startsLogicalLine(text, layout.getLineStart(row + 1))) {
            val rowStart = layout.getLineStart(row)
            val visibleEnd = layout.getLineVisibleEnd(row)
            if (visibleEnd > rowStart) {
                // 最后一个可见字符的右缘。`Layout` 在从左往右的正文里，主 / 副横坐标都落在字符的**左**缘
                // （745 真机：按副横坐标画，箭头压在了最后一个字上），所以这里自己量上这个字的宽度
                var last = visibleEnd - 1
                if (last > rowStart && Character.isLowSurrogate(text[last])) last--
                arrows[1] = layout.getPrimaryHorizontal(last) + editText.paint.measureText(text, last, visibleEnd) + WRAP_ARROW_GAP_DP.dp
            }
        }
        return arrows
    }

    /** 一枚 `↩`：尾巴从右上弯下来，横着往左，箭头朝左。 */
    private fun drawWrapArrow(canvas: Canvas, x: Float, baseline: Float) {
        val width = WRAP_ARROW_WIDTH_DP.dp
        val height = WRAP_ARROW_HEIGHT_DP.dp
        val y = baseline - height * 0.9f
        val path = wrapArrowPath
        path.reset()
        path.moveTo(x + width, y - height * 0.5f)
        path.cubicTo(x + width, y, x + width * 0.85f, y, x + width * 0.55f, y)
        path.lineTo(x, y)
        path.moveTo(x + height * 0.55f, y - height * 0.45f)
        path.lineTo(x, y)
        path.lineTo(x + height * 0.55f, y + height * 0.45f)
        canvas.drawPath(path, wrapArrowPaint)
    }

    /** 缩进参考线开关（versionCode 763）：只决定画不画，不动排版。 */
    fun applyIndentGuides(enabled: Boolean) {
        if (indentGuides == enabled) return
        indentGuides = enabled
        invalidate()
    }

    /** 空白符可视化开关（versionCode 832）：只决定画不画，不动排版。 */
    fun applyWhitespaceMarks(show: Boolean, hideSingle: Boolean) {
        if (showWhitespace == show && hideSingleSpaces == hideSingle) return
        showWhitespace = show
        hideSingleSpaces = hideSingle
        whitespaceCache.clear()
        invalidate()
    }

    /**
     * 空白符可视化（versionCode 832）：空格画一个点、制表符画一条横线，叠在正文上面。
     *
     * 不挂 span、不动排版：位置按「排版坐标 − 滚动位置」算，每一排量一次就进 [whitespaceCache]
     * （量文字比查表贵得多，长行上每帧重算会卡，同 746 的教训）。
     * 实时预览里不画：那里的空格是渲染后的正文的一部分。
     */
    private fun drawWhitespaceMarks(canvas: Canvas) {
        if (!showWhitespace || livePreview) return
        val layout = editText.layout ?: return
        val text = editText.text ?: return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val firstRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val lastRow = layout.getLineForVertical(scrollY + viewport).coerceIn(firstRow, layout.lineCount - 1)
        val left = editText.paddingLeft - horizontalScroller.scrollX
        val textSize = editText.textSize
        val radius = (textSize * WHITESPACE_DOT_RADIUS_EM).coerceAtLeast(WHITESPACE_MIN_RADIUS_DP.dp)
        for (row in firstRow..lastRow) {
            val boxes = whitespaceCache.get(row) ?: computeWhitespaceMarks(layout, text, row).also { whitespaceCache.put(row, it) }
            val y = layout.getLineBaseline(row) - scrollY - textSize * WHITESPACE_RISE_EM
            var n = 0
            while (n + 2 < boxes.size) {
                val x0 = left + boxes[n]
                val width = boxes[n + 1]
                if (boxes[n + 2] == WhitespaceMarks.KIND_TAB) {
                    // 横线两头各让出一点，别顶到相邻的字
                    val inset = min(WHITESPACE_TAB_INSET_DP.dp, width / 2f)
                    whitespacePaint.strokeWidth = WHITESPACE_TAB_STROKE_DP.dp
                    canvas.drawLine(x0 + inset, y, x0 + width - inset, y, whitespacePaint)
                } else {
                    whitespacePaint.strokeWidth = radius * 2f
                    canvas.drawPoint(x0 + width / 2f, y, whitespacePaint)
                }
                n += WhitespaceMarks.STRIDE
            }
        }
    }

    /**
     * 第 [row] 排的空白标记：`[左缘, 宽度, 种类] × 标记数`，没有标记是空数组。
     *
     * 先走快路 —— 画笔的宽度表一趟量完，量到行尾与排版自己说的（右缘）对得上才认；
     * 对不上（行里挂着改宽度的 span）就逐个问排版，太花的一排不画。
     * 整段方向不是从左往右的一排不画：横坐标 API 报的与画出来的位置对不上。
     */
    private fun computeWhitespaceMarks(layout: Layout, text: CharSequence, row: Int): FloatArray {
        val start = layout.getLineStart(row)
        // 折行处被折掉的行尾空白不算：它的位置已经在视口右边外面了
        val end = layout.getLineVisibleEnd(row).coerceIn(start, layout.getLineEnd(row))
        if (end <= start || layout.getParagraphDirection(row) != Layout.DIR_LEFT_TO_RIGHT) return WhitespaceMarks.NONE
        val marks = WhitespaceMarks.find(text, start, end, hideSingleSpaces)
        if (marks.isEmpty()) return WhitespaceMarks.NONE
        val widths = FloatArray(end - start + 1)
        val count = editText.paint.getTextWidths(text, start, end, widths)
        val fast = WhitespaceMarks.measure(text, start, end, marks, widths, count, layout.getPrimaryHorizontal(start)) { offset ->
            // 制表符的右缘 = 后面那个字符的左缘；它自己就是这一排最后一个字符时问它自己的右缘
            if (offset < end) layout.getPrimaryHorizontal(offset) else layout.getSecondaryHorizontal(offset - 1)
        }
        if (fast != null && abs(fast.endX - layout.getSecondaryHorizontal(end - 1)) <= WHITESPACE_VERIFY_TOLERANCE_PX) return fast.boxes
        return WhitespaceMarks.measureEach(
            text,
            start,
            end,
            marks,
            { layout.getPrimaryHorizontal(it) },
            { layout.getSecondaryHorizontal(it) },
        ) ?: WhitespaceMarks.NONE
    }

    // ── 空白符可视化 · 缩写标记（versionCode 833）──

    /** 缩写标记开关：只决定标不标；牌子比原字符宽，开关一变要重排所在的那一段。 */
    fun applySpecialCharMarks(ascii: Boolean, unicode: Boolean) {
        if (showAsciiControls == ascii && showUnicodeSpecials == unicode) return
        showAsciiControls = ascii
        showUnicodeSpecials = unicode
        abbrevFrom = -1
        abbrevTo = -1
        updateAbbrevSpans()
        editText.invalidate()
    }

    /**
     * 给可见范围附近（上下各多挂半屏）的 ASCII 控制字符 / Unicode 特殊字符挂上缩写小牌 —— **只挂这一段，不整篇挂**。
     *
     * 可见范围还在已挂的范围内就不动；滚出去了、开关变了才摘掉重挂（照 [updateSearchSpans] 的套路）。
     * 一段里最多挂 [ABBREV_MAX_SPANS] 个：一屏全是 NBSP 之类的文件再往上堆，排版会吃不消；
     * 挂满时窗口只记到停下的地方，往下滚会接着挂。
     */
    private fun updateAbbrevSpans() {
        val text = editText.text
        if (text !is Spannable || (!showAsciiControls && !showUnicodeSpecials)) {
            clearAbbrevSpans()
            return
        }
        val layout = editText.layout ?: return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        // 排版可能比正文旧（文本刚变、还没重排）：量出来的行边界一律夹在正文长度之内
        val length = text.length
        val visibleFrom = layout.getLineStart(layout.getLineForVertical(scrollY)).coerceIn(0, length)
        val visibleTo = layout.getLineEnd(layout.getLineForVertical(scrollY + viewport).coerceAtMost(layout.lineCount - 1))
            .coerceIn(visibleFrom, length)
        if (visibleFrom >= abbrevFrom && visibleTo <= abbrevTo) return
        clearAbbrevSpans()
        val pad = viewport / 2
        val from = layout.getLineStart(layout.getLineForVertical(max(0, scrollY - pad))).coerceIn(0, length)
        val to = layout.getLineEnd(layout.getLineForVertical(scrollY + viewport + pad).coerceAtMost(layout.lineCount - 1))
            .coerceIn(from, length)
        var i = from
        var attached = 0
        while (i < to) {
            val label = SpecialChars.label(text[i], showAsciiControls, showUnicodeSpecials)
            if (label != null) {
                if (attached >= ABBREV_MAX_SPANS) break
                text.setSpan(AbbrevSpan(label, palette.text, palette.indentGuide, abbrevPaint), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                attached++
            }
            i++
        }
        abbrevFrom = from
        abbrevTo = if (i < to) i else to
        if (attached > 0) invalidateTextRenderCache()
    }

    /**
     * 文本变了（[start] 处删了 [removed] 个、插了 [inserted] 个）：已挂的小牌跟着正文挪，只给新插进来的那一段补挂。
     *
     * 不整窗重挂：一屏里几百个牌子时，每个牌子的挂 / 摘都要重排所在的那一段，逐键重挂会卡。
     */
    private fun attachAbbrevSpans(start: Int, inserted: Int, removed: Int) {
        if (abbrevFrom < 0) return
        val text = editText.text ?: return
        if (text !is Spannable) return
        val delta = inserted - removed
        if (start + removed <= abbrevFrom) {
            abbrevFrom += delta
            abbrevTo += delta
        } else if (start < abbrevTo) {
            abbrevTo = (abbrevTo + delta).coerceAtLeast(start + inserted)
        }
        if (abbrevFrom < 0 || abbrevTo < abbrevFrom) {
            // 整个窗口都被删掉了：当作没挂，等下一次按可见范围重挂
            abbrevFrom = -1
            abbrevTo = -1
            return
        }
        if (!showAsciiControls && !showUnicodeSpecials) return
        val end = (start + inserted).coerceAtMost(text.length)
        var i = max(0, start)
        var attached = 0
        while (i < end) {
            val label = SpecialChars.label(text[i], showAsciiControls, showUnicodeSpecials)
            if (label != null && text.getSpans(i, i + 1, AbbrevSpan::class.java).isEmpty()) {
                text.setSpan(AbbrevSpan(label, palette.text, palette.indentGuide, abbrevPaint), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                attached++
            }
            i++
        }
        if (attached > 0) invalidateTextRenderCache()
    }

    /** 摘掉全部缩写小牌。 */
    private fun clearAbbrevSpans() {
        abbrevFrom = -1
        abbrevTo = -1
        val text = editText.text
        if (text !is Spannable) return
        val spans = text.getSpans(0, text.length, AbbrevSpan::class.java)
        if (spans.isEmpty()) return
        spans.forEach { text.removeSpan(it) }
        invalidateTextRenderCache()
        editText.invalidate()
    }

    /**
     * 缩写小牌（versionCode 833）：把一个看不见的字符换成写着缩写的灰色小牌。
     *
     * 牌子比原字符宽（零宽字符原本不占位置），所以它是 `ReplacementSpan`：挂上 / 摘掉会重排所在的那一段。
     * 不动行高（不改 `fm`）：牌里的字比正文小一号，贴着基线画在行内。
     */
    private class AbbrevSpan(
        val label: String,
        private val fg: Int,
        private val bg: Int,
        private val scratch: TextPaint,
    ) : ReplacementSpan() {
        private var measuredFor = -1f
        private var measuredTypeface: Typeface? = null
        private var width = 0f

        /** 牌子宽度：按 [paint] 的字号与字体量；字号或字体变了才重量。 */
        private fun width(paint: Paint): Float {
            val size = paint.textSize
            if (size != measuredFor || paint.typeface !== measuredTypeface) {
                scratch.typeface = paint.typeface
                scratch.textSize = size * ABBREV_LABEL_SCALE
                width = scratch.measureText(label) + 2f * size * ABBREV_PAD
                measuredFor = size
                measuredTypeface = paint.typeface
            }
            return width
        }

        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
            ceil(width(paint)).toInt()

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val size = paint.textSize
            val w = width(paint)
            val radius = size * ABBREV_RADIUS
            scratch.color = bg
            canvas.drawRoundRect(x, y - size * ABBREV_RISE, x + w, y + size * ABBREV_DESCENT, radius, radius, scratch)
            scratch.color = fg
            canvas.drawText(label, x + size * ABBREV_PAD, y - size * ABBREV_BASELINE_RISE, scratch)
        }
    }

    /**
     * 缩进参考线（versionCode 763）：每一排按它的缩进宽度，每级缩进画一条竖线。
     *
     * - 逻辑行的第一拍：量到第一个非空白字符为止；整行只有空白就量到行尾（空行没有缩进，不画）。
     * - 自动换行折出来的续拍：量这一拍自己的起点（[WrapIndentSpan] 缩出来的位置）。
     * - 每拍的级数缓存进 [indentGuideCache]：续拍的起点要从段首量过来，长行上每帧重算会卡（同 746 的教训）。
     */
    private fun drawIndentGuides(canvas: Canvas, layout: Layout, text: CharSequence) {
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        // 一级缩进 = 一个缩进单位（四个空格）的宽度
        val unit = editText.paint.measureText(EditorIndent.INDENT)
        if (unit <= 0f) return
        val scrollY = editText.scrollY
        val scrollX = horizontalScroller.scrollX
        val firstRow = layout.getLineForVertical(scrollY).coerceIn(0, layout.lineCount - 1)
        val lastRow = layout.getLineForVertical(scrollY + viewport).coerceIn(firstRow, layout.lineCount - 1)
        val inset = INDENT_GUIDE_INSET_DP.dp
        for (row in firstRow..lastRow) {
            var levels = indentGuideCache.get(row, -1)
            if (levels < 0) {
                levels = indentLevels(layout, text, row, unit)
                indentGuideCache.put(row, levels)
            }
            if (levels == 0) continue
            val top = layout.getLineTop(row) - scrollY + inset
            val bottom = layout.getLineBottom(row) - scrollY - inset
            for (level in 1..levels) {
                val x = editText.paddingLeft - scrollX + level * unit
                canvas.drawLine(x, top, x, bottom, indentGuidePaint)
            }
        }
    }

    /** 第 [row] 拍的缩进够几级（按 [unit] 一级的宽度算）。 */
    private fun indentLevels(layout: Layout, text: CharSequence, row: Int, unit: Float): Int {
        val start = layout.getLineStart(row)
        val end = if (EditorLines.startsLogicalLine(text, start)) {
            var i = start
            val rowEnd = layout.getLineEnd(row)
            while (i < rowEnd && (text[i] == ' ' || text[i] == '\t')) i++
            i
        } else {
            start
        }
        // 留一点容差：浮点累加出来的 3.9999 也算一级
        return (layout.getPrimaryHorizontal(end) / unit + 0.01f).toInt()
    }

    /**
     * 实时预览的行底纹（versionCode 805）：围栏块的底色、引用竖线、分隔线。
     *
     * 按「行号 → 底纹」那张表画（表在挂 span 时按 token 填，滚出附近的行已经摘掉），不逐拍去问分词结果。
     * 一个逻辑行折成好几拍时整段铺满；坐标按「排版坐标 − scrollY」算，与行号栏同一套。
     */
    private fun drawLiveDecorations(canvas: Canvas, layout: Layout, text: CharSequence) {
        if (!livePreview || highlightGroups.isEmpty()) return
        val session = highlightSession ?: return
        val viewport = editText.height
        if (viewport <= 0 || layout.lineCount == 0) return
        val scrollY = editText.scrollY
        val left = (editText.paddingLeft - horizontalScroller.scrollX).toFloat()
        for ((line, group) in highlightGroups) {
            val decoration = group.decoration ?: continue
            val start = session.startOfOrNull(line)
            if (start < 0 || start > text.length) continue
            val firstRow = layout.getLineForOffset(start)
            var lastRow = firstRow
            while (lastRow < layout.lineCount - 1 && !EditorLines.startsLogicalLine(text, layout.getLineStart(lastRow + 1))) lastRow++
            val top = (layout.getLineTop(firstRow) - scrollY).toFloat()
            val bottom = (layout.getLineBottom(lastRow) - scrollY).toFloat()
            if (bottom < 0 || top > viewport) continue
            when (decoration.kind) {
                EditorLiveLineKind.CODE_BLOCK -> canvas.drawRect(left, top, width.toFloat(), bottom, liveCodePaint)
                EditorLiveLineKind.QUOTE -> {
                    // 竖线画在引用标记让出来的那段位置里（排版可能比正文旧：偏移夹在正文长度之内）
                    val marker = (start + decoration.marker).coerceIn(start, min(text.length, layout.getLineEnd(firstRow)))
                    val x = left + layout.getPrimaryHorizontal(marker) + QUOTE_BAR_INSET_DP.dp
                    canvas.drawRect(x, top, x + QUOTE_BAR_WIDTH_DP.dp, bottom, liveRulePaint)
                }
                EditorLiveLineKind.RULE -> {
                    val y = (top + bottom) / 2f
                    canvas.drawRect(left, y - RULE_THICKNESS_DP.dp / 2f, width.toFloat(), y + RULE_THICKNESS_DP.dp / 2f, liveRulePaint)
                }
            }
        }
    }

    /**
     * 当前行高亮（versionCode 730）：光标所在的逻辑行铺一条浅黄，**从行号栏左缘到编辑器右缘**。
     *
     * - 只读态没有光标，不画；有选区时也不画（选区自己已经有底色）。
     * - 自动换行时一个逻辑行可能占好几排：这一条要把它们整段铺满，不能只铺光标所在的那一排。
     */
    private fun drawCurrentLine(canvas: Canvas, layout: Layout, text: CharSequence) {
        if (appliedReadOnly != false) return
        val offset = editText.selectionEnd.coerceIn(0, text.length)
        if (editText.selectionStart != offset) return
        if (layout.lineCount == 0) return
        val row = layout.getLineForOffset(offset)
        var firstRow = row
        while (firstRow > 0 && !EditorLines.startsLogicalLine(text, layout.getLineStart(firstRow))) firstRow--
        var lastRow = row
        while (lastRow < layout.lineCount - 1 && !EditorLines.startsLogicalLine(text, layout.getLineStart(lastRow + 1))) lastRow++
        val scrollY = editText.scrollY
        val top = (layout.getLineTop(firstRow) - scrollY).toFloat()
        val bottom = (layout.getLineBottom(lastRow) - scrollY).toFloat()
        canvas.drawRect(0f, top, width.toFloat(), bottom, currentLinePaint)
    }

    /** 纵向滚动条滑块（轨道透明）：内容不足一屏时不画。 */
    private fun drawScrollThumb(canvas: Canvas) {
        val layout = editText.layout ?: return
        val viewport = editText.height
        if (viewport <= 0) return
        val content = layout.height + editText.paddingTop + editText.paddingBottom
        if (content <= viewport) return
        val thumb = max(SCROLL_THUMB_MIN_DP.dp, viewport.toFloat() * viewport / content)
        val track = viewport - thumb
        val top = track * editText.scrollY / (content - viewport)
        val width = SCROLL_THUMB_WIDTH_DP.dp
        val right = getWidth() - SCROLL_THUMB_MARGIN_DP.dp
        canvas.drawRoundRect(right - width, top, right, top + thumb, width / 2f, width / 2f, scrollThumbPaint)
    }

    // ───────────────────── 内部 ─────────────────────

    /**
     * 换行与否只看两样：输入框的宽度档，以及 [CodeEditText.wrapWidth]。
     *
     * 宽度档只是给框架看的（`WRAP_CONTENT` 排成一行行不折、`MATCH_PARENT` 按视口折）；真正让正文折下来的
     * 是 `wrapWidth` —— 横向滚动容器量孩子时宽度不设上限，光靠 `MATCH_PARENT` 折不了（743 真机）。
     * 实际折行宽度在 [onMeasure] 里按视口交下去，这里只负责让这一档重新量一遍。
     */
    private fun applyWrap() {
        editText.setHorizontallyScrolling(!wrap)
        val width = if (wrap) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
        val params = editText.layoutParams
        if (params.width != width) {
            params.width = width
        }
        editText.requestLayout()
        // 排版变了、对象还是同一个 Layout：行号栏的续数缓存要作废
        gutterCacheLayout = null
        applyWrapIndent()
    }

    /**
     * 行号栏的宽度 = 左侧留白 + 位数 × 数字宽 + 与正文的间距；它就是 EditText 的左内边距。
     *
     * 没有行号栏的排版（纯文本 / 实时预览）原先左右内边距都是 0，正文贴着屏幕边（811 真机截图：标题从屏幕最左缘开始）。
     * 这类排版左右各留 [TEXT_EDGE_DP]；换行档右侧仍留拍尾那枚箭头的位置。
     */
    private fun updateGutterWidth() {
        val text = editText.text
        val gutter = if (showLineNumbers && text != null) {
            val digits = EditorLines.digitsFor(EditorLines.lineCount(text))
            (GUTTER_MARGIN_DP.dp + digits * gutterPaint.measureText("0") + GUTTER_GAP_DP.dp).roundToInt()
        } else {
            0
        }
        val edge = TEXT_EDGE_DP.dp.roundToInt()
        val left = if (gutter > 0) gutter else edge
        // 换行档右侧留出拍尾那枚箭头的位置
        val right = if (wrap) WRAP_END_RESERVE_DP.dp.roundToInt() else if (gutter > 0) 0 else edge
        if (gutter == gutterWidth && left == edgeLeft && right == gutterRight) return
        gutterWidth = gutter
        edgeLeft = left
        gutterRight = right
        editText.setPadding(left, 0, right, 0)
        invalidate()
    }

    /**
     * 续拍缩进（versionCode 745）：换行档给整段正文挂上 [WrapIndentSpan]，不换行档摘掉。
     *
     * 挂在整段上而不是一段一个：输入、撤销、行操作都只是改中间，span 的范围跟着正文走；
     * 整段换过（[setTextFromCaller]）之后是新的一段正文，那里要重新挂。
     */
    private fun applyWrapIndent() {
        val editable = editText.text ?: return
        indentSpan?.let { editable.removeSpan(it) }
        indentSpan = null
        // 实时预览里不要续拍缩进（805）：那是给折行箭头让位置的
        if (!wrap || livePreview) return
        // 空正文也挂：SPAN_INCLUSIVE_INCLUSIVE 的零长度 span，敲进去的头几个字就在它里面
        val span = WrapIndentSpan(WRAP_INDENT_DP.dp.roundToInt())
        editable.setSpan(span, 0, editable.length, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
        indentSpan = span
    }

    /**
     * 不换行时把横向滚动条带到光标处。
     *
     * `TextView` 自己的「把光标滚进视口」只在它比内容窄时横向滚，而这里它与内容一样宽，
     * 横向滚动是外层 `HorizontalScrollView` 的事 —— 光标跑出视口就没人管了，所以这里补上。
     */
    private fun ensureCaretVisible() {
        val text = editText.text ?: return
        ensureOffsetVisible(editText.selectionEnd.coerceIn(0, text.length))
    }

    /** [ensureCaretVisible] 的通用版：把**指定偏移**（不只是光标）横向带进视口。 */
    private fun ensureOffsetVisible(offset: Int) {
        if (wrap) return
        val layout = editText.layout ?: return
        val viewport = horizontalScroller.width
        if (viewport <= 0) return
        val x = editText.paddingLeft + layout.getPrimaryHorizontal(offset)
        val margin = CARET_MARGIN_DP.dp
        val scrollX = horizontalScroller.scrollX
        when {
            x < scrollX + margin -> horizontalScroller.scrollTo(max(0, (x - margin).roundToInt()), 0)
            x > scrollX + viewport - margin -> horizontalScroller.scrollTo((x - viewport + margin).roundToInt(), 0)
        }
    }

    /**
     * 行内代码的底色（versionCode 824）：从这一行的行顶画到行底，相邻两行都有行内代码时连成一片。
     *
     * 框架的 `BackgroundColorSpan` 走 `TextPaint.bgColor`，只画「基线 − ascent」到「基线 + descent」那一截，
     * 行距多出来的部分留白。`LineBackgroundSpan` 拿到的是整行的上下沿（`top` / `bottom` 含行距），
     * 但它收到的 `start` / `end` 是这一行的范围而不是 span 自己的，横向上下沿自己按 span 的起止去量。
     *
     * Android 16 起接口只有 `drawBackground`（不带排版对象），36 以下是 `draw`（带排版对象）—— 两个都实现：
     * 编译用的 SDK 里已经没有 `draw`，它不能写 `override`；在 36 以下的设备上虚拟机按签名把它对上接口方法。
     *
     * 贴到视觉行行尾的那一截（versionCode 827）：右边界不能拿行尾偏移去问 `getPrimaryHorizontal`——
     * 行尾偏移就是下一视觉行的起点，会被量到下一行行首；改用整行的横向宽度（见 [inlineCodeStripEnd]）。
     */
    private class InlineCodeBackgroundSpan(
        private val color: Int,
        private val layout: () -> Layout?,
    ) : LineBackgroundSpan {

        override fun drawBackground(
            canvas: Canvas,
            paint: Paint,
            left: Int,
            right: Int,
            top: Int,
            baseline: Int,
            bottom: Int,
            text: CharSequence,
            start: Int,
            end: Int,
            lineNumber: Int,
        ) {
            val layout = layout() ?: return
            if (lineNumber < 0 || lineNumber >= layout.lineCount) return
            fill(canvas, paint, text, layout, lineNumber, layout.getLineStart(lineNumber), layout.getLineEnd(lineNumber), top, bottom)
        }

        @Suppress("unused")
        fun draw(
            canvas: Canvas,
            paint: Paint,
            text: CharSequence,
            start: Int,
            end: Int,
            ltop: Int,
            lbaseline: Int,
            lbottom: Int,
            layout: Layout?,
        ) {
            if (layout == null || layout.lineCount == 0) return
            fill(canvas, paint, text, layout, layout.getLineForOffset(start), start, end, ltop, lbottom)
        }

        /** 画 [lineStart]..[lineEnd] 这一行里属于本 span 的那一截；一行里没有本 span 的字就不画。 */
        private fun fill(
            canvas: Canvas,
            paint: Paint,
            text: CharSequence,
            layout: Layout,
            line: Int,
            lineStart: Int,
            lineEnd: Int,
            top: Int,
            bottom: Int,
        ) {
            val spanned = text as? Spanned ?: return
            val from = max(spanned.getSpanStart(this), lineStart)
            val to = min(spanned.getSpanEnd(this), lineEnd)
            if (to <= from) return
            val x0 = layout.getPrimaryHorizontal(from)
            val x1 = inlineCodeStripEnd(to, lineEnd, layout.getPrimaryHorizontal(to), lineEndX(layout, line))
            val previous = paint.color
            paint.color = color
            canvas.drawRect(min(x0, x1), top.toFloat(), max(x0, x1), bottom.toFloat(), paint)
            paint.color = previous
        }

        /**
         * 这一行行尾的横向位置：LTR 就是整行的横向宽度（已含悬挂缩进与行尾空白），RTL 从右缘往左量。
         * 与 `getPrimaryHorizontal` 同一个原点，可以直接当右边界用。
         */
        private fun lineEndX(layout: Layout, line: Int): Float =
            if (layout.getParagraphDirection(line) == Layout.DIR_RIGHT_TO_LEFT) layout.width - layout.getLineWidth(line)
            else layout.getLineWidth(line)
    }

    /** 收起来的标记（versionCode 805）：占位宽度 0、什么都不画。 */
    private class HiddenSpan : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = 0

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) = Unit
    }

    /**
     * 无序列表的标记（versionCode 805）：画成一枚圆点。
     *
     * 圆点按字号的比例画（812），不画字体里的 `•` 字形：不同字体的这个字形大小差一倍
     * （2026-12-28 真机：系统宋体里只有 13px，同一字号的无衬线里约 25px）。
     */
    private class BulletSpan(private val color: Int) : ReplacementSpan() {
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
            (paint.textSize * BULLET_SLOT).roundToInt()

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val size = paint.textSize
            canvas.drawCircle(x + size * BULLET_SLOT / 2f, y - size * BULLET_RISE, size * BULLET_RADIUS, dot)
        }
    }

    /**
     * 图片占位（versionCode 813）：整段 `![alt](url)` 收成一枚圆角小牌 —— 左边一个图片图标，右边是替代文字。
     *
     * 不下载图片（编辑器不联网），也不把长长的网址摊在正文里；光标所在的行仍露出源码。
     * 小牌的大小按字号的比例走，不改行高。
     */
    private class ImageChipSpan(
        private val label: String,
        textColor: Int,
        backgroundColor: Int,
    ) : ReplacementSpan() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = backgroundColor }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            style = Paint.Style.STROKE
            alpha = 0x99
        }
        private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor }
        private val iconPath = Path()
        private val rect = RectF()

        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
            chipWidth(paint).roundToInt()

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) {
            val size = paint.textSize
            val height = size * CHIP_HEIGHT
            val chipTop = y - size * CHIP_RISE - height / 2f
            rect.set(x, chipTop, x + chipWidth(paint), chipTop + height)
            canvas.drawRoundRect(rect, size * CHIP_RADIUS, size * CHIP_RADIUS, fill)
            // 图标：一枚画框，里面一山一太阳
            val icon = size * CHIP_ICON
            val iconHeight = icon * 0.78f
            val ix = x + size * CHIP_PADDING
            val iy = chipTop + (height - iconHeight) / 2f
            stroke.strokeWidth = size * 0.07f
            rect.set(ix, iy, ix + icon, iy + iconHeight)
            canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, stroke)
            canvas.drawCircle(ix + icon * 0.72f, iy + iconHeight * 0.34f, iconHeight * 0.11f, stroke)
            iconPath.reset()
            iconPath.moveTo(ix + icon * 0.12f, iy + iconHeight * 0.82f)
            iconPath.lineTo(ix + icon * 0.38f, iy + iconHeight * 0.48f)
            iconPath.lineTo(ix + icon * 0.56f, iy + iconHeight * 0.68f)
            iconPath.lineTo(ix + icon * 0.7f, iy + iconHeight * 0.56f)
            iconPath.lineTo(ix + icon * 0.88f, iy + iconHeight * 0.82f)
            canvas.drawPath(iconPath, stroke)
            if (label.isNotEmpty()) {
                labelPaint.textSize = size
                labelPaint.typeface = paint.typeface
                canvas.drawText(label, ix + icon + size * CHIP_GAP, y.toFloat(), labelPaint)
            }
        }

        private fun chipWidth(paint: Paint): Float {
            val size = paint.textSize
            val base = size * (CHIP_PADDING * 2 + CHIP_ICON)
            return if (label.isEmpty()) base else base + size * CHIP_GAP + paint.measureText(label)
        }
    }

    /** 引用标记（versionCode 805）：不画，但留出一条竖线的位置（竖线由行底纹画）。 */
    private class QuoteMarkSpan(private val width: Int) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = width

        override fun draw(
            canvas: Canvas,
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) = Unit
    }

    /**
     * 悬挂缩进（versionCode 818 引用行、820 列表项）：第一拍不缩（标记自己占位），续拍缩进 [rest] 像素 ——
     * 跟标记后面的正文对齐，引用行也让开竖线。
     *
     * 继承 [MetricAffectingSpan] 是为了挂上 / 摘掉它时排版当场重排：框架只对「影响度量」的 span 重排，
     * [LeadingMarginSpan] 自己不算（816 真机录屏：续拍从左内边距起排，压在竖线上）。
     */
    private class HangingIndentSpan(private val rest: Int) : MetricAffectingSpan(), LeadingMarginSpan {
        override fun getLeadingMargin(first: Boolean): Int = if (first) 0 else rest

        override fun drawLeadingMargin(
            canvas: Canvas,
            paint: Paint,
            x: Int,
            dir: Int,
            top: Int,
            baseline: Int,
            bottom: Int,
            text: CharSequence,
            start: Int,
            end: Int,
            first: Boolean,
            layout: Layout,
        ) = Unit

        override fun updateDrawState(textPaint: TextPaint) = Unit

        override fun updateMeasureState(textPaint: TextPaint) = Unit
    }

    private val Float.dp: Float get() = this * resources.displayMetrics.density

    private companion object {
        /** 实时预览（versionCode 805）：引用标记让出的宽度、引用竖线、分隔线的粗细。 */
        const val QUOTE_MARK_WIDTH_DP = 12f
        const val QUOTE_BAR_INSET_DP = 3f
        const val QUOTE_BAR_WIDTH_DP = 3f
        const val RULE_THICKNESS_DP = 1f

        // 正文字号（sp）与行距倍数在 [EditorTypography]（762 起设置页能改了）。

        /** 行号栏左侧留白（dp）。 */
        const val GUTTER_MARGIN_DP = 8f

        /** 行号与正文之间的间距（dp）。 */
        const val GUTTER_GAP_DP = 8f

        /** 没有行号栏的排版（纯文本 / 实时预览）左右各留的边（dp），versionCode 811。 */
        const val TEXT_EDGE_DP = 16f

        /** 表格（814）：格子的左右 / 上下内边距、边框线宽，都是字号的倍数。 */
        const val TABLE_CELL_PAD_H = 0.4f
        const val TABLE_CELL_PAD_V = 0.28f
        const val TABLE_BORDER = 0.06f

        /** 表格比页宽时，没到头的那一侧渐隐多宽（按字号的比例，839）。 */
        const val TABLE_FADE_EM = 1.1f

        /** 表格底下那条横条的粗细（按字号的比例，839）。 */
        const val TABLE_BAR_EM = 0.1f

        /** 排好的表最多留几张（838）；超过时只清没人用的。 */
        const val TABLE_LAYOUT_CACHE = 6

        /** 图片占位小牌（813）：高度、左右内边距、图标边长、图标与文字的间距、圆角、圆心高过基线多少，都是字号的倍数。 */
        const val CHIP_HEIGHT = 1.3f
        const val CHIP_PADDING = 0.32f
        const val CHIP_ICON = 0.95f
        const val CHIP_GAP = 0.28f
        const val CHIP_RADIUS = 0.28f
        const val CHIP_RISE = 0.34f

        /** 项目符号（812）：让出的宽度、圆点半径、圆心高过基线多少，都是字号的倍数。 */
        const val BULLET_SLOT = 0.5f
        const val BULLET_RADIUS = 0.17f
        const val BULLET_RISE = 0.3f

        /** 缩进参考线的线宽（dp）与上下各让出的距离（dp），versionCode 763。 */
        const val INDENT_GUIDE_STROKE_DP = 1f
        const val INDENT_GUIDE_INSET_DP = 1f

        /**
         * 空白标记（versionCode 832）：点的半径与圆心高过基线多少（字号的倍数）、点最小多大（dp）、
         * 横线的线宽与两头各让出的距离（dp）、快路与排版对账允许的误差（px）。
         */
        const val WHITESPACE_DOT_RADIUS_EM = 0.07f
        const val WHITESPACE_RISE_EM = 0.25f
        const val WHITESPACE_MIN_RADIUS_DP = 0.75f
        const val WHITESPACE_TAB_STROKE_DP = 1f
        const val WHITESPACE_TAB_INSET_DP = 1.5f
        const val WHITESPACE_VERIFY_TOLERANCE_PX = 0.5f

        /**
         * 缩写小牌（versionCode 833）：牌里的字比正文小多少、左右各留多少、牌子从基线上多少画到基线下多少、
         * 圆角多大、牌里的字基线抬高多少（都是字号的倍数）；一段里最多挂多少个。
         */
        const val ABBREV_LABEL_SCALE = 0.7f
        const val ABBREV_PAD = 0.14f
        const val ABBREV_RISE = 0.8f
        const val ABBREV_DESCENT = 0.2f
        const val ABBREV_RADIUS = 0.16f
        const val ABBREV_BASELINE_RISE = 0.05f
        const val ABBREV_MAX_SPANS = 2000

        /** 光标离视口边缘至少这么远（dp），免得贴着边看不清。 */
        const val CARET_MARGIN_DP = 24f

        /** 光标宽度（dp）。 */
        const val CURSOR_WIDTH_DP = 2f

        /** 续拍缩进（versionCode 745）：给开头那枚折行箭头让出的位置。 */
        const val WRAP_INDENT_DP = 14f

        /** 折行箭头与文字之间的缝。 */
        const val WRAP_ARROW_GAP_DP = 2f

        /** 折行箭头的宽 / 高 / 笔画粗细。 */
        const val WRAP_ARROW_WIDTH_DP = 8f
        const val WRAP_ARROW_HEIGHT_DP = 5f
        const val WRAP_ARROW_STROKE_DP = 1f

        /** 换行档的右内边距：给拍尾那枚箭头留的位置（箭头不压到右侧的滚动条滑块）。 */
        const val WRAP_END_RESERVE_DP = 16f

        const val SCROLL_THUMB_WIDTH_DP = 3f
        const val SCROLL_THUMB_MIN_DP = 24f
        const val SCROLL_THUMB_MARGIN_DP = 2f

        /** 两次输入相隔不超过这么久（毫秒）才算「连续」，才并成一条可撤销的编辑。 */
        const val MERGE_WINDOW_MS = 1_000L

        /** 换排版 / 换行后等布局量完再对齐位置，量不出来就隔这么久再试一次（毫秒）。 */
        const val SCROLL_RETRY_DELAY_MS = 120L

        /** 一批最多带这么多行给后台分词（versionCode 780）。 */
        const val HIGHLIGHT_BATCH_LINES = 256

        /** 后台一批最多算这么久（纳秒）；到了就把剩下的留给下一批，顺便让「取消」有机会生效。 */
        const val HIGHLIGHT_BATCH_BUDGET_NANOS = 12_000_000L

        /** 可见行上下各多算这么多行的 token（预取）：滚过去时颜色已经备好。 */
        const val HIGHLIGHT_PREFETCH_LINES = 120

        /** 看门狗多久查一次心跳（毫秒）。 */
        const val HIGHLIGHT_WATCHDOG_MS = 1_000L

        /** 后台多久没有心跳就算卡死（纳秒）：卡住的那条线程停不下来，这一页退回无高亮。 */
        const val HIGHLIGHT_STALL_NANOS = 5_000_000_000L

        /** 写进剪贴板时的标签。 */
        const val CLIP_LABEL = "Branchbase"
    }
}

/**
 * 重摆光标时纵向要用的位置（versionCode 829）：光标所在那一排的中间，换算成输入框自己的坐标。
 *
 * `TextView.getOffsetForPosition(x, y)` 收的是相对输入框的纵坐标：内部先减掉上内边距、加上滚动位置，再去找是哪一排。
 */
internal fun rehitRowY(lineTop: Int, lineBottom: Int, scrollY: Int, paddingTop: Int): Float =
    (lineTop + lineBottom) / 2f - scrollY + paddingTop

/** 重摆光标的落点（versionCode 829）：夹回光标所在的那一排，不许落到别的排上去。 */
internal fun rehitOffset(hit: Int, rowStart: Int, rowEnd: Int): Int = hit.coerceIn(rowStart, rowEnd)
