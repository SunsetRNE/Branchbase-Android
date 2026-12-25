package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮自检的钉子（versionCode 771）：只在调试变体的单测里（`testDebugUnitTest`），自检程序本身在 `src/debug`。
 *
 * 设备上跑的是同一份 [EditorSelfCheck]、同一批样本、同一个期望文件；这里钉住的是「JVM 上应当是什么样」：
 * 全部译文编得过、逐行摘要与期望文件一致。设备上对不上，报告里会指出是哪一行的 token 不一样。
 */
class EditorSelfCheckTest {

    private fun asset(path: String): String =
        listOf(File("src/main/assets"), File("src/debug/assets")).map { File(it, path) }.first { it.isFile }.readText()

    @Test
    fun `自检跑完 24 个语种：只有那一条后顾翻不出来，逐行摘要与期望文件一致`() {
        val report = EditorSelfCheck.run(::asset)
        assertEquals(EditorLanguage.values().size, report.languages.size)
        for (language in report.languages) assertNull(language.language.label, language.error)

        // 翻不出来的只有 Ruby 那一条后顾（Markdown 内嵌的 Ruby 规则里还有一份同样的）；其余译文在 JDK 上全部编得过
        assertEquals(listOf("source.ruby", "text.html.markdown"), report.compileFailures.map { it.language.scopeName })
        assertTrue(report.compileFailures.all { it.error.startsWith("翻不出来") })
        assertTrue(report.variantCount > report.regexCount)

        assertTrue(report.hasExpected)
        assertEquals(0, report.mismatchedLines)
        assertEquals(608, report.totalLines)
        // 期望文件就是这次跑出来的样子：改了语法或分词器之后要重新生成
        assertEquals(asset(EditorSelfCheck.EXPECTED_PATH), EditorSelfCheck.renderExpected(report))
    }

    @Test
    fun `报告里有总数、每个语种的耗时与比对结论`() {
        val text = EditorSelfCheck.run(::asset).render()
        assertTrue(text.startsWith("高亮自检：24 个语种\n"))
        assertTrue(text.contains("608 行全对"))
        assertTrue(text.contains("[一致] Kotlin（source.kotlin）"))
        assertTrue(text.contains("翻不出来：后顾长度无上限"))
        for (language in EditorLanguage.values()) assertTrue(language.label, text.contains("（${language.scopeName}）"))
    }

    @Test
    fun `摘要对不上时能指出第一处`() {
        val report = EditorSelfCheck.run(::asset)
        val kotlin = report.languages.first { it.language == EditorLanguage.KOTLIN }
        val tampered = kotlin.copy(expected = kotlin.expected!!.toMutableList().also { it[3] = 0 })
        assertEquals(1, tampered.mismatches)
        assertEquals(3, tampered.firstMismatch)

        val shorter = kotlin.copy(expected = kotlin.expected.dropLast(2))
        assertEquals(2, shorter.mismatches)
        assertEquals(kotlin.digests.size - 2, shorter.firstMismatch)
    }
}
