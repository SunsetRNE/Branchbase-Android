package com.branchbase.terminal

import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 指令手册 `docs/manual/terminal/commands.md` §4「命令一览」必须与 `bridge help --json` 逐条一致：
 * 桥有的每种命令形式手册里都有，手册里也没有多余的行。
 *
 * 以后每加一条桥命令、改一个选项名，漏改手册这条钉子就红 —— 手册与 `bridge help` 是同一份内容的两种形态。
 *
 * 本机只改了手册、没动代码时，Gradle 不会重跑这个测试任务（手册不是它的输入），要加 `--rerun`；CI 每次都是全新运行。
 */
class TerminalManualCommandsTest {

    /** `bridge help` 用不到本机动作，给一个什么都不做的。 */
    private object NoLocalActions : TerminalBridgeLocalActions {
        override fun isFocused(): Boolean = false
        override fun focusedActivity(): android.app.Activity? = null
        override fun clipGet(): String? = null
        override fun clipSet(text: String) = Unit
        override fun notify(title: String?, text: String): Boolean = false
    }

    /** 仓库根目录：从测试的工作目录（`:app`）往上找到有 `settings.gradle.kts` 的那一层。 */
    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        while (!File(dir, "settings.gradle.kts").isFile) {
            dir = dir.parentFile ?: error("从 ${System.getProperty("user.dir")} 往上找不到仓库根目录")
        }
        return dir
    }

    /** 手册 §4 表格第一列的用法串（表格里为了不撞列分隔符写成的 `\|` 还原成 `|`）。 */
    private fun manualForms(): List<String> {
        val text = File(repoRoot(), "docs/manual/terminal/commands.md").readText(Charsets.UTF_8)
        val section = text.substringAfter("## 4. 命令一览").substringBefore("\n## ")
        val rows = section.lines().map { it.trim() }.filter { it.startsWith("| `") }
        return rows.map { it.removePrefix("| `").substringBefore("` |").replace("\\|", "|") }
    }

    /** `bridge help --json` 里每条命令的每种形式。 */
    private fun bridgeForms(): List<String> {
        val reply = runBlocking { TerminalBridgeCommands.run("bridge", listOf("help", "--json"), null, NoLocalActions) }
        assertEquals("bridge help --json 的退出码", 0, reply.exitCode)
        val commands = JSONObject(reply.body).getJSONArray("commands")
        return (0 until commands.length()).flatMap { index ->
            commands.getJSONObject(index).getString("usage").split(" | ")
        }
    }

    @Test
    fun `手册的命令一览与 bridge help 逐条一致`() {
        val manual = manualForms()
        val bridge = bridgeForms()
        assertTrue("手册 §4 里没解析出命令行", manual.isNotEmpty())
        assertEquals("bridge help 有、手册没有：${bridge - manual.toSet()}", emptyList<String>(), bridge - manual.toSet())
        assertEquals("手册有、bridge help 没有：${manual - bridge.toSet()}", emptyList<String>(), manual - bridge.toSet())
        assertEquals("手册 §4 里有重复的行", bridge.size, manual.size)
    }
}
