package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 符号栏**接线**的钉子（versionCode 734，743 补了标签栏那条）：键位、几何与手势各有单测直接钉，
 * 这里钉它们与编辑器、句柄、组件之间那几处「忘了接也照样编译」的环节。
 */
class SymbolBarWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    private fun view() = source("BranchbaseEditorView.kt")

    @Test
    fun `视图按纯函数的结果改文本`() {
        val view = view()
        listOf(
            "SymbolKeys.apply(key, editable.toString(), editText.selectionStart, editText.selectionEnd)",
            // 输入法合成中（拼音没上屏）先摘合成标记，否则攒着的那串改动一直归并不进撤销栈
            "BaseInputConnection.removeComposingSpans(editable)",
            "programmaticEditPending = true",
            // 只读态（预览中）什么都不做
            "if (appliedReadOnly != false) return",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
    }

    @Test
    fun `符号键不与前后的输入并成一条`() {
        assertTrue(
            "程序化编辑不算「打字」：后面的输入不能并进它这一条",
            view().contains(
                "typing = !programmaticEditPending && EditorHistory.isTyping(change.removed, change.inserted)",
            ),
        )
    }

    @Test
    fun `句柄把符号键露给页面`() {
        val controller = source("EditorController.kt")
        assertTrue(controller.contains("fun insertSymbol(key: SymbolKey)"))
        assertTrue(controller.contains("view?.insertSymbol(key)"))
    }

    @Test
    fun `栏的触摸全部由本层拦下并交给手势状态机`() {
        val bar = source("SymbolBarView.kt")
        listOf(
            "override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true",
            "gesture.down(key, event.x, event.rawY, currentHeight)",
            "gesture.move(event.x, event.rawY)",
            // 点按才插入字符
            // 837：键位可由用户改，布局在手指按着的时候换过就对不上，这时不插
            "is SymbolBarGesture.Release.Tap -> if (release.keyIndex in keys.indices) onKey?.invoke(keys[release.keyIndex])",
            // 拖动只决定栏停在哪一档
            "is SymbolBarGesture.Release.DragEnd -> animateTo(release.height)",
            // 按下高亮画在子视图上
            "keyViews[pressed].isPressed = true",
        ).forEach { assertTrue("SymbolBarView 缺 $it", bar.contains(it)) }
    }

    @Test
    fun `标签名字居中且收起态不画到栏外`() {
        val bar = source("SymbolBarView.kt")
        listOf(
            // 子视图只画在栏里：收起态标签栏整条在栏的上沿之外，不裁的话「默认」会压到编辑器上（743）
            "override fun dispatchDraw(canvas: Canvas)",
            "canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())",
            // 名字居中（2026-12-25 裁决），指示条跟着名字走
            // 837：居中的是整排标签（原来只有一个名字）
            "val tabLeft = max(TAB_PADDING_DP.dp, (width - tabsWidth) / 2)",
            "canvas.drawRect(tabView.left.toFloat(), stackTop - INDICATOR_HEIGHT_DP.dp, tabView.right.toFloat(), stackTop, indicatorPaint)",
        ).forEach { assertTrue("SymbolBarView 缺 $it", bar.contains(it)) }
    }

    @Test
    fun `栏不抢输入焦点`() {
        val bar = source("SymbolBarView.kt")
        assertTrue(bar.contains("isFocusable = false"))
        assertTrue(bar.contains("isFocusableInTouchMode = false"))
    }

    @Test
    fun `组件经句柄插入并按状态定高`() {
        val composable = source("BranchbaseSymbolBar.kt")
        listOf(
            "controller.insertSymbol(it)",
            "modifier.height(state.heightDp.dp.coerceAtMost(maxHeight))",
            "view.release()",
        ).forEach { assertTrue("BranchbaseSymbolBar 缺 $it", composable.contains(it)) }
    }

    @Test
    fun `多标签页与键位跟着布局重建`() {
        val bar = source("SymbolBarView.kt")
        listOf(
            // 布局或当前页变了：标签视图与键视图重建，键按该页的排数排
            "var layout: SymbolBarLayout = SymbolBarLayout.default(\"\")",
            "private fun rebuild()",
            "rows = SymbolBarGeometry.rowSizes(keys.size)",
            "val key = geometry.keyAt(event.x, event.y, width, currentHeight, rows)",
            // 按在标签上没拖就抬手：切到那一页
            "pressedTab = if (key < 0) tabIndexAt(event.x, event.y) else -1",
            "SymbolBarGesture.Release.Nothing -> if (tappedTab >= 0) onTab?.invoke(tappedTab)",
            // 指示条只画在当前页的名字下面
            "val tabView = tabViews.getOrNull(activeTab) ?: return",
        ).forEach { assertTrue("SymbolBarView 缺 $it", bar.contains(it)) }
        val composable = source("BranchbaseSymbolBar.kt")
        listOf(
            "layout: SymbolBarLayout,",
            "activeTab: Int,",
            "onTabChange: (Int) -> Unit,",
            "view.layout = layout",
            "view.activeTab = activeTab",
            "view.onTab = { tabCallback.value(it) }",
        ).forEach { assertTrue("BranchbaseSymbolBar 缺 $it", composable.contains(it)) }
    }
}
