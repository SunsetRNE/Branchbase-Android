package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「外层画的东西不许出界」的钉子（versionCode 776，源码级）。
 *
 * 775 的真机录屏：光标行滚出视口上方时，整条黄条画到了副栏、工具顶栏、状态栏上；第一排滚掉一半时
 * 行号与折行箭头压在副栏那一排。原因是托管方（Compose 的 `AndroidView`）不按视图边界裁剪，而外层
 * 自己的绘制按「排版坐标 − scrollY」算、没夹紧。JVM 单测里没有 View，按源码钉住「裁」这一步。
 */
class EditorDrawClipWiringTest {

    private fun view(): String {
        val file = File("src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `整层绘制裁在本视图边界里`() {
        val text = view()
        assertTrue("BranchbaseEditorView 应覆写 draw", text.contains("override fun draw(canvas: Canvas) {"))
        val body = text.substringAfter("override fun draw(canvas: Canvas) {")
            .substringBefore("override fun onDraw(canvas: Canvas) {")
        assertTrue("draw 里应先记下画布状态", body.contains("val save = canvas.save()"))
        assertTrue("draw 里应裁到本视图边界", body.contains("canvas.clipRect(0, 0, width, height)"))
        assertTrue("draw 里应照常交给父类画", body.contains("super.draw(canvas)"))
        assertTrue("draw 里应把画布恢复原样", body.contains("canvas.restoreToCount(save)"))
        val clip = body.indexOf("canvas.clipRect(0, 0, width, height)")
        val draw = body.indexOf("super.draw(canvas)")
        val restore = body.indexOf("canvas.restoreToCount(save)")
        assertTrue("裁必须排在父类绘制之前（clip=$clip，draw=$draw）", clip in 0 until draw)
        assertTrue("恢复必须排在父类绘制之后（draw=$draw，restore=$restore）", restore > draw)
    }

    @Test
    fun `会越界的四样东西都走这一层绘制`() {
        val text = view()
        listOf(
            // 当前行黄条
            "drawCurrentLine(canvas, layout, text)",
            // 缩进参考线
            "drawIndentGuides(canvas, layout, text)",
            // 行号
            "canvas.drawText((line + 1).toString(), right, (layout.getLineBaseline(row) - scrollY).toFloat(), gutterPaint)",
            // 折行箭头
            "drawWrapArrows(canvas)",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", text.contains(it)) }
    }
}
