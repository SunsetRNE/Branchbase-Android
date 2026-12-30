package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整屏页盖住编辑器时收掉选区（versionCode 840）在应用侧的接线钉子（源码级，套路同 [FileEditorToolMenuTest]）。
 *
 * 决策页与预览都只是把编辑器盖在下面：选中的浮动工具条与手柄是框架另开的弹窗，不会跟着消失，会漏到上面那一页。
 */
class FileEditorCoveredSelectionTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")

    @Test
    fun `决策页与预览盖住编辑器时收掉选区`() {
        assertTrue(
            "决策页与预览都算「盖住」",
            view.contains("val editorCovered = page !is FilePage.None || webPreview"),
        )
        assertTrue(
            "盖住的那一刻调句柄收选区",
            view.contains("LaunchedEffect(editorCovered) {") && view.contains("if (editorCovered) editorController.dismissSelectionUi()"),
        )
        assertTrue(
            "这句在决策页分发之前：分发里会 return，声明在后面的副作用不会被组合",
            view.indexOf("val editorCovered = page !is FilePage.None || webPreview") < view.indexOf("when (val p = page) {"),
        )
    }
}
