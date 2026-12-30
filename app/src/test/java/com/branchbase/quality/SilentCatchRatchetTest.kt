package com.branchbase.quality

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 静默兜底棘轮（versionCode 787）。
 *
 * 规则：`docs/specs/agent-constraints.md` §四 —— 结果被忽略的兜底必须留痕。
 * 这里扫各模块 `src/main/java` 里的 `runCatching { … }`，找出**结果被忽略**的那些（语句位置、后面没有链式调用），
 * 与基线 `src/test/resources/silent-catch-baseline.tsv` 逐条核对：
 *
 * - 源码里有、基线里没有 → 红：新增的静默兜底必须先登记（留痕后登记 B，或由用户登记 A）；
 * - 基线里有、源码里没有 → 红：条目过期，删掉；键变了就按新键重新登记；
 * - 类别：C 不许进基线；B 必须有注释（`runCatching` 上面一行，或 `runCatching` / 收尾那一行行尾）；
 *   A 的理由里要写 `EXEMPTED #n` 且落地说明 §六 里真有这一条；D 的数量必须等于 [D_CEILING]（基线里 D 变少时同步调低）；
 * - 理由不能空。
 *
 * 基线不存在时按当前源码生成一份（全部 D）并失败 —— 生成出来的是清单，不是结论，逐条看过再填类别与理由。
 *
 * 键 = 模块内相对路径 + `runCatching` 那一行去首尾空白后的原文（制表符换成空格）+「#n」（同一文件里同文行的第 n 次）。
 * 不带行号：别处的行增删不影响匹配。
 *
 * 第一版只管 `runCatching`；`catch` 块靠评审。只扫 `src/main/java`。
 */
class SilentCatchRatchetTest {

    private data class Site(val path: String, val key: String, val line: Int, val traced: Boolean)
    private data class Entry(val path: String, val key: String, val klass: String, val reason: String)

    private companion object {
        /** D（未盘点 / 尚未留痕）的条数：基线里 D 变少时同步调低，不许调高；核对时必须与基线里的 D 条数相等。 */
        const val D_CEILING = 88

        val MODULES = listOf(
            "app", "core-json", "downloader", "editor", "feature-browse", "fonts", "imageviewer",
            "joblogs", "messages", "terminal", "theme-api", "translate", "translate-onnx", "ui-kit",
        )
        val BASELINE = File("src/test/resources/silent-catch-baseline.tsv")
        val DOC = File("../docs/specs/agent-constraints.md")
        const val EXEMPTED_HEADING = "## 六、EXEMPTED 登记"
        const val NEXT_HEADING = "## 七、"
        val HEADER = """
            # 静默兜底基线（versionCode 787）。规则见 docs/specs/agent-constraints.md §四；由 SilentCatchRatchetTest 逐条核对。
            # 列（制表符分隔）：路径 / 键 / 类别 / 理由
            # 键 = runCatching 那一行去首尾空白后的原文（制表符换成空格）+「 #n」= 同一文件里同文行的第 n 次出现。不带行号。
            # 类别：A 有意设计的产品降级（理由里写 EXEMPTED #n，且落地说明 §六 真有这一条）
            #       B 合法的异常恢复（runCatching 上面一行或 runCatching / 收尾那一行有注释，写明为什么可以不管）
            #       C 缺口（不许进基线：先修，留痕或排期）
            #       D 未盘点 / 尚未留痕（数量不许超过 SilentCatchRatchetTest.D_CEILING）
            # 改源码时：多出一处 → 先留痕再登记；少了一处 → 删掉那一行；D 变少 → 同步调低 D_CEILING。
        """.trimIndent() + "\n"
    }

    // ───────────────── 扫描 ─────────────────

    private fun scan(): List<Site> {
        val sites = mutableListOf<Site>()
        MODULES.forEach { module ->
            val root = if (module == "app") File("src/main/java") else File("../$module/src/main/java")
            assertTrue("找不到模块源码目录：${root.absolutePath}", root.isDirectory)
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
                val src = file.readText()
                val masked = Scanner.mask(src)
                val bare = Scanner.bare(masked.code)
                if (bare.isEmpty()) return@forEach
                val lines = src.split('\n')
                val seen = mutableMapOf<String, Int>()
                bare.forEach { (s, _, k) ->
                    val ls = Scanner.lineIndex(src, s)
                    val text = lines[ls].trim().replace('\t', ' ')
                    val nth = (seen[text] ?: 0) + 1
                    seen[text] = nth
                    sites += Site(
                        path = "$module/src/main/java/" + file.relativeTo(root).path,
                        key = "$text #$nth",
                        line = ls + 1,
                        traced = Scanner.hasTrace(src, masked, s, k),
                    )
                }
            }
        }
        return sites.sortedWith(compareBy({ it.path }, { it.line }))
    }

    // ───────────────── 核对 ─────────────────

    /** 返回所有问题；空表示基线与源码、落地说明一致。 */
    private fun verify(sites: List<Site>, baseline: String, doc: String, ceiling: Int = D_CEILING): List<String> {
        val problems = mutableListOf<String>()
        val entries = mutableListOf<Entry>()
        baseline.lines().forEachIndexed { i, line ->
            if (line.isBlank() || line.trimStart().startsWith("#")) return@forEachIndexed
            val cells = line.split('\t')
            if (cells.size != 4) {
                problems += "基线第 ${i + 1} 行不是 4 列（路径 / 键 / 类别 / 理由，制表符分隔）：$line"
                return@forEachIndexed
            }
            entries += Entry(cells[0], cells[1], cells[2].trim(), cells[3].trim())
        }
        val siteByKey = sites.associateBy { it.path to it.key }
        val entryByKey = entries.groupBy { it.path to it.key }
        entryByKey.filterValues { it.size > 1 }.forEach { (k, _) ->
            problems += "基线里重复登记：${k.first}  ${k.second}"
        }
        sites.filter { (it.path to it.key) !in entryByKey }.forEach {
            problems += "源码里有、基线里没有（先留痕再登记 B，或由用户登记 A；确实没盘点就登记 D）：" +
                "${it.path}:${it.line}  ${it.key}"
        }
        entries.filter { (it.path to it.key) !in siteByKey }.forEach {
            problems += "基线里有、源码里没有（删掉这一行；键变了就按新键重新登记）：${it.path}  ${it.key}"
        }
        if (!doc.contains(EXEMPTED_HEADING)) {
            problems += "落地说明里找不到「$EXEMPTED_HEADING」"
        }
        val exempted = Regex("""(?m)^\|\s*(\d+)\s*\|""")
            .findAll(doc.substringAfter(EXEMPTED_HEADING).substringBefore(NEXT_HEADING))
            .map { it.groupValues[1] }
            .toSet()
        var dCount = 0
        entries.forEach { e ->
            val where = "${e.path}  ${e.key}"
            when (e.klass) {
                "A" -> {
                    val id = Regex("""EXEMPTED #(\d+)""").find(e.reason)?.groupValues?.get(1)
                    if (id == null) problems += "A 类的理由里要写 EXEMPTED #n：$where"
                    else if (id !in exempted) problems += "A 类引用的 EXEMPTED #$id 在落地说明 §六 里没有：$where"
                }
                "B" -> {
                    val site = siteByKey[e.path to e.key]
                    if (site != null && !site.traced) {
                        problems += "B 类要在 runCatching 上面一行或 runCatching / 收尾那一行有注释，写明为什么可以不管：$where"
                    }
                }
                "D" -> dCount++
                "C" -> problems += "C（缺口）不许进基线，先修（留痕或排期）：$where"
                else -> problems += "类别只能是 A / B / D：$where（写的是 ${e.klass}）"
            }
            if (e.reason.isEmpty()) problems += "理由不能空：$where"
        }
        if (dCount > ceiling) problems += "D 有 $dCount 条，超过上限 $ceiling（D 只许减不许增）"
        else if (dCount < ceiling) problems += "D 有 $dCount 条，上限还是 $ceiling：基线里 D 变少时要同步调低 D_CEILING"
        return problems
    }

    @Test
    fun `静默兜底与基线逐条一致`() {
        val sites = scan()
        if (!BASELINE.isFile) {
            BASELINE.parentFile?.mkdirs()
            BASELINE.writeText(
                HEADER + sites.joinToString("\n") { "${it.path}\t${it.key}\tD\t未盘点（787 生成，待逐条看）" } + "\n",
            )
            fail(
                "基线不存在：已按当前源码生成 ${sites.size} 条到 ${BASELINE.path}，全部标 D。" +
                    "逐条看过、填好类别与理由后重跑。",
            )
        }
        assertTrue("找不到落地说明：${DOC.absolutePath}", DOC.isFile)
        val problems = verify(sites, BASELINE.readText(), DOC.readText())
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    // ───────────────── 棘轮自己 ─────────────────

    @Test
    fun `棘轮对每一种违规都报得出来`() {
        val doc = "$EXEMPTED_HEADING\n\n| # | 范围 | 理由 | 批准人 | 受影响约束 | 复核条件 |\n" +
            "|---|---|---|---|---|---|\n| 1 | x | y | 用户 | z | w |\n\n$NEXT_HEADING\n"
        val a = Site("app/src/main/java/a.kt", "runCatching { a() } #1", 3, traced = true)
        val b = Site("app/src/main/java/b.kt", "runCatching { b() } #1", 4, traced = true)
        val c = Site("app/src/main/java/c.kt", "runCatching { c() } #1", 5, traced = false)
        val sites = listOf(a, b, c)
        fun row(s: Site, klass: String, reason: String) = "${s.path}\t${s.key}\t$klass\t$reason"
        fun baseline(vararg rows: String) = rows.joinToString("\n") + "\n"
        val ok = baseline(row(a, "A", "EXEMPTED #1：抓现场"), row(b, "B", "注释已说明"), row(c, "D", "未盘点"))
        fun problemsOf(text: String, list: List<Site> = sites, ceiling: Int = 1) =
            verify(list, text, doc, ceiling)

        assertEquals("合规的基线不该报任何问题", emptyList<String>(), verify(sites, ok, doc, ceiling = 1))

        // 新增一处没登记
        val newcomer = Site("app/src/main/java/d.kt", "runCatching { d() } #1", 1, traced = false)
        assertTrue(problemsOf(ok, sites + newcomer).any { it.contains("d.kt") && it.contains("基线里没有") })
        // 条目过期（基线里有、源码里没有）
        val gone = Site("app/src/main/java/e.kt", "runCatching { e() } #1", 1, traced = false)
        assertTrue(problemsOf(ok + row(gone, "D", "已经删掉的兜底")).any { it.contains("e.kt") && it.contains("源码里没有") })
        // C 进基线
        assertTrue(
            problemsOf(baseline(row(a, "A", "EXEMPTED #1：抓现场"), row(b, "B", "注释已说明"), row(c, "C", "缺口")))
                .any { it.contains("C（缺口）不许进基线") },
        )
        // D 超过上限
        assertTrue(problemsOf(ok, ceiling = 0).any { it.contains("超过上限") })
        // D 变少没同步调低上限（797：794、796 两次都差点漏掉，全靠人算）
        assertTrue(problemsOf(ok, ceiling = 2).any { it.contains("同步调低") })
        // 理由为空
        assertTrue(
            problemsOf(baseline(row(a, "A", "EXEMPTED #1：抓现场"), row(b, "B", "注释已说明"), row(c, "D", "")))
                .any { it.contains("理由不能空") },
        )
        // A 引用的 EXEMPTED 不存在 / 没写
        assertTrue(
            problemsOf(baseline(row(a, "A", "EXEMPTED #9：不存在"), row(b, "B", "注释已说明"), row(c, "D", "未盘点")))
                .any { it.contains("EXEMPTED #9") },
        )
        assertTrue(
            problemsOf(baseline(row(a, "A", "抓现场"), row(b, "B", "注释已说明"), row(c, "D", "未盘点")))
                .any { it.contains("要写 EXEMPTED #n") },
        )
        // B 没有注释
        assertTrue(
            problemsOf(baseline(row(a, "A", "EXEMPTED #1：抓现场"), row(b, "D", "未盘点"), row(c, "B", "想登记成 B")))
                .any { it.contains("B 类要") },
        )
        // 重复登记 / 类别写错 / 列数不对
        assertTrue(problemsOf(ok + row(b, "B", "重复")).any { it.contains("重复登记") })
        assertTrue(
            problemsOf(baseline(row(a, "A", "EXEMPTED #1：抓现场"), row(b, "B", "注释已说明"), row(c, "X", "未盘点")))
                .any { it.contains("类别只能是") },
        )
        assertTrue(problemsOf("这一行不是四列\n").any { it.contains("不是 4 列") })
    }

    @Test
    fun `扫描器认得出哪些 runCatching 的结果被忽略`() {
        val src = listOf(
            "fun f() {",
            "    runCatching { a() }",
            "    runCatching { b() }.getOrNull()",
            "    runCatching { c() }",
            "        .onFailure { log(it) }",
            "    val x = runCatching { d() }",
            "    launch { runCatching { e() } }",
            "    foo(",
            "        runCatching { g() },",
            "    )",
            "    val y =",
            "        runCatching { h() }",
            "    // runCatching { i() }",
            "    val s = \"runCatching { j() }\"",
            "    if (runCatching { k() }.isSuccess) return",
            "    val t = \"\"\"runCatching { l() }\"\"\"",
            "    val u = \"\"\"\${runCatching { m() }.getOrNull()}\"\"\"",
            "    launch { return@launch runCatching { n() } }",
            "}",
        ).joinToString("\n")
        val lines = src.split('\n')
        val found = Scanner.bare(Scanner.mask(src).code).map { lines[Scanner.lineIndex(src, it.first)].trim() }
        assertEquals(
            listOf(
                "runCatching { a() }",
                "launch { runCatching { e() } }",
                "launch { return@launch runCatching { n() } }",
            ),
            found,
        )
    }

    @Test
    fun `扫描器分得清注释与字符串，认得留痕注释`() {
        val src = listOf(
            "fun f() {",
            "    /* runCatching { p() } */",
            "    val c = '{'",
            "    val u = \"https://example.com/a\"",
            "    runCatching { q() } // 收尾，失败无妨",
            "    // 尽力而为：删不掉下次再来",
            "    runCatching { r() }",
            "    runCatching { s() }",
            "}",
        ).joinToString("\n")
        val masked = Scanner.mask(src)
        val bare = Scanner.bare(masked.code)
        assertEquals("p 在块注释里；q / r / s 是三处静默兜底", 3, bare.size)
        assertEquals(
            "q 行尾有注释、r 上面有注释、s 都没有（s 上一行没有注释；q 上一行的 https:// 是字符串不是注释）",
            listOf(true, true, false),
            bare.map { Scanner.hasTrace(src, masked, it.first, it.third) },
        )
    }

    // ───────────────── 扫描器 ─────────────────

    private object Scanner {
        private const val CODE = 0
        private const val STRING = 1
        private const val RAW = 2

        /** 后面紧跟这些字符说明结果被用掉了（链式调用 / 作为参数 / 参与运算），不是静默兜底。 */
        private const val NOT_BARE_AFTER = ".,)]?=&+-|!<>*/%:"

        /** 上一行以这些字符结尾说明这一行是上一行的续行（`=` / `(` / `,` / 运算符 …）。`->` 除外，那是 lambda 开头。 */
        private const val CONTINUES_PREV = "=+(,-*/%?:&|!"

        private val CALL = Regex("(?<![\\w.@])runCatching\\b")
        private val LABEL = Regex("\\w+@$")
        private val RETURN_LABEL = Regex("return@\\w+$")

        /**
         * 两份与原文等长的文本：
         * [code] 把注释和字符串字面量都换成空格（字符串模板里的表达式留着当代码），用来找 `runCatching` 与配对花括号；
         * [withComments] 只把字符串字面量换成空格、注释留着，用来看某一行有没有真注释。
         */
        class Masked(val code: String, val withComments: String)

        fun mask(src: String): Masked {
            val n = src.length
            val out = src.toCharArray()
            val keep = src.toCharArray()
            val mode = ArrayDeque<Int>()
            val depth = ArrayDeque<Int>()
            mode.addLast(CODE)
            depth.addLast(0)
            fun blank(k: Int) {
                if (src[k] != '\n') {
                    out[k] = ' '
                    keep[k] = ' '
                }
            }
            var i = 0
            while (i < n) {
                when (mode.last()) {
                    CODE -> {
                        val c = src[i]
                        when {
                            src.startsWith("//", i) -> {
                                var j = src.indexOf('\n', i)
                                if (j < 0) j = n
                                for (k in i until j) if (src[k] != '\n') out[k] = ' '
                                i = j
                            }
                            src.startsWith("/*", i) -> {
                                var d = 1
                                var j = i + 2
                                while (j < n && d > 0) {
                                    when {
                                        src.startsWith("/*", j) -> { d++; j += 2 }
                                        src.startsWith("*/", j) -> { d--; j += 2 }
                                        else -> j++
                                    }
                                }
                                for (k in i until minOf(j, n)) if (src[k] != '\n') out[k] = ' '
                                i = j
                            }
                            src.startsWith("\"\"\"", i) -> { mode.addLast(RAW); depth.addLast(0); i += 3 }
                            c == '"' -> { mode.addLast(STRING); depth.addLast(0); i++ }
                            c == '\'' -> {
                                var j = i + 1
                                j = if (j < n && src[j] == '\\') j + 2 else j + 1
                                if (j < n && src[j] == '\'') j++
                                for (k in i until minOf(j, n)) blank(k)
                                i = j
                            }
                            c == '{' -> { depth.addLast(depth.removeLast() + 1); i++ }
                            c == '}' -> {
                                if (depth.last() == 0 && mode.size > 1) {
                                    mode.removeLast()
                                    depth.removeLast()
                                } else {
                                    depth.addLast(depth.removeLast() - 1)
                                }
                                i++
                            }
                            else -> i++
                        }
                    }
                    STRING -> {
                        val c = src[i]
                        when {
                            c == '\\' -> {
                                blank(i)
                                if (i + 1 < n) blank(i + 1)
                                i += 2
                            }
                            src.startsWith("\${", i) -> { mode.addLast(CODE); depth.addLast(0); i += 2 }
                            c == '"' -> { mode.removeLast(); depth.removeLast(); i++ }
                            else -> { blank(i); i++ }
                        }
                    }
                    else -> {
                        when {
                            src.startsWith("\"\"\"", i) -> { mode.removeLast(); depth.removeLast(); i += 3 }
                            src.startsWith("\${", i) -> { mode.addLast(CODE); depth.addLast(0); i += 2 }
                            else -> { blank(i); i++ }
                        }
                    }
                }
            }
            return Masked(String(out), String(keep))
        }

        /** [code]（已屏蔽注释与字符串）里结果被忽略的 `runCatching { … }`：返回（runCatching 位置，左花括号，右花括号）。 */
        fun bare(code: String): List<Triple<Int, Int, Int>> {
            val found = mutableListOf<Triple<Int, Int, Int>>()
            for (match in CALL.findAll(code)) {
                val s = match.range.first
                var j = match.range.last + 1
                while (j < code.length && code[j].isWhitespace()) j++
                if (j < code.length && code[j] == '(') {
                    j++
                    while (j < code.length && code[j].isWhitespace()) j++
                }
                if (j >= code.length || code[j] != '{') continue
                var d = 0
                var k = j
                while (k < code.length) {
                    if (code[k] == '{') d++
                    else if (code[k] == '}') {
                        d--
                        if (d == 0) break
                    }
                    k++
                }
                if (k >= code.length) continue
                var n = k + 1
                while (n < code.length && code[n].isWhitespace()) n++
                if (n < code.length && code[n] in NOT_BARE_AFTER) continue
                val lineStart = code.lastIndexOf('\n', s) + 1
                val prefix = code.substring(lineStart, s).trimEnd()
                if (prefix.isNotEmpty()) {
                    val atStatementStart = prefix.endsWith(";") || prefix.endsWith("{") || prefix.endsWith("->") ||
                        LABEL.containsMatchIn(prefix) || RETURN_LABEL.containsMatchIn(prefix)
                    if (!atStatementStart) continue
                } else {
                    var p = lineStart - 1
                    while (p >= 0 && code[p].isWhitespace()) p--
                    if (p >= 0) {
                        val prev = code.substring(code.lastIndexOf('\n', p) + 1, p + 1).trimEnd()
                        if (prev.isNotEmpty() && !prev.endsWith("->") && prev.last() in CONTINUES_PREV) continue
                    }
                }
                found += Triple(s, j, k)
            }
            return found
        }

        fun lineIndex(src: String, pos: Int): Int = src.substring(0, pos).count { it == '\n' }

        /** 留痕注释：`runCatching` 上面一行是注释，或 `runCatching` / 收尾那一行行尾有注释。 */
        fun hasTrace(src: String, masked: Masked, s: Int, k: Int): Boolean {
            val lines = src.split('\n')
            val commentLines = masked.withComments.split('\n')
            val ls = lineIndex(src, s)
            val le = lineIndex(src, k)
            if (commentLines[ls].contains("//") || commentLines[le].contains("//")) return true
            if (ls == 0) return false
            val above = lines[ls - 1].trim()
            return above.startsWith("//") || above.startsWith("*") || above.startsWith("/*")
        }
    }
}
