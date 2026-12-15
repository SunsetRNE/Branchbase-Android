package com.branchbase.ui.search

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B6c（versionCode 459）的壳接线钉子：搜索页的**只读渲染**搬进 `:feature-browse` 之后，
 * 模块不许碰 `:app` 的取数 / 写链路 / 资源符号，壳必须把行卡与抽屉接回去、取数仍然只在壳里。
 *
 * ## 为什么必须有
 *
 * 这一页是「只读写混装」（规格 §1.4）：会话解析、缓存直出与回源、请求序号、分页请求、
 * 选项落盘、保留状态、结果点击派发与日志都留在 `:app`，模块只渲染行卡与抽屉。
 * 这条链路上**没有任何编译期约束**：模块里手滑写回一个引擎调用，编译照样过，只是 lite 壳跑不动；
 * 壳忘了调某个行卡，编译也照样过，只是那一页变成空白。
 *
 * 所以按源码钉四件事：
 * 1. 模块的 `SearchRows.kt` / `SearchOptionsContent.kt` 里不许出现这些实现符号（含 KDoc —— 源码扫描按字面量命中）；
 * 2. 壳的 `SearchScreen.kt` 必须把每种行卡 / 抽屉 / 骨架 / 页脚 / 徽标 / 5 个 `parse*` 都接上，
 *    且取数 / 缓存 / 日志 / 错误解析仍然只在壳里；
 * 3. 模块与壳**不同文件名**（同包同名会生成重复 facade 类）；
 * 4. 只读渲染搬走后不许在壳里再留一份（回退成「壳里再抄一份」不会有任何报错）。
 *
 * `SearchOptions`（壳的选项数据类）与模块的 `SearchOptionsSheet` / `SearchOptionsContent.kt` 同前缀，
 * 所以这一条按**整词**比。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class SearchRowsShellWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/search"
    private val moduleRows = "$moduleDir/SearchRows.kt"
    private val moduleOptions = "$moduleDir/SearchOptionsContent.kt"
    /** 搜索页空态的热门列表（Trending）：行卡与解析在模块，面板与取数在壳。 */
    private val moduleTrending = "$moduleDir/TrendingRows.kt"
    private val shell = "src/main/java/com/branchbase/ui/search/SearchScreen.kt"
    private val shellPanel = "src/main/java/com/branchbase/ui/search/TrendingPanel.kt"

    @Test
    fun `模块的行卡与抽屉不碰取数与写链路符号`() {
        val forbidden = listOf(
            // 取数：引擎 / 缓存 / 预取 / 会话 / 保留状态 / 账号 / 日志
            "RustBridge", "SearchCacheManager", "SearchCacheDatabase", "ListCache", "PreloadStore", "PageCache",
            "sessionInfo", "sessionWithToken", "markdownToHtml", "pendingDraftPaths", "loadFailure",
            "ListForceGate", "logFileTree", "FILE_TREE_LOG_TAG",
            "AccountStore", "viewModel(", "SearchOptionStore", "SearchViewModel",
            "friendlySearchError", "SearchTextShell",
            // 导航与日志
            "BranchbaseLazyColumn", "PageResumeEffect", "PageBackHandler", "Logger",
            // 写链路与失败判定
            "ListError", "RepoAccessActions", "repoAccessHint", "scopeVerdict", "engineErrorText",
            "ui.decision",
            // 资源：`:app` 的 R 类不许进模块（独占键读模块自己的 R，且只经 `browseText` 那一处）
            "com.branchbase.R", "R.string.", "R.plurals.", "stringResource(",
        )
        val hits = forbidden.filter {
            source(moduleRows).contains(it) || source(moduleOptions).contains(it) || source(moduleTrending).contains(it)
        }
        assertTrue(
            "模块源码里又出现取数 / 写链路 / 资源符号了（必须走注入接口或留在壳里）：$hits",
            hits.isEmpty(),
        )
        // 壳的选项数据类：模块里只有 `SearchOptionsSheet` / `SearchOptionsTab`（按整词比）
        val optionsWord = Regex("""\bSearchOptions\b""")
        listOf(moduleRows, moduleOptions, moduleTrending).forEach { path ->
            assertFalse(
                "$path 不许出现壳的选项数据类 SearchOptions（模块只有 SearchOptionsSheet / SearchOptionsTab）",
                optionsWord.containsMatchIn(source(path)),
            )
        }
        // 头像：模块的行卡用 Coil 的 `AsyncImage` 自己画，不走壳的头像组件（按整词比）
        assertFalse(
            "模块不许引用壳的头像组件",
            Regex("""\bAvatar\b""").containsMatchIn(source(moduleRows)),
        )
        // 形变图标由模块自己渲染（B7b 起形变台账在 `:ui-kit`，模块不再经插槽向壳要图标）
        val moduleOptionsSource = source(moduleOptions)
        assertTrue(
            "高级筛选行必须真的渲染形变组件",
            moduleOptionsSource.contains("AnimatedMorphIcon("),
        )
        assertTrue(
            "高级筛选行必须引用台账里的 PlusMinus",
            moduleOptionsSource.contains("MorphIcons.PlusMinus"),
        )
        assertFalse(
            "形变图标不再是插槽：模块里不许再有 toggleIcon",
            moduleOptionsSource.contains("toggleIcon"),
        )
        // 行卡与抽屉本身要在（少一个就是「搬了但没接」）
        val rows = source(moduleRows)
        listOf(
            "fun SearchHeader(", "private fun SearchCard(", "private fun OptionsEntry(",
            "data class SearchBadge(", "private fun BadgeStrip(", "private fun BadgeSlot(",
            "private class BadgeRetainer", "private fun OptionBadge(",
            "fun searchTypeRole(", "fun ResultCountBar(", "private fun SearchLeadingIcon(",
            "private fun MineBadge(", "fun SearchSkeleton(", "fun SearchItemCard(",
            "fun CodeResultCard(", "private fun CodeBlock(", "private fun LanguagePill(",
            "private fun MatchCountPill(", "fun PullCard(", "private fun StatusBadge(",
            "fun CommitCard(", "fun TopicCard(", "private fun fileIcon(",
            "private fun buildCodeText(", "private fun findStringEnd(", "private val codeKeywords",
            "internal fun typeIcon(",
            "data class SearchItem(", "data class CodeResult(", "data class MatchRange(",
            "data class PullResult(", "data class CommitResult(", "data class TopicResult(",
            "fun parseResults(", "fun parseCodeResults(", "fun parsePullResults(",
            "fun parseCommitResults(", "fun parseTopicResults(", "fun SearchPagingFooter(",
        ).forEach { assertTrue("模块里缺这个行卡：$it", rows.contains(it)) }
        // 热门列表：模型 / 解析 / 行卡在模块里（少一个就是「搬了但没接」）
        val trending = source(moduleTrending)
        listOf("data class TrendingRepo(", "fun parseTrending(", "fun TrendingCard(").forEach {
            assertTrue("模块里缺这个热门列表件：$it", trending.contains(it))
        }
        // 语言色与计数格式化各有唯一一份（`:theme-api` 的 `LanguageColors` / 仓库侧的 `formatCount`）
        assertFalse("模块里不许再抄一份语言色映射", rows.contains("private fun langColor("))
        assertFalse("模块里不许再抄一份计数格式化", rows.contains("private fun formatCount("))
        assertTrue("语言色要走 theme-api 的唯一一份", rows.contains("LanguageColors.of("))
        val options = source(moduleOptions)
        listOf(
            "fun optionBadges(", "private enum class SearchOptionsTab", "fun SearchOptionsSheet(",
            "private fun OptionRow(", "private fun LanguageDot(", "private fun AdvancedOptionRow(",
            "private val sortOptions", "private fun sortLabelKey(", "private val languages",
            "val advancedFilters", "private fun advancedFilterLabelKey(",
        ).forEach { assertTrue("模块里缺这个抽屉件：$it", options.contains(it)) }
    }

    @Test
    fun `壳把每种行卡与抽屉都接上且取数仍然只在壳里`() {
        val src = source(shell)
        val required = listOf(
            // 头部 / 骨架 / 计数条 / 页脚
            "SearchHeader(", "SearchSkeleton()", "ResultCountBar(", "SearchPagingFooter(",
            // 五类结果卡
            "CodeResultCard(code)", "PullCard(pull)", "CommitCard(commit)",
            "TopicCard(topicResults)", "SearchItemCard(item, type)",
            // 选项抽屉与徽标
            "SearchOptionsSheet(", "optionBadges(",
            // 五个解析函数（模块的纯函数，壳只管把 JSON 喂进去）
            "parseResults(json, type0, me = login)", "parseCodeResults(json)", "parsePullResults(json)",
            "parseCommitResults(json)", "parseTopicResults(json)",
            // 查询组装与缓存键共用模块的筛选表
            "advancedFilters",
            // 取数 / 缓存 / 保留状态 / 日志 / 错误解析仍然只在壳里
            "SearchCacheManager", "RustBridge.searchCode(", "viewModel(", "Logger.",
            "BranchbaseLazyColumn", "friendlySearchError",
        )
        val missing = required.filterNot { src.contains(it) }
        assertTrue("壳漏接了这些（或取数不再在壳里）：$missing", missing.isEmpty())
        // 计数条的语义色与结果单位都由模块按类型自己算（`ResultCountBar(type, …)`），壳不再传
        assertFalse("壳不许再自己算计数条的语义色", src.contains("searchTypeRole("))
        // B7b 起形变图标归模块渲染：壳里不许再有插槽，也不再引用台账里的 PlusMinus
        assertFalse("壳不许再注入形变图标插槽", src.contains("toggleIcon"))
        assertFalse("高级筛选的 +/− 形变已搬进模块，壳不许再引用 PlusMinus", src.contains("MorphIcons.PlusMinus"))
        assertTrue(
            "计数条由模块按类型自己取语义色与单位",
            source(moduleRows).contains("fun ResultCountBar(type: SearchType"),
        )
        // 空态接的是热门面板；面板自己只做取数 / 保留状态 / 三态，行卡与解析仍用模块那一份
        assertTrue("壳的搜索页空态必须接上热门面板", src.contains("TrendingPanel("))
        val panel = source(shellPanel)
        listOf("RustBridge.trending(", "parseTrending(", "TrendingCard(", "TrackSwitchCard(").forEach {
            assertTrue("热门面板漏接了：$it", panel.contains(it))
        }
    }

    @Test
    fun `模块与壳不同文件名`() {
        // 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类 → dex 阶段重复类
        assertFalse(
            "模块里不许有 SearchScreen.kt（同包同名 → 重复的 SearchScreenKt）",
            File("$moduleDir/SearchScreen.kt").exists(),
        )
        listOf("SearchRows.kt", "SearchOptionsContent.kt", "TrendingRows.kt").forEach { name ->
            assertFalse(
                "壳里不许再留一份 $name（同包同名 → 重复的 facade 类）",
                File("src/main/java/com/branchbase/ui/search/$name").exists(),
            )
        }
    }

    @Test
    fun `只读渲染搬走后壳里不留第二份`() {
        val src = source(shell)
        val moved = listOf(
            "fun SearchHeader(", "fun SearchCard(", "fun OptionsEntry(", "data class SearchBadge(",
            "fun BadgeStrip(", "fun BadgeSlot(", "class BadgeRetainer", "fun OptionBadge(",
            "fun searchTypeRole(", "fun ResultCountBar(", "fun SearchLeadingIcon(", "fun MineBadge(",
            "fun SearchSkeleton(", "fun SearchItemCard(", "fun CodeResultCard(", "fun CodeBlock(",
            "fun LanguagePill(", "fun MatchCountPill(", "fun PullCard(", "fun StatusBadge(",
            "fun CommitCard(", "fun TopicCard(", "fun fileIcon(", "fun buildCodeText(",
            "fun findStringEnd(", "val codeKeywords", "fun typeIcon(", "fun formatCount(",
            "fun langColor(", "data class SearchItem(", "data class CodeResult(",
            "data class MatchRange(", "data class PullResult(", "data class CommitResult(",
            "data class TopicResult(", "fun parseResults(", "fun parseCodeResults(",
            "fun parsePullResults(", "fun parseCommitResults(", "fun parseTopicResults(",
            "fun SearchPagingFooter(", "fun optionBadges(", "enum class SearchOptionsTab",
            "fun SearchOptionsSheet(", "fun OptionRow(", "fun LanguageDot(",
            "fun AdvancedOptionRow(", "val sortOptions", "fun sortLabelKey(", "val languages",
            "val advancedFilters", "fun advancedFilterLabelKey(",
        )
        val panel = source(shellPanel)
        val hits = moved.filter { src.contains(it) || panel.contains(it) }
        assertTrue("壳里还留着已搬走的只读渲染（模块与壳各一份）：$hits", hits.isEmpty())
    }
}
