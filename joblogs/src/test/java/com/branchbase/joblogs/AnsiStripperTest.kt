package com.branchbase.joblogs

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ANSI 转义序列剥离的钉子。
 *
 * 真机现场：GitHub 的彩色日志（`\u001B[32m` 之类）被原样渲染，「仅看错误」与搜索
 * 匹配的是**带控制码的原文**，用户看到的字一个都搜不到；少数字体下还会显示方块。
 */
class AnsiStripperTest {

    @Test
    fun `普通文本原样保留`() {
        assertEquals("compiling app", stripAnsi("compiling app"))
        assertEquals("中文与符号 ✓ →", stripAnsi("中文与符号 ✓ →"))
        assertEquals("", stripAnsi(""))
    }

    @Test
    fun `颜色码与复位码被剥掉`() {
        assertEquals("ERROR", stripAnsi("\u001B[31mERROR\u001B[0m"))
        assertEquals("Build succeeded", stripAnsi("\u001B[1;32mBuild succeeded\u001B[0m"))
        // 只有码没有正文 → 空串，而不是留下不可见字符
        assertEquals("", stripAnsi("\u001B[0m\u001B[2K"))
    }

    @Test
    fun `OSC 超链接只留文字`() {
        val link = "\u001B]8;;https://example.com\u0007link\u001B]8;;\u0007"
        assertEquals("link", stripAnsi(link))
    }

    @Test
    fun `行首时间戳与颜色码可以叠加出现`() {
        val segs = splitJobLogBySteps(
            "2026-09-07T13:42:40.0000000Z \u001B[31mFAIL\u001B[0m src/a.kt",
        )
        assertEquals(listOf("FAIL src/a.kt"), segs.single().lines)
    }

    @Test
    fun `group 标题里的颜色码不会进标题`() {
        val segs = splitJobLogBySteps("##[group]\u001B[1;36mRun tests\u001B[0m\nok\n##[endgroup]")
        assertEquals("Run tests", segs.single().title)
        assertEquals(listOf("ok"), segs.single().lines)
    }

    @Test
    fun `文件开头的 BOM 不会挡住第一行时间戳的剥离`() {
        // 真机现场：GitHub 日志文件以 UTF-8 BOM 开头，第一行显示成
        // "﻿2026-12-03T05:15:38.9254119Z Current runner version…"
        val segs = splitJobLogBySteps("﻿2026-12-03T05:15:38.9254119Z Current runner version: '2.338.2'")
        assertEquals(listOf("Current runner version: '2.338.2'"), segs.single().lines)
    }
}
