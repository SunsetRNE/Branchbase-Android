package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「文件页打开即编辑、头部拆掉、返回走预测性返回」的结构性钉子（740，源码级）。
 *
 * 用户 2026-12-24 的裁决：拆掉返回卡片 / 文件名卡片 / 「编辑」与三段视图轨道所在的那块头部；
 * 打开文件就能直接改（没有只读的查看态）；返回改成预测性返回手势；文件名放副栏；
 * 撤销 / 重做 / 铅笔 / 保存那排照旧。这些全都只有真机肉眼可见，JVM 单测里没有 Compose 运行时，
 * 只能把规则钉在源码上（套路同 `FileEditorWiringTest`）。
 */
class FileViewerDirectEditTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"
    private val navPath = "src/main/java/com/branchbase/ui/navigation/PredictiveBackTier.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去掉 import 行后再匹配，避免把 import 里的名字算进去。 */
    private fun code(path: String): String =
        source(path).lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")

    @Test
    fun `没有只读的查看态，也没有编辑入口`() {
        val text = code(viewerPath)
        // 「编辑」按钮与只读正文都随查看态一起下线
        assertFalse("不该再有「编辑」入口", text.contains("onEdit ="))
        assertFalse("不该再有只读 / 编辑的开关", Regex("""\bediting\b""").containsMatchIn(text))
        assertFalse("不该再走带返回卡片与文件名卡片的壳", text.contains("FileViewerScaffold("))
        assertFalse(
            "不该再有只读正文",
            text.contains("FileViewerReadOnlyBody(") || text.contains("FileViewerPlainBody("),
        )
        // 正文只有编辑器这一份；Markdown 预览只是盖在它上面
        assertEquals(1, Regex("BranchbaseCodeEditor\\(").findAll(text).count())
        assertTrue("预览读的是草稿", text.contains("val previewSource = draft"))
    }

    @Test
    fun `草稿跟着正文走，落盘的草稿要问`() {
        val text = code(viewerPath)
        assertTrue(
            "正文到位 / 刷新时：用户没动过草稿就让它跟上，并显式通知编辑器换文本",
            Regex("""LaunchedEffect\(content\) \{[\s\S]{0,120}?if \(draft == draftBase\) \{[\s\S]{0,120}?draft = content[\s\S]{0,80}?draftRevision\+\+""")
                .containsMatchIn(text),
        )
        assertTrue(
            "草稿与正文一致时查落盘的草稿：存在且与正文不同就进草稿恢复决策页",
            Regex("""if \(draft == content\) \{[\s\S]{0,80}?loadDraft\(\)[\s\S]{0,200}?FilePage\.Draft\(""")
                .containsMatchIn(text),
        )
        // 用户动过草稿之后正文再变（回源刷新）不许把输入抹掉
        assertTrue("草稿要记着它是从哪一版正文来的", text.contains("draftBase = content"))
        // 正文还没到位时什么都不做（拿空正文去比，落盘的草稿会被误判成「与正文不同」）
        assertTrue(
            "正文没到位不做判定",
            Regex("""LaunchedEffect\(content\) \{\s*if \(loading \|\| error != null\) return@LaunchedEffect""")
                .containsMatchIn(text),
        )
        // 编辑器等草稿跟上正文之后再组合：不拿空文本建编辑器，再回灌一次
        assertTrue("编辑器在草稿跟上之后才组合", text.contains("if (ready && draftReady) {"))
    }

    @Test
    fun `返回走预测性返回，有改动先弹守卫`() {
        val text = code(viewerPath)
        assertTrue("离开本页要走带守卫的预测性返回", text.contains("GuardedPredictiveBackHandler("))
        assertTrue("没改动才直接离开", text.contains("canLeave = { !isNew && draft == content }"))
        assertTrue("被拦下时走离开前的守卫", text.contains("onBlocked = { requestLeave() }"))
        assertTrue("能走时直接离开（位移留在手势预览里，由切换器带着退场）", text.contains("onBack = onBack,"))
        // 决策页盖着时仍是普通返回（那一层不是一次页面切换，不做手势预览）
        assertTrue(
            "决策页盖着时关掉那一层",
            Regex("""if \(page != FilePage\.None\) \{\s*PageBackHandler\(true\) \{ page = FilePage\.None \}""")
                .containsMatchIn(text),
        )
        // 守卫处理器在导航包里，与切换器共用同一份手势预览
        val nav = code(navPath)
        assertTrue("导航包里有带守卫的预测性返回", nav.contains("internal fun GuardedPredictiveBackHandler("))
        assertTrue("被拦下时页面弹回原位", nav.contains("preview.offset.animateTo(0f, CoverMotion.spec())"))
        assertTrue("能走时不再挂起（这一格随即变成退场页）", nav.contains("leave()"))
    }

    @Test
    fun `三条提交路成功后都把正文跟上草稿`() {
        val text = code(viewerPath)
        // 单文件 / 批量 / 本地三条；本地那条以前漏了 —— 提交完「草稿 ≠ 正文」会被当成没保存的改动，
        // 防抖落盘又写出一份草稿
        assertEquals(3, Regex("content = draft").findAll(text).count())
    }

    @Test
    fun `守卫框的两个按钮都离开页面`() {
        val text = code(viewerPath)
        // 「保存草稿」：写盘后离开（页面一走本页的反馈条就没了，结果用 Toast 说）
        assertTrue(
            "保存草稿后离开",
            Regex("""withContext\(Dispatchers\.IO\) \{ saveDraft\(\) \}[\s\S]{0,400}?onBack\(\)""").containsMatchIn(text),
        )
        assertTrue("结果用 Toast 说", text.contains("Toast.makeText("))
        // 「放弃」：草稿回到正文、清掉落盘的那一份，然后离开
        assertTrue(
            "放弃后离开",
            Regex("""draft = content[\s\S]{0,260}?withContext\(Dispatchers\.IO\) \{ clearDraft\(\) \}[\s\S]{0,80}?onBack\(\)""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `正文没到位时保存与工具弹窗不可点`() {
        val text = code(viewerPath)
        // 加载中 / 出错时编辑器还没组合：让「保存」可点，提交上去的就是空文本
        assertTrue("可点与否看正文与草稿到没到位", text.contains("val canAct = ready && draftReady"))
        assertTrue("保存不可点", text.contains("Modifier.clickable(enabled = !submitting && canAct) { openCommitPage() }"))
        assertTrue("工具弹窗不可点", text.contains("EditorToolMenu(onRun = { editorController.runLineOp(it) }, enabled = canAct && editable, showToggleComment = canToggleComment)"))
    }

    @Test
    fun `工具顶栏与动作那排平齐，视图切换进「更多」列表`() {
        val text = code(viewerPath)
        assertFalse("视图轨道已拆", text.contains("FileViewModeTrack("))
        assertTrue(
            "动作那排在工具顶栏的尾槽里（同一行），不是另起一行",
            Regex("""FileViewerToolBar\(onMore = \{ showModeSheet = true \}\) \{[\s\S]{0,1600}?BranchbaseIcons\.AutoMirrored\.Filled\.Undo""")
                .containsMatchIn(text),
        )
        assertFalse(
            "工具顶栏与动作之间不许再起一行 Row（741 是两行，742 起平齐）",
            Regex("""FileViewerToolBar\([\s\S]{0,120}?\n\s*Row\(""").containsMatchIn(text),
        )
        assertTrue("「更多」点开是视图列表", text.contains("FileViewerModeSheet("))
        val modes = code("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
        assertTrue("工具顶栏留了右侧尾槽", modes.contains("trailing: @Composable RowScope.() -> Unit = {}"))
    }

    @Test
    fun `文件名在副栏`() {
        val text = code(viewerPath)
        assertTrue(
            "副栏左侧是文件名",
            Regex("""FileEditorStatusBar\(\s*fileName = path\.substringAfterLast\('/'\)""").containsMatchIn(text),
        )
        assertFalse("文件名卡片已拆", text.contains("title = path.substringAfterLast('/')"))
    }
}
