package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B5a（versionCode 454）的壳接线钉子：Issue 详情的**只读渲染**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 写链路符号，壳必须把写入口与两个插槽都接回来。
 *
 * ## 为什么必须有
 *
 * 这一页是「只读写混装」（规格 §1.4）：取数（缓存 + 引擎 + 本地反应登记表）与写链路
 * （评论 / 反应 / 删除 / 关闭 / 重开）留在 `:app`，模块只渲染。这条链路上**没有任何编译期约束**：
 * 模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了传 `actions` 或插槽，编译也照样过，只是页面少了输入器 / 写入口全变只读。
 *
 * 所以按源码钉两件事：
 * 1. 模块的 `IssueDetailContent.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `IssueDetailScreen.kt` 必须接上写入口与插槽，且写端点仍然只出现在壳里。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class IssueDetailShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleContent = "../feature-browse/src/main/java/com/branchbase/ui/repository/IssueDetailContent.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/IssueDetailScreen.kt"

    @Test
    fun `模块的只读内容不碰取数与写链路符号`() {
        val src = source(moduleContent)
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 本地登记表 / 会话 / 相对时间 / markdown 渲染
            "RustBridge", "SearchCacheManager", "SearchCacheDatabase", "PageCache",
            "IssueReactionStore", "sessionInfo", "markdownToHtml",
            // 导航与日志
            "BranchbaseLazyColumn", "PageBackHandler", "LocalFloatingBarReservedHeight",
            "barAwareBottomPadding", "Logger",
            // 写端点（远端写操作一个都不许进模块）
            "createIssueComment", "deleteIssueComment", "updateIssueComment",
            "updateIssueBody", "updateIssueState", "postJson", "deleteJson",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.",
        )
        val hits = forbidden.filter { src.contains(it) }
        assertTrue(
            "模块源码里又出现取数 / 写链路 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 注入面本身要在（少一个就是「搬了但没接」）
        assertTrue(src.contains("actions: IssueDetailActions?"))
        assertTrue(src.contains("richBody: (@Composable (String) -> Unit)?"))
        assertTrue(src.contains("composer: (@Composable () -> Unit)?"))
        assertTrue(src.contains("data class IssueDetailView("))
        // 模块自己定义的公开面
        assertTrue(src.contains("fun applyReactionDelta("))
        assertTrue(src.contains("fun needsRichRenderer("))
    }

    @Test
    fun `壳把写入口与两个插槽都接上`() {
        val src = source(shell)
        val required = listOf(
            "IssueDetailContent(",
            "view = IssueDetailView(",
            "actions = actions",
            "richBody = { html ->",
            "composer = {",
            "listBottomPadding = barAwareBottomPadding(",
            "scrollToEnd = pendingScrollToEnd",
            // 写端点仍然只在壳里
            "RustBridge.createIssueComment(",
            "RustBridge.deleteIssueComment(",
            "RustBridge.updateIssueComment(",
            "RustBridge.updateIssueBody(",
            "RustBridge.updateIssueState(",
            "RustBridge.postJson(",
            "RustBridge.deleteJson(",
            // 编辑态的返回键仍然由页面自己消费
            "PageBackHandler(editing != null)",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些：$missing", missing.isEmpty())
        // 相对时间由模块自己算（`relativeTimeText`），壳不再注入
        assertFalse("壳不许再注入相对时间", src.contains("relativeTime"))
        assertFalse(
            "模块的入口不许再带相对时间注入参数",
            source(moduleContent).contains("relativeTime: (String) -> LocalizedText"),
        )
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        assertFalse(
            "模块里不许有 IssueDetailScreen.kt（同包同名 → 重复的 IssueDetailScreenKt）",
            File("../feature-browse/src/main/java/com/branchbase/ui/repository/IssueDetailScreen.kt").exists(),
        )
    }

    @Test
    fun `文案入口只剩共享键那一个重载`() {
        // B5c（versionCode 456）起独占键由模块读自己的 R、模型层文案由模块解析 ——
        // 壳只回答「共享键是哪一句」，另两个重载没有调用方，按规格 §6 删掉（不留空壳）。
        val module = source("../feature-browse/src/main/java/com/branchbase/browse/BrowseStrings.kt")
        assertTrue(
            "模块的 BrowseStrings 只该剩带参数的那一个重载",
            module.contains("fun text(key: BrowseTextKey, vararg args: Any): String"),
        )
        listOf(
            "fun text(key: BrowseTextKey): String",
            "fun text(text: BrowseText): String",
        ).forEach { sig ->
            assertFalse("没有调用方的重载不许留：$sig", module.contains(sig))
        }
        val impl = source("src/main/java/com/branchbase/browse/BrowseStringsShell.kt")
        assertTrue("壳实现缺 stringResource(key.res(), *args)", impl.contains("stringResource(key.res(), *args)"))
        // 模块的读文案入口按 key 的族分派（独占键 → 模块 R，共享键 → 壳）
        val owned = source("../feature-browse/src/main/java/com/branchbase/browse/BrowseOwnedText.kt")
        listOf(
            "internal fun browseText(key: BrowseKey, vararg args: Any): String",
            "internal fun browseText(text: BrowseText): String",
            "is BrowseOwnedKey -> stringResource(key.res, *args)",
            "is BrowseTextKey -> LocalBrowseStrings.current.text(key, *args)",
        ).forEach { line ->
            assertTrue("模块的读文案入口缺 $line", owned.contains(line))
        }
        // 页面只认那个入口，不直接碰资源
        assertTrue("Issue 详情页要经 browseText 读文案", source(moduleContent).contains("browseText("))
    }
}
