package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「文件页编辑态 = `:editor` 模块的代码编辑器」的结构性钉子（源码级，套路同 `BackConsumptionTest`：
 * 这些行为只有真机上肉眼可见，JVM 单测里没有 Compose / Android 运行时，只能把规则钉在源码上）。
 *
 * 背景（602）：`:editor` 模块写好了，但组件 `BranchbaseCodeEditor` 在 App 里**一次都没被调用过** ——
 * 文件页的编辑态用的还是 Material 的 `OutlinedTextField`：四周一圈方框、没有行号，
 * 观感比同一页的只读预览还差。这类「模块写了却没人接」的缺陷编译不报、测试不红，
 * 只有真机肉眼能看出来，所以钉两条：
 *
 * 1. 文件页必须调用 `BranchbaseCodeEditor`（`:editor` 不是摆设）；
 * 2. 编辑态的**正文**不得回退到带方框的输入框（提交信息那种单行输入不受此限）。
 *
 * 另两条是 728 换内核时从 `HighlightWiringTest` 挪过来的：只读视图走不走编辑器、纯文本留不留白，
 * 与高亮无关（那两条原先和高亮钉子写在同一个类里，高亮整套下线后类删了，钉子不能跟着丢）。
 */
class FileEditorWiringTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去掉 import 行后再匹配，避免把 `import androidx.compose.material3.OutlinedTextField` 算进去。 */
    private fun code(path: String): String =
        source(path).lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")

    @Test
    fun `文件页编辑态必须用模块提供的代码编辑器`() {
        assertTrue(
            "文件页必须调用 :editor 的 BranchbaseCodeEditor —— 模块只有真被接上才不是摆设（带行号、无方框）",
            code(viewerPath).contains("BranchbaseCodeEditor("),
        )
    }

    @Test
    fun `编辑态的正文不得再用带方框的输入框`() {
        // 2026-11-29（D-v）：编辑态底部整块下线 —— 提交信息搬进提交页，本页**一个都不该有**。
        // 正文若出现 OutlinedTextField，说明回退成了「一圈边框 + 没有行号」。
        val count = Regex("\\bOutlinedTextField\\s*\\(").findAll(code(viewerPath)).count()
        assertEquals(
            "文件页不该再有 OutlinedTextField：正文走代码编辑器，提交信息在提交页（当前数量：$count）",
            0,
            count,
        )
    }

    @Test
    fun `编辑器跟随三档主题与页面代码表面色`() {
        val text = code(viewerPath)
        // 深色判定必须用 App 的生效值（用户可在设置里锁定浅色 / 深色），
        // 用 isSystemInDarkTheme() 会在「锁浅色 + 系统深色」时让编辑器与页面不一致
        assertTrue(
            "编辑器必须用 LocalIsDarkTheme.current 判定明暗",
            Regex("darkTheme\\s*=\\s*LocalIsDarkTheme\\.current").containsMatchIn(text),
        )
        // 编辑器自带的默认底色（白 / #0D1117）与页面代码表面色（CodeSyntax.CodeBg）不同，
        // 不传就会在页面里贴出一块颜色不一样的砖，切「查看 ↔ 编辑」时肉眼可见。
        // 602 起底色跟着视图选项走：代码排版 = CodeSyntax.CodeBg，纯文本排版 = 白面。
        assertTrue(
            "页面代码表面色必须仍是 CodeSyntax.CodeBg",
            Regex("val codeSurface = CodeSyntax\\.CodeBg").containsMatchIn(text),
        )
        assertTrue(
            "必须把页面按选项算出的表面色传给编辑器（backgroundColor = editorSurface…），否则编辑区与只读正文色差可见",
            Regex("backgroundColor\\s*=\\s*editorSurface\\.toArgb\\(\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `只读代码视图与纯文本视图也走编辑器`() {
        val text = code(viewerPath)
        assertTrue(
            "查看态的代码与纯文本视图应交给编辑器（决策 i；纯文本 633 起）",
            Regex("""ready && \(viewMode == FileViewMode\.CODE \|\| viewMode == FileViewMode\.PLAIN\) && canUseEditorReadOnly""")
                .containsMatchIn(text),
        )
        assertTrue(
            "带行锚点或正文过大时仍走原列表",
            Regex("""val canUseEditorReadOnly = highlightLines == null && content\.length <= EDITOR_READONLY_MAX_CHARS""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `编辑态顶栏有撤销与重做两枚图标`() {
        val text = source(viewerPath)
        listOf(
            "BranchbaseIcons.AutoMirrored.Filled.Undo",
            "BranchbaseIcons.AutoMirrored.Filled.Redo",
            // 没得可撤 / 可重做时置灰（点不动）
            "enabled = editorController.canUndo) { editorController.undo() }",
            "enabled = editorController.canRedo) { editorController.redo() }",
            // 句柄要真的传给编辑态那个编辑器
            "controller = editorController",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `编辑态有行列与编码副栏`() {
        val text = source(viewerPath)
        listOf(
            "FileEditorStatusBar(",
            "line = editorController.cursorLine",
            "column = editorController.cursorColumn",
            "R.string.editor_status_line",
            "R.string.editor_status_column",
            "EDITOR_ENCODING_LABEL = \"UTF-8\"",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertTrue(
            "副栏必须排在视图轨道之后（轨道下面、编辑器上面）",
            Regex("""FileViewModeTrack\([\s\S]{0,300}?FileEditorStatusBar\(""").containsMatchIn(text),
        )
    }

    @Test
    fun `自动换行开关在副栏右侧`() {
        val text = source(viewerPath)
        listOf(
            // 用户没拨过就跟着视图段走，拨过就按用户的
            "val wordWrap = wrapOverride ?: (viewMode == FileViewMode.PLAIN)",
            "onToggleWrap = { wrapOverride = !wordWrap }",
            "R.string.editor_status_wrap",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertEquals(
            "编辑态与只读态必须用同一个换行档（切换「查看 ↔ 编辑」时排版不能跳）",
            2,
            Regex("wordWrap = wordWrap").findAll(text).count(),
        )
    }

    @Test
    fun `编辑态顶栏的铅笔图标弹出工具弹窗`() {
        val text = source(viewerPath)
        listOf(
            "EditorToolMenu(onRun = { editorController.runLineOp(it) })",
            "BranchbaseIcons.Filled.Edit",
            "DropdownMenu(expanded = open, onDismissRequest = { open = false })",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        // 9 项行操作一项不少（用户裁决：「替换行」留到 M3）
        listOf(
            "COPY_LINE", "CUT_LINE", "DELETE_LINE", "CLEAR_LINE", "DUPLICATE_LINE",
            "UPPERCASE", "LOWERCASE", "INDENT", "OUTDENT",
        ).forEach { op ->
            assertTrue("工具弹窗缺 $op", text.contains("LineOp.$op to R.string.editor_op_"))
        }
    }

    @Test
    fun `编辑态底部有符号栏`() {
        val text = source(viewerPath)
        listOf(
            "BranchbaseSymbolBar(",
            "controller = editorController",
            "R.string.label_default",
            "darkTheme = LocalIsDarkTheme.current",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertTrue(
            "符号栏必须排在编辑态那个编辑器之后（编辑器下面、贴着键盘上沿）",
            Regex("""BranchbaseCodeEditor\([\s\S]{0,2600}?BranchbaseSymbolBar\(""").containsMatchIn(text),
        )
        assertTrue(
            "Markdown 预览里没有输入框（编辑器被盖住、只读），符号栏不该出现",
            Regex("""viewMode != FileViewMode\.MARKDOWN\) \{\s*BranchbaseSymbolBar\(""").containsMatchIn(text),
        )
        assertEquals(
            "符号栏只在编辑态出现一次（查看态与合并冲突页都没有）",
            1,
            Regex("BranchbaseSymbolBar\\(").findAll(text).count(),
        )
    }

    @Test
    fun `只读纯文本编辑器铺到底部，不留白`() {
        val text = source(viewerPath)
        assertTrue(
            "纯文本仍留左右 16dp 的正文边距",
            Regex("""if \(viewMode == FileViewMode\.PLAIN\) Modifier\.padding\(horizontal = 16\.dp\) else Modifier""")
                .containsMatchIn(text),
        )
        assertFalse(
            "只读编辑器不能带底部留白：留白把编辑器压短，底下露出一块页面底色（634）",
            Regex("""BranchbaseCodeEditor\([\s\S]{0,400}?\.padding\(bottom = """).containsMatchIn(text),
        )
    }
}
