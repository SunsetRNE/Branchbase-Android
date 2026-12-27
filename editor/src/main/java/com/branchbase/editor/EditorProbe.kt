package com.branchbase.editor

import android.content.Context
import java.util.Locale

/**
 * 触摸 / 选区诊断的钩子（versionCode 775）。
 *
 * 774 的光标锁在真机上没守住：手指抬起的那一下光标还是会被改掉（录屏里 7 次拖动有 4 次），
 * 而按 AOSP 源码推不出是谁改的。框架抬手那条路（`Editor.onTouchUpEvent`）已经被上锁时的
 * `cancelLongPress()` 关掉，剩下能改选区的只有厂商框架或输入法。所以真机取证优先：每一次触摸、
 * 每一次选区变化（带调用栈）、抬手后一小段时间里的每一次滚动与预绘制（带调用栈）都落到文件里。
 *
 * 正式包里这个钩子恒为空操作：实现类 `DebugEditorProbe` 只在调试源集里，这里按类名反射取
 * （与壳里 `DebugOnlyEditorSection` 同一套做法），取不到就是 null，调用点全部短路。
 */
internal interface EditorProbe {

    /** 输入框第一次被按下时挂上：记下几何信息并开始落盘。重复调用无事。 */
    fun attach(context: Context, width: Int, height: Int, paddingLeft: Int, paddingTop: Int)

    /**
     * 一次触摸事件。
     *
     * [decision] 是输入框对这一下的处理：`down` / `forward` / `scroll-first` / `scroll` /
     * `forward-untracked` / `up` / `cancel`。[touchLine] / [touchColumn] 是抬手那一下按框架公式
     * `getOffsetForPosition(x, y)` 算出来的落点（其余事件是 -1）。
     */
    fun touch(
        action: Int,
        x: Float,
        y: Float,
        rawX: Float,
        rawY: Float,
        eventTime: Long,
        decision: String,
        selStart: Int,
        selEnd: Int,
        scrollY: Int,
        touchLine: Int,
        touchColumn: Int,
    )

    /** 选区变了；[stack] 是此刻的调用栈，[line] / [column] 是新光标的行列（都从 1 起）。 */
    fun selection(
        selStart: Int,
        selEnd: Int,
        line: Int,
        column: Int,
        scrollY: Int,
        stack: Array<StackTraceElement>,
    )

    /** 滚动位置变了；[stack] 是此刻的调用栈。 */
    fun scrolled(scrollY: Int, oldScrollY: Int, stack: Array<StackTraceElement>)

    /**
     * 一次预绘制：框架在这里把视口外的光标滚进来。
     * [scrollYBefore] / [scrollYAfter] 是框架那一步前后的滚动位置，[stack] 是此刻的调用栈。
     * [skipped] = 这一步被输入框跳过了（用户已把内容滚离光标，779）。
     */
    fun preDraw(
        scrollYBefore: Int,
        selStart: Int,
        selEnd: Int,
        scrollYAfter: Int,
        skipped: Boolean,
        stack: Array<StackTraceElement>,
    )
}

/** 诊断钩子的入口：调试包里有实现，正式包里恒为 null。 */
internal object EditorProbes {

    private const val IMPLEMENTATION = "com.branchbase.editor.DebugEditorProbe"

    /** 第一次读到时解析一次，之后只是读字段。类不存在（正式包）或反射被拦都只是 null。 */
    val active: EditorProbe? by lazy {
        runCatching {
            Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance() as EditorProbe
        }.getOrNull()
    }
}

/**
 * 诊断日志的排版（纯函数，JVM 单测直接钉）。
 *
 * 一条记录占一行：序号、开机毫秒、种类，字段用制表符隔开、写成 `key=value`；调用栈每帧另起一行，
 * 以制表符加 `@ ` 开头。只留框架文本 / 视图 / 输入法、厂商框架同层包名与本应用的帧，其余（线程、
 * 协程、Compose）丢掉。
 */
internal object EditorProbeFormat {

    private val KEEP = listOf(
        "android.text.",
        "android.widget.",
        "android.view.",
        "com.android.",
        "com.branchbase.",
        "com.oplus.",
        "com.coloros.",
        "com.heytap.",
        "com.oneplus.",
    )

    private const val MAX_FRAMES = 14

    fun actionName(action: Int): String = when (action) {
        0 -> "DOWN"
        1 -> "UP"
        2 -> "MOVE"
        3 -> "CANCEL"
        else -> "ACTION_$action"
    }

    /** 调用栈里值得记的那几帧，最多 [MAX_FRAMES] 帧。 */
    fun frames(stack: Array<StackTraceElement>): List<String> =
        stack.asSequence()
            .filter { frame -> KEEP.any { frame.className.startsWith(it) } }
            .take(MAX_FRAMES)
            .map { frame ->
                val where = frame.fileName?.let { "$it:${frame.lineNumber}" } ?: "${frame.lineNumber}"
                "${frame.className}.${frame.methodName}($where)"
            }
            .toList()

    fun touchLine(
        seq: Int,
        uptimeMs: Long,
        action: Int,
        x: Float,
        y: Float,
        rawX: Float,
        rawY: Float,
        eventTime: Long,
        decision: String,
        selStart: Int,
        selEnd: Int,
        scrollY: Int,
        touchLine: Int,
        touchColumn: Int,
    ): String = buildString {
        append(seq).append('\t').append(uptimeMs).append("\ttouch")
        append("\taction=").append(actionName(action))
        append("\tdecision=").append(decision)
        append("\tx=").append(px(x)).append("\ty=").append(px(y))
        append("\trawX=").append(px(rawX)).append("\trawY=").append(px(rawY))
        append("\tevt=").append(eventTime)
        append("\tsel=").append(selStart).append(':').append(selEnd)
        append("\tscrollY=").append(scrollY)
        if (touchLine >= 0) append("\ttouchAt=").append(touchLine).append(':').append(touchColumn)
    }

    fun selectionLines(
        seq: Int,
        uptimeMs: Long,
        fromStart: Int,
        fromEnd: Int,
        toStart: Int,
        toEnd: Int,
        line: Int,
        column: Int,
        scrollY: Int,
        stack: Array<StackTraceElement>,
    ): List<String> = withStack(
        "$seq\t$uptimeMs\tsel\tfrom=$fromStart:$fromEnd\tto=$toStart:$toEnd\tat=$line:$column\tscrollY=$scrollY",
        stack,
    )

    fun scrollLines(
        seq: Int,
        uptimeMs: Long,
        from: Int,
        to: Int,
        stack: Array<StackTraceElement>,
    ): List<String> = withStack("$seq\t$uptimeMs\tscroll\tfrom=$from\tto=$to", stack)

    fun preDrawLines(
        seq: Int,
        uptimeMs: Long,
        before: Int,
        after: Int,
        selStart: Int,
        selEnd: Int,
        skipped: Boolean,
        stack: Array<StackTraceElement>,
    ): List<String> = withStack(
        "$seq\t$uptimeMs\tpreDraw\tscrollY=$before->$after\tsel=$selStart:$selEnd" +
            if (skipped) "\tskipped=1" else "",
        stack,
    )

    private fun withStack(first: String, stack: Array<StackTraceElement>): List<String> =
        listOf(first) + frames(stack).map { "\t@ $it" }

    private fun px(value: Float): String = String.format(Locale.US, "%.1f", value)
}
