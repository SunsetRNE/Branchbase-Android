package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B6e（versionCode 461）的壳接线钉子：文件查看器的**只读块**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的编辑器 / 草稿 / 提交 / 决策页符号，壳必须把四块接回去、
 * 写链路仍然只在壳里。
 *
 * ## 为什么必须有
 *
 * 这一页是「只读写混装」（规格 §1.4）：`FileViewerScreen` 的函数体里取数、编辑面、草稿与防抖落盘、
 * 敏感扫描、三条提交路、本地 git 工作台、13 个决策页、提交模式弹窗与返回守卫全在 `:app`，
 * 模块只渲染四块只读内容。这条链路上**没有任何编译期约束**：模块里手滑写回一个草稿读写，
 * 编译照样过，只是 lite 壳跑不动；壳忘了调某一块，编译也照样过，只是那一页少一块。
 *
 * 所以按源码钉四件事：
 * 1. 模块的 `FileViewerReadOnly.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `RepositoryFileViewer.kt` 必须把四块都接上，且编辑器 / 草稿 / 提交 / 决策页 / 全部反馈写入
 *    仍然只在壳里；
 * 3. 模块与壳**不同文件名**（同包同名会生成重复 facade 类）；
 * 4. 搬走的符号不许在壳里留第二份（回退成「壳里再抄一份」不会有任何报错）。
 *
 * 裸 `optString` 与函数体里的正则构造由 `JsonNullConventionTest` / `RegexHoistTest` 钉
 * （它们的扫描根已经含模块），这里不重复写那两个字面量。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class FileViewerReadOnlyShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val moduleReadOnly = "$moduleDir/FileViewerReadOnly.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    @Test
    fun `模块的只读块不碰编辑器与写链路符号`() {
        val src = source(moduleReadOnly)
        val forbidden = listOf(
            // 编辑面 / 决策页 / 提交 / 导航与日志
            "BranchbaseCodeEditor", "BranchbaseLazyColumn", "PageBackHandler", "PageResumeEffect",
            "Logger", "ui.decision", "ui.profile", "ui.settings", "ui.task",
            // 取数与缓存
            "RustBridge", "SessionRepository", "SearchCacheManager", "SearchCacheDatabase", "PageCache",
            "AppPrefs", "PrefsJsonCache",
            // 草稿与提交（全部留在壳里，模块只收一个 onEdit 回调）
            "FilePage", "DraftInfo", "loadDraft", "draftRemoteChanged", "requestExitEdit", "openCommitPage",
            // 资源：`:app` 的 R 类不许进模块（这一页没有独占键，两句文案都是共享键、只经 browseText 读）
            "com.branchbase.R", "R.string.", "R.plurals.", "stringResource(", "context.getString(",
        )
        val hits = forbidden.filter { src.contains(it) }
        assertTrue(
            "模块源码里又出现编辑器 / 写链路 / 资源符号了（必须留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 结果条只收文案与语气两个参数，不认识壳那个反馈类型（按整词比，`FeedbackBar` 不算）
        assertFalse(
            "模块不许引用壳的反馈类型（结果条只收 text / ok 两个参数）",
            Regex("""\bFeedback\b""").containsMatchIn(src),
        )
        // 四块本身要在（少一个就是「搬了但没接」）
        listOf(
            "fun FeedbackBar(", "fun parseLineRange(",
            "fun FileViewerReadOnlyBody(", "fun FileViewerScaffold(",
        ).forEach { assertTrue("模块里缺这一块：$it", src.contains(it)) }
    }

    @Test
    fun `壳把四块都接上且写链路仍然只在壳里`() {
        val src = source(shell)
        val required = listOf(
            // 四块只读内容的接线
            "FeedbackBar(", "FileViewerReadOnlyBody(", "FileViewerScaffold(",
            // 列表容器的「给悬浮底栏留白」由壳算好传进去
            "barAwareBottomPadding(", "LocalFloatingBarReservedHeight.current",
            // 编辑面 / 草稿 / 提交 / 决策页仍然只在壳里
            "BranchbaseCodeEditor(", "loadDraft()", "draftRemoteChanged()", "openCommitPage()",
            "requestExitEdit()", "FilePage.Draft(", "DraftInfo(", "com.branchbase.ui.decision",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些（或写链路不再在壳里）：$missing", missing.isEmpty())
        // 全部反馈写入仍然只在壳里（结果条是唯一的读取点）
        // 739 起侧栏退场，只喂侧栏的那批写入跟着删了，剩下提交 / 草稿 / 冲突这几条路
        assertTrue(
            "本页应仍有大量 feedback 写入",
            Regex("feedback\\s*=\\s*Feedback\\(").findAll(src).count() >= 12,
        )
        assertTrue("feedback 必须被渲染出来", src.contains("feedback?.let { fb ->"))
        // 模块里一行写入都不该有
        assertFalse(
            "模块里不许有反馈写入（结果条只读 text / ok）",
            source(moduleReadOnly).contains("= Feedback("),
        )
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        assertFalse(
            "模块里不许有 RepositoryFileViewer.kt（同包同名 → 重复的 RepositoryFileViewerKt）",
            File("$moduleDir/RepositoryFileViewer.kt").exists(),
        )
        assertFalse(
            "壳里不许再留一份 FileViewerReadOnly.kt（同包同名 → 重复的 facade 类）",
            File("src/main/java/com/branchbase/ui/repository/FileViewerReadOnly.kt").exists(),
        )
    }

    @Test
    fun `只读块搬走后壳里不留第二份`() {
        val src = source(shell)
        val moved = listOf(
            "fun FeedbackBar(", "fun parseLineRange(",
            "fun FileViewerReadOnlyBody(", "fun FileViewerScaffold(",
            "private fun FeedbackBar(", "private fun parseLineRange(",
            // 行渲染搬走了：壳里不该再有只读正文那几行
            "line.ifEmpty { \" \" }", "CodeSyntax.MatchBg", "CodeSyntax.LineNo",
        )
        val hits = moved.filter { src.contains(it) }
        assertTrue("壳里还留着已搬走的只读块（模块与壳各一份）：$hits", hits.isEmpty())
    }
}
