package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 诊断日志排版的钉子（versionCode 775，纯 JVM）。
 *
 * 775 的探针要在真机上回答「光标是谁挪的」，靠的就是这几样：调用栈里只留框架与本应用的帧、
 * 触摸行带上输入框对这一下的处理、抬手那一下带上框架公式算出来的落点。排版错了，日志就读不出来。
 */
class EditorProbeFormatTest {

    private fun frame(className: String, method: String, file: String?, line: Int): StackTraceElement =
        StackTraceElement(className, method, file, line)

    @Test
    fun `动作名`() {
        assertEquals("DOWN", EditorProbeFormat.actionName(0))
        assertEquals("UP", EditorProbeFormat.actionName(1))
        assertEquals("MOVE", EditorProbeFormat.actionName(2))
        assertEquals("CANCEL", EditorProbeFormat.actionName(3))
        assertEquals("ACTION_5", EditorProbeFormat.actionName(5))
    }

    @Test
    fun `调用栈只留框架与本应用的帧`() {
        val stack = arrayOf(
            frame("java.lang.Thread", "getStackTrace", "Thread.java", 1),
            frame("android.text.Selection", "setSelection", "Selection.java", 96),
            frame("android.widget.Editor", "onTouchUpEvent", "Editor.java", 2749),
            frame("kotlinx.coroutines.internal.ScopeCoroutine", "afterResume", "ScopeCoroutine.kt", 10),
            frame("com.branchbase.editor.CodeEditText", "onSelectionChanged", "CodeEditText.kt", 99),
            frame("com.oplus.widget.OplusEditText", "onTouchEvent", "OplusEditText.java", 12),
            frame("androidx.compose.ui.platform.AndroidComposeView", "dispatchTouchEvent", "AndroidComposeView.android.kt", 1),
        )
        assertEquals(
            listOf(
                "android.text.Selection.setSelection(Selection.java:96)",
                "android.widget.Editor.onTouchUpEvent(Editor.java:2749)",
                "com.branchbase.editor.CodeEditText.onSelectionChanged(CodeEditText.kt:99)",
                "com.oplus.widget.OplusEditText.onTouchEvent(OplusEditText.java:12)",
            ),
            EditorProbeFormat.frames(stack),
        )
    }

    @Test
    fun `调用栈最多留十四帧，没有源文件名的帧只写行号`() {
        val stack = Array(30) { frame("android.widget.TextView", "m$it", null, it) }
        val frames = EditorProbeFormat.frames(stack)
        assertEquals(14, frames.size)
        assertEquals("android.widget.TextView.m0(0)", frames.first())
        assertEquals("android.widget.TextView.m13(13)", frames.last())
    }

    @Test
    fun `触摸行带上处理方式与抬手落点`() {
        val up = EditorProbeFormat.touchLine(7, 1234, 1, 806f, 1354f, 806f, 1474f, 1200, "up", 100, 100, 2100, 57, 1)
        assertEquals(
            "7\t1234\ttouch\taction=UP\tdecision=up\tx=806.0\ty=1354.0\trawX=806.0\trawY=1474.0" +
                "\tevt=1200\tsel=100:100\tscrollY=2100\ttouchAt=57:1",
            up,
        )
        val move = EditorProbeFormat.touchLine(8, 1250, 2, 800f, 1300f, 800f, 1420f, 1216, "scroll", 100, 100, 2050, -1, -1)
        assertFalse("非抬手事件不带落点", move.contains("touchAt"))
        assertTrue(move.contains("\taction=MOVE\tdecision=scroll\t"))
    }

    @Test
    fun `选区、滚动与预绘制各带调用栈`() {
        val stack = arrayOf(frame("android.text.Selection", "setSelection", "Selection.java", 96))
        val tail = "\t@ android.text.Selection.setSelection(Selection.java:96)"

        val sel = EditorProbeFormat.selectionLines(9, 1300, 100, 100, 200, 200, 57, 1, 2100, stack)
        assertEquals("9\t1300\tsel\tfrom=100:100\tto=200:200\tat=57:1\tscrollY=2100", sel.first())
        assertEquals(tail, sel[1])

        val scroll = EditorProbeFormat.scrollLines(10, 1316, 2100, 2200, stack)
        assertEquals("10\t1316\tscroll\tfrom=2100\tto=2200", scroll.first())
        assertEquals(tail, scroll[1])

        val pre = EditorProbeFormat.preDrawLines(11, 1333, 2200, 2250, 200, 200, false, stack)
        assertEquals("11\t1333\tpreDraw\tscrollY=2200->2250\tsel=200:200", pre.first())
        assertEquals(tail, pre[1])

        // 被输入框跳过的那一步（用户已把内容滚离光标，779）要看得出来
        val skipped = EditorProbeFormat.preDrawLines(12, 1350, 2200, 2200, 0, 0, true, stack)
        assertEquals("12\t1350\tpreDraw\tscrollY=2200->2200\tsel=0:0\tskipped=1", skipped.first())
    }
}
