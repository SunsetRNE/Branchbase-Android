package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码页路径条的**纯函数**断言（`PathMatch.kt`）。
 *
 * 四件事：
 * 1. 输入怎么拆成路径段、根怎么显示（[pathSegments] / [pathDisplay]）；
 * 2. 三档匹配各自怎么算命中（[matchName] / [filterBySegment]）；
 * 3. 逐级下钻每一步怎么走（[drillStep]：唯一命中目录才进，其余停在原地过滤）；
 * 4. 零命中时整条输入能不能当全新路径创建（[newPathOf]：末段不以 `/` 结尾）。
 *
 * 接线（路径条怎么画、壳怎么解析）留在 `:app` 的 `PathFilterWiringSourceTest`。
 */
class PathMatchTest {

    private fun dir(name: String) = FileTreeItem(name = name, type = "dir", size = 0)
    private fun file(name: String) = FileTreeItem(name = name, type = "file", size = 12)

    // ── 1. 拆段与显示 ──

    @Test
    fun `空输入与只有斜杠都是零段`() {
        assertEquals(emptyList<String>(), pathSegments(""))
        assertEquals(emptyList<String>(), pathSegments("/"))
        assertEquals(emptyList<String>(), pathSegments("  "))
    }

    @Test
    fun `首尾与连续的斜杠都只是分隔符`() {
        assertEquals(listOf("app", "src"), pathSegments("app/src"))
        assertEquals(listOf("app", "src"), pathSegments("/app//src/"))
        assertEquals(listOf("app"), pathSegments("app"))
    }

    @Test
    fun `仓库根显示成一个斜杠`() {
        assertEquals("/", pathDisplay(""))
        assertEquals("/", pathDisplay("   "))
        assertEquals("app/src", pathDisplay("app/src"))
    }

    // ── 2. 三档匹配 ──

    @Test
    fun `严格档按前缀且区分大小写`() {
        assertTrue("前缀算命中（输一半也能定位）", matchName("app", "ap", PathMatchMode.STRICT))
        assertTrue(matchName("app", "app", PathMatchMode.STRICT))
        assertFalse("不是前缀不命中", matchName("app", "pp", PathMatchMode.STRICT))
        assertFalse("严格档区分大小写", matchName("App", "app", PathMatchMode.STRICT))
    }

    @Test
    fun `忽略大小写档仍是前缀`() {
        assertTrue(matchName("App", "app", PathMatchMode.IGNORE_CASE))
        assertTrue(matchName("app", "AP", PathMatchMode.IGNORE_CASE))
        assertFalse("仍然只认前缀", matchName("app", "pp", PathMatchMode.IGNORE_CASE))
    }

    @Test
    fun `粗略档认子串且不分大小写`() {
        assertTrue(matchName("main", "ai", PathMatchMode.ROUGH))
        assertTrue(matchName("Main", "AI", PathMatchMode.ROUGH))
        assertFalse(matchName("main", "nim", PathMatchMode.ROUGH))
    }

    @Test
    fun `空段不过滤`() {
        PathMatchMode.entries.forEach { assertTrue(matchName("anything", "", it)) }
        val items = listOf(dir("app"), file("README.md"))
        assertEquals(items, filterBySegment(items, "", PathMatchMode.STRICT))
        assertEquals(items, filterBySegment(items, "  ", PathMatchMode.ROUGH))
    }

    @Test
    fun `过滤只留下命中的且不重排`() {
        val items = listOf(dir("app"), dir("core"), dir("core-json"), file("README.md"))
        assertEquals(
            listOf(dir("core"), dir("core-json")),
            filterBySegment(items, "core", PathMatchMode.STRICT),
        )
        assertEquals(
            listOf(dir("core-json")),
            filterBySegment(items, "core-", PathMatchMode.STRICT),
        )
        // 顺序原样保留（排序只有 sortFileTree 一个真源）：`e` 命中 core / core-json / README.md
        assertEquals(
            listOf(dir("core"), dir("core-json"), file("README.md")),
            filterBySegment(items, "e", PathMatchMode.ROUGH),
        )
    }

    // ── 3. 逐级下钻 ──

    @Test
    fun `唯一命中目录就进去并带着剩下的段`() {
        val entries = listOf(dir("app"), dir("core"), file("README.md"))
        val step = drillStep(entries, listOf("app", "src", "main"), PathMatchMode.STRICT)
        assertEquals(DrillStep.Into("app", listOf("src", "main")), step)
    }

    @Test
    fun `最后一段唯一命中目录也进去（输完整条路径就停在那个目录）`() {
        val entries = listOf(dir("app"), dir("core"))
        assertEquals(DrillStep.Into("app", emptyList()), drillStep(entries, listOf("app"), PathMatchMode.STRICT))
    }

    @Test
    fun `命中多个就停在原地用这一段过滤`() {
        val entries = listOf(dir("core"), dir("core-json"), dir("app"))
        assertEquals(DrillStep.Stop("core"), drillStep(entries, listOf("core", "src"), PathMatchMode.STRICT))
    }

    @Test
    fun `唯一命中的是文件就不进去`() {
        val entries = listOf(file("README.md"), dir("app"))
        assertEquals(DrillStep.Stop("README"), drillStep(entries, listOf("README"), PathMatchMode.STRICT))
    }

    @Test
    fun `一个都没命中单独一档`() {
        val entries = listOf(dir("app"), dir("core"))
        // 不是一个 Stop：调用方要靠它区分「第一段就全不命中」（不该导航）与「走进目录后最后一段没命中」
        assertEquals(DrillStep.None("zzz"), drillStep(entries, listOf("zzz", "src"), PathMatchMode.STRICT))
        assertEquals(DrillStep.None("zzz"), drillStep(entries, listOf("zzz"), PathMatchMode.STRICT))
    }

    @Test
    fun `解析结论默认不是「什么都没命中」`() {
        // 只有第一段在根目录全不命中时，壳才标 nothingMatched（不导航）
        assertFalse(PathMatch("", "zzz").nothingMatched)
        assertFalse(PathMatch("app", null).nothingMatched)
        assertTrue(PathMatch("", "zzz", nothingMatched = true).nothingMatched)
    }

    @Test
    fun `没有段时不下钻`() {
        assertEquals(DrillStep.Stop(""), drillStep(listOf(dir("app")), emptyList(), PathMatchMode.STRICT))
    }

    @Test
    fun `粗略档下钻同样只认唯一命中`() {
        val entries = listOf(dir("main"), dir("manifest"))
        // 粗略档下 `ma` 命中两个 → 停在原地；`manif` 只命中一个 → 进去
        assertEquals(DrillStep.Stop("ma"), drillStep(entries, listOf("ma"), PathMatchMode.ROUGH))
        assertEquals(DrillStep.Into("manifest", emptyList()), drillStep(entries, listOf("manif"), PathMatchMode.ROUGH))
    }

    // ── 4. 零命中时的全新路径 ──

    @Test
    fun `末段不以斜杠结尾才可创建`() {
        assertEquals("a/b/c.txt", newPathOf("a/b/c.txt"))
        // 没有扩展名也照样是文件
        assertEquals("docs/Makefile", newPathOf("docs/Makefile"))
        assertEquals(".gitignore", newPathOf(".gitignore"))
        // 只打到目录：建不出东西（远端没有空文件夹）
        assertNull(newPathOf("a/b/"))
        assertNull(newPathOf("a/b/  "))
    }

    @Test
    fun `空输入与只有斜杠不可创建`() {
        assertNull(newPathOf(""))
        assertNull(newPathOf("/"))
        assertNull(newPathOf("  "))
    }

    @Test
    fun `连续斜杠与首尾空白只是分隔符`() {
        assertEquals("a/b", newPathOf("/a//b"))
        assertEquals("a/b", newPathOf(" a / b "))
    }

    @Test
    fun `跑出仓库根或盖住 git 目录的路径不可创建`() {
        assertNull(newPathOf("../x.txt"))
        assertNull(newPathOf("a/../b.txt"))
        assertNull(newPathOf("a/./b.txt"))
        assertNull(newPathOf(".git/config"))
        assertNull(newPathOf("a/.GIT/config"))
        assertNull(newPathOf("a\\b.txt"))
        assertNull(newPathOf("a/\u0000b.txt"))
    }

    @Test
    fun `解析结论默认不带全新路径`() {
        // 只有解析出「一个都没命中」时，壳才填 newPath（给创建入口用）
        assertNull(PathMatch("", "zzz").newPath)
        assertNull(PathMatch("app", null).newPath)
        assertEquals("zzz/x.txt", PathMatch("", "zzz", nothingMatched = true, newPath = "zzz/x.txt").newPath)
    }
}
