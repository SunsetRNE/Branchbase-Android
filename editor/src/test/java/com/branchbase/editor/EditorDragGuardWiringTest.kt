package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖动光标锁**接线**的钉子（versionCode 774 起）：状态机由 `EditorDragGuardTest` 钉，
 * 这里钉输入框触摸处理里那几处「忘了接也照样编译」的环节。
 *
 * 少接一处，真机上就是「拖着滚、光标还是跟着跑」—— 编译不报、JVM 单测里没有 View，
 * 只有真机肉眼能看出来，所以按源码钉。
 */
class EditorDragGuardWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `按下与挪动都问过光标锁，上锁后自己滚`() {
        val text = source("CodeEditText.kt")
        listOf(
            // 容差取框架同一把尺子
            "private val dragGuard = EditorDragGuard(ViewConfiguration.get(context).scaledTouchSlop.toFloat())",
            // 按下：记起点与当时的光标
            "dragGuard.onDown(event.x, event.y, selectionStart, selectionEnd)",
            // 挪动：手指 / Shift / 此刻的选区都要报给状态机
            "dragGuard.onMove(",
            "isFinger(event),",
            "(event.metaState and KeyEvent.META_SHIFT_ON) != 0,",
            // 没上锁照常交给框架；上锁的那一下先取消长按（之后的挪动框架收不到了）
            "is EditorDragGuard.Move.Forward -> super.onTouchEvent(event)",
            "if (move.first) {",
            "cancelLongPress()",
            // 自己滚：只动纵向，夹在可滚范围内
            "scrollTo(0, (scrollY + move.dy.toInt()).coerceIn(0, maxScrollY()))",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }

    @Test
    fun `抬手与取消时先让框架收尾再把光标摆回去`() {
        val text = source("CodeEditText.kt")
        listOf(
            "val finish = dragGuard.onFinish(selectionStart, selectionEnd)",
            "if (finish.restoreStart >= 0) {",
            "setSelection(finish.restoreStart, finish.restoreEnd)",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
        // 抬手 / 取消那一支里，框架收尾必须排在摆回前面：排在后面的话，框架在抬手那一下里挪的光标会把摆回盖掉
        val branch = text.substringAfterLast("MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {")
        val framework = branch.indexOf("super.onTouchEvent(event)")
        val restore = branch.indexOf("dragGuard.onFinish(")
        assertTrue("抬手 / 取消那一支里应先调框架收尾", framework >= 0)
        assertTrue("抬手 / 取消那一支里应再问光标锁要不要摆回", restore >= 0)
        assertTrue("摆回必须排在框架收尾之后（framework=$framework，restore=$restore）", framework < restore)
    }

    @Test
    fun `上锁的拖动抬手时不让框架挪光标`() {
        val text = source("CodeEditText.kt")
        listOf(
            "setMovementMethod(DragAwareMovementMethod())",
            "suppressFrameworkCaretMove = dragGuard.isLocked",
            "suppressFrameworkCaretMove = false",
            "private class DragAwareMovementMethod : ArrowKeyMovementMethod()",
            "override fun onTouchEvent(widget: TextView, buffer: Spannable, event: MotionEvent): Boolean",
            "(widget as? CodeEditText)?.suppressFrameworkCaretMove != true",
            "cancel.action = MotionEvent.ACTION_CANCEL",
            "super.onTouchEvent(widget, buffer, cancel)",
            "cancel.recycle()",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
        // 抬手 / 取消那一支里：上锁的拖动先置真，再交给框架收尾，最后复位
        val branch = text.substringAfterLast("MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {")
        val set = branch.indexOf("suppressFrameworkCaretMove = dragGuard.isLocked")
        val framework = branch.indexOf("super.onTouchEvent(event)")
        val reset = branch.indexOf("suppressFrameworkCaretMove = false")
        assertTrue("上锁的拖动应在框架收尾之前置真（set=$set，framework=$framework）", set in 0 until framework)
        assertTrue("框架收尾之后必须复位（framework=$framework，reset=$reset）", reset > framework)
    }

    @Test
    fun `诊断钩子接在触摸、选区、滚动与预绘制上`() {
        val edit = source("CodeEditText.kt")
        listOf(
            "EditorProbes.active?.scrolled(",
            "probe.selection(",
            "probe.preDraw(",
            "probe?.attach(context, width, height, paddingLeft, paddingTop)",
            "probe.touch(",
            "EditorProbes.active?.touch(",
            // 抬手那一下把框架公式算出来的落点也记上：与实际落点对不对得上，一眼可见
            "lineAndColumnAt(getOffsetForPosition(event.x, event.y))",
        ).forEach { assertTrue("CodeEditText 缺 $it", edit.contains(it)) }

        val probe = source("EditorProbe.kt")
        listOf(
            "private const val IMPLEMENTATION = \"com.branchbase.editor.DebugEditorProbe\"",
            "Class.forName(IMPLEMENTATION)",
        ).forEach { assertTrue("EditorProbe.kt 缺 $it", probe.contains(it)) }
        assertFalse("主源集里不应有探针的实现（它只在调试源集）", probe.contains("class DebugEditorProbe : EditorProbe"))

        val debug = File("src/debug/java/com/branchbase/editor/DebugEditorProbe.kt")
        assertTrue("调试源集里应有 ${debug.name}", debug.exists())
        assertTrue("调试源集里应是那个实现类", debug.readText().contains("internal class DebugEditorProbe : EditorProbe"))
    }

    @Test
    fun `鼠标与触控笔不上锁`() {
        val text = source("CodeEditText.kt")
        listOf(
            "MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_UNKNOWN -> true",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }
}
