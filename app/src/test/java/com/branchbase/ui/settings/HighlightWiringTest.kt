package com.branchbase.ui.settings

import com.branchbase.editor.EditorHighlightStage
import com.branchbase.editor.EditorLanguage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮接线的钉子（versionCode 603；728 换内核时删掉，782 按新内核接回）。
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
    private val settings = "src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt"

    // ───────────────── 提示的编码（纯函数） ─────────────────

    @Test
    fun `提示的编码往返`() {
        val notice = HighlightNotice(HighlightCrashKind.SILENT, EditorHighlightStage.RENDER, EditorLanguage.RUST, "StackOverflowError")
        assertEquals(notice, HighlightNotice.decode(notice.encode()))
        val stall = HighlightNotice(HighlightCrashKind.SILENT, EditorHighlightStage.STALL, EditorLanguage.RUST, "EditorHighlightStallException")
        assertEquals(stall, HighlightNotice.decode(stall.encode()))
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
    fun `文件页按勾选的语种高亮，并把挂上与出错两个回调接给编辑器`() {
        val text = source(viewer)
        listOf(
            "HighlightPrefs.languageFor(context, path)",
            "onHighlightAttached = onHighlightAttached",
            "onHighlightFailure = onHighlightFailure",
            "HighlightCrashWatch.markActive(context, path, language)",
            "HighlightCrashWatch.markInactive(context, path)",
            "HighlightCrashWatch.reportSilent(context, failure)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertTrue(
            "只在代码视图里高亮；语种按用户勾选的定（冲突的扩展名取第一个勾着的，629）",
            Regex("""if \(viewMode == FileViewMode\.CODE\) HighlightPrefs\.languageFor\(context, path\) else null""")
                .containsMatchIn(text),
        )
    }

    // ───────────────── 设置页与启动 ─────────────────

    @Test
    fun `三枚开关与语种列表在编辑器设置页`() {
        val text = source(settings)
        listOf("R.string.highlight_pre_cache", "R.string.highlight_auto_close", "R.string.highlight_crash_dialog").forEach {
            assertTrue("缺开关：$it", text.contains(it))
        }
        assertTrue("语种列表应逐个列出全部语种", text.contains("EditorLanguage.entries.forEach { language ->"))
        assertTrue("静默崩溃的提示在进入本页时弹", text.contains("HighlightCrashKind.SILENT"))
        assertTrue("刚打开预缓存就预热一次（否则要等下次启动才生效）", text.contains("HighlightCrashWatch.warmAsync(context)"))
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
            "崩溃栈里要有高亮引擎自己的帧（认整个 :editor 会把编辑器别处的错也算进来）",
            text.contains("HIGHLIGHT_FRAMES.none { trace.contains(it) }"),
        )
        assertTrue("当时必须挂着那个语种（面包屑）", text.contains("parseBreadcrumb") && text.contains("it.pid == last.pid"))
    }

    @Test
    fun `归因认的类名在编辑器模块里都还在`() {
        val block = source(watch)
            .substringAfter("private val HIGHLIGHT_FRAMES = listOf(")
            .substringBefore(").map {")
        val names = Regex("\"([A-Za-z]+)\"").findAll(block).map { it.groupValues[1] }.toList()
        assertTrue("没从 HighlightCrashWatch 里读到类名清单", names.size >= 10)
        val editorDir = File("../editor/src/main/java/com/branchbase/editor")
        assertTrue("找不到 :editor 源码目录：${editorDir.absolutePath}", editorDir.isDirectory)
        val declarations = editorDir.listFiles { file: File -> file.extension == "kt" }!!
            .joinToString("\n") { it.readText() }
        names.forEach { name ->
            assertTrue(
                ":editor 里找不到 $name 的声明 —— 内核改了类名要同步 HighlightCrashWatch 的 HIGHLIGHT_FRAMES",
                Regex("(class|object|interface) $name\\b").containsMatchIn(declarations),
            )
        }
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
            Regex("""HighlightPrefs\.recentLanguages\(app\)[\s\S]{0,200}?\.take\(EditorSyntaxCache\.MAX_ENTRIES\)""")
                .containsMatchIn(source(watch)),
        )
    }

    @Test
    fun `单个语种的语法文件加载失败不算崩溃`() {
        val text = source(watch)
        assertTrue(
            "只有渲染期出错、后台分词卡死、或 Error 级才算崩溃",
            Regex("""failure\.stage == EditorHighlightStage\.RENDER \|\|[\s\S]{0,160}?failure\.error is Error""")
                .containsMatchIn(text),
        )
    }
}
