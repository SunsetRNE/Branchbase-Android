package com.branchbase.ui.repository

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地工作树目录读取的断言（`LocalTree.kt`）。
 *
 * 用临时目录搭一棵真的工作树：`.git` 是真是假不重要（只看它在不在），列表、排序、忽略规则
 * 与路径校验都读盘验证。
 */
class LocalTreeTest {

    private fun workTree(build: File.() -> Unit): File {
        val root = File.createTempFile("bb-local-tree", "").let { it.delete(); it.mkdirs(); it }
        File(root, ".git").mkdirs()
        root.build()
        return root
    }

    private fun File.file(path: String, text: String = "x") {
        val f = File(this, path)
        f.parentFile?.mkdirs()
        f.writeText(text)
    }

    private fun File.dir(path: String) {
        File(this, path).mkdirs()
    }

    private fun names(items: List<FileTreeItem>) = items.map { it.name }

    @Test
    fun `没有 git 目录就不是本地仓库`() = runBlocking {
        val root = File.createTempFile("bb-no-repo", "").let { it.delete(); it.mkdirs(); it }
        assertEquals(LocalTree.NoRepo, localTreeAt(root.path, ""))
    }

    @Test
    fun `列表与远端同一套排序（目录优先、同类里点开头最前、字母序）`() = runBlocking {
        val root = workTree {
            file("README.md", "hello")
            file(".gitignore", "")
            dir("app")
            dir("core")
            file("build.gradle.kts")
        }
        val tree = localTreeAt(root.path, "") as LocalTree.Entries
        // 排序只有 sortFileTree 一个真源：目录全在最前，文件里点开头的排前面
        assertEquals(listOf("app", "core", ".gitignore", "README.md", "build.gradle.kts"), names(tree.items))
        assertEquals("dir", tree.items[0].type)
        assertEquals("file", tree.items[2].type)
        assertEquals(5L, tree.items[3].size)
    }

    @Test
    fun `git 目录不出现在列表里`() = runBlocking {
        val root = workTree { file("a.txt") }
        val tree = localTreeAt(root.path, "") as LocalTree.Entries
        assertEquals(listOf("a.txt"), names(tree.items))
    }

    @Test
    fun `被 gitignore 忽略的条目不出现`() = runBlocking {
        val root = workTree {
            file(".gitignore", "build/\n*.iml\nlocal.properties\n")
            dir("build")
            file("build/out.txt")
            file("app/a.iml")
            file("app/a.kt")
            file("local.properties")
        }
        val rootItems = localTreeAt(root.path, "") as LocalTree.Entries
        assertEquals(listOf("app", ".gitignore"), names(rootItems.items))
        val appItems = localTreeAt(root.path, "app") as LocalTree.Entries
        assertEquals(listOf("a.kt"), names(appItems.items))
    }

    @Test
    fun `子目录的 gitignore 只管它下面`() = runBlocking {
        val root = workTree {
            file(".gitignore", "*.log\n")
            file("app/.gitignore", "!keep.log\n")
            file("app/keep.log")
            file("app/a.log")
            file("core/keep.log")
        }
        val app = localTreeAt(root.path, "app") as LocalTree.Entries
        assertEquals(listOf(".gitignore", "keep.log"), names(app.items))
        val core = localTreeAt(root.path, "core") as LocalTree.Entries
        assertEquals(emptyList<String>(), names(core.items))
    }

    @Test
    fun `git info exclude 也算忽略且仓库的 gitignore 盖过它`() = runBlocking {
        val root = workTree {
            file(".git/info/exclude", "*.log\nscratch/\n")
            file(".gitignore", "!keep.log\n")
            file("a.log")
            file("keep.log")
            dir("scratch")
            file("app/x.kt")
        }
        val items = localTreeAt(root.path, "") as LocalTree.Entries
        // a.log / scratch/ 被 info/exclude 忽略；keep.log 被根 .gitignore 的 `!` 救回来（.gitignore 优先级更高）
        assertEquals(listOf("app", ".gitignore", "keep.log"), names(items.items))
    }

    @Test
    fun `全局忽略按 git config 的 core excludesfile 读`() = runBlocking {
        val global = File.createTempFile("bb-global-ignore", "").apply { writeText("*.tmp\n") }
        val root = workTree {
            file(".git/config", "[core]\n\texcludesfile = ${global.path}\n")
            file("a.tmp")
            file("b.kt")
        }
        val items = localTreeAt(root.path, "") as LocalTree.Entries
        assertEquals(listOf("b.kt"), names(items.items))
    }

    @Test
    fun `被忽略的全新路径建不了`() = runBlocking {
        val root = workTree {
            file(".gitignore", "build/\n*.iml\n")
            file(".git/info/exclude", "scratch/\n")
            file("app/.gitignore", "gen/\n")
            file("app/a.kt")
        }
        assertTrue("目录被忽略", localNewPathIgnored(root.path, "build/x.txt"))
        assertTrue("上层目录被忽略", localNewPathIgnored(root.path, "build/a/b/x.txt"))
        assertTrue("文件本身命中", localNewPathIgnored(root.path, "app/a.iml"))
        assertTrue("已存在那层的 gitignore 管得到还不存在的子目录", localNewPathIgnored(root.path, "app/gen/x.kt"))
        assertTrue("info exclude 也算", localNewPathIgnored(root.path, "scratch/x.txt"))
        assertFalse(localNewPathIgnored(root.path, "app/b.kt"))
        assertFalse("不存在的目录里没有规则", localNewPathIgnored(root.path, "new/deep/x.kt"))
        assertFalse(localNewPathIgnored(root.path, ""))
        assertFalse("没有克隆就无从判定", localNewPathIgnored(File(root, "nope").path, "a.kt"))
    }

    @Test
    fun `没有这一层或路径跑出仓库根时如实报缺`() = runBlocking {
        val root = workTree { file("app/a.kt") }
        assertEquals(LocalTree.NoDir, localTreeAt(root.path, "nope"))
        assertEquals(LocalTree.NoDir, localTreeAt(root.path, "../"))
        assertEquals(LocalTree.NoDir, localTreeAt(root.path, "app/../.."))
        assertEquals(LocalTree.NoDir, localTreeAt(root.path, "app/a.kt"))
        assertNull(localEntriesAt(root.path, "nope"))
    }

    @Test
    fun `未跟踪的新文件同样列得出来`() = runBlocking {
        val root = workTree {
            file("tracked.txt")
            file("new/deep.txt")
        }
        val tree = localTreeAt(root.path, "new") as LocalTree.Entries
        assertEquals(listOf("deep.txt"), names(tree.items))
    }

    // ── 路径校验与读文件 ──

    @Test
    fun `路径校验拒掉空段、点点与仓库外`() {
        val root = workTree { file("app/a.kt") }
        assertTrue(localFileIn(root.path, "app/a.kt")!!.isFile)
        assertNull(localFileIn(root.path, "../x"))
        assertNull(localFileIn(root.path, "app/../x"))
        assertNull(localFileIn(root.path, "app//a.kt"))
        assertNull(localFileIn(root.path, ""))
        assertNull("绝对路径不是仓库内相对路径", localFileIn(root.path, "/etc/passwd"))
    }

    @Test
    fun `读本地文件文本`() = runBlocking {
        val root = workTree {
            file("app/a.kt", "fun main() {}")
            dir("empty")
        }
        assertEquals("fun main() {}", readLocalFileText(root.path, "app/a.kt"))
        assertNull("目录不是文件", readLocalFileText(root.path, "empty"))
        assertNull("不存在", readLocalFileText(root.path, "app/b.kt"))
        assertNull("跑出仓库根", readLocalFileText(root.path, "../x"))
    }

    @Test
    fun `读本地文件字节`() = runBlocking {
        val root = workTree {
            file("app/a.kt", "fun main() {}")
            dir("empty")
        }
        assertArrayEquals("fun main() {}".toByteArray(), readLocalFileBytes(root.path, "app/a.kt"))
        assertNull("目录不是文件", readLocalFileBytes(root.path, "empty"))
        assertNull("不存在", readLocalFileBytes(root.path, "app/b.kt"))
        assertNull("跑出仓库根", readLocalFileBytes(root.path, "../x"))
    }
}
