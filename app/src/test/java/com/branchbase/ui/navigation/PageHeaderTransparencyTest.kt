package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏**不画底**的源码级钉子（2026-12-17 用户裁决：全 App 顶栏背后的白带砍成透明，内容从顶栏小卡底下穿过）。
 *
 * ## 为什么钉在源码上
 *
 * 「顶栏背后是白的」不是一个颜色参数，而是排版：页面把顶栏排在 `Column` 第一行、内容从它下沿才开始。
 * 改回那种排版、或者给顶栏 / 容器补一个 `background(…)`，真机上就是那条白带回来。JVM 单测里没有
 * Compose 运行时，所以按源码钉住（套路同 [PageHeaderUnificationTest]）。
 *
 * | # | 钉子 | 防的回归 |
 * |---|---|---|
 * | 1 | 顶栏组件自己不画底 | 给顶栏 / 容器补 `background` / `Surface` / 白 |
 * | 2 | 调用点不许给顶栏传画底的 `modifier` | 某页给顶栏单独垫一块底 |
 * | 3 | 容器把内容放在顶栏下面、高度实测、不自己取系统栏 | 顶栏画到内容底下 / 高度写死 / 内容穿到状态栏下 |
 * | 4 | 裸顶栏只许出现在登记的例外里 | 新页面又写成「顶栏在上、内容在下」 |
 * | 5 | 用容器的页面：根容器先画页面底、再取状态栏内边距 | 内容穿到状态栏底下（状态栏那一截要保持不透明） |
 * | 6 | 个人主页四个 Tab 都接了顶栏留白 | 某个 Tab 的首条被顶栏盖住、滚起来不穿 |
 */
class PageHeaderTransparencyTest {

    private val roots = listOf(
        "src/main/java",
        "../feature-browse/src/main/java",
        "../imageviewer/src/main/java",
        "../messages/src/main/java",
        "../ui-kit/src/main/java",
    )

    private val headerPath = "../ui-kit/src/main/java/com/branchbase/uikit/PageHeader.kt"

    /** 画底的参数：出现在顶栏组件或它的 `modifier` 实参里就算违规。 */
    private val paintPatterns = listOf(
        Regex("""(?<![A-Za-z0-9_])background\("""),
        Regex("""(?<![A-Za-z0-9_])Surface\("""),
        Regex("""(?<![A-Za-z0-9_])cardSurface\("""),
        Regex("""drawBehind"""),
        Regex("""drawRect"""),
        Regex("""(?<![A-Za-z0-9_])shadow\("""),
        Regex("""Color\.White"""),
        Regex("""Primer\.Background"""),
    )

    /**
     * 还允许直接调裸顶栏 `PageHeaderCards(` 的文件。
     *
     * - **永久例外**：图片查看器 —— 顶栏叠在黑底图片上，本来就没有白带。
     * - **存量**：还没迁到 `PageHeaderScaffold` 的页面。每迁完一批就把对应文件从这里删掉；
     *   清单里留着已经迁完的文件也会红（见 [裸顶栏只许出现在登记的例外里]）。
     */
    private val bareHeaderAllowed = setOf(
        "imageviewer/com/branchbase/imageviewer/ImageViewerDialog.kt",
    )

    private fun ktFiles(): List<File> = roots.flatMap { root ->
        val dir = File(root)
        assertTrue("找不到源码根：${dir.absolutePath}（单测工作目录应为 app 模块根）", dir.isDirectory)
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.exists())
        return file.readText()
    }

    /** 清单用的短路径：`app/com/branchbase/…`、`imageviewer/com/branchbase/…`。 */
    private fun key(file: File): String {
        val path = file.path.replace('\\', '/')
        val marker = "src/main/java/"
        val at = path.indexOf(marker)
        if (at < 0) return path
        val module = if (at == 0) "app" else path.substring(3, at).trimEnd('/')
        return "$module/${path.substring(at + marker.length)}"
    }

    /**
     * 把注释与字符串字面量换成空格（换行保留）—— 长度不变，所以行号还能按原文件算。
     * 注释里会提到被禁的参数，字符串里的 `//` 也不能当注释。
     */
    private fun codeOnly(src: String): String {
        val out = src.toCharArray()

        fun blank(from: Int, to: Int) {
            for (k in from until to) if (out[k] != '\n') out[k] = ' '
        }

        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c == '/' && i + 1 < src.length && src[i + 1] == '/' -> {
                    var j = i + 2
                    while (j < src.length && src[j] != '\n') j++
                    blank(i, j)
                    i = j
                }
                c == '/' && i + 1 < src.length && src[i + 1] == '*' -> {
                    var j = i + 2
                    while (j + 1 < src.length && !(src[j] == '*' && src[j + 1] == '/')) j++
                    val end = minOf(src.length, j + 2)
                    blank(i, end)
                    i = end
                }
                c == '"' -> {
                    val triple = src.startsWith("\"\"\"", i)
                    var j = i + if (triple) 3 else 1
                    while (j < src.length) {
                        if (src[j] == '\\') { j += 2; continue }
                        if (triple && src.startsWith("\"\"\"", j)) { j += 3; break }
                        if (!triple && (src[j] == '"' || src[j] == '\n')) { j++; break }
                        j++
                    }
                    val end = minOf(src.length, j)
                    blank(i, end)
                    i = end
                }
                c == '\'' -> {
                    var j = i + 1
                    while (j < src.length) {
                        if (src[j] == '\\') { j += 2; continue }
                        if (src[j] == '\'' || src[j] == '\n') { j++; break }
                        j++
                    }
                    val end = minOf(src.length, j)
                    blank(i, end)
                    i = end
                }
                else -> i++
            }
        }
        return String(out)
    }

    private data class HeaderCall(val name: String, val line: Int, val modifier: String?)

    /** `index` 所在的行号（从 1 起）。 */
    private fun lineOf(code: String, index: Int): Int = code.substring(0, index).count { it == '\n' } + 1

    /** 顶栏三件套的调用点：名字、行号、以及 `modifier` 实参（没传就 null）。 */
    private fun headerCalls(code: String): List<HeaderCall> {
        val calls = mutableListOf<HeaderCall>()
        Regex("""\b(PageHeaderCards|PageHeaderScaffold|PageHeaderBackCard)\s*\(""").findAll(code).forEach { m ->
            val args = topLevelArgs(code, m.range.last)
            // 位置实参里的 modifier 槽位（按各自的形参顺序）。
            val slot = when (m.groupValues[1]) {
                "PageHeaderScaffold" -> 1
                "PageHeaderCards" -> 3
                else -> 4
            }
            val named = args.firstOrNull { Regex("""modifier\s*=.*""", RegexOption.DOT_MATCHES_ALL).matches(it) }
            val positional = args.getOrNull(slot)?.takeIf { it.isNotBlank() && !it.contains('=') }
            calls += HeaderCall(
                name = m.groupValues[1],
                line = lineOf(code, m.range.first),
                modifier = (named?.substringAfter('=') ?: positional)?.trim(),
            )
        }
        return calls
    }

    /** 从 `open`（一个 `(`）起，按顶层逗号切出实参表达式。 */
    private fun topLevelArgs(code: String, open: Int): List<String> {
        val args = mutableListOf<String>()
        var depth = 0
        var start = open + 1
        var i = open
        while (i < code.length) {
            when (code[i]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> {
                    depth--
                    if (depth == 0) {
                        args += code.substring(start, i)
                        return args.map { it.trim() }.filter { it.isNotEmpty() }
                    }
                }
                ',' -> if (depth == 1) {
                    args += code.substring(start, i)
                    start = i + 1
                }
            }
            i++
        }
        return args.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** `index` 所在的那个顶层函数体（从 `fun` 行到第一个顶格 `}`）；找不到就 null。 */
    private fun enclosingTopLevelFun(code: String, index: Int): String? {
        val modifiers = "(?:(?:public|internal|private|protected|inline|expect|actual|operator|infix|suspend|tailrec|external|open|override|abstract|final)\\s+)*"
        val decl = Regex(
            """^(?:@\w+(?:\([^()]*\))?\s+)?${modifiers}fun\s+(?:<[^>]*>\s*)?\w+\s*\(""",
            RegexOption.MULTILINE,
        )
        val start = decl.findAll(code).lastOrNull { it.range.first < index }?.range?.first ?: return null
        val end = Regex("""^}""", RegexOption.MULTILINE).find(code, index)?.range?.first ?: code.length
        return code.substring(start, end)
    }

    // ── ① 顶栏组件自己不画底 ────────────────────────────────────────────────

    @Test
    fun `顶栏组件自己不画底`() {
        val code = codeOnly(source(headerPath))
        // 标题卡那一处 `cardSurface(` 是卡面，由 PageHeaderUnificationTest 钉着，不算「画底」。
        val hits = paintPatterns.filter { it.pattern != """(?<![A-Za-z0-9_])cardSurface\(""" && it.containsMatchIn(code) }
        assertEquals(
            "PageHeader.kt 里出现了画底的参数（${hits.map { it.pattern }}）：顶栏与容器都不许画底，卡面只走 cardSurface",
            emptyList<Regex>(),
            hits,
        )
    }

    // ── ② 调用点不许给顶栏传画底的 modifier ─────────────────────────────────

    @Test
    fun `调用点不许给顶栏传画底的 modifier`() {
        val offenders = mutableListOf<String>()
        ktFiles().filter { it.path != headerPath }.forEach { file ->
            headerCalls(codeOnly(file.readText())).forEach { call ->
                val modifier = call.modifier ?: return@forEach
                val hit = paintPatterns.firstOrNull { it.containsMatchIn(modifier) } ?: return@forEach
                offenders += "${key(file)}:${call.line} 的 ${call.name} 传了带 `${hit.pattern}` 的 modifier"
            }
        }
        assertEquals(
            "顶栏不许带底色：页面底由宿主根容器画，内容从顶栏小卡底下穿过去",
            emptyList<String>(),
            offenders,
        )
    }

    // ── ③ 容器的结构 ────────────────────────────────────────────────────────

    @Test
    fun `容器把内容放在顶栏下面`() {
        val code = codeOnly(source(headerPath))
        val start = code.indexOf("fun PageHeaderScaffold(")
        assertTrue("找不到 PageHeaderScaffold（锚点写歪了）", start >= 0)
        val body = code.substring(start).substringBefore("\n}\n")
        val contentAt = body.indexOf("content(")
        val headerAt = body.indexOf("PageHeaderCards(")
        assertTrue("容器必须先放内容、再放顶栏（同一个 Box 里后组合的兄弟画在上面）", contentAt in 0 until headerAt)
        assertTrue("顶栏高度必须实测（onGloballyPositioned），不许写死", body.contains("onGloballyPositioned"))
        assertTrue("内容拿到的必须是顶部留白", body.contains("PaddingValues(top ="))
        assertTrue("顶栏必须钉在容器顶边", body.contains("Alignment.TopCenter"))
        listOf("statusBarsPadding", "navigationBarsPadding", "systemBarsPadding", "windowInsetsPadding", "consumeWindowInsets")
            .forEach {
                assertFalse(
                    "容器自己不许取系统栏内边距（$it）：那是宿主根容器的事 —— 状态栏那一截保持不透明",
                    body.contains(it),
                )
            }
    }

    // ── ④ 裸顶栏只许出现在登记的例外里 ─────────────────────────────────────

    @Test
    fun `裸顶栏只许出现在登记的例外里`() {
        val callers = ktFiles()
            .filter { it.path != headerPath && codeOnly(it.readText()).contains("PageHeaderCards(") }
            .map { key(it) }
            .toSet()
        assertEquals(
            "这些文件直接调了裸顶栏 PageHeaderCards：页面顶栏只许走 PageHeaderScaffold（图片查看器是登记的例外）",
            emptySet<String>(),
            callers - bareHeaderAllowed,
        )
        assertEquals(
            "存量清单里的文件已经不再直接调 PageHeaderCards，请从 bareHeaderAllowed 里删掉",
            emptySet<String>(),
            bareHeaderAllowed - callers,
        )
    }

    // ── ⑤ 状态栏那一截保持不透明 ────────────────────────────────────────────

    @Test
    fun `用容器的页面_根容器先画页面底再取状态栏内边距`() {
        val problems = mutableListOf<String>()
        ktFiles().forEach { file ->
            val code = codeOnly(file.readText())
            Regex("""\bPageHeaderScaffold\s*\(""").findAll(code).forEach { m ->
                val body = enclosingTopLevelFun(code, m.range.first) ?: return@forEach
                val statusAt = body.indexOf("statusBarsPadding()")
                if (statusAt < 0) return@forEach
                if (body.indexOf("background(") !in 0 until statusAt) {
                    problems += "${key(file)}:${lineOf(code, m.range.first)} 所在函数里，background( 没有排在 statusBarsPadding() 之前"
                }
            }
        }
        assertEquals(
            "状态栏那一截必须保持不透明：根容器先画页面底（background），再取状态栏内边距",
            emptyList<String>(),
            problems,
        )
    }

    /** `open`（一个 `(`）配平的右括号下标；没配平就抛错。 */
    private fun matchingParen(code: String, open: Int): Int {
        var depth = 0
        for (i in open until code.length) {
            when (code[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        throw AssertionError("括号没有配平")
    }

    // ── ⑥ 试点页：个人主页四个 Tab 都接了顶栏留白 ──────────────────────────

    @Test
    fun `个人主页四个 Tab 都接了顶栏留白`() {
        val profile = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        val profileCode = codeOnly(profile)
        val subPages = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
        listOf(
            "ProfileTab.Overview -> ProfileOverview(",
            "ProfileTab.Repositories -> ProfileRepositories(",
            "ProfileTab.Activity -> ProfileActivity(",
            "ProfileTab.Settings -> SettingsScreen(",
        ).forEach { anchor ->
            val start = profile.indexOf(anchor)
            assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
            // 概览那一处是多行调用，所以取整段实参而不是那一行。
            val call = profile.substring(start, matchingParen(profileCode, start + anchor.length - 1) + 1)
            assertTrue("个人主页的 `$anchor` 没有接顶栏留白（contentPadding = pv）", call.contains("contentPadding = "))
        }
        listOf(
            profile to "fun ProfileOverview(",
            profile to "fun ProfileRepositories(",
            profile to "fun ProfileActivity(",
            subPages to "fun SettingsScreen(",
        ).forEach { (src, anchor) ->
            val start = src.indexOf(anchor)
            assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
            val params = src.substring(start, src.indexOf("\n) {", start))
            assertTrue("$anchor 要有 contentPadding: PaddingValues 形参", params.contains("contentPadding: PaddingValues"))
        }
        val main = profile.substringAfter("ProfileRoute.Main ->").substringBefore("SpringCoverSwitcher(")
        assertTrue("个人主页顶栏要走 PageHeaderScaffold", main.contains("PageHeaderScaffold("))
        assertFalse("个人主页顶栏又退回裸顶栏", main.contains("PageHeaderCards("))
    }
}
