package com.branchbase.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 查找纯逻辑的钉子。
 *
 * 命中位置算错一个，真机上就是「高亮停在错的地方」「下一个跳到同一处」——
 * 编译不报，只有肉眼能看出来，所以按纯函数钉住。
 */
class EditorSearchTest {

    private val plain = EditorSearchOptions()

    private fun find(text: String, query: String, options: EditorSearchOptions = plain): IntArray =
        EditorSearch.compile(query, options)?.let { EditorSearch.findAll(text, it) } ?: IntArray(0)

    @Test
    fun `普通文字按字面量找，查询里的正则符号不解释`() {
        //            0123456789
        // "a.c a.c abc"
        assertArrayEquals(intArrayOf(0, 3, 4, 7), find("a.c a.c abc", "a.c"))
        assertArrayEquals(intArrayOf(0, 3, 4, 7), find("[x] [x]", "[x]"))
        // 开了正则才解释：`a.c` 的点匹配任意字符，abc 也命中
        assertArrayEquals(intArrayOf(0, 3), find("abc", "a.c", plain.copy(regex = true)))
    }

    @Test
    fun `默认不区分大小写，开了才区分`() {
        assertArrayEquals(intArrayOf(0, 3, 4, 7), find("Foo foo", "foo"))
        assertArrayEquals(intArrayOf(4, 7), find("Foo foo", "foo", plain.copy(caseSensitive = true)))
        // Unicode 一起折：É 命中 é
        assertArrayEquals(intArrayOf(0, 1), find("é", "É"))
        assertArrayEquals(intArrayOf(), find("é", "É", plain.copy(caseSensitive = true)))
    }

    @Test
    fun `全词只命中两侧是词边界的`() {
        val options = plain.copy(wholeWord = true)
        //            01234567890123
        // "foobar bar foo"
        assertArrayEquals(intArrayOf(11, 14), find("foobar bar foo", "foo", options))
        // 下划线是词字符：created_at 里的两处 at 都不算全词
        assertArrayEquals(intArrayOf(), find("created_at", "at", options))
        assertArrayEquals(intArrayOf(8, 10), find("created at", "at", options))
        // 全词 + 普通文字：查询里的符号照样不解释（abc 不该被 a.c 命中）
        assertArrayEquals(intArrayOf(4, 7), find("abc a.c", "a.c", options))
    }

    @Test
    fun `正则按正则找，写错了编不出来`() {
        assertArrayEquals(intArrayOf(0, 2, 3, 5), find("ab ab", "a.", plain.copy(regex = true)))
        assertArrayEquals(intArrayOf(0, 3, 4, 7), find("aaa aaa", "a+", plain.copy(regex = true)))
        assertNull(EditorSearch.compile("[", plain.copy(regex = true)))
        assertNull(EditorSearch.compile("(", plain.copy(regex = true)))
        // 写错的那条查询在页面里要显示「正则无效」，命中数是 0
        assertArrayEquals(intArrayOf(), find("abc", "[", plain.copy(regex = true)))
        // 没开正则时 `[` 就是普通文字
        assertArrayEquals(intArrayOf(0, 1), find("[", "["))
    }

    @Test
    fun `零长度的命中不要`() {
        // `a*` 在没 a 的位置也能空命中；空命中没法高亮，也没法当「一处」
        assertArrayEquals(intArrayOf(0, 3), find("aaa", "a*", plain.copy(regex = true)))
        assertArrayEquals(intArrayOf(0, 1, 2, 3), find("aba", "a*", plain.copy(regex = true)))
        assertArrayEquals(intArrayOf(), find("bbb", "a*", plain.copy(regex = true)))
        assertArrayEquals(intArrayOf(), find("abc", "x*", plain.copy(regex = true)))
    }

    @Test
    fun `空查询与空文本没有命中`() {
        assertNull(EditorSearch.compile("", plain))
        assertArrayEquals(intArrayOf(), find("", "a"))
        assertEquals(0, EditorSearch.count(find("abc", "x")))
    }

    //            012345678
    // "a b a b a" → 0..1, 4..5, 8..9
    private val three = intArrayOf(0, 1, 4, 5, 8, 9)

    @Test
    fun `往后找是起点不早于光标的第一处，到头绕回`() {
        val matches = find("a b a b a", "a")
        assertArrayEquals(three, matches)
        assertEquals(0, EditorSearch.indexAtOrAfter(matches, 0))
        assertEquals(1, EditorSearch.indexAtOrAfter(matches, 1))
        // 光标正好在某一处命中的起点：那一处就算「往后」的第一处
        assertEquals(1, EditorSearch.indexAtOrAfter(matches, 4))
        assertEquals(2, EditorSearch.indexAtOrAfter(matches, 5))
        // 最后一处之后：绕回第一处
        assertEquals(0, EditorSearch.indexAtOrAfter(matches, 9))
        assertEquals(-1, EditorSearch.indexAtOrAfter(IntArray(0), 0))
    }

    @Test
    fun `往前找是终点不晚于光标的最后一处，到头绕回`() {
        val matches = find("a b a b a", "a")
        assertEquals(2, EditorSearch.indexAtOrBefore(matches, 9))
        assertEquals(1, EditorSearch.indexAtOrBefore(matches, 8))
        assertEquals(1, EditorSearch.indexAtOrBefore(matches, 5))
        assertEquals(0, EditorSearch.indexAtOrBefore(matches, 1))
        // 第一处之前（光标在 0）：绕回最后一处
        assertEquals(2, EditorSearch.indexAtOrBefore(matches, 0))
        assertEquals(2, EditorSearch.indexAtOrBefore(matches, -1))
        assertEquals(-1, EditorSearch.indexAtOrBefore(IntArray(0), 0))
    }

    @Test
    fun `第一处与某段有交集的命中`() {
        val matches = find("a b a b a", "a")
        assertEquals(0, EditorSearch.firstOverlapping(matches, 0, 1))
        assertEquals(0, EditorSearch.firstOverlapping(matches, 0, 5))
        // 起点在段内
        assertEquals(1, EditorSearch.firstOverlapping(matches, 1, 5))
        assertEquals(1, EditorSearch.firstOverlapping(matches, 4, 5))
        assertEquals(2, EditorSearch.firstOverlapping(matches, 5, 9))
        // 段从两处命中之间开始、越过第二处
        assertEquals(2, EditorSearch.firstOverlapping(matches, 6, 20))
        // 段在两处命中之间
        assertEquals(-1, EditorSearch.firstOverlapping(matches, 1, 4))
        // 段在最后一处之后
        assertEquals(-1, EditorSearch.firstOverlapping(matches, 9, 20))
        assertEquals(-1, EditorSearch.firstOverlapping(IntArray(0), 0, 10))
    }

    @Test
    fun `命中跨行也照常给一对起止`() {
        val matches = find("ab\ncd", "b\nc")
        assertArrayEquals(intArrayOf(1, 4), matches)
        assertEquals(1, EditorSearch.count(matches))
        assertEquals(1, EditorSearch.start(matches, 0))
        assertEquals(4, EditorSearch.end(matches, 0))
    }

    // ── 替换（versionCode 755）──

    private fun pattern(query: String, options: EditorSearchOptions = plain) = EditorSearch.compile(query, options)!!

    @Test
    fun `全部替换：普通文字模式下替换串当字面量`() {
        assertEquals("baz bar baz", EditorSearch.replaceAll("foo bar foo", pattern("foo"), "baz", literal = true))
        // 替换串里的 $1 与反斜杠在普通文字模式下不解释
        assertEquals("$1x bar", EditorSearch.replaceAll("foo bar", pattern("foo"), "$1x", literal = true))
        assertEquals("a\\b bar", EditorSearch.replaceAll("foo bar", pattern("foo"), "a\\b", literal = true))
        // 没有命中：原样
        assertEquals("foo bar", EditorSearch.replaceAll("foo bar", pattern("zzz"), "x", literal = true))
    }

    @Test
    fun `全部替换：正则模式下替换串里的捕获组展开`() {
        val email = pattern("(\\w+)@(\\w+)", plain.copy(regex = true))
        assertEquals("b:a d:c", EditorSearch.replaceAll("a@b c@d", email, "$2:$1", literal = false))
        // 没参与匹配的组展开成空
        val either = pattern("(a)|(b)", plain.copy(regex = true))
        assertEquals("[a][b]", EditorSearch.replaceAll("ab", either, "[$1$2]", literal = false))
    }

    @Test
    fun `替换串里的组引用写错了，整条按普通文字`() {
        val one = pattern("(a)", plain.copy(regex = true))
        // $2：只有 1 个捕获组
        assertEquals("$2 $2", EditorSearch.replaceAll("a a", one, "$2", literal = false))
        assertEquals("$2 a", EditorSearch.replaceOne("a a", one, 0, "$2", literal = false))
        // 结尾一个孤零零的 $
        assertEquals("a$ a$", EditorSearch.replaceAll("a a", one, "a$", literal = false))
        // 结尾一个等着转义的反斜杠
        assertEquals("a\\ a\\", EditorSearch.replaceAll("a a", one, "a\\", literal = false))
    }

    @Test
    fun `换一处：从起点起的第一个命中`() {
        //            0123456789
        // "foo bar foo" → 0..3, 8..11
        val foo = pattern("foo")
        assertEquals("X bar foo", EditorSearch.replaceOne("foo bar foo", foo, 0, "X", literal = true))
        assertEquals("foo bar X", EditorSearch.replaceOne("foo bar foo", foo, 8, "X", literal = true))
        // 起点之后没有命中（最后一处命中从 8 开始）：原样
        assertEquals("foo bar foo", EditorSearch.replaceOne("foo bar foo", foo, 9, "X", literal = true))
        // 正则 + 捕获组："a@b c@d" 的第二处从 4 开始
        val email = pattern("(\\w+)@(\\w+)", plain.copy(regex = true))
        assertEquals("a@b d/c", EditorSearch.replaceOne("a@b c@d", email, 4, "$2/$1", literal = false))
    }

    @Test
    fun `零长度的命中不换`() {
        assertEquals("bbb", EditorSearch.replaceAll("bbb", pattern("a*", plain.copy(regex = true)), "X", literal = false))
        assertEquals("bbb", EditorSearch.replaceOne("bbb", pattern("a*", plain.copy(regex = true)), 0, "X", literal = false))
    }
}
