package com.branchbase.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 括号配对的钉子。
 *
 * 配错位置时高亮会停在不相干的括号上，编译不报、跑起来不崩，只有真机上看得到，所以按纯函数钉住。
 */
class BracketMatcherTest {

    @Test
    fun `光标贴着的一对括号`() {
        assertArrayEquals(intArrayOf(0, 1), BracketMatcher.match("()", 0))
        assertArrayEquals(intArrayOf(0, 1), BracketMatcher.match("()", 1))
        assertArrayEquals(intArrayOf(0, 1), BracketMatcher.match("()", 2))
    }

    @Test
    fun `光标后面的字符优先于前面的`() {
        // "(())"：光标在 1 时后面是内层的 '('（配内层的 ')'）、前面是外层的 '('（配外层的 ')'）—— 取后面那个
        assertArrayEquals(intArrayOf(1, 2), BracketMatcher.match("(())", 1))
        // 后面那个配不上对时，退回前面那个
        assertArrayEquals(intArrayOf(0, 2), BracketMatcher.match("(x)(", 3))
    }

    @Test
    fun `嵌套按深度配对`() {
        val text = "(a(b)c)"
        assertArrayEquals(intArrayOf(0, 6), BracketMatcher.match(text, 0))
        assertArrayEquals(intArrayOf(2, 4), BracketMatcher.match(text, 2))
        assertArrayEquals(intArrayOf(2, 4), BracketMatcher.match(text, 3))
        assertArrayEquals(intArrayOf(0, 6), BracketMatcher.match(text, 7))
    }

    @Test
    fun `三种括号各自配对`() {
        assertArrayEquals(intArrayOf(0, 2), BracketMatcher.match("[a]", 0))
        assertArrayEquals(intArrayOf(0, 5), BracketMatcher.match("{a{b}}", 0))
        assertArrayEquals(intArrayOf(2, 4), BracketMatcher.match("{a{b}}", 2))
    }

    @Test
    fun `没有配对就返回 null`() {
        assertNull(BracketMatcher.match("(abc", 0))
        assertNull(BracketMatcher.match("abc)", 4))
        assertNull(BracketMatcher.match("abc", 1))
        assertNull(BracketMatcher.match("", 0))
    }

    @Test
    fun `越界的光标位置返回 null`() {
        assertNull(BracketMatcher.match("()", -1))
        assertNull(BracketMatcher.match("()", 3))
    }

    @Test
    fun `不同类型的括号不互相配对`() {
        // "(]"：开的是圆括号，闭的是方括号
        assertNull(BracketMatcher.match("(]", 0))
    }

    @Test
    fun `扫描超出上限当作没有配对`() {
        val limit = BracketMatcher.MAX_SCAN
        // 闭括号正好落在扫描范围里 → 配对
        val within = "(" + "a".repeat(limit - 1) + ")"
        assertArrayEquals(intArrayOf(0, limit), BracketMatcher.match(within, 0))
        // 再远一个字符 → 超出上限，不高亮（不报错）
        val beyond = "(" + "a".repeat(limit) + ")"
        assertNull(BracketMatcher.match(beyond, 0))
    }
}
