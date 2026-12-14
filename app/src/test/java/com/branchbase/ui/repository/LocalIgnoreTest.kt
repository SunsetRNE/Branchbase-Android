package com.branchbase.ui.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `.gitignore` 子集匹配的断言（`LocalIgnore.kt`）。
 *
 * 这套匹配只服务一件事：本地工作树的目录列表不把 git 不纳管的构建产物列出来。
 * 判据是「与 git 的常见写法一致」，不是逐位复刻 git。
 */
class LocalIgnoreTest {

    private fun root(text: String) = listOf(IgnoreRuleSet("", parseIgnoreRules(text)))

    private fun ignored(path: String, isDir: Boolean, sets: List<IgnoreRuleSet>) = isIgnored(path, isDir, sets)

    // ── 不带斜杠：任意深度下的文件名 ──

    @Test
    fun `不带斜杠的模式匹配任意深度的文件名`() {
        val sets = root("build/\n*.iml\nlocal.properties")
        assertTrue(ignored("build", true, sets))
        assertTrue(ignored("app/build", true, sets))
        assertTrue(ignored("a.iml", false, sets))
        assertTrue(ignored("app/src/a.iml", false, sets))
        assertTrue(ignored("local.properties", false, sets))
        assertFalse(ignored("build.gradle.kts", false, sets))
        assertFalse(ignored("app", true, sets))
    }

    @Test
    fun `结尾斜杠只匹配目录`() {
        val sets = root("build/")
        assertTrue(ignored("build", true, sets))
        assertFalse("同名文件不忽略", ignored("build", false, sets))
    }

    // ── 带斜杠：锚定在 gitignore 所在目录 ──

    @Test
    fun `带斜杠的模式锚定在所在目录`() {
        val sets = root("/docs\napp/src/gen")
        assertTrue(ignored("docs", true, sets))
        assertTrue(ignored("app/src/gen", true, sets))
        assertFalse("根上的规则不往深层跑", ignored("app/docs", true, sets))
        assertFalse(ignored("x/app/src/gen", true, sets))
    }

    @Test
    fun `子目录的 gitignore 只管它下面`() {
        val sets = listOf(
            IgnoreRuleSet("", parseIgnoreRules("*.log")),
            IgnoreRuleSet("app", parseIgnoreRules("build/\n!keep.log")),
        )
        assertTrue(ignored("app/build", true, sets))
        assertFalse("app 的规则管不到 core", ignored("core/build", true, sets))
        // 子目录的 `!` 覆盖根上的 `*.log`；根管不到 `app` 里面
        assertFalse(ignored("app/keep.log", false, sets))
        assertTrue(ignored("core/keep.log", false, sets))
        assertTrue(ignored("app/a.log", false, sets))
    }

    // ── 通配 ──

    @Test
    fun `星号不跨斜杠`() {
        val sets = root("a/*")
        assertTrue(ignored("a/b", true, sets))
        assertTrue(ignored("a/b/c", false, sets))
        assertFalse(ignored("a", true, sets))
        assertFalse(ignored("ax/b", false, sets))
    }

    @Test
    fun `双星号跨斜杠`() {
        val sets = root("a/**/b\n**/gen\nx/**")
        assertTrue(ignored("a/b", true, sets))
        assertTrue(ignored("a/m/b", true, sets))
        assertTrue(ignored("a/m/n/b", true, sets))
        assertFalse(ignored("am/b", true, sets))
        assertTrue(ignored("gen", true, sets))
        assertTrue(ignored("m/n/gen", true, sets))
        assertTrue(ignored("x/y", false, sets))
        assertTrue(ignored("x/y/z", false, sets))
    }

    @Test
    fun `问号只吃一个字符`() {
        val sets = root("a?.txt")
        assertTrue(ignored("ab.txt", false, sets))
        assertFalse(ignored("a.txt", false, sets))
        assertFalse(ignored("abc.txt", false, sets))
    }

    @Test
    fun `字符类`() {
        val sets = root("[ab].txt\n[!c]d.txt")
        assertTrue(ignored("a.txt", false, sets))
        assertTrue(ignored("b.txt", false, sets))
        assertFalse(ignored("c.txt", false, sets))
        assertTrue(ignored("ad.txt", false, sets))
        assertFalse(ignored("cd.txt", false, sets))
    }

    // ── 取消忽略 ──

    @Test
    fun `感叹号取消忽略且后面的规则盖过前面的`() {
        val sets = root("*.log\n!keep.log\nkeep.log")
        assertTrue(ignored("a.log", false, sets))
        assertTrue("最后一条又把它忽略了", ignored("keep.log", false, sets))
        val other = root("*.log\n!keep.log")
        assertFalse(ignored("keep.log", false, other))
    }

    @Test
    fun `被忽略目录里的文件救不回来`() {
        val sets = root("build/\n!build/keep.txt")
        assertTrue(ignored("build/keep.txt", false, sets))
    }

    // ── 注释、空行、坏正则 ──

    @Test
    fun `注释与空行不算规则`() {
        val sets = root("# 注释\n\n   \nbuild/")
        assertTrue(ignored("build", true, sets))
        assertFalse(ignored("# 注释", false, sets))
    }

    @Test
    fun `转义的首字符按字面量`() {
        val sets = root("\\#notes\n\\!important")
        assertTrue(ignored("#notes", false, sets))
        assertTrue(ignored("!important", false, sets))
    }

    @Test
    fun `写坏的正则只作废它自己`() {
        // `[z-a]` 是非法字符类：这一条丢掉，其余规则照常生效
        val sets = root("[z-a].txt\nbuild/")
        assertTrue(ignored("build", true, sets))
        assertFalse(ignored("a.txt", false, sets))
    }

    @Test
    fun `没有规则时什么都不忽略`() {
        assertFalse(isIgnored("build", true, emptyList()))
        assertFalse(isIgnored("", true, emptyList()))
    }
}
