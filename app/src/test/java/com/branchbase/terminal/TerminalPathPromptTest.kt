package com.branchbase.terminal

import java.io.File
import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TerminalPathPrompt] 的钉子：与 shell 侧 `terminal/src/main/assets/terminal_mkshrc` 按同一份用例逐条对齐。
 *
 * 用例在 `app/src/test/resources/prompt-cases.json`（由工作区的 `mksh-lab.py gen-cases` 生成）。
 * 同一个文件既喂给这里，也喂给 shell 侧的对照实验：那边用伪终端起真 mksh、逐条比对它打印的提示符。
 * 两边都过，App 里的会话浮窗 / 通知与终端里的提示符才是同一套规则。
 *
 * 放在 `:app` 的单测里是因为 CI 只跑 `:app` 的单测（与 [PromptEraseRestorerTest] 同款理由）。
 */
class TerminalPathPromptTest {

    private val doc: JSONObject = JSONObject(
        requireNotNull(javaClass.getResourceAsStream("/prompt-cases.json")).reader(Charsets.UTF_8).readText(),
    )

    /** 按用例文件里的布局搭一棵假的家目录，跑完删掉。 */
    private fun withTree(block: (File) -> Unit) {
        val home = Files.createTempDirectory("prompt-home").toFile()
        try {
            val tree = doc.getJSONArray("tree")
            for (index in 0 until tree.length()) {
                val entry = tree.getJSONObject(index)
                if (entry.has("dir")) {
                    File(home, entry.getString("dir")).mkdirs()
                } else {
                    val file = File(home, entry.getString("file"))
                    file.parentFile.mkdirs()
                    file.writeText(entry.getString("text"))
                }
            }
            block(home)
        } finally {
            home.deleteRecursively()
        }
    }

    private fun expand(path: String?, home: File): String? = when {
        path == null -> null
        path == "~" -> home.path
        path.startsWith("~/") -> home.path + path.removePrefix("~")
        else -> path
    }

    private fun optional(json: JSONObject, key: String): String? =
        if (json.isNull(key)) null else json.getString(key)

    @Test
    fun `共享用例逐条对齐`() {
        withTree { home ->
            val cases = doc.getJSONArray("cases")
            assertTrue("用例不该是空的", cases.length() > 0)
            for (index in 0 until cases.length()) {
                val case = cases.getJSONObject(index)
                val name = case.getString("name")
                val cwd = expand(case.getString("cwd"), home)!!
                val repo = expand(optional(case, "repo"), home)
                val branch = optional(case, "branch")
                val columns = case.getInt("cols")
                // 仓库根与分支从文件系统读出来（shell 侧也是这么找的）
                assertEquals("$name：仓库根", repo, TerminalPathPrompt.repoRoot(cwd))
                if (repo != null) assertEquals("$name：分支", branch, TerminalPathPrompt.branch(repo))
                val prompt = TerminalPathPrompt.prompt(
                    cwd = cwd,
                    home = home.path,
                    repoRoot = repo,
                    branch = branch,
                    exitCode = case.getInt("code"),
                    columns = columns,
                    asciiOnly = !case.getBoolean("utf"),
                )
                assertEquals("$name（$columns 列）", case.getString("expect"), prompt.text)
            }
        }
    }

    @Test
    fun `浮窗与通知用的标签只有路径与分支`() {
        withTree { home ->
            val repo = File(home, "workspace/branchbase").path
            val deep = File(repo, "termlib/src/main/java").path
            // 仓库根：预算 22 时中间段缩首字符后连分支一起放得下（21 列）；预算 20 时分支先让掉
            assertEquals(
                "~/w/branchbase (main)",
                TerminalPathPrompt.label(repo, home.path, repo, "main", budget = 22).text,
            )
            assertEquals("~/w/branchbase", TerminalPathPrompt.label(repo, home.path, repo, "main", budget = 20).text)
            // 预算给到下限（14）为止：路径本身 14 列，不会再缩
            assertEquals("~/w/branchbase", TerminalPathPrompt.label(repo, home.path, repo, "main", budget = 10).text)
            // 仓库里五层深：预算 25 时中间段缩首字符后刚好（25 列）；预算 22 连它也放不下，只留末段
            assertEquals(
                "~/w/branchbase/t/s/m/java",
                TerminalPathPrompt.label(deep, home.path, repo, "main", budget = 25).text,
            )
            assertEquals(".../java", TerminalPathPrompt.label(deep, home.path, repo, "main", budget = 22).text)
            assertTrue(TerminalPathPrompt.label(repo, home.path, repo, "main", budget = 22).spans.none {
                it.role == TerminalPathPrompt.Role.PROMPT || it.role == TerminalPathPrompt.Role.EXIT_CODE
            })
        }
    }

    @Test
    fun `角色的语义`() {
        withTree { home ->
            val repo = File(home, "workspace/branchbase").path
            // 50 列（预算 30）：带退出码与分支的完整路径 36 列放不下，中间段缩首字符后 28 列放得下。
            // 45 列（预算 25）下 28 列也放不下，按让路顺序先去掉分支 —— 见共享用例「五层深，Ctrl+C」。
            val failed = TerminalPathPrompt.prompt(repo, home.path, repo, "main", exitCode = 130, columns = 50)
            assertEquals("130 ~/w/branchbase (main) $ ", failed.text)
            assertEquals("130", failed.exitCode)
            assertEquals("main", failed.branch)
            assertEquals(1, failed.level)
            assertEquals(TerminalPathPrompt.Role.EXIT_CODE, failed.spans.first().role)
            assertTrue(failed.spans.any { it.role == TerminalPathPrompt.Role.REPO_ROOT && it.text == "branchbase" })
            assertTrue(failed.spans.any { it.role == TerminalPathPrompt.Role.BRANCH && it.text == "main" })
            assertEquals(TerminalPathPrompt.Role.PROMPT, failed.spans.last().role)

            val ok = TerminalPathPrompt.prompt(home.path, home.path, null, null, exitCode = 0, columns = 45)
            assertEquals("~ $ ", ok.text)
            assertNull(ok.exitCode)
            assertNull(ok.branch)
            assertEquals(0, ok.level)

            val deep = File(repo, "termlib/src/main/java").path
            val elided = TerminalPathPrompt.prompt(deep, home.path, repo, "main", exitCode = 0, columns = 45)
            assertEquals(".../java $ ", elided.text)
            assertEquals(3, elided.level)
            assertEquals(TerminalPathPrompt.Role.ELISION, elided.spans.first().role)
        }
    }

    @Test
    fun `宽度按显示列算`() {
        assertEquals(2, TerminalPathPrompt.displayWidth("ab"))
        assertEquals(4, TerminalPathPrompt.displayWidth("中文"))
        assertEquals(2, TerminalPathPrompt.displayWidth("é"))
        assertEquals(2, TerminalPathPrompt.displayWidth("…"))
        // 深中文路径：完整 34 列放不进 25 列的预算，中间段缩首字符后 24 列放得下
        withTree { home ->
            val deep = File(home, "文档/项目/需求/设计/评审/终稿").path
            assertEquals(
                "~/文/项/需/设/评/终稿 $ ",
                TerminalPathPrompt.prompt(deep, home.path, null, null, exitCode = 0, columns = 45).text,
            )
        }
    }

    @Test
    fun `非 UTF 模式把非 ASCII 字符换成问号`() {
        withTree { home ->
            val cjk = File(home, "文档/项目").path
            assertEquals(
                "~/?/? $ ",
                TerminalPathPrompt.prompt(cjk, home.path, null, null, exitCode = 0, columns = 45, asciiOnly = true).text,
            )
        }
    }

    @Test
    fun `工作目录换成以家目录为前缀的写法`() {
        val home = "/data/user/0/pkg/files/home"
        val other = "/data/data/pkg/files/home"
        // 内核报告的是另一个挂载点下的同一个目录：家目录本身、家目录下、都没有这三种
        val same = { a: String, b: String -> a == other && b == home }
        assertEquals(home, TerminalPathPrompt.underHome(other, home, same))
        assertEquals("$home/r/termlib", TerminalPathPrompt.underHome("$other/r/termlib", home, same))
        assertEquals("/system/bin", TerminalPathPrompt.underHome("/system/bin", home, same))
        // 本来就在家目录下：原样返回，不去比
        assertEquals("$home/r", TerminalPathPrompt.underHome("$home/r", home) { _, _ -> error("不该比较") })
        // 名字像家目录但不是同一个目录（比不出「同一个」）：原样返回
        assertEquals("/x/files/home/r", TerminalPathPrompt.underHome("/x/files/home/r", home) { _, _ -> false })
    }

    @Test
    fun `终端预算与 rc 一致`() {
        assertEquals(25, TerminalPathPrompt.terminalBudget(45))
        assertEquals(14, TerminalPathPrompt.terminalBudget(30))
        assertEquals(14, TerminalPathPrompt.terminalBudget(5))
    }
}
