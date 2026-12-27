package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「滚离光标之后不跟着光标回去」**接线**的钉子（versionCode 779，源码级）。
 *
 * 779 真机（778 的包）：手指拖着滚下去、抬手甩动，甩动停下约半秒后整篇弹回第一行 —— 框架在预绘制里
 * 把视口外的光标滚进视口，而光标一直锁在第一行。闸门就是拦这一下：上锁的拖动之后关掉，
 * 光标或文本一变再打开。
 *
 * 闸门本身是三个基本类型字段（父类构造期间回调就会碰到，引用类型那时还是 null），没有可单测的状态机；
 * 少接一处编译照样过、真机上才看得见，所以按源码钉。
 */
class EditorCaretFollowWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `闸门是基本类型字段，默认开着`() {
        val text = source("CodeEditText.kt")
        listOf(
            "private var caretFollowOpen = true",
            "private var lockedGesture = false",
            "private var restoringLockedSelection = false",
        ).forEach { assertTrue("CodeEditText 缺 $it", text.contains(it)) }
    }

    @Test
    fun `上锁的那一下关闸门`() {
        val text = source("CodeEditText.kt")
        val branch = text.substringAfterLast("is EditorDragGuard.Move.Scroll -> {")
            .substringBefore("private fun startFling")
        val close = branch.indexOf("caretFollowOpen = false")
        val lock = branch.indexOf("lockedGesture = true")
        val scroll = branch.indexOf("scrollTo(0, (scrollY + move.dy.toInt()).coerceIn(0, maxScrollY()))")
        assertTrue("上锁的那一下应关闸门（close=$close）", close >= 0)
        assertTrue("上锁的那一下应记下「拖动上锁中」（lock=$lock）", lock >= 0)
        assertTrue("关闸门必须排在这次自己滚之前（close=$close，scroll=$scroll）", close in 0 until scroll)
    }

    @Test
    fun `预绘制里闸门关着就整步跳过`() {
        val text = source("CodeEditText.kt")
        val body = text.substringAfter("override fun onPreDraw(): Boolean {")
            .substringBefore("override fun onTextChanged")
        listOf(
            "if (!caretFollowOpen && layout != null) {",
            "return true",
            "val result = super.onPreDraw()",
        ).forEach { assertTrue("onPreDraw 缺 $it", body.contains(it)) }
        // 跳过的分支里不能调框架那一步；放行的分支必须调
        val skipped = body.substringAfter("if (!caretFollowOpen && layout != null) {").substringBefore("return true")
        assertTrue("跳过时不应调框架的预绘制", !skipped.contains("super.onPreDraw()"))
        assertTrue("放行时必须调框架的预绘制", body.substringAfter("return true").contains("super.onPreDraw()"))
    }

    @Test
    fun `布局里框架补的那一下按回原位`() {
        val text = source("CodeEditText.kt")
        val body = text.substringAfter("override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {")
            .substringBefore("// 只通知重画行号栏")
        listOf(
            "val beforeX = scrollX",
            "val beforeY = scrollY",
            "super.onLayout(changed, left, top, right, bottom)",
            "if (!caretFollowOpen && (scrollX != beforeX || scrollY != beforeY)) scrollTo(beforeX, beforeY)",
        ).forEach { assertTrue("onLayout 缺 $it", body.contains(it)) }
        val framework = body.indexOf("super.onLayout(")
        val restore = body.indexOf("scrollTo(beforeX, beforeY)")
        assertTrue("按回原位必须排在框架布局之后（framework=$framework，restore=$restore）", framework in 0 until restore)
    }

    @Test
    fun `光标或文本一变就重新开闸门`() {
        val text = source("CodeEditText.kt")
        val selection = text.substringAfter("override fun onSelectionChanged(selStart: Int, selEnd: Int) {")
            .substringBefore("override fun onPreDraw")
        assertTrue(
            "选区变化应开闸门，但上锁拖动期间框架自己挪的光标、抬手摆回的那一下不算",
            selection.contains("if (!lockedGesture && !restoringLockedSelection) caretFollowOpen = true"),
        )
        val changed = text.substringAfter("override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {")
            .substringBefore("override fun onLayout")
        assertTrue("文本变化应开闸门", changed.contains("caretFollowOpen = true"))
    }

    @Test
    fun `抬手摆回光标不算光标动了`() {
        val text = source("CodeEditText.kt")
        val branch = text.substringAfterLast("MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {")
        val finish = branch.indexOf("val finish = dragGuard.onFinish(selectionStart, selectionEnd)")
        val unlock = branch.indexOf("lockedGesture = false")
        val mark = branch.indexOf("restoringLockedSelection = true")
        val restore = branch.indexOf("setSelection(finish.restoreStart, finish.restoreEnd)")
        val unmark = branch.indexOf("restoringLockedSelection = false")
        assertTrue("抬手 / 取消那一支里应问光标锁要不要摆回（finish=$finish）", finish >= 0)
        assertTrue("手势结束应清掉「拖动上锁中」（unlock=$unlock）", unlock > finish)
        assertTrue("摆回之前先标记（mark=$mark，restore=$restore）", mark in finish until restore)
        assertTrue("摆回之后必须清掉标记（restore=$restore，unmark=$unmark）", unmark > restore)
    }

    @Test
    fun `探针记下被跳过的预绘制与任何时刻的光标跟随滚动`() {
        val probe = source("EditorProbe.kt")
        assertTrue(
            "预绘制钩子应带「是否被跳过」",
            probe.contains("scrollYAfter: Int,\n        skipped: Boolean,"),
        )
        assertTrue(
            "排版里应写出跳过标记",
            probe.contains("if (skipped) \"\\tskipped=1\" else \"\""),
        )
        val debug = File("src/debug/java/com/branchbase/editor/DebugEditorProbe.kt")
        assertTrue("调试源集里应有 ${debug.name}", debug.exists())
        val text = debug.readText()
        listOf(
            "it.className == \"android.widget.TextView\" && it.methodName == \"bringPointIntoView\"",
            "if (!caretFollow && !inWindow()) return",
        ).forEach { assertTrue("DebugEditorProbe 缺 $it", text.contains(it)) }
    }
}
