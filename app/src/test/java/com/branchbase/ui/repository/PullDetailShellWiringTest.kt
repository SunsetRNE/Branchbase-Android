package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B5b（versionCode 455）的壳接线钉子：PR / 提交详情的**只读渲染**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 写链路符号，壳必须把写入口与正文插槽都接回来。
 *
 * ## 为什么必须有
 *
 * 这两页是「只读写混装」（规格 §1.4）：取数（缓存 + 引擎 + 两个分页请求）、本地仓库探测、
 * 合并子页与「拉到本地解决」真正打开决策页的那一步留在 `:app`，模块只渲染。
 * 这条链路上**没有任何编译期约束**：模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了传 `actions` 或插槽，编译也照样过，只是页面少了合并入口 / 正文退化成纯文本。
 *
 * 所以按源码钉三件事：
 * 1. 模块的 `PullCommitDetailContent.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `RepositoryDetailScreens.kt` 必须接上写入口与插槽，且合并子页 / 引擎仍然只出现在壳里；
 * 3. 四个共用件的归属（`ListPagingFooter` / `DiffLineRow` + `parseUnifiedDiff` / `stateColor` / `iconTap`）
 *    钉在它们该在的模块里 —— 归属是本单的裁决，回退成「壳里再抄一份」不会有任何报错。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class PullDetailShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val moduleContent = "$moduleDir/PullCommitDetailContent.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryDetailScreens.kt"

    @Test
    fun `模块的只读内容不碰取数与写链路符号`() {
        val src = source(moduleContent)
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 会话 / 正文 markdown 渲染 / 本地仓库探测
            "RustBridge", "SearchCacheManager", "SearchCacheDatabase", "PageCache",
            "sessionInfo", "markdownToHtml", "localRepoDir", "File(",
            // 导航与日志
            "BranchbaseLazyColumn", "PageBackHandler", "LocalFloatingBarReservedHeight",
            "barAwareBottomPadding", "Logger",
            // 写链路：合并子页与决策页入口
            "PrMergeScreen", "ui.decision",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.",
        )
        val hits = forbidden.filter { src.contains(it) }
        assertTrue(
            "模块源码里又出现取数 / 写链路 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 注入面本身要在（少一个就是「搬了但没接」）
        assertTrue(src.contains("actions: PullDetailActions?"))
        assertTrue(src.contains("body: (@Composable (String) -> Unit)?"))
        assertTrue(src.contains("data class PullDetailView("))
        assertTrue(src.contains("data class CommitDetailView("))
        // 模块自己定义的纯函数
        assertTrue(src.contains("internal fun reviewStateKey("))
        assertTrue(src.contains("internal fun diffToneOf("))
    }

    @Test
    fun `壳把写入口与正文插槽都接上`() {
        val src = source(shell)
        val required = listOf(
            "PullDetailContent(",
            "view = PullDetailView(",
            "actions = actions",
            "body = { html ->",
            "listBottomPadding = barAwareBottomPadding(",
            "onLoadMoreFiles = {",
            "onLoadMoreComments = {",
            // 写入口仍然只在壳里（可空回调的实现）
            "override fun openMerge()",
            "override fun resolveLocally(headRef: String)",
            // 合并子页 / 引擎 / 本地探测 / 日志锚点 / 返回键仍然只在壳里
            "PrMergeScreen(",
            "Logger.local(",
            "PageBackHandler(mergeOpen)",
            "localRepoDir(",
            "RustBridge.getJson(",
            // 提交详情同样委托给模块
            "CommitDetailContent(",
            "view = CommitDetailView(",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些：$missing", missing.isEmpty())
        // 合并本身仍然不在这一页跑
        assertFalse("PR 详情页只给出口，不自己跑合并", src.contains("RustBridge.gitMerge("))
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
            "模块里不许有 RepositoryDetailScreens.kt（同包同名 → 重复的 RepositoryDetailScreensKt）",
            File("$moduleDir/RepositoryDetailScreens.kt").exists(),
        )
        assertFalse(
            "壳里不许再留一份 ListPagingFooter.kt（同包同名 → 重复的 ListPagingFooterKt）",
            File("src/main/java/com/branchbase/ui/repository/ListPagingFooter.kt").exists(),
        )
    }

    @Test
    fun `四个共用件留在本单裁决的模块里`() {
        // ① 页脚与四个分页纯函数都在模块（B6b / versionCode 458 起 ListPaging.kt 整文件搬进 :feature-browse；
        //    搬之前这里钉的是「分页纯函数留在壳里」，B6b 随列表行卡一起搬走后改成钉模块）
        val footer = source("$moduleDir/ListPagingFooter.kt")
        assertTrue(footer.contains("fun ListPagingFooter("))
        val paging = source("$moduleDir/ListPaging.kt")
        listOf("fun pagedPath(", "fun pageItemCount(", "fun pageMayHaveNext(", "fun <T> appendUnique(")
            .forEach { assertTrue("分页纯函数要在模块里：$it", paging.contains(it)) }
        assertFalse("分页纯函数那个文件里不许再有一个页脚", paging.contains("fun ListPagingFooter("))
        assertFalse(
            "分页纯函数搬走后壳里不许再留一份 ListPaging.kt（同包同名 → 重复的 ListPagingKt）",
            File("src/main/java/com/branchbase/ui/repository/ListPaging.kt").exists(),
        )

        // ② diff 的解析与渲染都在模块，壳里不再有同名文件
        assertTrue(source("$moduleDir/BranchDiff.kt").contains("fun parseUnifiedDiff("))
        assertTrue(source("$moduleDir/DiffLines.kt").contains("fun DiffLineRow("))
        assertFalse(File("src/main/java/com/branchbase/ui/repository/BranchDiff.kt").exists())
        assertFalse(File("src/main/java/com/branchbase/ui/repository/DiffLines.kt").exists())

        // ③ stateColor 函数级拆到模块
        assertTrue(source("$moduleDir/StateColor.kt").contains("fun stateColor("))

        // ④ iconTap 在 :ui-kit（共享 UI 底座）
        assertTrue(
            source("../ui-kit/src/main/java/com/branchbase/uikit/theme/IconTap.kt").contains("fun Modifier.iconTap("),
        )
        assertFalse(File("src/main/java/com/branchbase/ui/theme/IconTap.kt").exists())
    }
}
