package com.branchbase.terminal

import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PromptEraseRestorer] 的钉子：认出 mksh 在列数变化后发出的「擦掉提示符那一行」序列，
 * 并把擦除前那一行补画回来；不该认的一律不认。
 *
 * 序列样本来自真机实测（本机 Python 伪终端里跑 `/system/bin/sh`，把 80 列改成 55 列）：
 * `sh` 只吐了 `\r` + 54 个空格 + 54 个退格，之后一直静默到下一次按键。
 * 这是「提示符 47 列比 55 − 10 宽」的情形，mksh 有意把提示符挤掉、输入行从第 0 列开始，所以补画带换行。
 *
 * 放在 `:app` 的单测里是因为 CI 的 android job 只跑 `:app` 的单测（与 [PtyNativeSignatureTest] 同款理由）；
 * 被测类是纯 Kotlin，`:terminal` 在 debug 通道的依赖里，单测能直接拿到。
 */
class PromptEraseRestorerTest {

    /** 终端页里的真实提示符：47 字节。 */
    private val prompt = ":/data/user/0/com.branchbase.beta/files/home $ "

    /** 861 起的带颜色提示符：可见 24 列、50 字节 —— 字节数远大于列数，宽度判断必须跳过转义序列。 */
    private val coloredPrompt =
        "~/w/\u001b[1mbranchbase\u001b[0m \u001b[36m(main)\u001b[0m \u001b[32m$\u001b[0m "

    private val coloredPromptBytes = coloredPrompt.toByteArray(StandardCharsets.US_ASCII)

    /** 竖屏（55 列）下补画出来的字节：提示符过宽，补画带换行，提示符独占一行。 */
    private val promptOwnRow = bytes("$prompt\r\n")

    /** 删掉光标上一行的那段序列：光标上移一行（`CSI A`）→ 擦空该行（`CSI 2 K`）→ 删除该行（`CSI M`）。 */
    private val removeAbove = byteArrayOf(
        0x1b, '['.code.toByte(), 'A'.code.toByte(),
        0x1b, '['.code.toByte(), '2'.code.toByte(), 'K'.code.toByte(),
        0x1b, '['.code.toByte(), 'M'.code.toByte(),
    )

    private fun bytes(text: String): ByteArray = text.toByteArray(StandardCharsets.US_ASCII)

    private fun erase(spaces: Int, prefix: String = ""): ByteArray =
        bytes("\r$prefix${" ".repeat(spaces)}${"\b".repeat(spaces)}")

    private fun feed(vararg chunks: ByteArray, columns: Int = 55, match: Boolean = true): ByteArray? {
        val restorer = PromptEraseRestorer()
        var result: ByteArray? = null
        chunks.forEach { result = restorer.feed(it, it.size, columns, match) }
        return result
    }

    /** 竖屏启动后的状态：提示符被 mksh 擦掉、补画带换行（提示符在上一行，输入行空着、光标在输入行行首）。 */
    private fun startedRestorer(): PromptEraseRestorer {
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(first, first.size, 55, true))
        restorer.onRestored(promptOwnRow)
        return restorer
    }

    @Test
    fun `擦除序列被认出并补画擦除前那一行`() {
        // 竖屏 55 列：mksh 把整行擦到行尾（54 个空格），提示符 47 列 > 55 − 10，补画时带换行
        assertArrayEquals(promptOwnRow, feed(bytes(prompt), erase(54)))
    }

    @Test
    fun `擦除序列跨段到达也能认出`() {
        val whole = erase(54)
        val head = whole.copyOfRange(0, 20)
        val tail = whole.copyOfRange(20, whole.size)
        assertArrayEquals(promptOwnRow, feed(bytes(prompt), head, tail))
    }

    @Test
    fun `不在改列数的窗口里不认`() {
        // Ctrl-U 之类编辑动作发出的也是「回车 + 空格 + 退格」，补画就错了
        assertNull(feed(bytes(prompt), erase(54), match = false))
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
        // 提示符放得下（或有输入内容）时 mksh 发的是「回车 + 行尾 + 空格 + 退格」：行尾已经留在屏幕上，再补画就成了两行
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
        assertArrayEquals(promptOwnRow, restorer.feed(pure, pure.size, 55, true))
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
        assertArrayEquals(promptOwnRow, restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `确认窗口里又来了输出就作废`() {
        val restorer = PromptEraseRestorer()
        restorer.feed(bytes(prompt), bytes(prompt).size, 55, true)
        val eraseChunk = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(eraseChunk, eraseChunk.size, 55, true))
        // 紧接着又来一段输出：这是进度条之类的正常擦除，调用方拿到 null 就不补画
        val more = bytes("\r50%\r")
        assertNull(restorer.feed(more, more.size, 55, true))
    }

    @Test
    fun `转屏一圈后上一行那条多余的提示符被删掉`() {
        // 850 的回归（用户录屏：横屏里两行提示符）：竖屏（55 列）→ 横屏（121 列）→ 再转回竖屏（55 列）。
        // 竖屏提示符过宽：纯擦除，补画带换行（提示符在上一行、输入行空着）；横屏提示符放得下：mksh 在输入行
        // 自己重画提示符 —— 上一行那条就多余了，删掉它；转回竖屏：mksh 把那一行擦掉，补画带换行。
        // 横竖屏都只有一条提示符，转多少圈都一样。
        val restorer = startedRestorer()
        val redraw = erase(120, prefix = prompt)
        assertNull(restorer.feed(redraw, redraw.size, 121, true))
        assertTrue(restorer.awaitingQuiet)
        val removed = requireNotNull(restorer.settle(121))
        assertArrayEquals(removeAbove, removed)
        assertTrue(PromptEraseRestorer.isRemoveAbove(removed))
        restorer.onRestored(removed)
        val back = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(back, back.size, 55, true))
        restorer.onRestored(promptOwnRow)
        // 再转一圈：还是一样
        val redrawAgain = erase(118, prefix = prompt)
        assertNull(restorer.feed(redrawAgain, redrawAgain.size, 121, true))
        assertArrayEquals(removeAbove, requireNotNull(restorer.settle(121)))
        restorer.onRestored(removeAbove)
        assertArrayEquals(promptOwnRow, restorer.feed(back, back.size, 55, true))
    }

    @Test
    fun `上一行是 mksh 自己印的提示符时同样删掉`() {
        // 命令跑完之后 mksh 印出新提示符（过宽 → 强制换行，提示符独占一行），转横屏后它在输入行再画一条：删掉上一行那条
        val restorer = PromptEraseRestorer()
        val output = bytes("hi\r\n$prompt\r\n")
        restorer.feed(output, output.size, 55, true)
        val redraw = erase(120, prefix = prompt)
        assertNull(restorer.feed(redraw, redraw.size, 121, true))
        val removed = requireNotNull(restorer.settle(121))
        assertArrayEquals(removeAbove, removed)
        restorer.onRestored(removed)
        val back = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(back, back.size, 55, true))
    }

    @Test
    fun `上一行没删成时退回不补画`() {
        // 「删除上一行」的序列在确认窗口里作废了（调用方不写进模拟器、不调 onRestored）：上一行那条提示符还在，
        // 转回竖屏时上一行已经是同一条 → 不补画（849 的保守做法）
        val restorer = startedRestorer()
        val redraw = erase(120, prefix = prompt)
        assertNull(restorer.feed(redraw, redraw.size, 121, true))
        assertArrayEquals(removeAbove, requireNotNull(restorer.settle(121)))
        val back = erase(54)
        assertNull(restorer.feed(back, back.size, 55, true))
    }

    @Test
    fun `重画之前这一行放不进一行时不删上一行`() {
        val restorer = startedRestorer()
        val typed = bytes("x".repeat(60))
        restorer.feed(typed, typed.size, 55, true)
        val redraw = erase(40, prefix = "x".repeat(60))
        assertNull(restorer.feed(redraw, redraw.size, 50, true) ?: restorer.settle(50))
    }

    @Test
    fun `重画的那截放不进一行时不删上一行`() {
        val restorer = startedRestorer()
        val redraw = erase(100, prefix = prompt + "x".repeat(80))
        assertNull(restorer.feed(redraw, redraw.size, 121, true) ?: restorer.settle(121))
    }

    @Test
    fun `上一行不是同一条时照常补画`() {
        val restorer = PromptEraseRestorer()
        val output = bytes("hi\r\n")
        restorer.feed(output, output.size, 55, true)
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val pure = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `上一行只是前缀相同不算同一条`() {
        val restorer = PromptEraseRestorer()
        val above = bytes("${prompt}x\r\n")
        restorer.feed(above, above.size, 55, true)
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val pure = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `横屏敲了字再转回竖屏由 mksh 自己重画输入`() {
        // 横屏重画的是「提示符 + 已输入」，上一行那条提示符删掉；转回竖屏提示符过宽，mksh 自己把已输入的内容
        // 重画在输入行上（「回车 + ls + 空格 + 退格」），补画器不插手
        val restorer = startedRestorer()
        val typed = bytes("ls")
        restorer.feed(typed, typed.size, 55, true)
        // 提示符末尾自带一个空格，mksh 重画的是「提示符 + ls」，中间不多不少
        val redraw = erase(120, prefix = "${prompt}ls")
        val removed = requireNotNull(restorer.feed(redraw, redraw.size, 121, true) ?: restorer.settle(121))
        assertArrayEquals(removeAbove, removed)
        restorer.onRestored(removed)
        val back = erase(52, prefix = "ls")
        assertNull(restorer.feed(back, back.size, 55, true) ?: restorer.settle(55))
    }

    @Test
    fun `补画不带换行时上一行相同也照常补画`() {
        // 57 列：提示符放得下，补画不带换行（提示符和输入在同一行），上一行相同不影响
        val restorer = PromptEraseRestorer()
        val above = bytes("$prompt\r\n")
        restorer.feed(above, above.size, 57, true)
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 57, true)
        val first = erase(56)
        assertArrayEquals(promptBytes, restorer.feed(first, first.size, 57, true))
    }

    @Test
    fun `补画后不告诉行跟踪就不再补画`() {
        // 钉住上面那条回归的根因：行跟踪记的成了上一段擦除序列本身，放不进 55 列
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(first, first.size, 55, true))
        val second = erase(54)
        assertNull(restorer.feed(second, second.size, 55, true))
    }

    @Test
    fun `补画带换行后敲了字再擦除认的是输入那一行`() {
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(first, first.size, 55, true))
        restorer.onRestored(promptOwnRow)
        // 补画带换行：提示符在上一行，shell 回显的输入字节落在下一行行首（当前行）
        val typed = bytes("ls")
        restorer.feed(typed, typed.size, 55, true)
        // 再改一次列数：mksh 重画的是输入行（先重画再擦），不补画
        val redraw = erase(52, prefix = "ls")
        assertNull(restorer.feed(redraw, redraw.size, 55, true))
        // 行跟踪钉子：紧接着的纯擦除认的是输入内容「ls」，不是提示符
        val pure = erase(54)
        assertArrayEquals(bytes("ls"), restorer.feed(pure, pure.size, 55, true))
    }

    @Test
    fun `补画带换行后紧接着再擦一次不补画`() {
        // 输入行还是空的：mksh 擦的也是输入行，提示符那一行不动，再补画就叠成两行提示符了
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(first, first.size, 55, true))
        restorer.onRestored(promptOwnRow)
        val second = erase(54)
        assertNull(restorer.feed(second, second.size, 55, true))
    }

    @Test
    fun `补画带不带换行按列数减十的阈值`() {
        // 47 列的提示符：列数 56 时 47 > 46 → 带换行；列数 57 时 47 ≤ 47 → 不带
        assertArrayEquals(promptOwnRow, feed(bytes(prompt), erase(54), columns = 56))
        assertArrayEquals(bytes(prompt), feed(bytes(prompt), erase(56), columns = 57))
    }

    @Test
    fun `可见宽度跳过转义序列`() {
        assertEquals(24, PromptEraseRestorer.visibleWidth(coloredPromptBytes))
        assertEquals(47, PromptEraseRestorer.visibleWidth(bytes(prompt)))
        // CSI / OSC / 两字节与带中间字节的 ESC 序列都不占列
        assertEquals(0, PromptEraseRestorer.visibleWidth(bytes("\u001b[2K\u001b]0;title\u0007\u001b[(B")))
        // 非 ASCII 按 2 列：中文 4 列 + " $ " 3 列
        assertEquals(7, PromptEraseRestorer.visibleWidth("中文 $ ".toByteArray(StandardCharsets.UTF_8)))
        // 只看前 length 个字节
        assertEquals(3, PromptEraseRestorer.visibleWidth(coloredPromptBytes, 3))
    }

    @Test
    fun `带颜色的提示符按可见宽度补画`() {
        // 45 列：可见 24 列 ≤ 45 − 10，补画不带换行（按字节数 50 > 45 就会漏补）
        assertArrayEquals(coloredPromptBytes, feed(coloredPromptBytes, erase(44), columns = 45))
        // 30 列：可见 24 列 > 30 − 10，补画带换行
        assertArrayEquals(coloredPromptBytes + bytes("\r\n"), feed(coloredPromptBytes, erase(29), columns = 30))
    }

    @Test
    fun `带颜色的提示符重画后字节数超过列数也认得出上一行`() {
        // 提示符独占一行（上一行），转成 45 列后 mksh 在输入行重画它：重画的那截 50 字节 > 45 列，
        // 可见宽度只有 24 列 —— 认得出，删掉上一行那条多余的
        val restorer = PromptEraseRestorer()
        val output = bytes("hi\r\n") + coloredPromptBytes + bytes("\r\n")
        restorer.feed(output, output.size, 20, true)
        val redraw = erase(44, prefix = coloredPrompt)
        val removed = requireNotNull(restorer.feed(redraw, redraw.size, 45, true) ?: restorer.settle(45))
        assertArrayEquals(removeAbove, removed)
    }

    @Test
    fun `行里有退格就不补画`() {
        // 补画后没告诉行跟踪：记下来的是「空格 + 退格」那段擦除序列本身，按可见宽度只有 54 个空格、放得进 55 列 ——
        // 不挡一下就会把那段序列当成一行补回去（按字节数算时它 108 字节放不下，恰好挡住了）
        val restorer = PromptEraseRestorer()
        val promptBytes = bytes(prompt)
        restorer.feed(promptBytes, promptBytes.size, 55, true)
        val first = erase(54)
        assertArrayEquals(promptOwnRow, restorer.feed(first, first.size, 55, true))
        val second = erase(54)
        assertNull(restorer.feed(second, second.size, 55, true))
    }

    @Test
    fun `重画的那截里有制表符就不删上一行`() {
        // 「先重画再擦」而重画的那截里有制表符：可见宽度算不准（制表符跳到下一个制表位），不删上一行
        val restorer = PromptEraseRestorer()
        val output = bytes("hi\r\n$prompt\r\n")
        restorer.feed(output, output.size, 55, true)
        val redraw = erase(40, prefix = "$prompt\tx")
        assertNull(restorer.feed(redraw, redraw.size, 121, true) ?: restorer.settle(121))
    }

    @Test
    fun `回车换行之后补画的是最新那一行`() {
        val second = "$prompt"
        assertArrayEquals(promptOwnRow, feed(bytes("id\r\nuid=10610\r\n"), bytes(second), erase(54)))
    }

    @Test
    fun `空行不补`() {
        assertNull(feed(bytes("id\r\n"), erase(54)))
    }

    @Test
    fun `超长的行不补`() {
        val huge = "x".repeat(5000)
        assertNull(feed(bytes(huge), erase(54), columns = 8000))
    }
}
