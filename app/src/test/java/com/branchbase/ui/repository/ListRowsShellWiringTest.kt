package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B6b（versionCode 458）的壳接线钉子：仓库列表页的**行 / 卡级只读渲染**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 写链路符号，壳必须把行卡接回去、取数仍然只在壳里。
 *
 * ## 为什么必须有
 *
 * 这一页是「只读写混装」（规格 §1.4）：八个列表页的会话解析、缓存直出与回源、分页请求、
 * 写权限判定、日志锚点、以及失败卡里「为什么打不开 + 出路」那套判定都留在 `:app`，模块只渲染行卡。
 * 这条链路上**没有任何编译期约束**：模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了调某个行卡，编译也照样过，只是那一页变成空白。
 *
 * 所以按源码钉四件事：
 * 1. 模块的 `ListRows.kt` / `RelativeTime.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `RepositoryListScreens.kt` 必须把每种行卡都接上，且取数 / 日志 / 失败判定仍然只在壳里；
 * 3. 模块与壳**不同文件名**（同包同名会生成重复 facade 类）；
 * 4. 只读渲染搬走后不许在壳里再留一份（回退成「壳里再抄一份」不会有任何报错）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class ListRowsShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val moduleRows = "$moduleDir/ListRows.kt"
    private val moduleTime = "$moduleDir/RelativeTime.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt"

    @Test
    fun `模块的行卡不碰取数与写链路符号`() {
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 预取 / 会话 / 正文 markdown 渲染 / 草稿遍历 / 失败落点 / 日志
            "RustBridge", "SearchCacheManager", "SearchCacheDatabase", "ListCache", "PreloadStore", "PageCache",
            "sessionInfo", "sessionWithToken", "markdownToHtml", "pendingDraftPaths", "loadFailure",
            "ListForceGate", "logFileTree", "FILE_TREE_LOG_TAG",
            // 导航与日志
            "BranchbaseLazyColumn", "PageResumeEffect", "PageBackHandler", "Logger",
            // 失败卡的「为什么打不开 + 出路」判定留在壳里（要探测令牌权限、读壳的访问提示）
            "ListError", "RepoAccessActions", "repoAccessHint", "scopeVerdict", "engineErrorText",
            // 写链路
            "ui.decision",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.", "R.plurals.", "stringResource(",
        )
        val hits = forbidden.filter { source(moduleRows).contains(it) || source(moduleTime).contains(it) }
        assertTrue(
            "模块源码里又出现取数 / 写链路 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 头像：模块的行卡用 Coil 的 `AsyncImage` 自己画，不走壳的头像组件（按整词比）
        assertFalse(
            "模块不许引用壳的头像组件",
            Regex("""\bAvatar\b""").containsMatchIn(source(moduleRows)),
        )
        // 行卡本身要在（少一个就是「搬了但没接」）
        val rows = source(moduleRows)
        listOf(
            "fun ListLoading(", "fun ListEmpty(", "fun AccessAction(",
            "fun stateLabelKeyOrNull(", "fun stateLabelOf(",
            "const val PARENT_ROW_KEY", "fun ParentFolderRow(", "fun PathFilterBar(",
            "fun FileTreeRow(",
            "fun IssueRow(", "fun PullRow(", "fun CommitRow(", "fun WorkflowRow(",
            "fun NewReleaseButton(", "fun ReleaseRow(", "fun ReleaseChip(", "fun ReleaseTagChip(",
            "fun TagRow(",
            "fun UserRow(", "fun ForkRow(",
        ).forEach { assertTrue("模块里缺这个行卡：$it", rows.contains(it)) }
        // 相对时间的真源在模块（壳里的同名薄封装只做键 → 壳资源的映射）
        val time = source(moduleTime)
        assertTrue(time.contains("const val JUST_NOW_MS"))
        assertTrue(time.contains("fun relativeTimeOf("))
        assertTrue(time.contains("fun relativeTimeText("))
    }

    @Test
    fun `壳把每种行卡都接上且取数仍然只在壳里`() {
        val src = source(shell)
        val required = listOf(
            // 文件树：路径条 / 「上一层」/ 目录行
            "PathFilterBar(",
            "item(key = PARENT_ROW_KEY) { ParentFolderRow { go(parentPath(path)) } }",
            "FileTreeRow(f, rowTimes[f.name] ?: 0L) {",
            // 五个分页列表的行卡
            "IssueRow(it) { onItemClick(it) }",
            "PullRow(it) { onItemClick(it) }",
            "CommitRow(it) { onItemClick(it) }",
            "WorkflowRow(it, onClick = { onItemClick(it) }, onLongClick = { onLongPress(it) })",
            "ReleaseRow(item, isLatest = item.id != 0L && item.id == latestId) { onOpenDetail(item) }",
            "TagRow(tag, date = ",
            // 星标 / 复刻 / 关注
            "items(forks) { ForkRow(it) }",
            "items(users) { UserRow(it) }",
            // 三态
            "ListLoading()", "ListEmpty(", "ListError(error!!)",
            // 取数 / 缓存 / 分页 / 日志 / 失败落点仍然只在壳里
            "RustBridge.getJson(", "ListCache.readCached(", "PageResumeEffect(",
            "pagedPath(", "pageItemCount(", "pageMayHaveNext(", "appendUnique(",
            "class ListForceGate", "private fun logFileTree(", "private fun loadFailure(",
            "internal suspend fun pendingDraftPaths(", "internal fun sessionInfo(",
            "internal suspend fun markdownToHtml(", "internal fun shortTime(",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些（或取数不再在壳里）：$missing", missing.isEmpty())
        // 2026-12-23 用户裁决：「新建发布」的加号挪进顶栏，列表页不再自己画（入口在仓库页那一层）
        assertFalse("列表页不再自己画「新建发布」入口", src.contains("NewReleaseButton("))
    }

    @Test
    fun `「新建发布」是顶栏里的方块卡`() {
        // 2026-12-23 用户裁决：加号从「发布 · N」标题行右侧的圆钮挪进顶栏，做成与返回小卡同形的方块卡。
        // 版式只在真机上看得出，JVM 单测里没有 Compose 运行时，所以按源码钉住。
        val body = source(moduleRows).substringAfter("fun NewReleaseButton(").substringBefore("\n}\n")
        assertTrue("走浮层卡按钮", body.contains("FloatingCardButton("))
        assertTrue("32dp 见方（与返回小卡同一行高）", body.contains("Modifier.size(FloatCardRowHeight)"))
        assertTrue("方块卡的 9dp 圆角", body.contains("shape = FloatCardShape"))
        assertTrue("图标 18dp（与返回小卡同尺寸）", body.contains("Modifier.size(18.dp)"))
        assertFalse("不再是圆形钮", body.contains("CircleShape"))
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        assertFalse(
            "模块里不许有 RepositoryListScreens.kt（同包同名 → 重复的 RepositoryListScreensKt）",
            File("$moduleDir/RepositoryListScreens.kt").exists(),
        )
        listOf("ListRows.kt", "RelativeTime.kt", "ListPaging.kt", "DetailScaffold.kt", "RepoAccessKind.kt").forEach { name ->
            assertFalse(
                "壳里不许再留一份 $name（同包同名 → 重复的 facade 类）",
                File("src/main/java/com/branchbase/ui/repository/$name").exists(),
            )
        }
    }

    @Test
    fun `只读渲染搬走后壳里不留第二份`() {
        val src = source(shell)
        val moved = listOf(
            "fun ListLoading(", "fun ListEmpty(", "fun AccessAction(",
            "fun stateLabelKeyOrNull(", "fun stateLabelOf(", "fun stateLabelResOrNull(",
            "const val JUST_NOW_MS", "const val PARENT_ROW_KEY",
            "private const val PARENT_ENTRY_NAME",
            "fun ParentFolderRow(", "fun PathFilterBar(",
            "fun FileTreeRow(",
            "fun IssueRow(", "fun PullRow(", "fun CommitRow(", "fun WorkflowRow(",
            "fun NewReleaseButton(", "fun ReleaseRow(", "fun ReleaseChip(", "fun ReleaseTagChip(",
            "fun TagRow(",
            "fun UserRow(", "fun ForkRow(",
            "fun relativeTimeOf(", "fun relativeTimeText(",
        )
        val hits = moved.filter { src.contains(it) }
        assertTrue("壳里还留着已搬走的只读渲染（模块与壳各一份）：$hits", hits.isEmpty())
    }
}
