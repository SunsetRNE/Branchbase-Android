package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码页「在当前目录新建」（落在**本地工作树**）的钉子：纯逻辑行为 + 源码级接线。
 *
 * ## 它守的是哪几条结论
 *
 * 1. **只建一层、只建在仓库里**：名字带 `/`、`.` / `..`、或目录跑出仓库根，一律不建；
 * 2. **不覆盖**：同名的文件 / 文件夹已经存在就如实失败，不悄悄覆盖别人的东西；
 * 3. **空文件夹不上传**：git 不纳管「一个文件都没有」的目录 —— [emptyFoldersIn] 就是提交页那句
 *    提示的唯一数据源，所以「最外层才报」「`.git` 不算」「读不到不猜成空」这几条必须钉住；
 * 4. **入口与提示真的接上了**：顶栏入口只在代码页出现、三个本地提交入口都把仓库目录交给了提交页。
 */
class LocalEntryCreateTest {

    private fun repo(tag: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "bb-localcreate-$tag-${ProcessHandle.current().pid()}")
        dir.deleteRecursively()
        File(dir, ".git").mkdirs()
        return dir
    }

    private fun failureOf(result: CreateEntryResult): CreateEntryFailure =
        (result as CreateEntryResult.Failed).failure

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ── 名字规整 ──

    @Test
    fun `名字规整_去掉首尾空白_只收单层名字`() {
        assertEquals("a.kt", normalizeEntryName("  a.kt "))
        assertEquals("新建 文件", normalizeEntryName("新建 文件"))
        assertNull("空串", normalizeEntryName(""))
        assertNull("全空白", normalizeEntryName("   "))
        assertNull("当前目录", normalizeEntryName("."))
        assertNull("上一层", normalizeEntryName(".."))
        assertNull("带正斜杠是路径不是名字", normalizeEntryName("a/b"))
        assertNull("带反斜杠是路径不是名字", normalizeEntryName("a\\b"))
        assertNull("NUL", normalizeEntryName("a\u0000b"))
    }

    // ── 新建 ──

    @Test
    fun `在仓库根与子目录里建文件_返回仓库内相对路径`() {
        val root = repo("file")
        File(root, "core").mkdirs()

        val atRoot = createLocalEntryIn(root.path, "", "README.md", LocalEntryKind.FILE)
        assertEquals(CreateEntryResult.Created("README.md"), atRoot)
        assertTrue(File(root, "README.md").isFile)
        assertEquals("新建的文件是空的", 0L, File(root, "README.md").length())

        val inDir = createLocalEntryIn(root.path, "core", "Main.kt", LocalEntryKind.FILE)
        assertEquals(CreateEntryResult.Created("core/Main.kt"), inDir)
        assertTrue(File(root, "core/Main.kt").isFile)
    }

    @Test
    fun `新建文件夹_是真的目录`() {
        val root = repo("folder")
        val result = createLocalEntryIn(root.path, "", "feature", LocalEntryKind.FOLDER)
        assertEquals(CreateEntryResult.Created("feature"), result)
        assertTrue(File(root, "feature").isDirectory)
    }

    @Test
    fun `同名已存在_如实失败_不覆盖`() {
        val root = repo("exists")
        File(root, "a.txt").writeText("原有内容")
        File(root, "docs").mkdirs()

        assertEquals(
            CreateEntryFailure.ALREADY_EXISTS,
            failureOf(createLocalEntryIn(root.path, "", "a.txt", LocalEntryKind.FILE)),
        )
        assertEquals("不许覆盖", "原有内容", File(root, "a.txt").readText())
        assertEquals(
            "文件在、又要建同名文件夹",
            CreateEntryFailure.ALREADY_EXISTS,
            failureOf(createLocalEntryIn(root.path, "", "a.txt", LocalEntryKind.FOLDER)),
        )
        assertEquals(
            "文件夹在、又要建同名文件",
            CreateEntryFailure.ALREADY_EXISTS,
            failureOf(createLocalEntryIn(root.path, "", "docs", LocalEntryKind.FILE)),
        )
    }

    @Test
    fun `名字不可用_不建任何东西`() {
        val root = repo("invalid")
        for (bad in listOf("", "  ", ".", "..", "a/b", "a\\b")) {
            assertEquals(
                "名字：$bad",
                CreateEntryFailure.INVALID_NAME,
                failureOf(createLocalEntryIn(root.path, "", bad, LocalEntryKind.FILE)),
            )
        }
        assertEquals("根下只该有 .git", listOf(".git"), root.list()!!.sorted())
    }

    @Test
    fun `目录跑出仓库根_不建`() {
        val root = repo("escape")
        val outside = File(root.parentFile, "bb-localcreate-outside-${ProcessHandle.current().pid()}")
        outside.deleteRecursively()
        outside.mkdirs()
        try {
            assertEquals(
                CreateEntryFailure.INVALID_NAME,
                failureOf(createLocalEntryIn(root.path, "../${outside.name}", "x", LocalEntryKind.FILE)),
            )
            assertFalse("仓库外不许多出文件", File(outside, "x").exists())
        } finally {
            outside.deleteRecursively()
        }
    }

    @Test
    fun `本地没有这个目录_如实失败`() {
        val root = repo("parent")
        assertEquals(
            CreateEntryFailure.PARENT_MISSING,
            failureOf(createLocalEntryIn(root.path, "not/there", "x", LocalEntryKind.FILE)),
        )
        assertFalse("不该顺手把缺的层级建出来", File(root, "not").exists())
    }

    @Test
    fun `没有本地克隆_如实失败`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "bb-localcreate-noclone-${ProcessHandle.current().pid()}")
        dir.deleteRecursively()
        dir.mkdirs()
        assertEquals(
            CreateEntryFailure.NO_LOCAL_REPO,
            failureOf(createLocalEntryIn(dir.path, "", "x", LocalEntryKind.FILE)),
        )
        assertFalse(dir.list()!!.contains("x"))
    }

    // ── 空文件夹扫描 ──

    @Test
    fun `空文件夹扫描_只报最外层_有文件的目录不报`() {
        val root = repo("scan")
        File(root, ".git/HEAD").writeText("ref: refs/heads/main")
        File(root, "README.md").writeText("x")
        File(root, "docs").mkdirs()
        File(root, "docs/guide.md").writeText("x")
        File(root, "empty").mkdirs()
        File(root, "nested/inner").mkdirs()
        File(root, "build").mkdirs()

        // `nested/inner` 也是空的，但报 `nested` 就够：在它里面任何一处放文件，整条路径都会跟着上传
        assertEquals(listOf("build", "empty", "nested"), emptyFoldersIn(root.path))

        // 放一个文件进去：那一支就不再是空文件夹
        File(root, "empty/.gitkeep").writeText("")
        assertEquals(listOf("build", "nested"), emptyFoldersIn(root.path))
    }

    @Test
    fun `空文件夹扫描_没有本地克隆时什么都不报`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "bb-localcreate-scan-noclone-${ProcessHandle.current().pid()}")
        dir.deleteRecursively()
        File(dir, "empty").mkdirs()
        assertEquals(emptyList<String>(), emptyFoldersIn(dir.path))
    }

    @Test
    fun `空文件夹扫描_新建的空文件夹会被报出来`() {
        val root = repo("scan-new")
        File(root, "README.md").writeText("x")
        assertEquals(emptyList<String>(), emptyFoldersIn(root.path))
        assertTrue(createLocalEntryIn(root.path, "", "feature", LocalEntryKind.FOLDER) is CreateEntryResult.Created)
        assertEquals(listOf("feature"), emptyFoldersIn(root.path))
    }

    // ── 源码级接线 ──

    @Test
    fun `新建入口挂在文件列表页_顶栏不再有它`() {
        val repoPage = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val codePage = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        assertTrue("入口挂在文件列表页上", codePage.contains("CodeCreateFab("))
        assertFalse("顶栏不再有代码页专属的入口", repoPage.contains("CodeCreateEntryAction("))
        val header = repoPage.substringAfter("private fun RepoScaffold(").substringBefore("\n}\n")
        // 2026-12-23 起 actions 槽重新接上（issue 页的筛选入口），但代码页的「新建」不在里面
        assertFalse("顶栏的 actions 槽里没有代码页的「新建」", header.contains("CodeCreate"))
    }

    @Test
    fun `入口是右下角的大圆悬浮球`() {
        // 679：文件列表拆成独立页面，「新建」改成悬浮球；682：挪到右下角（适配单手）、大圆、取用户给的颜色；
        // 2026-12-21：用户裁决悬浮球去掉阴影（对齐 GitHub 网页端），球本身保留
        val create = source("src/main/java/com/branchbase/ui/repository/LocalEntryCreate.kt")
        val page = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        val body = create.substringAfter("internal fun CodeCreateFab(").substringBefore("\n}\n")
        assertTrue("走浮层卡按钮", body.contains("FloatingCardButton("))
        assertTrue("圆形", body.contains("shape = CircleShape"))
        assertTrue("64dp 大圆", body.contains("modifier.size(CodeCreateFabSize)") && create.contains("internal val CodeCreateFabSize = 64.dp"))
        assertTrue("不要阴影", body.contains("level = null"))
        assertTrue(
            "浮层卡按钮的 level 收成可空（null = 只要卡面、不要阴影）",
            source("../ui-kit/src/main/java/com/branchbase/uikit/FloatingCard.kt").contains("level: CardShadowLevel? = CardElevation"),
        )
        assertTrue(
            "底色走色板角色（浅色取用户给的截图）",
            body.contains("containerColor = Primer.FabSurface") &&
                source("../theme-api/src/main/java/com/branchbase/theme/ThemePalette.kt").contains("fabSurface = Color(0xFFDDE5FC)"),
        )
        assertTrue("图标 28dp", body.contains("Modifier.size(28.dp)"))
        assertTrue("不占布局位置（由调用方给落点）", body.contains("modifier: Modifier = Modifier,"))
        assertTrue("落在右下角", page.contains("Modifier\n                .align(Alignment.BottomEnd)"))
        assertTrue(
            "离底部有一段距离",
            page.contains(".padding(end = CodeCreateFabEndInset, bottom = CodeCreateFabBottomInset),") &&
                create.contains("internal val CodeCreateFabBottomInset = 72.dp"),
        )
    }

    @Test
    fun `没有本地克隆时悬浮球也在_只建文件`() {
        val create = source("src/main/java/com/branchbase/ui/repository/LocalEntryCreate.kt")
        val body = create.substringAfter("internal fun CodeCreateFab(").substringBefore("\n}\n")
        assertFalse("不再按「有没有克隆」决定画不画", body.contains("if (!cloned) return"))
        assertTrue("弹窗按克隆状态决定给不给「文件夹」", body.contains("allowFolder = cloned == true,"))
        val dialog = create.substringAfter("private fun CreateEntryDialog(").substringBefore("\n}\n")
        assertTrue("没有本地工作树：名字规整后交给文件页开成新文件", dialog.contains("onCreated(joinPath(path.trim('/'), valid))"))
        assertTrue("「文件夹」只在有本地工作树时出现", dialog.contains("if (allowFolder) {"))
    }

    @Test
    fun `三个本地提交入口都把仓库目录交给提交页`() {
        val callers = listOf(
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
            "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt",
        )
        for (path in callers) {
            assertTrue(
                "$path 的 StageCommitScreen 没传 repoDir（空文件夹提示会失效）",
                Regex("StageCommitScreen\\([\\s\\S]*?repoDir =").containsMatchIn(source(path)),
            )
        }
    }

    @Test
    fun `提交页真的扫空文件夹并提示`() {
        val prep = source("src/main/java/com/branchbase/ui/decision/CommitPrepScreens.kt")
        assertTrue("提交页扫工作树", prep.contains("emptyFoldersIn(repoDir)"))
        assertTrue("只在本地仓库档扫", prep.contains("if (localRepo && repoDir != null)"))
        assertTrue("提示走复数资源（计数）", prep.contains("R.plurals.note_empty_folders_not_committed"))
        assertTrue("名字清单只有一处真源", prep.contains("emptyFolderNames(emptyFolders)"))
    }

    @Test
    fun `只建了空文件夹时_提交出口要说清为什么没有可提交内容`() {
        // 工作区「干净」+ 空文件夹：只说「没有可提交的东西」，用户会以为新建没生效
        for (path in listOf(
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
        )) {
            val text = source(path)
            assertTrue("$path：没有改动时先扫空文件夹", text.contains("emptyFoldersIn(dir)"))
            assertTrue("$path：扫到了就说空文件夹那句", text.contains("emptyFoldersNote(context, empties)"))
        }
    }
}
