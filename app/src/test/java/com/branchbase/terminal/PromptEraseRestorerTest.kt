package com.branchbase.terminal

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PromptEraseRestorer] 的钉子：认出 mksh 在列数变化后发出的「擦掉提示符那一行」序列，
 * 并把擦除前那一行补画回来；不该认的一律不认。
 *
 * 序列样本来自真机实测（本机 Python 伪终端里跑 `/system/bin/sh`，把 80 列改成 55 列）：
 * `sh` 只吐了 `\r` + 54 个空格 + 54 个退格，之后一直静默到下一次按键。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [PtyNativeSignatureTest] 同款理由）；
 * 被测类是纯 Kotlin，`:terminal` 在 debug 通道的依赖里，单测能直接拿到。
 */
class PromptEraseRestorerTest {

    /** 终端页里的真实提示符：47 字节。 */
    private val prompt = ":/data/user/0/com.branchbase.beta/files/home $ "

    private fun bytes(text: String): ByteArray = text.toByteArray(StandardCharsets.US_ASCII)

    private fun erase(spaces: Int, prefix: String = ""): ByteArray =
        bytes("\r$prefix${" ".repeat(spaces)}${"\b".repeat(spaces)}")

    private fun feed(vararg chunks: ByteArray, columns: Int = 55, match: Boolean = true): ByteArray? {
        val restorer = PromptEraseRestorer()
        var result: ByteArray? = null
        chunks.forEach { result = restorer.feed(it, it.size, columns, match) }
        return result
    }

    @Test
    fun `擦除序列被认出并补画擦除前那一行`() {
        // mksh 擦的是 47 字节提示符里的 45 列（去掉结尾空格与一个边距）
        assertArrayEquals(bytes(prompt), feed(bytes(prompt), erase(45)))
    }

    @Test
    fun `擦除序列跨段到达也能认出`() {
        val whole = erase(45)
        val head = whole.copyOfRange(0, 20)
        val tail = whole.copyOfRange(20, whole.size)
        assertArrayEquals(bytes(prompt), feed(bytes(prompt), head, tail))
    }

    @Test
    fun `不在改列数的窗口里不认`() {
        // Ctrl-U 之类编辑动作发出的也是「回车 + 空格 + 退格」，补画就错了
        assertNull(feed(bytes(prompt), erase(45), match = false))
    }

    @Test
    fun `单个空格的退格回显不算擦除`() {
        // 行编辑回显的「退格 空格 退格」只有一个空格
        assertNull(feed(bytes(prompt), bytes("\r$prompt"), bytes("\b \b")))
    }

    @Test
    fun `退格数与空格数不相等不算擦除`() {
        assertNull(feed(bytes(prompt), bytes("\r${" ".repeat(5)}${"\b".repeat(4)}x")))
    }

    @Test
    fun `退格中途夹了别的字节不算擦除`() {
        assertNull(feed(bytes(prompt), bytes("\r${" ".repeat(5)}${"\b".repeat(2)}x${"\b".repeat(3)}")))
    }

    @Test
    fun `那一行放不进当前列数就不补`() {
        // 列数变窄、提示符加已输入的内容放不下：折行会留下残行，交给 shell 下一次按键自己重画
        val line = "$prompt ls -la /sdcard"
        assertNull(feed(bytes(line), erase(52), columns = 55))
    }

    @Test
    fun `擦除的空格数超过列数就不补`() {
        // 空格会折到下一行，退格回不到行首，补画位置就错了
        assertNull(feed(bytes(prompt), erase(60), columns = 55))
    }

    @Test
    fun `mksh 先重画行尾再擦时不补画`() {
        // 有输入内容时 mksh 发的是「回车 + 行尾 + 空格 + 退格」：行尾已经留在屏幕上，再补画就成了两行
        val line = "$prompt ls"
        assertNull(feed(bytes(line), erase(44, prefix = "home $ ls")))
    }

    @Test
    fun `重画再擦之后行跟踪记的是重画的那一截`() {
        // 真机日志：转横屏时 mksh 发「回车 + 提示符 + 73 空格 + 73 退格」（提示符末尾自带一个空格，
        // 所以退格比空格少一个，要等输出静下来才收尾），提示符留在屏幕上；转回竖屏时发纯擦除，
        // 这时要补画的是提示符本身 —— 行跟踪不更新的话记的是横屏那一大段，放不进 55 列。
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val redraw = erase(73, prefix = prompt)
        assertNull(restorer.feed(redraw, redraw.size, 121, true))
        assertTrue(restorer.awaitingQuiet)
        assertNull(restorer.settle(121))
        val pure = erase(54)
        assertArrayEquals(promptBytes, restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `重画再擦断在退格中间时由收尾补上行跟踪`() {
        // 同一段序列被读成两段：前一段断在退格中间，后一段接着退格；下一次回车到来时先把没数完的退格收尾
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val whole = erase(73, prefix = prompt)
        val head = whole.copyOfRange(0, whole.size - 30)
        val tail = whole.copyOfRange(whole.size - 30, whole.size)
        assertNull(restorer.feed(head, head.size, 121, true))
        assertTrue(restorer.awaitingQuiet)
        assertNull(restorer.feed(tail, tail.size, 121, true))
        val pure = erase(54)
        assertArrayEquals(promptBytes, restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `确认窗口里又来了输出就作废`() {
        val restorer = PromptEraseRestorer()
        restorer.feed(bytes(prompt), bytes(prompt).size, 55, true)
        val eraseChunk = erase(45)
        assertArrayEquals(bytes(prompt), restorer.feed(eraseChunk, eraseChunk.size, 55, true))
        // 紧接着又来一段输出：这是进度条之类的正常擦除，调用方拿到 null 就不补画
        val more = bytes("\r50%\r")
        assertNull(restorer.feed(more, more.size, 55, true))
    }

    @Test
    fun `补画之后再擦一次仍能补画`() {
        // 真机录屏的回归：竖屏（55 列）→ 横屏（121 列）→ 再转回竖屏（55 列），每次列数变化 mksh 都擦一次
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptBytes, restorer.feed(first, first.size, 55, true))
        restorer.onRestored(promptBytes)
        val second = erase(120)
        assertArrayEquals(promptBytes, restorer.feed(second, second.size, 121, true))
        restorer.onRestored(promptBytes)
        val third = erase(54)
        assertArrayEquals(promptBytes, restorer.feed(third, third.size, 55, true))
    }

    @Test
    fun `补画后不告诉行跟踪就不再补画`() {
        // 钉住上面那条回归的根因：行跟踪记的成了上一段擦除序列本身，放不进 55 列
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptBytes, restorer.feed(first, first.size, 55, true))
        val second = erase(54)
        assertNull(restorer.feed(second, second.size, 55, true))
    }

    @Test
    fun `补画后敲了字再擦除认的是带输入的那一行`() {
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 121, true)
        val first = erase(120)
        assertArrayEquals(promptBytes, restorer.feed(first, first.size, 121, true))
        restorer.onRestored(promptBytes)
        // 补画后光标在提示符末尾，shell 回显的输入字节紧跟其后（同一行）
        val typed = bytes("ls")
        restorer.feed(typed, typed.size, 121, true)
        val second = erase(120)
        assertArrayEquals(bytes("${prompt}ls"), restorer.feed(second, second.size, 121, true))
    }

    @Test
    fun `回车换行之后补画的是最新那一行`() {
        val second = "$prompt"
        assertArrayEquals(bytes(second), feed(bytes("id\r\nuid=10610\r\n"), bytes(second), erase(45)))
    }

    @Test
    fun `空行不补`() {
        assertNull(feed(bytes("id\r\n"), erase(45)))
    }

    @Test
    fun `超长的行不补`() {
        val huge = "x".repeat(5000)
        assertNull(feed(bytes(huge), erase(45), columns = 8000))
    }
}
