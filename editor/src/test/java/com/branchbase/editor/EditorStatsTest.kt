package com.branchbase.editor

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 文本统计的钉子（清单 §3.1 #7，口径见 §3.8）。
 *
 * 五个数都是弹窗上直接给用户看的：数错一个，用户对不上文件就以为编辑器把正文改了。
 */
class EditorStatsTest {

    @Test
    fun `空文本五个零，行数是一`() {
        assertEquals(EditorStats(bytes = 0, characters = 0, words = 0, chinese = 0, lines = 1), EditorStats.of(""))
    }

    @Test
    fun `ASCII 文本的字节数等于字符数`() {
        val stats = EditorStats.of("abc 123")
        assertEquals(7, stats.bytes)
        assertEquals(7, stats.characters)
        assertEquals(2, stats.words)
        assertEquals(0, stats.chinese)
        assertEquals(1, stats.lines)
    }

    @Test
    fun `行数是换行符加一，末尾的空行也算一行`() {
        assertEquals(1, EditorStats.of("abc").lines)
        assertEquals(2, EditorStats.of("a\nb").lines)
        assertEquals(3, EditorStats.of("a\nb\n").lines)
    }

    @Test
    fun `单词按字母数字串数，下划线连写的整段不计`() {
        // 清单 §3.8 的样例：`created_at` 因下划线整段不计 —— `_` 也是「词字符」，
        // `created` 后面没有词边界、`at` 前面也没有，整串一个都不算。
        assertEquals(0, EditorStats.of("created_at").words)
        assertEquals(1, EditorStats.of("foo_bar baz").words)
        assertEquals(2, EditorStats.of("a1 b2").words)
        assertEquals(2, EditorStats.of("1.2").words)
        assertEquals(0, EditorStats.of("你好，世界").words)
    }

    @Test
    fun `中文数只算汉字，标点与全角字母数字不算`() {
        // 你、好、世、界、〇 五个汉字；「，」「！」「々」与全角字母数字都不是
        assertEquals(5, EditorStats.of("你好，世界！ＡＢＣ１２３〇々").chinese)
        assertEquals(0, EditorStats.of("abc, 123.").chinese)
    }

    @Test
    fun `字符数按码点算，表情不是一个字符两个`() {
        val stats = EditorStats.of("a😀b")
        assertEquals(3, stats.characters)
        assertEquals(6, stats.bytes) // a(1) + 😀(4) + b(1)
        assertEquals(2, stats.words)
    }

    @Test
    fun `字节数按给的编码算`() {
        assertEquals(4, EditorStats.of("中a").bytes) // UTF-8：3 + 1
        assertEquals(4, EditorStats.of("中a", Charsets.UTF_16LE).bytes) // 2 + 2，不带 BOM
        assertEquals(3, EditorStats.of("中a", Charset.forName("GBK")).bytes) // 2 + 1
    }

    @Test
    fun `清单样例的口径：ASCII 文件字节数等于字符数，20 个换行符是 21 行`() {
        val text = (1..20).joinToString("\n") { "  \"key$it\": \"value$it\"," } + "\n"
        val stats = EditorStats.of(text)
        assertEquals(text.length, stats.bytes)
        assertEquals(text.length, stats.characters)
        assertEquals(21, stats.lines)
        assertEquals(0, stats.chinese)
    }
}
