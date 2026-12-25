package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件编辑器「草稿旁挂文件 / sha 回写 / ref 贯通」的钉子（issue #2 P0-4 D 组 6 小项）。
 *
 * 前 7 条钉纯函数（旁挂文件过滤、两种 sha 解析）；后几条是源码级扫描 ——
 * 这些行为只有真机上连着 GitHub 才看得见（`?ref=` 带没带、第二次保存 409、反馈条有没有出现），
 * JVM 单测没有网络与 Compose 运行时，只能把规则钉在源码上（套路同 `FileEditorWiringTest`）。
 */
class FileEditorDraftTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private fun code(path: String): String =
        source(path).lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")

    // ── stagedDraftPaths：`.base` / `.remote` 不是待提交文件 ──

    @Test
    fun `草稿的 eol 旁挂文件不进待提交清单`() {
        // 成对出现：跟着草稿一起滤掉
        assertEquals(
            listOf("src/Foo.kt", "README.md"),
            stagedDraftPaths(listOf("src/Foo.kt", "src/Foo.kt.eol", "README.md")),
        )
        // 仓库里真有一个叫 Foo.eol 的文件：它的草稿也叫 Foo.eol，旁挂是 Foo.eol.eol —— 只滤旁挂
        assertEquals(
            listOf("Foo.eol"),
            stagedDraftPaths(listOf("Foo.eol", "Foo.eol.eol")),
        )
        // 孤儿旁挂（原草稿已删）：内容是换行符名字的也滤掉
        assertEquals(
            listOf("a.txt"),
            stagedDraftPaths(listOf("a.txt", "b.md.eol"), eolLike = setOf("b.md.eol")),
        )
        // 孤儿但内容不是换行符名字（仓库里真有这么一个文件）：留着
        assertEquals(
            listOf("a.txt", "b.md.eol"),
            stagedDraftPaths(listOf("a.txt", "b.md.eol")),
        )
    }

    @Test
    fun `草稿的 enc 旁挂文件不进待提交清单`() {
        // 成对出现：跟着草稿一起滤掉
        assertEquals(
            listOf("src/Foo.kt", "README.md"),
            stagedDraftPaths(listOf("src/Foo.kt", "src/Foo.kt.enc", "README.md")),
        )
        // 仓库里真有一个叫 Foo.enc 的文件：它的草稿也叫 Foo.enc，旁挂是 Foo.enc.enc —— 只滤旁挂
        assertEquals(
            listOf("Foo.enc"),
            stagedDraftPaths(listOf("Foo.enc", "Foo.enc.enc")),
        )
        // 孤儿旁挂（原草稿已删）：内容是编码名的也滤掉
        assertEquals(
            listOf("a.txt"),
            stagedDraftPaths(listOf("a.txt", "b.md.enc"), encLike = setOf("b.md.enc")),
        )
        // 孤儿但内容不是编码名（仓库里真有这么一个文件）：留着
        assertEquals(
            listOf("a.txt", "b.md.enc"),
            stagedDraftPaths(listOf("a.txt", "b.md.enc")),
        )
    }

    @Test
    fun `草稿的 base 与 remote 旁挂文件不进待提交清单`() {
        val all = listOf("src/Foo.kt", "src/Foo.kt.base", "src/Foo.kt.remote", "README.md")
        assertEquals(
            listOf("src/Foo.kt", "README.md"),
            stagedDraftPaths(all),
        )
    }

    @Test
    fun `仓库里真叫 Foo_base 的文件不会被后缀一刀切误杀`() {
        // 仓库里有一个 Foo.base：它的草稿叫 Foo.base，旁挂文件才是 Foo.base.base
        val all = listOf("Foo.base", "Foo.base.base")
        assertEquals(listOf("Foo.base"), stagedDraftPaths(all))
    }

    @Test
    fun `孤儿 base 按内容是 40 位 sha 识别`() {
        // 旧版本的批量提交删了草稿却留下 `.base`（原文件已不在目录里）
        val all = listOf("Legacy.kt.base")
        assertEquals(emptyList<String>(), stagedDraftPaths(all, shaLike = setOf("Legacy.kt.base")))
        // 不提供内容判据时无法确认，保持原样（宁可多列，不可把真草稿抹掉）
        assertEquals(all, stagedDraftPaths(all))
    }

    @Test
    fun `当前内存草稿的旁挂文件也要过滤`() {
        // 当前文件还没落盘为草稿，只有基准文件在磁盘上
        assertEquals(emptyList<String>(), stagedDraftPaths(listOf("A.kt.base"), currentPath = "A.kt"))
    }

    // ── 两种 sha 解析 ──

    @Test
    fun `GET 响应取顶层 blob sha`() {
        val json = """{"name":"Foo.kt","sha":"a1b2c3d4e5f60718293a4b5c6d7e8f9012345678","type":"file"}"""
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f9012345678", contentSha(json))
    }

    @Test
    fun `PUT 响应取 content sha 而不是 commit sha`() {
        val json = """
            {"content":{"name":"Foo.kt","sha":"1111111111111111111111111111111111111111","path":"Foo.kt"},
             "commit":{"sha":"2222222222222222222222222222222222222222","message":"update"}}
        """.trimIndent()
        // 下一次编辑要交给 PUT 的是文件 blob 的 sha；拿 commit sha 会直接 409
        assertEquals("1111111111111111111111111111111111111111", putContentSha(json))
    }

    @Test
    fun `失败与空响应解析为 null`() {
        assertNull(contentSha(null))
        assertNull(contentSha("ERROR:网络不可用"))
        assertNull(contentSha("{}"))
        assertNull(putContentSha("""{"commit":{"sha":"x"}}"""))
    }

    // ── 源码扫描：读/写都带 ref，提交后回写 sha ──

    @Test
    fun `读文件内容必须带 ref`() {
        val text = code(viewerPath)
        assertTrue(
            "内容 GET 必须带 ?ref=（否则非默认分支的仓库读到的是 main 的文件）",
            text.contains("contents/\$encoded\${refQuery()}"),
        )
        assertTrue(
            "离线冲突检测的 GET 也必须带 ref",
            text.contains("contents/\${encodePath(path)}\${refQuery()}"),
        )
        assertTrue("缓存键必须按 ref 隔离", text.contains("PageCache.fileKey(owner, repo, p, ref)"))
    }

    @Test
    fun `提交必须写回触发这次编辑的 ref 而不是硬编码 main`() {
        val text = code(viewerPath)
        assertTrue(
            "putContents 的分支参数必须是 ref",
            Regex("putContents\\([^)]*,\\s*sha,\\s*ref\\)").containsMatchIn(text),
        )
        assertTrue(
            "commitFiles 的分支参数必须是 ref",
            Regex("commitFiles\\(host, token, owner, repo, ref, message, files\\)").containsMatchIn(text),
        )
        assertFalse(
            "不得再把分支硬编码成 main",
            text.contains("putContents(host, token, owner, repo, path, message, draft, sha, \"main\")"),
        )
        assertFalse(
            "不得再把分支硬编码成 main",
            text.contains("commitFiles(host, token, owner, repo, \"main\", message, files)"),
        )
    }

    @Test
    fun `单文件提交成功后回写新 blob sha`() {
        val text = code(viewerPath)
        assertTrue(
            "PUT 成功后必须把 content.sha 回写到内存态，否则第二次编辑保存必然 409",
            text.contains("val newSha = putContentSha(result)"),
        )
        assertTrue("批量提交没有 per-file sha，必须按 ref 重读一次", text.contains("refreshBlobSha()"))
    }

    @Test
    fun `离线冲突保留本地后要更新草稿基准 sha`() {
        val text = code(viewerPath)
        // 只改内存 sha：紧接着的 doCommitSingle 会再判一次冲突 → 同一弹窗无限循环
        assertTrue(
            "「保留本地」必须把草稿基准改成远端当前 sha",
            Regex("\"keep\"[\\s\\S]{0,900}saveDraftBaseSha\\(fresh\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `恢复草稿与放弃草稿要显式通知编辑器换文本`() {
        val text = code(viewerPath)
        assertTrue(
            "编辑器必须收到 draftRevision",
            text.contains("textRevision = draftRevision"),
        )
        // 六处外部替换：正文到位、恢复草稿、放弃草稿回到原文、查看远端、冲突后载入远端、
        // 重新加载（来源里的正文没变、但草稿改过 —— 756；用户输入不 +1）
        assertEquals(
            6,
            Regex("draftRevision\\+\\+").findAll(text).count(),
        )
    }

    // ── 草稿 500ms 防抖落盘 ──

    @Test
    fun `草稿与正文不同才自动落盘`() {
        // 740 起页面打开即编辑，没有「进没进编辑态」这一问
        assertTrue(shouldAutosaveDraft(draft = "改过的", content = "原文"))
        assertFalse("内容没变不该写草稿", shouldAutosaveDraft(draft = "原文", content = "原文"))
    }

    @Test
    fun `草稿在输入后 500ms 防抖落盘且写盘在 IO`() {
        val text = code(viewerPath)
        assertTrue("防抖窗口必须是 500ms", text.contains("DRAFT_AUTOSAVE_MS = 500L"))
        assertTrue(
            "输入（draft / content）变化要启动防抖计时",
            Regex("LaunchedEffect\\(draft, content, submitting, page\\)[\\s\\S]{0,300}delay\\(DRAFT_AUTOSAVE_MS\\)")
                .containsMatchIn(text),
        )
        assertTrue(
            "写盘必须在 IO 线程（组合期 / 主线程不做文件 IO）",
            Regex("delay\\(DRAFT_AUTOSAVE_MS\\)[\\s\\S]{0,160}withContext\\(Dispatchers\\.IO\\) \\{ saveDraft\\(\\) }")
                .containsMatchIn(text),
        )
        assertFalse(
            "自动落盘不得动编辑器回灌版本号（413 契约：只有外部替换才 +1）",
            Regex("DRAFT_AUTOSAVE_MS[\\s\\S]{0,240}draftRevision").containsMatchIn(text),
        )
    }

    @Test
    fun `放弃编辑时清掉防抖落盘的草稿`() {
        val text = code(viewerPath)
        // 防抖可能已经写过一版；用户选「放弃」后不该再弹「恢复草稿」
        assertTrue(
            "「放弃」必须清掉磁盘上的自动草稿",
            Regex("draft = content[\\s\\S]{0,260}clearDraft\\(\\)").containsMatchIn(text),
        )
        // 守卫框里的两处落盘都要离开主线程
        assertTrue(
            "守卫框的保存草稿也要在 IO 线程",
            Regex("withContext\\(Dispatchers\\.IO\\) \\{ saveDraft\\(\\) }").containsMatchIn(text),
        )
    }

    // ── 新文件（「文件即路径」：点「创建」之后、保存之前，它不存在于任何地方） ──

    @Test
    fun `清掉草稿后空掉的目录一并收掉`() {
        val root = File.createTempFile("bb-draft", "").let { it.delete(); it.mkdirs(); it }
        val draft = File(root, "a/b/c.txt")
        draft.parentFile?.mkdirs()
        draft.writeText("x")
        File(root, "a/keep.txt").writeText("y")

        // 草稿文件还在时 b 不算空：只收确定空掉的目录
        pruneEmptyDirs(draft.parentFile, root)
        assertTrue(File(root, "a/b").exists())

        draft.delete()
        pruneEmptyDirs(draft.parentFile, root)
        assertFalse("草稿删掉后空掉的 b 收掉", File(root, "a/b").exists())
        assertTrue("a 里还有东西，不动", File(root, "a").exists())

        File(root, "a/keep.txt").delete()
        pruneEmptyDirs(File(root, "a"), root)
        assertFalse("a 也空了就收掉", File(root, "a").exists())
        assertTrue("草稿根自己不动", root.isDirectory)
    }

    @Test
    fun `非空目录与草稿根自己不删`() {
        val root = File.createTempFile("bb-draft", "").let { it.delete(); it.mkdirs(); it }
        File(root, "a/b").mkdirs()
        File(root, "a/b/c.txt").writeText("x")
        pruneEmptyDirs(File(root, "a/b"), root)
        assertTrue(File(root, "a/b/c.txt").exists())
        // from 就是 root：什么都不做
        pruneEmptyDirs(root, root)
        assertTrue(root.isDirectory)
        // root 之外的目录不碰
        val outside = File.createTempFile("bb-draft-out", "").let { it.delete(); it.mkdirs(); it }
        pruneEmptyDirs(outside, root)
        assertTrue(outside.isDirectory)
    }

    @Test
    fun `新文件提交成功才通知宿主`() {
        val text = code(viewerPath)
        // 740 起所有文件都打开即编辑；新文件只是「正文还不存在」，不去远端白取一次
        assertTrue("新文件初始不加载", text.contains("mutableStateOf(!newFile)"))
        assertTrue("新文件不去远端白取一次", Regex("if \\(isNew\\) \\{[\\s\\S]{0,80}loading = false").containsMatchIn(text))
        assertEquals(
            "三条提交路（单次 / 批量 / 本地）成功后都要翻成已存在并通知宿主",
            3,
            Regex("if \\(isNew\\) \\{[\\s\\S]{0,120}onCreated\\(path\\)").findAll(text).count(),
        )
        assertTrue("空的新文件也算一条待提交内容", text.contains("draft.isNotBlank() || isNew"))
    }

    @Test
    fun `新文件不留时路径与文件都不创建`() {
        val text = code(viewerPath)
        // 一个字都没写就离开：清掉草稿（连空目录）再回代码页
        assertTrue(
            "没写内容直接离开",
            Regex("isNew && draft == content -> scope\\.launch \\{[\\s\\S]{0,160}clearDraft\\(\\)[\\s\\S]{0,80}onBack\\(\\)").containsMatchIn(text),
        )
        // 守卫框的「放弃」：清掉再回代码页
        assertTrue(
            "守卫框选「放弃」",
            Regex("withContext\\(Dispatchers\\.IO\\) \\{ clearDraft\\(\\) \\}[\\s\\S]{0,160}onBack\\(\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `feedback 写入必须有读取点`() {
        val text = code(viewerPath)
        // 写入口（739 起侧栏退场，只喂侧栏的那批写入跟着删了，剩下提交 / 草稿 / 冲突这几条路）
        assertTrue("本页应仍有大量 feedback 写入", Regex("feedback\\s*=\\s*Feedback\\(").findAll(text).count() >= 12)
        // 读取点：唯一的渲染出口
        assertTrue("feedback 必须被渲染出来", text.contains("feedback?.let { fb ->"))
        assertTrue("必须使用产生方给出的语气（ok），不按文案猜", text.contains("ok = fb.ok"))
        // B6e（versionCode 461）起反馈条搬进了 :feature-browse 的 FileViewerReadOnly.kt（private → public）
        assertTrue(
            "反馈条本身要存在",
            source("../feature-browse/src/main/java/com/branchbase/ui/repository/FileViewerReadOnly.kt")
                .contains("fun FeedbackBar("),
        )
    }
}
