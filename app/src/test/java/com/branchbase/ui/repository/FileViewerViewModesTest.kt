package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件页视图轨道（Markdown / 代码 / 纯文本）的钉子（versionCode 601）。
 *
 * 两层：
 * 1. 段数是纯函数 [fileViewModes] —— 只有 `.md` / `.markdown` 给三段，其余两段；
 * 2. 壳必须把轨道卡与 Markdown 预览接上，且「按编辑时从 Markdown 落到代码」。
 *
 * 第 2 层是源码级钉子（套路同 `FileEditorWiringTest`）：轨道滑没滑、预览画没画只有真机肉眼可见，
 * JVM 单测里没有 Compose 运行时，只能把规则钉在源码上。
 */
class FileViewerViewModesTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ───────────────── 段数（纯函数） ─────────────────

    @Test
    fun `md 与 markdown 给三段且 Markdown 在最前`() {
        listOf("README.md", "docs/guide.markdown", "a.MD", "x/y/z.Markdown").forEach { path ->
            assertEquals(
                "$path 应给三段（Markdown / 代码 / 纯文本）",
                listOf(FileViewMode.MARKDOWN, FileViewMode.CODE, FileViewMode.PLAIN),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `其余文件只给两段`() {
        listOf("main.kt", "core/src/lib.rs", "LICENSE", "data.json", "notes.txt", "Makefile").forEach { path ->
            assertEquals(
                "$path 不是 Markdown：给两段（代码 / 纯文本），不给「点了必然空」的分段",
                listOf(FileViewMode.CODE, FileViewMode.PLAIN),
                fileViewModes(path),
            )
        }
    }

    @Test
    fun `目录名里的点不算扩展名`() {
        // `docs/v1.2/README` 的「最后一个点之后」是 `2/README`，不是扩展名
        assertEquals(listOf(FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README"))
        assertEquals(listOf(FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README.txt"))
        assertEquals(listOf(FileViewMode.MARKDOWN, FileViewMode.CODE, FileViewMode.PLAIN), fileViewModes("docs/v1.2/README.md"))
    }

    // ───────────────── 壳的接线（源码级） ─────────────────

    @Test
    fun `文件页接上轨道卡与 Markdown 预览`() {
        val text = source(viewerPath)
        listOf("FileViewModeTrack(", "FileViewerMarkdownBody(", "MarkdownLinkBase(").forEach {
            assertTrue("文件页漏接了 $it", text.contains(it))
        }
    }

    @Test
    fun `轨道只在正文就绪时画`() {
        // 加载中 / 出错时没有可切换的正文，画出来就是一枚点了没反应的分段
        assertTrue(
            "轨道卡必须包在「非加载中且无错误」里",
            Regex("""if \(!loading && error == null\) \{\s*FileViewModeTrack\(""").containsMatchIn(source(viewerPath)),
        )
    }

    @Test
    fun `按编辑时从 Markdown 落到代码`() {
        // 轨道只管「怎么看」，但预览里没有能打字的地方：按「编辑」时必须落到可编辑的视图
        assertTrue(
            "onEdit 里应在进入编辑态时把 Markdown 切成代码",
            Regex("""editing = true\s+draft = content[\s\S]{0,240}?viewMode = FileViewMode\.CODE""")
                .containsMatchIn(source(viewerPath)),
        )
    }

    @Test
    fun `编辑态下的预览读的是草稿`() {
        assertTrue(
            "编辑态切到 Markdown 时预览的应是草稿（不是原文）",
            Regex("""source = if \(editing\) draft else content""").containsMatchIn(source(viewerPath)),
        )
    }
}
