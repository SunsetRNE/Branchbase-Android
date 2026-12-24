package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 查找**接线**的钉子（versionCode 753）：算法由 `EditorSearchTest` 钉，
 * 这里钉它与编辑器、句柄之间那几处「忘了接也照样编译」的环节。
 *
 * 少接一处，真机上就是「搜到了不高亮」「高亮铺满整篇卡死」「下一个跳到同一处」——
 * 编译不报、JVM 单测里没有 View，只有真机肉眼能看出来，所以按源码钉。
 */
class EditorSearchWiringTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `命中底色只挂可见行附近，滚动与换配色时跟着走`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            // 可见范围还在已挂的范围内就不动；滚出去了才摘掉重挂
            "if (visibleFrom >= searchSpanFrom && visibleTo <= searchSpanTo) return",
            // 从「第一处与这段有交集的命中」开始挂，不是从第 0 处
            "EditorSearch.firstOverlapping(searchMatches, from, to)",
            // 滚动 / 选区 / 文本 / 布局变了都要补挂（onContentInvalidated）
            "editText.onContentInvalidated = { invalidate(); updateSearchSpans() }",
            // 底色烤在 span 里，换配色要重挂
            "clearSearchSpans()\n            updateSearchSpans()",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
    }

    @Test
    fun `当前命中选中并滚进视口，文本变了不抢光标`() {
        val view = source("BranchbaseEditorView.kt")
        listOf(
            "editText.stopFling()",
            "editText.setSelection(start, end)",
            "revealRow(layout.getLineForOffset(start))",
            // 横向带到命中起点（不是选区末尾）
            "ensureOffsetVisible(start)",
            // 文本变化只重找、不动光标与滚动位置
            "if (searchQuery.isNotEmpty()) rerunSearch(searchOrigin, select = false)",
            // 往后 / 往前按光标处算，到头绕回
            "EditorSearch.indexAtOrAfter(searchMatches, editText.selectionEnd)",
            "EditorSearch.indexAtOrBefore(searchMatches, editText.selectionStart)",
            // 起点只在刚开始查找时取光标处
            "if (!wasSearching) searchOrigin = editText.selectionEnd",
        ).forEach { assertTrue("BranchbaseEditorView 缺 $it", view.contains(it)) }
    }

    @Test
    fun `句柄把命中数、当前第几处与正则是否写错露给页面`() {
        val controller = source("EditorController.kt")
        listOf(
            "var matchCount by mutableIntStateOf(0)",
            "var currentMatch by mutableIntStateOf(0)",
            "var searchInvalid by mutableStateOf(false)",
            "fun search(query: String, options: EditorSearchOptions = EditorSearchOptions())",
            "fun findNext()",
            "fun findPrevious()",
            "fun clearSearch()",
            "view.publishSearch()",
        ).forEach { assertTrue("EditorController 缺 $it", controller.contains(it)) }
    }
}
