package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B6a（versionCode 457）的壳接线钉子：仓库概览页的**只读渲染**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 写链路 / 关系模型符号，壳必须把数据、写入口与两个插槽都接回来。
 *
 * ## 为什么必须有
 *
 * 这一页是「只读写混装」（规格 §1.4）：取数（缓存直出 + 并行回源 + README 单独那条依赖分支的
 * effect + 首帧快照记忆）、README 渲染器的持有者与页面级释放留在 `:app`，模块只渲染。
 * 这条链路上**没有任何编译期约束**：模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了传 `actions` / `readme` / `avatar`，编译也照样过，只是页面少了 README 或头像。
 *
 * 所以按源码钉四件事：
 * 1. 模块的 `OverviewContent.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `RepositoryOverviewScreen.kt` 必须接上数据 / 写入口 / 两个插槽，且取数与释放仍然只在壳里；
 * 3. 模块与壳**不同文件名**（同包同名会生成重复 facade 类）；
 * 4. 只读渲染的 15 个组件搬走后不许在壳里再留一份（回退成「壳里再抄一份」不会有任何报错）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class OverviewShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val moduleContent = "$moduleDir/OverviewContent.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryOverviewScreen.kt"

    @Test
    fun `模块的只读内容不碰取数与写链路符号`() {
        val src = source(moduleContent)
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 预取 / 首帧快照
            "RustBridge", "SearchCacheManager", "SearchCacheDatabase", "PreloadStore", "PageCache",
            "defaultBranchOf", "repoOverviewMemory", "ReadmeViewHolder",
            // 导航与日志
            "BranchbaseLazyColumn", "LocalFloatingBarReservedHeight", "barAwareBottomPadding", "Logger",
            // 壳侧组件与关系模型（头像走插槽；关系态压成三个布尔）
            "RepoViewerRelation", "ForkDecision", "ForkMode", "WatchLevel",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.", "R.plurals.",
        )
        val hits = forbidden.filter { src.contains(it) }
        assertTrue(
            "模块源码里又出现取数 / 写链路 / 关系模型 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 头像组件按整词比：`ownerAvatarUrl` 是模块模型的字段名，不是壳组件的引用
        assertFalse(
            "模块不许引用壳的头像组件（要走 avatar 插槽）",
            Regex("""\bAvatar\b""").containsMatchIn(src),
        )
        // 注入面本身要在（少一个就是「搬了但没接」）
        assertTrue(src.contains("data class OverviewView("))
        assertTrue(src.contains("data class OverviewActions("))
        assertTrue(src.contains("actions: OverviewActions?"))
        assertTrue(src.contains("readme: (@Composable () -> Unit)?"))
        assertTrue(src.contains("onOpenFiles: () -> Unit"))
        assertTrue(src.contains("private fun FilesEntryRow("))
        assertTrue(src.contains("avatar: @Composable (url: String?, login: String, size: Dp) -> Unit"))
        // 模块自己定义的纯函数
        assertTrue(src.contains("internal fun formatCount("))
    }

    @Test
    fun `壳把数据写入口与两个插槽都接上`() {
        val src = source(shell)
        val required = listOf(
            "OverviewContent(",
            "view = OverviewView(",
            "actions = OverviewActions(",
            "onOpenContributors = onOpenContributors",
            "onOpenFiles = onOpenFiles",
            "readme = readmeSlot",
            "avatar = { url, name, size ->",
            "listBottomPadding = barAwareBottomPadding(",
            // 三个关系结论由壳算好（模块不认关系模型）
            "starred = relation?.starred == true",
            "ignoring = relation?.subscription == WatchLevel.IGNORE",
            "forkEnabled = forkDecision.mode != ForkMode.DISABLED",
            // README 正文与持有者仍然只在壳里
            "ReadmeWebView(",
            "holder = readmeHolder",
            "DisposableEffect(readmeHolder)",
            "readmeHolder.release()",
            // 取数仍然只在壳里
            "RustBridge.getRepoLanguages(",
            "RustBridge.getRepoContributors(",
            "RustBridge.readmeHtml(",
            "PreloadStore.readStaleBundle(",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些：$missing", missing.isEmpty())
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        assertFalse(
            "模块里不许有 RepositoryOverviewScreen.kt（同包同名 → 重复的 RepositoryOverviewScreenKt）",
            File("$moduleDir/RepositoryOverviewScreen.kt").exists(),
        )
        assertFalse(
            "壳里不许再留一份 OverviewContent.kt（同包同名 → 重复的 OverviewContentKt）",
            File("src/main/java/com/branchbase/ui/repository/OverviewContent.kt").exists(),
        )
    }

    @Test
    fun `只读渲染的组件搬走后壳里不留第二份`() {
        val src = source(shell)
        val moved = listOf(
            "private fun RepoIdentityCard(",
            "private fun ActionRow(",
            "private fun FilesEntryRow(",
            "private fun RowScope.ActionCard(",
            "private fun SectionHeader(",
            "private fun SectionCard(",
            "private fun LicenseCard(",
            "private fun ContributorsCard(",
            "private fun ContributorRow(",
            "private fun LanguagesCard(",
            "private fun LanguageSection(",
            "private fun EmptyHint(",
            "private fun SectionLoading(",
            "private fun ErrorState(",
            "private fun formatCount(",
            "CONTRIBUTORS_PREVIEW",
        )
        val hits = moved.filter { src.contains(it) }
        assertTrue("壳里还留着已搬走的只读组件（模块与壳各一份）：$hits", hits.isEmpty())
    }
}
