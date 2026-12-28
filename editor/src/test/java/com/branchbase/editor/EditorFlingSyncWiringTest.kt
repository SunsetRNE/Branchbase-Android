package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「黄条与行号和正文同一帧」的钉子（versionCode 778，源码级）。
 *
 * 甩动由输入框的 `OverScroller` 推进，而 `computeScroll()` 是在父层画完自己之后、画孩子的时候才被调到的：
 * 外层 `onDraw` 先读 `editText.scrollY`，读到的是上一帧的位置，于是甩动时黄条与行号比正文晚一帧
 * （774 真机录屏：差 2–6 排）。修法是外层读之前先让输入框推一步。
 */
class EditorFlingSyncWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `外层读滚动位置之前先推进输入框的甩动`() {
        val text = source("BranchbaseEditorView.kt")
        val body = text.substringAfter("override fun onDraw(canvas: Canvas) {")
            .substringBefore("override fun dispatchDraw(canvas: Canvas) {")
        val advance = body.indexOf("editText.computeScroll()")
        val firstRead = body.indexOf("editText.scrollY")
        assertTrue("onDraw 里应先推进输入框的甩动", advance >= 0)
        assertTrue("推进必须排在第一次读 scrollY 之前（advance=$advance，read=$firstRead）", advance < firstRead)
        // 读 scrollY 的三样都在这一次 onDraw 里
        listOf(
            "drawCurrentLine(canvas, layout, text)",
            "drawIndentGuides(canvas, layout, text)",
            "val scrollY = editText.scrollY",
        ).forEach { assertTrue("onDraw 里应有 $it", body.contains(it)) }
    }

    @Test
    fun `输入框的甩动只在 computeScroll 里按时间推进`() {
        val text = source("CodeEditText.kt")
        val body = text.substringAfter("override fun computeScroll() {").substringBefore("fun stopFling()")
        assertTrue("甩动位置由滚动条按时间算", body.contains("flingScroller.computeScrollOffset()"))
        assertTrue(
            "算出来才滚（817 起带上甩动期间攒下的滚动补偿）",
            body.contains("scrollTo(scrollX, (flingScroller.currY + flingShift).coerceIn(0, maxScrollY()))"),
        )
    }
}
