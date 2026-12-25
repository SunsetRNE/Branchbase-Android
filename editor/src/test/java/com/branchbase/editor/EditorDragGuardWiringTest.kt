package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖动光标锁**接线**的钉子（versionCode 774）：状态机由 `EditorDragGuardTest` 钉，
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
            // 没上锁照常交给框架；上锁的那一下先取消长按（顺带让抬手不再挪光标）
            "is EditorDragGuard.Move.Forward -> super.onTouchEvent(event)",
            "if (move.first) cancelLongPress()",
            // 自己滚：只动纵向，夹在可滚范围内
            "scrollTo(0, (scrollY + move.dy.toInt()).coerceIn(0, maxScrollY()))",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }

    @Test
    fun `抬手与取消时光标被带跑了就摆回去`() {
        val text = source("CodeEditText.kt")
        listOf(
            "val finish = dragGuard.onFinish(selectionStart, selectionEnd)",
            "if (finish.restoreStart >= 0) setSelection(finish.restoreStart, finish.restoreEnd)",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }

    @Test
    fun `鼠标与触控笔不上锁`() {
        val text = source("CodeEditText.kt")
        listOf(
            "MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_UNKNOWN -> true",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }
}
