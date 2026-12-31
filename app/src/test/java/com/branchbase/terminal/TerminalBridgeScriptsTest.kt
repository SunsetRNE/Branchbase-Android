package com.branchbase.terminal

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力桥的客户端：分发器脚本 + `FPATH` 里的函数定义 —— 装进 `$HOME` 的内容、重复安装的行为。
 *
 * 客户端与服务端协议（[TerminalBridgeProtocol]）是**手工对齐**的两头，所以这里把脚本里那几行关键字节钉住；
 * 真机上的端到端（mksh 自动装载、`nc -U`、`printf '%s\0'`）另在 `terminal-design.md` §6 里记了验收。
 */
class TerminalBridgeScriptsTest {

    private fun withHome(block: (File) -> Unit) {
        val home = Files.createTempDirectory("bridge-home").toFile()
        try {
            block(home)
        } finally {
            home.deleteRecursively()
        }
    }

    private fun bin(home: File): File = File(home, TerminalBridgeScripts.BIN_DIR)

    @Test
    fun installWritesTheDispatcherAndEveryFunction() {
        withHome { home ->
            val dir = TerminalBridgeScripts.install(home)
            assertEquals(bin(home).path, dir.path)
            assertTrue(dir.isDirectory)
            assertEquals(TerminalBridgeScripts.DISPATCHER, File(home, TerminalBridgeScripts.DISPATCHER_PATH).readText())
            TerminalBridgeScripts.COMMANDS.forEach { name ->
                val file = File(dir, name)
                assertTrue("$name 没装上", file.isFile)
                assertEquals(TerminalBridgeScripts.shim(name), file.readText())
            }
        }
    }

    @Test
    fun reinstallLeavesUnchangedFilesAloneAndRepairsEditedOnes() {
        withHome { home ->
            TerminalBridgeScripts.install(home)
            val dispatcher = File(home, TerminalBridgeScripts.DISPATCHER_PATH)
            val repo = File(bin(home), "repo")
            // 模拟「用户改过 repo」与「时间流逝」：没改的文件不该被重写，改过的要被应用收回
            repo.writeText("repo() { echo mine; }\n")
            val before = dispatcher.lastModified() - 60_000L
            assertTrue(dispatcher.setLastModified(before))
            TerminalBridgeScripts.install(home)
            assertEquals("没改过的文件不重写", before, dispatcher.lastModified())
            assertEquals(TerminalBridgeScripts.shim("repo"), repo.readText())
        }
    }

    @Test
    fun dispatcherSpeaksTheProtocol() {
        val script = TerminalBridgeScripts.DISPATCHER
        assertTrue(script.startsWith("#!/system/bin/sh\n"))
        // 一行头（协议版本 + 命令名 + 参数个数），参数各带一个 NUL
        assertTrue(script.contains("""printf 'BB1 %s %d\n' "${'$'}cmd" "$#""""))
        assertTrue(script.contains("""printf '%s\0' "${'$'}@""""))
        assertTrue(script.contains("""printf 'BB1 %s 0\n' "${'$'}cmd""""))
        // 命令名就是第一个参数；不带参数时是 help
        assertTrue(script.contains("""cmd=${'$'}1"""))
        assertTrue(script.contains("shift"))
        assertTrue(script.contains("set -- help"))
        // socket 路径：环境变量优先，退到 $HOME/../bridge.sock；超时与 `-U`
        assertTrue(script.contains("""sock=${'$'}{BRANCHBASE_BRIDGE:-${'$'}HOME/../bridge.sock}"""))
        assertTrue(script.contains("""nc -w 5 -W 60 -U "${'$'}sock""""))
        // 响应：状态行 + 正文；成功走标准输出，失败走标准错误并照抄退出码
        assertTrue(script.contains("""status=${'$'}{response%%"${'$'}nl"*}"""))
        assertTrue(script.contains("""body=${'$'}{response#*"${'$'}nl"}"""))
        assertTrue(script.contains("""[ -n "${'$'}body" ] && printf '%s\n' "${'$'}body" >&2"""))
        assertTrue(script.contains("""exit "${'$'}status""""))
        // 连不上时本地造一条 BRIDGE_UNAVAILABLE
        assertTrue(script.contains(""""code":"BRIDGE_UNAVAILABLE""""))
    }

    @Test
    fun scriptsCarryNoStrayControlCharacters() {
        val scripts = listOf(TerminalBridgeScripts.DISPATCHER) +
            TerminalBridgeScripts.COMMANDS.map { TerminalBridgeScripts.shim(it) }
        scripts.forEach { script ->
            script.forEach { ch ->
                assertFalse("脚本里不该有裸控制字符 U+%04X".format(ch.code), ch.code < 0x20 && ch != '\n')
            }
        }
    }

    @Test
    fun shimsDefineFunctionsThatCallTheDispatcherThroughSh() {
        TerminalBridgeScripts.COMMANDS.forEach { name ->
            val script = TerminalBridgeScripts.shim(name)
            // mksh 自动装载要的是完整的函数定义（函数体风格的写法会被判成「没定义出这个函数」）
            assertTrue("$name 要定义函数", script.contains("$name() {"))
            val argument = if (name == "bridge") "" else "$name "
            assertTrue(
                "$name 要经 sh 调分发器",
                script.contains("""sh "${'$'}HOME/.branchbase/bridge" ${argument}"${'$'}@""""),
            )
            assertTrue(script.contains("# usage: "))
        }
        // 只有 clip 的函数读标准输入（clip set 不带文本时）
        assertTrue(TerminalBridgeScripts.shim("clip").contains("""set -- set "${'$'}(cat)""""))
        assertFalse(TerminalBridgeScripts.shim("notify").contains("cat"))
    }

    @Test
    fun installedScriptsAreValidShell() {
        val shell = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .map { File(it, "sh") }
            .firstOrNull { it.canExecute() }
            ?: return // 没有 sh 的机器（Windows）跳过；CI 是 Linux
        withHome { home ->
            val dir = TerminalBridgeScripts.install(home)
            val files = listOf(File(home, TerminalBridgeScripts.DISPATCHER_PATH)) +
                TerminalBridgeScripts.COMMANDS.map { File(dir, it) }
            files.forEach { file ->
                val process = ProcessBuilder(shell.path, "-n", file.path)
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().readText()
                assertEquals("${file.name} 语法检查没过：$output", 0, process.waitFor())
            }
        }
    }
}
