package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「滑动时整篇上下跳」的接线钉子（versionCode 817，源码级）。
 *
 * 根因：高亮窗口的上边界按像素算，而摘掉上方行的样式会让那些行变高，同一批行下一次滚动事件又落回窗口里
 * 被重新挂上 —— 来回翻转。修法两件事：窗口按逻辑行算；视口上方的高度变了就把滚动位置挪同样的像素。
 * 这两件事少接一处都不报错，只有真机滑动时肉眼能看出来，所以按源码钉。
 */
class EditorScrollWindowWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `窗口边界按逻辑行算，不再按像素`() {
        val view = source("BranchbaseEditorView.kt")
        val update = view.substringAfter("private fun applyHighlightSpans(session: EditorHighlightSession) {")
            .substringBefore("private fun anchorTop(")
        assertTrue("窗口来自视口顶上 / 底上的逻辑行", update.contains("EditorHighlightNear.near(session.lineAt(anchor), session.lineAt(bottom))"))
        assertFalse("上边界不能再按「滚动位置减半屏」量像素", update.contains("scrollY - pad"))
        assertFalse("下边界不能再按「视口底加半屏」量像素", update.contains("scrollY + viewport + pad"))
    }

    @Test
    fun `视口上方的高度变了，滚动位置跟着挪同样的像素`() {
        val view = source("BranchbaseEditorView.kt")
        val apply = view.substringAfter("private fun applyHighlightWindow(").substringBefore("实时预览：表格（versionCode 814）")
        assertTrue("挂 / 摘之前先量视口顶上那一排的位置", apply.contains("val topBefore = editText.layout?.let { anchorTop(it, anchor) }"))
        assertTrue("摘 / 挂完再量一次，差多少挪多少", apply.contains("editText.shiftScrollBy(topAfter - topBefore)"))
        assertTrue(
            "中途 return（这一段一行都没算好）时上面那些行也已经摘过了，补偿不能漏",
            apply.contains("} finally {") && apply.indexOf("} finally {") > apply.indexOf("val ready = window.ready ?: return"),
        )
        assertTrue(
            "当场量不到、要等布局那一趟的记下来，下一趟开头补",
            view.contains("private fun settlePendingScrollShift(length: Int)") && view.contains("pendingAnchorOffset = anchor"),
        )
    }

    @Test
    fun `补偿滚动位置触发的回调不重算窗口`() {
        val view = source("BranchbaseEditorView.kt")
        assertTrue(
            "正在算的时候再来一次就直接返回",
            Regex("""private fun updateHighlightSpans\(\) \{[\s\S]{0,400}?if \(updatingHighlightSpans\) return""").containsMatchIn(view),
        )
        assertTrue(
            "离开时一定放开",
            Regex("""try \{\s*applyHighlightSpans\(session\)\s*\} finally \{\s*updatingHighlightSpans = false""").containsMatchIn(view),
        )
    }

    @Test
    fun `甩动中补偿攒进甩动里，不被下一帧盖回去`() {
        val edit = source("CodeEditText.kt")
        assertTrue("有补偿入口", edit.contains("fun shiftScrollBy(dy: Int) {"))
        assertTrue("没在甩就直接滚", edit.contains("if (flingScroller.isFinished) {\n            scrollTo(scrollX, target)"))
        assertTrue("在甩就攒起来", edit.contains("flingShift += target - scrollY"))
        assertTrue("甩动的每一帧都带上", edit.contains("scrollTo(scrollX, (flingScroller.currY + flingShift).coerceIn(0, maxScrollY()))"))
        assertTrue("新起一次甩动时清零", edit.contains("flingShift = 0\n        flingScroller.fling("))
        assertTrue("停掉甩动时清零", edit.contains("fun stopFling() {\n        flingScroller.forceFinished(true)\n        flingShift = 0"))
    }
}
