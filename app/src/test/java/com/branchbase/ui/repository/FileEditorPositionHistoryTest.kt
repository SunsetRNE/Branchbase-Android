package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置历史（versionCode 831）在文件页的接线钉子（源码级，套路同 [FileEditorReadOnlyModeTest]）。
 *
 * 「更多」列表里「上个位置 / 下个位置」两项：没有历史时置灰；预览里先切回代码段再跳；只读模式下照常能跳。
 */
class FileEditorPositionHistoryTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText().lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")
    }

    private val view = code("src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt")

    @Test
    fun `更多列表里有上个位置与下个位置`() {
        assertTrue(
            "排在「转到指定行」后面",
            view.indexOf("labelRes = R.string.editor_go_to_line") < view.indexOf("labelRes = R.string.editor_position_back"),
        )
        assertTrue(
            "图标用上 / 下尖角（返回箭头只许出现在统一顶栏里，见 PageHeaderUnificationTest）",
            view.contains("icon = BranchbaseIcons.Filled.KeyboardArrowUp") &&
                view.contains("icon = BranchbaseIcons.Filled.KeyboardArrowDown"),
        )
        assertFalse("不许借返回箭头当图标", view.contains("BranchbaseIcons.AutoMirrored.Filled.ArrowBack"))
    }

    @Test
    fun `没有历史时置灰，只读模式下照常能跳`() {
        listOf("back" to "canGoBack", "forward" to "canGoForward").forEach { (name, flag) ->
            val call = "editorController.go${name.replaceFirstChar { it.uppercase() }}()"
            val action = view.substringAfter("labelRes = R.string.editor_position_$name").substringBefore(call)
            assertTrue(
                "$name：文件没加载好或没有历史时置灰",
                action.contains("enabled = !loading && error == null && draftReady && editorController.$flag"),
            )
            assertFalse("$name：只读锁不该关掉跳转", action.contains("editable"))
            assertTrue("$name：点了要真的跳", view.contains(call))
        }
    }

    @Test
    fun `预览里先切回代码段再跳`() {
        listOf("goBack", "goForward").forEach { call ->
            assertTrue(
                "$call 之前先切到代码段（同搜索）",
                Regex("""if \(viewMode\.group == FileViewGroup\.PREVIEW\) selectView\(FileViewMode\.CODE_EDIT\)\s+editorController\.$call\(\)""")
                    .containsMatchIn(view),
            )
        }
    }

    @Test
    fun `文案键在十份 strings 与抽取表里都在`() {
        listOf("editor_position_back", "editor_position_forward").forEach { key ->
            listOf("", "-en", "-ja", "-ko", "-fr", "-es", "-ru", "-ar", "-id", "-b+zh+Hant").forEach { suffix ->
                val file = File("src/main/res/values$suffix/strings.xml")
                assertTrue("${file.path} 里缺 $key", file.readText().contains("""<string name="$key">"""))
            }
            assertTrue("抽取表里缺 $key", File("../tools/i18n/strings.tsv").readText().contains("\t$key"))
        }
    }
}
