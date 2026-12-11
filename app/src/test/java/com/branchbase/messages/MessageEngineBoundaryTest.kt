package com.branchbase.messages

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **消息这一摊不许再直连引擎**（M4 的验收钉子，规格 `docs/specs/messages-module-design.md` §5 M4 行）。
 *
 * 起因：2026-12-11 的走查发现 `MessageGuardian` 的「唯一入口」只对 `/notifications` 成立 ——
 * 预览 / 富化 / 安全告警 / run 解析 / 写操作各自直连引擎，401 自愈 / 过期兜底 / 统一日志只在主列表那一路成立，
 * 冷启动无条件续期撞 401 时这些旁路各自失败，而 `消息守护` 日志里看不到。M3 / M4 把它们收进 `:messages`，
 * 这条钉子就是「收口」二字的执法者：往 `ui/notification/` 或消息模块里再写一次 `RustBridge.` 就红。
 *
 * **按字面量命中，注释 / KDoc 也算** —— 注释里写着被禁的符号名，下一次「照着注释抄」就会把它变成真的调用。
 *
 * 唯一的例外是壳桥接文件 [bridgeFile]（端口实现本来就该在那里）。工作目录是 `app/` 模块根。
 */
class MessageEngineBoundaryTest {

    private val uiDir = File("src/main/java/com/branchbase/ui/notification")
    private val moduleRoot = File("../messages/src/main/java")
    private val bridgeFile = File("src/main/java/com/branchbase/messages/MessageShell.kt")

    private fun ktFiles(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun hitsIn(root: File): List<String> = ktFiles(root).flatMap { file ->
        file.readLines().mapIndexedNotNull { index, line ->
            if (line.contains("RustBridge.")) "${file.name}:${index + 1} ${line.trim()}" else null
        }
    }

    @Test
    fun `消息页面目录里不出现引擎桥接`() {
        val hits = hitsIn(uiDir)
        assertTrue("ui/notification/ 里不许直连引擎（注释也算）：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `消息模块里不出现引擎桥接`() {
        val hits = hitsIn(moduleRoot)
        assertTrue(":messages 里不许出现引擎桥接（注释也算）：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `扫描根不是空的且例外文件仍是那一个`() {
        // 路径写错时上面两条会「什么也没扫到」而假绿 —— 这一条保证它们真的扫到了文件，
        // 并钉住「例外」不是一句空话：端口实现确实还住在壳桥接文件里。
        assertTrue("ui/notification/ 下没有 Kotlin 文件", ktFiles(uiDir).isNotEmpty())
        assertTrue("../messages/src/main/java 下没有 Kotlin 文件", ktFiles(moduleRoot).isNotEmpty())
        assertTrue("找不到壳桥接文件：${bridgeFile.absolutePath}", bridgeFile.isFile)
        assertTrue("壳桥接文件里应当有引擎桥接调用", bridgeFile.readText().contains("RustBridge."))
    }
}
