package com.branchbase.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地仓库目录迁移（外部存储 → 内部存储，1.0.91 的兼容处理）的钉子。
 *
 * ## 它守的是哪条结论
 *
 * 真机日志里 clone 稳定失败在 `.git/HEAD.lock`（见 `LocalRepos.base` 的说明）：
 * App 私有的**外部**存储目录这棵 FUSE 子树对 git 的锁文件语义不兼容，
 * 而同一个 FUSE 的别的子树与 ext4 都正常 → 仓库整体换到内部存储。
 *
 * 于是有两件事必须钉住：
 *
 * 1. **搬迁不能丢东西**：换存储位置是「兼容处理」，不是清理 —— 用户可能已经拉过仓库、
 *    里面有未推送的提交。`moveTree` 先试 rename、跨文件系统退化成复制 + 删源，
 *    两条路都要把整棵树带过去；
 * 2. **别改回去**：`base()` 一旦换回 `getExternalFilesDir`，这台机器上的 clone/commit
 *    会再次坏在锁文件上，而且**只会在真机上坏**（单测跑在 JVM 上，永远发现不了）——
 *    所以这条用源码级钉子钉住（与 `JniSignatureTest` 同一手法）。
 */
class LocalReposMigrationTest {

    private fun tempDir(tag: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "bb-localrepos-$tag-${ProcessHandle.current().pid()}")
        dir.deleteRecursively()
        dir.mkdirs()
        return dir
    }

    /** 造一棵「账号目录 → 仓库 → .git」的树，返回 (根, 文件清单)。 */
    private fun seedTree(root: File): List<String> {
        val files = listOf(
            "SunsetRNE/Branchbase-Android/.git/HEAD",
            "SunsetRNE/Branchbase-Android/.git/config",
            "SunsetRNE/Branchbase-Android/.git/refs/heads/main",
            "SunsetRNE/Branchbase-Android/README.md",
            "_guest/scratch/notes.txt",
        )
        files.forEach { rel ->
            val f = File(root, rel)
            f.parentFile?.mkdirs()
            f.writeText("内容：$rel")
        }
        return files
    }

    private fun assertTree(root: File, files: List<String>) {
        files.forEach { rel ->
            val f = File(root, rel)
            assertTrue("搬迁后缺少 $rel", f.exists())
            assertEquals("内容：$rel", f.readText())
        }
    }

    @Test
    fun `moveTree 把整棵树搬到新位置且源不残留`() {
        val src = tempDir("move-src")
        val dst = File(tempDir("move-dst"), "repos")
        val files = seedTree(src)

        assertTrue(moveTree(src, dst))

        assertTree(dst, files)
        assertFalse("搬完源目录不该还在（否则下次启动会再搬一遍）", src.exists())
    }

    @Test
    fun `copyTree 用于跨文件系统的退化路径`() {
        // rename 跨文件系统会失败，moveTree 退化成 copyTree + 删源 —— 这条路径必须自己成立
        val src = tempDir("copy-src")
        val dst = File(tempDir("copy-dst"), "repos")
        val files = seedTree(src)

        assertTrue(copyTree(src, dst))

        assertTree(dst, files)
        assertTrue("复制不删源（删源是 moveTree 的事）", src.exists())
    }

    @Test
    fun `单文件也能搬`() {
        val src = tempDir("file-src")
        val dst = tempDir("file-dst")
        val f = File(src, "branchbase-cacert.pem").apply { writeText("ca") }

        assertTrue(moveTree(f, File(dst, "branchbase-cacert.pem")))
        assertEquals("ca", File(dst, "branchbase-cacert.pem").readText())
        assertFalse(f.exists())
    }

    @Test
    fun `源不存在时返回失败而不是假成功`() {
        // 假成功会让迁移提前写标记文件，把「没搬完」当成「搬完了」
        val missing = File(tempDir("missing"), "nope")
        assertFalse(moveTree(missing, File(tempDir("missing-dst"), "nope")))
    }

    // ── v4：`{login}/{repo}` → `{login}/{owner}/{repo}` ─────────────────────────
    //
    // 这一族守的是 issue #2 P0-3 的「目录缺 owner」：上游与 fork 同名，平铺只能存在一个，
    // 而 picker 按仓库名判「已在本地」会把 fork 误标成上游已拉过。

    /** 造一个平铺仓库：`{loginRoot}/{repoName}/.git/config` 里写 origin URL。 */
    private fun seedFlat(loginRoot: File, repoName: String, originUrl: String): File {
        val dir = File(loginRoot, repoName)
        val cfg = File(dir, ".git/config")
        cfg.parentFile?.mkdirs()
        cfg.writeText(
            """
            [core]
                repositoryformatversion = 0
            [remote "origin"]
                url = $originUrl
                fetch = +refs/heads/*:refs/remotes/origin/*
            """.trimIndent(),
        )
        File(dir, "README.md").writeText("内容：$repoName")
        return dir
    }

    private fun loginRoot(tag: String): File = File(tempDir(tag), "SunsetRNE")

    @Test
    fun `owner 迁移把平铺仓库搬进 owner 子目录`() {
        val root = loginRoot("owner-basic").apply { mkdirs() }
        val src = seedFlat(root, "Branchbase-Android", "https://github.com/SunsetRNE/Branchbase-Android.git")

        assertTrue(migrateOneRepo(root, src))

        val dest = File(root, "SunsetRNE/Branchbase-Android")
        assertTrue("搬完应在 {login}/{owner}/{repo}：${dest.absolutePath}", dest.isDirectory)
        assertEquals("内容：Branchbase-Android", File(dest, "README.md").readText())
        assertTrue("config 必须整份跟过去", File(dest, ".git/config").isFile)
        assertFalse("旧目录不该还在", src.exists())
    }

    @Test
    fun `owner 迁移认 ssh 写法的 origin`() {
        val root = loginRoot("owner-ssh").apply { mkdirs() }
        val src = seedFlat(root, "Branchbase", "git@github.com:SunsetRNE/Branchbase.git")

        assertTrue(migrateOneRepo(root, src))
        assertTrue(File(root, "SunsetRNE/Branchbase/.git/config").isFile)
    }

    @Test
    fun `owner 迁移只认 remote origin`() {
        // upstream 不参与归属判定：拿它反推会把 fork 目录认成上游
        val both = """
            [remote "upstream"]
                url = https://github.com/SunsetRNE/Branchbase.git
            [remote "origin"]
                url = https://github.com/me/fork.git
        """.trimIndent()
        assertEquals("https://github.com/me/fork.git", originUrl(both))

        // 只有 upstream、没有 origin → 读不到（不拿别的 remote 反推归属）
        val onlyUpstream = """
            [remote "upstream"]
                url = https://github.com/SunsetRNE/Branchbase.git
        """.trimIndent()
        assertEquals(null, originUrl(onlyUpstream))
    }

    @Test
    fun `owner 迁移在没有 origin 时原地不动`() {
        val root = loginRoot("owner-noorigin").apply { mkdirs() }
        val src = File(root, "scratch")
        File(src, ".git").mkdirs()
        File(src, ".git/config").writeText("[core]\n\trepositoryformatversion = 0\n")

        assertFalse(migrateOneRepo(root, src))
        assertTrue("读不出 owner 时不许动目录", src.isDirectory)
    }

    @Test
    fun `owner 迁移目标已存在时不覆盖`() {
        val root = loginRoot("owner-collision").apply { mkdirs() }
        val src = seedFlat(root, "Branchbase-Android", "https://github.com/SunsetRNE/Branchbase-Android.git")
        val dest = File(root, "SunsetRNE/Branchbase-Android")
        File(dest, ".git").mkdirs()
        File(dest, "README.md").writeText("新目录里的内容")

        assertFalse("目标已存在不算成功（下一次启动还会再试）", migrateOneRepo(root, src))
        assertEquals("已存在的那棵树优先，不许被覆盖", "新目录里的内容", File(dest, "README.md").readText())
        assertEquals("内容：Branchbase-Android", File(src, "README.md").readText())
    }

    @Test
    fun `owner 迁移是幂等的且跳过已是 owner 层的目录`() {
        val root = loginRoot("owner-idempotent").apply { mkdirs() }
        seedFlat(root, "Branchbase-Android", "https://github.com/SunsetRNE/Branchbase-Android.git")

        LocalRepos.migrateOwnerLayout(root)
        val moved = File(root, "SunsetRNE/Branchbase-Android")
        assertTrue(moved.isDirectory)
        assertTrue("全部搬完应写标记", File(root, ".layout-owner").isFile)

        // 再跑一次：不许把 SunsetRNE/Branchbase-Android 当成平铺仓库再搬一层
        LocalRepos.migrateOwnerLayout(root)
        assertTrue(File(moved, "README.md").isFile)
        assertFalse("不许出现 {login}/{repo}/... 再套一层", File(root, "Branchbase-Android").exists())
    }

    @Test
    fun `owner 迁移有失败时不写标记`() {
        val root = loginRoot("owner-partial").apply { mkdirs() }
        seedFlat(root, "ok", "https://github.com/SunsetRNE/ok.git")
        val noOrigin = File(root, "scratch")
        File(noOrigin, ".git").mkdirs()
        File(noOrigin, ".git/config").writeText("[core]\n\trepositoryformatversion = 0\n")

        LocalRepos.migrateOwnerLayout(root)

        assertTrue("能搬的那份先搬", File(root, "SunsetRNE/ok/.git").isDirectory)
        assertFalse("有一份搬不动就不写标记，下次启动接着试", File(root, ".layout-owner").exists())
    }

    // ── v2：平铺 `{repo}` → `{login}/{repo}` ─────────────────────────────────
    //
    // 这一族守的是「搬不走的仓库不能被标记成搬完了」：标记一旦写下，账号目录里找不到的仓库
    // 在用户眼里就永远消失了（里面可能有未推送的提交）。口径与另外两条迁移一致：有失败就不写标记。

    /** 造一个平铺仓库：`{base}/{repoName}/.git/HEAD`。 */
    private fun seedFlatRepo(base: File, repoName: String): File {
        val dir = File(base, repoName)
        File(dir, ".git").mkdirs()
        File(dir, ".git/HEAD").writeText("ref: refs/heads/main")
        File(dir, "README.md").writeText("内容：$repoName")
        return dir
    }

    @Test
    fun `平铺迁移全部搬完才写标记`() {
        val base = tempDir("flat-ok")
        seedFlatRepo(base, "a")
        seedFlatRepo(base, "b")
        val target = File(base, "SunsetRNE")

        LocalRepos.migrateFlatLayout(base, target)

        assertEquals("内容：a", File(target, "a/README.md").readText())
        assertEquals("内容：b", File(target, "b/README.md").readText())
        assertTrue("全部搬完应写标记", File(base, ".layout-v2").isFile)
    }

    @Test
    fun `平铺迁移有失败时不写标记，旧目录留着，下次再试`() {
        val base = tempDir("flat-partial")
        val a = seedFlatRepo(base, "a")
        val b = seedFlatRepo(base, "b")
        // 账号目录的位置被一个同名文件占住：两条都搬不进去（renameTo 返回 false）
        val blocker = File(base, "SunsetRNE").apply { writeText("占位") }
        val target = File(base, "SunsetRNE")

        LocalRepos.migrateFlatLayout(base, target)

        assertFalse("搬不动就不写标记", File(base, ".layout-v2").exists())
        assertTrue("搬不走的仓库必须原地留着", File(a, "README.md").isFile)
        assertTrue("搬不走的仓库必须原地留着", File(b, "README.md").isFile)

        // 挡住的东西没了：下一次再跑，两条都搬进去、标记写上
        blocker.delete()
        LocalRepos.migrateFlatLayout(base, target)
        assertEquals("内容：a", File(target, "a/README.md").readText())
        assertEquals("内容：b", File(target, "b/README.md").readText())
        assertTrue("这次全部搬完，标记写上", File(base, ".layout-v2").isFile)
    }

    @Test
    fun `平铺迁移目标已存在时不覆盖，两边都留着`() {
        val base = tempDir("flat-collision")
        val old = seedFlatRepo(base, "a")
        val target = File(base, "SunsetRNE")
        File(target, "a/.git").mkdirs()
        File(target, "a/README.md").writeText("账号目录里已有的那份")

        LocalRepos.migrateFlatLayout(base, target)

        assertEquals("账号目录里已有的那棵树优先", "账号目录里已有的那份", File(target, "a/README.md").readText())
        assertEquals("旧根目录里的那份也留着", "内容：a", File(old, "README.md").readText())
        assertTrue("同名目标已存在不算失败", File(base, ".layout-v2").isFile)
    }

    @Test
    fun `仓库键认新旧两种布局`() {
        val root = loginRoot("keys").apply { mkdirs() }
        File(root, "SunsetRNE/Branchbase-Android/.git").mkdirs()
        File(root, "SunsetRNE/branchbase-fork/.git").mkdirs()
        // 迁移没搬走的旧键
        File(root, "scratch/.git").mkdirs()
        // 空目录 / 半成品不是仓库
        File(root, "SunsetRNE/empty").mkdirs()
        File(root, ".layout-owner").writeText("owner")

        assertEquals(
            listOf("SunsetRNE/Branchbase-Android", "SunsetRNE/branchbase-fork", "scratch"),
            LocalRepos.keysIn(root),
        )
    }

    @Test
    fun `仓库键带上 owner 与仓库名两段`() {
        assertEquals("SunsetRNE/Branchbase-Android", LocalRepos.key("SunsetRNE", "Branchbase-Android"))
        // 两段都 trim：带空白的目录名在备份 / 分享里是另一个名字
        assertEquals("SunsetRNE/Branchbase-Android", LocalRepos.key(" SunsetRNE ", " Branchbase-Android "))
    }

    @Test
    fun `远端 URL 反推 owner 与仓库名`() {
        assertEquals("SunsetRNE" to "Branchbase-Android", parseOwnerRepo("https://github.com/SunsetRNE/Branchbase-Android.git"))
        assertEquals("SunsetRNE" to "Branchbase-Android", parseOwnerRepo("git@github.com:SunsetRNE/Branchbase-Android.git"))
        assertEquals("a" to "b", parseOwnerRepo("file:///tmp/a/b"))
        assertEquals(null, parseOwnerRepo(""))
    }

    @Test
    fun `仓库根目录走内部存储`() {
        val source = File("src/main/java/com/branchbase/core/LocalRepos.kt")
        assertTrue("找不到 ${source.absolutePath}（单测工作目录应为 app 模块根）", source.exists())
        val text = source.readText()
        val base = text.substringAfter("fun base(context: Context): File =")
            .substringBefore("\n")
        assertTrue("base() 必须落在内部存储：$base", base.contains("noBackupFilesDir"))
        assertFalse(
            "base() 不能再回到外部存储 —— FUSE 子树上的锁文件语义会再次让 clone/commit 坏掉：$base",
            base.contains("getExternalFilesDir"),
        )
    }
}
