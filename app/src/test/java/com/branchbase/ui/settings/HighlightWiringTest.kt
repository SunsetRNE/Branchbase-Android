package com.branchbase.ui.settings

import com.branchbase.editor.EditorHighlightStage
import com.branchbase.editor.EditorLanguage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮接线的钉子（versionCode 603）。
 *
 * 这一串（语种 → 文件页 → 编辑器 → 设置页 → 启动预热 → 崩溃提示）全是「忘了接也照样编译」的环节：
 * 少接一处，界面不报错，只是高亮不出现 / 开关不生效 / 崩了没人管。所以按源码钉住。
 */
class HighlightWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    private val viewer = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"
    private val watch = "src/main/java/com/branchbase/ui/settings/HighlightCrashWatch.kt"
    private val section = "src/main/java/com/branchbase/ui/profile/HighlightSettingsSection.kt"

    // ───────────────── 提示的编码（纯函数） ─────────────────

    @Test
    fun `提示的编码往返`() {
        val notice = HighlightNotice(HighlightCrashKind.SILENT, EditorHighlightStage.RENDER, EditorLanguage.RUST, "StackOverflowError")
        assertEquals(notice, HighlightNotice.decode(notice.encode()))
        val preCache = HighlightNotice(HighlightCrashKind.SILENT, EditorHighlightStage.LOAD, null, "OutOfMemoryError")
        assertEquals(preCache, HighlightNotice.decode(preCache.encode()))
        assertNull(HighlightNotice.decode("garbage"))
        assertNull(HighlightNotice.decode("CRASH|-|-|X|Y"))
    }

    @Test
    fun `同一类崩溃的 key 相同、不同类不同`() {
        fun notice(language: EditorLanguage?, type: String) =
            HighlightNotice(HighlightCrashKind.SILENT, EditorHighlightStage.RENDER, language, type)
        assertEquals(notice(EditorLanguage.RUST, "A").key, notice(EditorLanguage.RUST, "A").key)
        assertNotEquals(notice(EditorLanguage.RUST, "A").key, notice(EditorLanguage.GO, "A").key)
        assertNotEquals(notice(EditorLanguage.RUST, "A").key, notice(EditorLanguage.RUST, "B").key)
        // 预缓存整体出事（没有语种）与某语种出事不是同一类
        assertNotEquals(
            notice(null, "A").key,
            notice(EditorLanguage.RUST, "A").key,
        )
    }

    // ───────────────── 文件页 ─────────────────

    @Test
    fun `文件页把语种、颜色与两个回调接给编辑器`() {
        val text = source(viewer)
        listOf(
            "language = highlightLanguage.takeIf { highlightOn }",
            "highlightColors = highlightColors",
            "onHighlightAttached = onHighlightAttached",
            "onHighlightFailure = onHighlightFailure",
            "HighlightCrashWatch.markActive(context, path, language)",
            "HighlightCrashWatch.markInactive(context, path)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `代码与纯文本高亮，Markdown 预览不高亮`() {
        val text = source(viewer)
        assertTrue(
            "高亮给代码与纯文本两种视图；Markdown 预览是渲染后的网页，不高亮（633 起纯文本也高亮）",
            Regex("""val highlightOn = viewMode != FileViewMode\.MARKDOWN && highlightLanguage != null""").containsMatchIn(text),
        )
        assertTrue(
            "语种按路径经 HighlightPrefs 定（冲突的扩展名取第一个勾着的，629）",
            Regex("""HighlightPrefs\.languageFor\(context, path\)""").containsMatchIn(text),
        )
        assertTrue(
            "只读纯文本有语种时改走编辑器（633），没有语种时仍是纯阅读列表",
            Regex("""val plainUsesEditor = highlightLanguage != null""").containsMatchIn(text) &&
                Regex("""viewMode == FileViewMode\.PLAIN && !plainUsesEditor""").containsMatchIn(text),
        )
        assertTrue(
            "语法令牌的颜色取自 CodeSyntax",
            Regex("""keyword = CodeSyntax\.Keyword\.toArgb\(\)""").containsMatchIn(text) &&
                Regex("""string = CodeSyntax\.StringLit\.toArgb\(\)""").containsMatchIn(text),
        )
    }

    @Test
    fun `只读代码视图也走编辑器`() {
        val text = source(viewer)
        assertTrue(
            "查看态的代码视图应交给编辑器（决策 i；633 起纯文本视图也是）",
            Regex("""ready && \(viewMode == FileViewMode\.CODE \|\| viewMode == FileViewMode\.PLAIN\) && canUseSoraReadOnly""")
                .containsMatchIn(text),
        )
        assertTrue(
            "带行锚点或正文过大时仍走原列表",
            Regex("""val canUseSoraReadOnly = highlightLines == null && content\.length <= SORA_READONLY_MAX_CHARS""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `只读纯文本编辑器铺到底部，不留白`() {
        val text = source(viewer)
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

    // ───────────────── 设置页与启动 ─────────────────

    @Test
    fun `三枚开关与语种列表在 Git 行为管理页`() {
        assertTrue(
            "Git 行为管理页应挂上语法高亮这一组",
            source("src/main/java/com/branchbase/ui/profile/CommitModeScreen.kt").contains("HighlightSettingsSection()"),
        )
        val text = source(section)
        listOf("R.string.highlight_pre_cache", "R.string.highlight_auto_close", "R.string.highlight_crash_dialog").forEach {
            assertTrue("缺开关：$it", text.contains(it))
        }
        assertTrue("语种列表应逐个列出全部语种", text.contains("EditorLanguage.entries.forEach { language ->"))
        assertTrue("静默崩溃的提示在进入本页时弹", text.contains("HighlightCrashKind.SILENT"))
    }

    @Test
    fun `启动时先归因上一程再预热`() {
        val text = source("src/main/java/com/branchbase/StartupWork.kt")
        assertTrue(
            "顺序不能反：先归因（可能自动关掉某个语种），再预热",
            Regex("""HighlightCrashWatch\.checkPreviousCrash\(app\)[\s\S]{0,160}?HighlightCrashWatch\.warm\(app\)""")
                .containsMatchIn(text),
        )
        assertTrue("预缓存整体出事要按崩溃记", text.contains("HighlightCrashWatch.reportPreCacheCrash(app, it)"))
        assertTrue("开屏提示挂在根层", source("src/main/java/com/branchbase/MainActivity.kt").contains("HighlightCrashNoticeHost()"))
    }

    // ───────────────── 崩溃守望 ─────────────────

    @Test
    fun `闪退归因要三条件齐了才成立`() {
        val text = source(watch)
        assertTrue("上一程必须是闪退", text.contains("ApplicationExitInfo.REASON_CRASH"))
        assertTrue(
            "崩溃栈里要有 tm4e 或 Sora 的 TextMate 层的帧（认整个 Sora 会把编辑器别处的错也算进来）",
            text.contains("io.github.rosemoe.sora.langs.textmate") && text.contains("org.eclipse.tm4e"),
        )
        assertTrue("当时必须挂着那个语种（面包屑）", text.contains("parseBreadcrumb") && text.contains("it.pid == last.pid"))
    }

    @Test
    fun `自动关闭走级联取消`() {
        val text = source(watch)
        assertTrue(
            "归因到语种 → 关该语种（630 起连靠它的语种一起关）；预缓存出事 → 关预缓存",
            Regex("""HighlightPrefs\.setLanguageEnabled\(context, language, false, commit = true\)""").containsMatchIn(text) &&
                Regex("""HighlightPrefs\.setPreCache\(context, false, commit = true\)""").containsMatchIn(text),
        )
        assertTrue("自动关闭与弹窗各由自己的开关管", text.contains("if (HighlightPrefs.autoCloseOnCrash(context))") && text.contains("if (HighlightPrefs.crashDialog(context))"))
    }

    // ───────────────── 必然校验：前置语种（630） ─────────────────

    @Test
    fun `勾选联动与启动收拾走的是前置语种的判据`() {
        val prefs = source("src/main/java/com/branchbase/ui/settings/HighlightPrefs.kt")
        assertTrue(
            "能不能高亮要看前置语种齐不齐",
            Regex("""EditorLanguage\.isUsable\(language, enabledLanguages\(context\)\)""").containsMatchIn(prefs),
        )
        assertTrue(
            "勾一个 = 连前置一起勾",
            Regex("""EditorLanguage\.withPrerequisites\(current, language\)""").containsMatchIn(prefs),
        )
        assertTrue(
            "取消一个 = 连靠它的一起取消",
            Regex("""EditorLanguage\.withoutDependents\(current, language\)""").containsMatchIn(prefs),
        )
        assertTrue(
            "启动时先收拾旧的勾选集合，再归因、预热",
            Regex("""HighlightPrefs\.settleEnabled\(app\)[\s\S]{0,160}?HighlightCrashWatch\.checkPreviousCrash\(app\)""")
                .containsMatchIn(source("src/main/java/com/branchbase/StartupWork.kt")),
        )
    }

    @Test
    fun `预缓存只预热最近打开过的语种`() {
        assertTrue(
            "预热的是最近用过的、且勾着的语种，受缓存上限约束",
            Regex("""HighlightPrefs\.recentLanguages\(app\)[\s\S]{0,200}?\.take\(EditorGrammarCache\.MAX_ENTRIES\)""")
                .containsMatchIn(source(watch)),
        )
    }

    @Test
    fun `单个语种的语法文件加载失败不算崩溃`() {
        val text = source(watch)
        assertTrue(
            "只有渲染期出错或 Error 级才算崩溃",
            Regex("""failure\.stage == EditorHighlightStage\.RENDER \|\| failure\.error is Error""").containsMatchIn(text),
        )
    }
}
