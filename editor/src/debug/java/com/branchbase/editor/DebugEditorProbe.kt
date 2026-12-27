package com.branchbase.editor

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import java.io.File
import java.io.FileWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 调试包里的触摸 / 选区诊断（versionCode 775）。
 *
 * 落到 `<外部 files 目录>/editor-probe/touch.log`（外部目录不可用时落到应用私有目录）：
 * 每次触摸一行；每次选区变化一行并带调用栈；抬手后 [WINDOW_MS] 毫秒内的每次滚动、每次预绘制
 * 各一行并带调用栈（甩动惯性与框架「把光标滚进视口」都发生在这段时间里）；框架「把光标滚进视口」
 * 造成的滚动不管什么时候都记（779：真机上它发生在甩动停下约半秒之后，落在窗口外面）。
 *
 * 写盘排在一条后台线程上，主线程只把排好版的行塞进队列：诊断不能反过来把拖动卡顿掉。
 * 旧日志超过 [MAX_BYTES] 就清掉重写；写满 [MAX_LINES] 行后不再写。
 */
internal class DebugEditorProbe : EditorProbe {

    private val queue = LinkedBlockingQueue<String>()
    private val seq = AtomicInteger(0)

    @Volatile private var writer: FileWriter? = null

    /** 抬手之后这段时间里的滚动与预绘制才记（带调用栈），其余时候只记触摸与选区。 */
    @Volatile private var windowEnd = 0L
    private var windowLeft = 0
    private var lastStart = -1
    private var lastEnd = -1

    override fun attach(context: Context, width: Int, height: Int, paddingLeft: Int, paddingTop: Int) {
        if (writer != null) return
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "editor-probe")
        runCatching {
            dir.mkdirs()
            val file = File(dir, "touch.log")
            if (file.length() > MAX_BYTES) file.delete()
            val out = FileWriter(file, true)
            // 每个进程写一行抬头：同一次打开编辑器里的记录都排在它后面
            out.write(
                "# editor-probe $VERSION pkg=${context.packageName} sdk=${Build.VERSION.SDK_INT}" +
                    " uptime=${SystemClock.uptimeMillis()}" +
                    " w=$width h=$height padLeft=$paddingLeft padTop=$paddingTop\n",
            )
            out.flush()
            writer = out
            Thread({ drain(out) }, "editor-probe").apply {
                isDaemon = true
                start()
            }
        }
    }

    override fun touch(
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
    ) {
        if (writer == null) return
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            windowEnd = now + WINDOW_MS
            windowLeft = WINDOW_LINES
        }
        offer(
            EditorProbeFormat.touchLine(
                seq.incrementAndGet(), now, action, x, y, rawX, rawY, eventTime,
                decision, selStart, selEnd, scrollY, touchLine, touchColumn,
            ),
        )
    }

    override fun selection(
        selStart: Int,
        selEnd: Int,
        line: Int,
        column: Int,
        scrollY: Int,
        stack: Array<StackTraceElement>,
    ) {
        if (writer == null) return
        val fromStart = lastStart
        val fromEnd = lastEnd
        lastStart = selStart
        lastEnd = selEnd
        offerAll(
            EditorProbeFormat.selectionLines(
                seq.incrementAndGet(), SystemClock.uptimeMillis(),
                fromStart, fromEnd, selStart, selEnd, line, column, scrollY, stack,
            ),
        )
    }

    override fun scrolled(scrollY: Int, oldScrollY: Int, stack: Array<StackTraceElement>) {
        // 框架「把光标滚进视口」的那几下不管什么时候都记：上锁的拖动之后不该再出现（779）
        val caretFollow = stack.any { it.className == "android.widget.TextView" && it.methodName == "bringPointIntoView" }
        if (!caretFollow && !inWindow()) return
        offerAll(EditorProbeFormat.scrollLines(seq.incrementAndGet(), SystemClock.uptimeMillis(), oldScrollY, scrollY, stack))
    }

    override fun preDraw(
        scrollYBefore: Int,
        selStart: Int,
        selEnd: Int,
        scrollYAfter: Int,
        skipped: Boolean,
        stack: Array<StackTraceElement>,
    ) {
        if (!inWindow()) return
        offerAll(
            EditorProbeFormat.preDrawLines(
                seq.incrementAndGet(), SystemClock.uptimeMillis(),
                scrollYBefore, scrollYAfter, selStart, selEnd, skipped, stack,
            ),
        )
    }

    /** 在抬手后的窗口里且还有名额：记一条，返回 true。 */
    private fun inWindow(): Boolean {
        if (writer == null) return false
        if (SystemClock.uptimeMillis() > windowEnd || windowLeft <= 0) return false
        windowLeft--
        return true
    }

    private fun offer(line: String) {
        if (seq.get() > MAX_LINES) return
        queue.offer(line)
    }

    private fun offerAll(lines: List<String>) = lines.forEach(::offer)

    private fun drain(out: FileWriter) {
        try {
            while (true) {
                val first = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                out.write(first)
                out.write("\n")
                while (true) {
                    val next = queue.poll() ?: break
                    out.write(next)
                    out.write("\n")
                }
                out.flush()
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
            // 写不下去就算了：诊断不能把编辑器带崩
        }
    }

    private companion object {
        /** 抬头里的版本号：日志排版或口径变了就加一。 */
        const val VERSION = 779
        const val WINDOW_MS = 600L
        const val WINDOW_LINES = 80
        const val MAX_BYTES = 1L shl 20
        const val MAX_LINES = 20000
    }
}
