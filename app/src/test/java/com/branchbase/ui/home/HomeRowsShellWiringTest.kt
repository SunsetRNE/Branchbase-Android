package com.branchbase.ui.home

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B6d（versionCode 460）的壳接线钉子：首页 / 常用仓库页的**只读内容**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 落盘 / 资源符号，壳必须把行卡与抽屉接回去、取数仍然只在壳里。
 *
 * ## 为什么必须有
 *
 * 这两页是「只读写混装」（规格 §1.4）：首页的会话解析、三路计数、缓存直出与回源、预取、日志，
 * 管理页的候选全集取数、置顶选择按账号落盘、选满时的提示全在壳的函数体里，模块只渲染行卡与抽屉。
 * 这条链路上**没有任何编译期约束**：模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了调某个行卡，编译也照样过，只是那一页变成空白。
 *
 * 所以按源码钉四件事：
 * 1. 模块的 `FrequentRepoRows.kt` / `HomeRows.kt` / `TodoState.kt` 里不许出现这些实现符号
 *    （含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `HomeScreen.kt` / `FrequentReposScreen.kt` 必须把 5 个组件 + `RepoBadges` + `langColor` +
 *    `parseRepoList` / `parseActivities` + `ActivityItem` 都接上，且取数 / 落盘 / 日志仍然只在壳里；
 * 3. 模块与壳**不同文件名**（同包同名会生成重复 facade 类）；
 * 4. 只读内容搬走后不许在壳里再留一份（回退成「壳里再抄一份」不会有任何报错）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class HomeRowsShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/home"
    private val moduleRows = "$moduleDir/FrequentRepoRows.kt"
    private val moduleHome = "$moduleDir/HomeRows.kt"
    private val moduleTodo = "$moduleDir/TodoState.kt"
    private val moduleItems = "$moduleDir/TodoItems.kt"
    private val shellHome = "src/main/java/com/branchbase/ui/home/HomeScreen.kt"
    private val shellFrequent = "src/main/java/com/branchbase/ui/home/FrequentReposScreen.kt"

    @Test
    fun `模块的行卡与抽屉不碰取数与落盘符号`() {
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 预取 / 会话 / 账号 / 任务 / 日志
            "RustBridge", "SessionRepository", "SearchCacheManager", "SearchCacheDatabase", "AppPrefs",
            "PrefsJsonCache", "PageCache", "RepoPrefetcher", "AccountStore", "Logger",
            // 导航与页面可见性
            "BranchbaseLazyColumn", "PageResumeEffect",
            // 落盘与页面骨架（两个 store 整文件留在壳里）
            "FrequentRepoStore", "TodoFoldStore", "SubPageHeader",
            // 写链路与壳的其它页面
            "ui.decision", "ui.settings", "ui.task", "TaskStore",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.", "R.plurals.", "stringResource(", "pluralStringResource(",
            // JSON 口径（唯一口径是 `optNonNullString`）与正则不许写在函数体里这两条，
            // 由 `JsonNullConventionTest` / `RegexHoistTest` 自己的扫描钉（它们的根已经含模块），
            // 这里不重复列 —— 禁词清单里写上这两个字面量会被前者当成违规命中。
        )
        val hits = forbidden.filter {
            source(moduleRows).contains(it) || source(moduleHome).contains(it) ||
                source(moduleTodo).contains(it) || source(moduleItems).contains(it)
        }
        assertTrue(
            "模块源码里又出现取数 / 落盘 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 头像 / 提示 / 任务记录：模块里一行都不许出现（按整词比）
        val words = listOf("Avatar", "Toast", "TaskRecord")
        listOf(moduleRows, moduleHome, moduleTodo, moduleItems).forEach { path ->
            val src = source(path)
            words.forEach { word ->
                assertFalse(
                    "$path 不许出现 $word（壳的头像组件 / 系统提示 / 任务记录）",
                    Regex("""\b$word\b""").containsMatchIn(src),
                )
            }
        }
        // 行卡与抽屉本身要在（少一个就是「搬了但没接」）
        val rows = source(moduleRows)
        listOf(
            "fun SelectionBadge(", "fun PinCheckIcon(", "fun DrawerChip(",
            "fun SelectedReposSheet(", "fun PinnableRepoRow(",
        ).forEach { assertTrue("模块里缺这个组件：$it", rows.contains(it)) }
        val home = source(moduleHome)
        listOf(
            "fun RepoBadges(", "private fun RepoBadge(", "fun langColor(",
            "data class RepoSummary(", "fun parseRepoList(",
        ).forEach { assertTrue("模块里缺这个声明：$it", home.contains(it)) }
        // 待处理条目（477）：模型 / 解析 / 合并 / 收起的计数 / 行卡
        val items = source(moduleItems)
        listOf(
            "enum class TodoKind", "data class TodoItem(", "fun parseTodoItems(",
            "fun todoVisibleItems(", "fun todoHiddenCounts(", "fun TodoItemRow(",
        ).forEach { assertTrue("模块里缺这个声明：$it", items.contains(it)) }
        // 四态判定随 `TodoState.kt` 整文件搬进模块（5 个声明全是 public，`:app` 的测试照旧能编译）
        val todo = source(moduleTodo)
        listOf(
            "enum class TodoState", "fun todoStateOf(", "fun todoCollapsedByDefault(",
            "fun todoCollapsed(", "fun todoSummaryCount(",
        ).forEach { assertTrue("模块里缺这个声明：$it", todo.contains(it)) }
    }

    @Test
    fun `壳把行卡与抽屉都接上且取数仍然只在壳里`() {
        val home = source(shellHome)
        val frequent = source(shellFrequent)
        val required = listOf(
            // 首页：解析 + 活动项 + 仓库卡上的徽标与语言色
            home to "parseRepoList(",
            home to "RepoBadges(repo)",
            home to "langColor(",
            // 待处理条目（477）：解析 + 合并 + 行卡都在壳里接上
            home to "parseTodoItems(",
            home to "todoVisibleItems(",
            home to "todoHiddenCounts(",
            home to "TodoItemRow(",
            // 常用仓库页：徽标 / 行 / 抽屉
            frequent to "SelectionBadge(",
            frequent to "PinnableRepoRow(",
            frequent to "SelectedReposSheet(",
            frequent to "parseRepoList(",
            // 取数 / 缓存 / 落盘 / 日志仍然只在壳里
            home to "RustBridge.getJson(",
            home to "PrefsJsonCache",
            home to "BranchbaseLazyColumn",
            home to "PageResumeEffect",
            home to "Avatar(",
            // 852 起壳里读任务走 `observeRunning`（跟着库走），取数仍然只在壳里
            home to "TaskStore.observeRunning(",
            home to "Logger.",
            frequent to "RustBridge.getJson(",
            frequent to "PrefsJsonCache",
            frequent to "BranchbaseLazyColumn",
            frequent to "Logger.",
        )
        val missing = required.filterNot { (src, needle) -> src.contains(needle) }.map { it.second }
        assertTrue("壳漏接了这些（或取数不再在壳里）：$missing", missing.isEmpty())
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        listOf("HomeScreen.kt", "FrequentReposScreen.kt").forEach { name ->
            assertFalse(
                "模块里不许有 $name（同包同名 → 重复的 facade 类）",
                File("$moduleDir/$name").exists(),
            )
        }
        listOf("FrequentRepoRows.kt", "HomeRows.kt", "TodoState.kt", "TodoItems.kt").forEach { name ->
            assertFalse(
                "壳里不许再留一份 $name（同包同名 → 重复的 facade 类）",
                File("src/main/java/com/branchbase/ui/home/$name").exists(),
            )
        }
    }

    @Test
    fun `只读内容搬走后壳里不留第二份`() {
        val shells = listOf(source(shellHome), source(shellFrequent))
        val moved = listOf(
            "fun SelectionBadge(", "fun PinCheckIcon(", "fun DrawerChip(",
            "fun SelectedReposSheet(", "fun PinnableRepoRow(",
            "fun RepoBadges(", "fun RepoBadge(", "fun langColor(",
            "data class RepoSummary(", "data class Activity(", "fun ActivityItem(",
            "fun parseRepoList(", "fun parseActivities(",
            // 壳里那份私有的计数格式化与相对时间随调用点一起走（模块的真源是 `formatCount` / `relativeTimeText`）
            "private fun formatCount(", "private fun relativeTime(",
            "enum class TodoState", "fun todoStateOf(", "fun todoCollapsedByDefault(",
            "fun todoCollapsed(", "fun todoSummaryCount(",
        )
        val hits = moved.filter { needle -> shells.any { it.contains(needle) } }
        assertTrue("壳里还留着已搬走的只读内容（模块与壳各一份）：$hits", hits.isEmpty())
    }
}
