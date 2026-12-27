package com.branchbase.ui.settings

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Agent 工程约束入库的钉子（versionCode 784）。
 *
 * 原文（根目录 `AGENT_CONSTRAINTS.md`）逐字不动：版本号与哈希记在落地说明里，钉子核它们 ——
 * 原文一改，这里就红，先把落地说明过一遍再更新记录。
 * 落地说明（`docs/specs/agent-constraints.md`）只写本项目怎么落地：不复述英文条文；EXEMPTED 每条五项齐全、批准人是用户。
 */
class AgentConstraintsWiringTest {

    private fun text(path: String): String {
        val file = File(path)
        assertTrue("找不到文件：${file.absolutePath}（单测工作目录应为 app 模块根，仓库根在 ..）", file.isFile)
        return file.readText()
    }

    private val original = "../AGENT_CONSTRAINTS.md"
    private val binding = "../docs/specs/agent-constraints.md"

    @Test
    fun `原文在根目录，版本号与哈希和落地说明记的一致`() {
        val source = text(original)
        val doc = text(binding)
        val version = Regex("""(?m)^Version: (\S+)$""").find(source)?.groupValues?.get(1)
        assertEquals(
            "落地说明记的版本号与原文不一致",
            version,
            Regex("""Version ([0-9.]+)，sha256""").find(doc)?.groupValues?.get(1),
        )
        val recorded = Regex("""sha256 `([0-9a-f]{64})`""").find(doc)?.groupValues?.get(1)
        assertTrue("落地说明里没记原文的 sha256", recorded != null)
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals("原文被改过了：先把落地说明过一遍，再更新里面记的哈希", recorded, actual)
    }

    @Test
    fun `每条 EXEMPTED 登记五项齐全，批准人是用户`() {
        val section = text(binding).substringAfter("## 六、EXEMPTED 登记").substringBefore("## 七、")
        // 表头一行 + 分隔行一行，之后每一行是一条登记
        val rows = section.lines().filter { it.trimStart().startsWith("|") }.drop(2)
        assertTrue("EXEMPTED 登记不能是空的", rows.size >= 4)
        rows.forEach { row ->
            val cells = row.trim().trim('|').split("|").map { it.trim() }
            assertEquals("每行 6 格（编号 + 范围 / 理由 / 批准人 / 受影响约束 / 复核条件）：$row", 6, cells.size)
            cells.forEach { assertTrue("有空格子：$row", it.isNotEmpty()) }
            assertTrue("批准人必须是用户：$row", cells[3].contains("用户"))
        }
    }

    @Test
    fun `入口与索引都在`() {
        val agents = text("../AGENTS.md")
        listOf("AGENT_CONSTRAINTS.md", "docs/specs/agent-constraints.md").forEach {
            assertTrue("AGENTS.md 缺入口：$it", agents.contains(it))
        }
        val index = text("../docs/README.md")
        listOf(
            "[`../AGENT_CONSTRAINTS.md`](../AGENT_CONSTRAINTS.md)",
            "[`specs/agent-constraints.md`](specs/agent-constraints.md)",
        ).forEach { assertTrue("docs/README.md §五 缺索引行：$it", index.contains(it)) }
    }

    @Test
    fun `落地说明不重述原文条文`() {
        val englishSentence = Regex("""[A-Za-z]+(?: [A-Za-z]+){11,}""")
        text(binding).lines().forEach { line ->
            assertTrue("落地说明里出现了整句英文（条文只留在根目录那份原文里）：$line", !englishSentence.containsMatchIn(line))
        }
    }

    @Test
    fun `权威模型与兜底留痕两节都在`() {
        val doc = text(binding)
        listOf("## 二、权威模型", "## 四、兜底留痕（本项目新增）", "结果被忽略的兜底必须留痕", "**P2** = 机制层").forEach {
            assertTrue("落地说明缺：$it", doc.contains(it))
        }
    }
}
