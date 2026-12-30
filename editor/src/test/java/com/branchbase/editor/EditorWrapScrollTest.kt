package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑动手势归属的钉子（versionCode 748 起）。
 *
 * 747 真机录屏：斜着划的时候内容跟手走了几帧后骤停，而手指还在走 —— 外层的横向滚动容器
 * （`HorizontalScrollView`）只看手指横向漂没漂过触摸容差，漂过了就把手势接走，输入框收到
 * `ACTION_CANCEL`。748 真机：自动换行档已不骤停，不换行档照旧。749 起按「先往哪边挪」定归属。
 * JVM 单测里没有 Android 运行时，按源码钉。
 */
class EditorWrapScrollTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `换行档整段手势都归输入框（起手落在可滑的表里时，横向的那一半归那张表）`() {
        val text = source("BranchbaseEditorView.kt")
        assertTrue(
            "按下时没有按换行档锁定",
            Regex("""MotionEvent\.ACTION_DOWN -> \{[\s\S]{0,500}?verticalLock = wrap && panTable == null""").containsMatchIn(text),
        )
        // 839：只有起手落在「比页宽宽的表」里时才留出横向那一半
        assertTrue(text.contains("panTable = if (wrap) tableScrollAt(ev.x, ev.y) else null"))
    }

    @Test
    fun `不换行档按先往哪边挪定方向`() {
        val text = source("BranchbaseEditorView.kt")
        // 第一次挪过触摸容差时：纵向不小于横向就整段归输入框
        assertTrue(text.contains("if (max(dx, dy) > touchSlop) {") && text.contains("dy >= dx -> verticalLock = true"))
        // 横向为主：起手在可滑的表里就归那张表（839），否则归横向滚动容器自己
        assertTrue(text.contains("panTable != null -> {") && text.contains("if (panning) return true"))
        // 锁定之后框架每次移动来问都答「不拦」
        assertTrue(text.contains("if (verticalLock && ev.actionMasked == MotionEvent.ACTION_MOVE) return false"))
    }

    @Test
    fun `横向只归外层`() {
        val text = source("CodeEditText.kt")
        // 框架的拖动滚动会顺手把输入框横向带着走：处理完按回 0
        assertTrue(text.contains("if (scrollX != 0) scrollTo(0, scrollY)"))
        // 748 在输入框里按换行档拦的做法已并入容器
        assertFalse(text.contains("requestDisallowInterceptTouchEvent"))
    }
}
