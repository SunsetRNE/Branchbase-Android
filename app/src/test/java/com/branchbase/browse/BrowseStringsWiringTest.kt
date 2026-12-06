package com.branchbase.browse

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块组合函数的文案接线钉子（versionCode 446 / B4a；B5c / versionCode 456 起按新口径）。
 *
 * B4a 把 `MarkdownBody` 搬进 `:feature-browse` 之后，它的两处文案不再直接读 `:app` 的资源 ID ——
 * 模块只出 key，壳映射成自己的资源。这条链路**没有任何编译期约束**：忘了 provide 不会编译失败，
 * 漏映射一个 key 也不会。
 *
 * B5c 按「谁独占谁拥有」把独占键的字符串搬进了模块自己的 `res`：模块的读文案入口
 * `browseText(key, …)` 按 key 的族分派 —— 独占键读模块自己的 `R`，共享键读 [LocalBrowseStrings]。
 * 所以这里按源码钉三件事：
 *
 * 1. `:app` 的根组合必须 provide `LocalBrowseStrings`（漏了 = 共享键当场崩）；
 *    B4c2 起它在 `MainActivity` 的 `setContent` 里 —— 主题层搬进 `:ui-kit` 之后不能再 provide
 *    上层模块的接口（那会让底座反过来依赖 `:feature-browse`），provide 挑到了 `:app` 的根；
 * 2. 模块的页面文件不许碰资源：只经 `browseText(...)` 读文案（`MarkdownBody` 是第一个，B5a / B5b
 *    的两个详情页与页脚同口径）；
 * 3. 模块里**只有** `BrowseOwnedText.kt` 那一个文件引用 `R.string.` —— 独占键 → 模块资源的映射
 *    收在一处（穷尽 `when`），别的文件再出现就是有人把资源直接写回了页面。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class BrowseStringsWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `根组合提供模块的文案入口`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue(
            "MainActivity 的根组合必须 provide LocalBrowseStrings（模块的组合函数靠它拿共享键的文案）",
            main.contains("LocalBrowseStrings provides AppBrowseStrings"),
        )
        // 主题层（:ui-kit）里不许再出现这处 provide：底座不能反过来依赖 :feature-browse。
        val theme = source("../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt")
        assertFalse(
            "BranchbaseTheme 不许再 provide 模块的文案入口（:ui-kit 不能依赖 :feature-browse）",
            theme.contains("LocalBrowseStrings"),
        )
        val shell = source("src/main/java/com/branchbase/browse/BrowseStringsShell.kt")
        assertTrue(
            "壳实现必须把共享键映射到自己的资源",
            shell.contains("stringResource(key.res(), *args)"),
        )
    }

    @Test
    fun `模块的 MarkdownBody 只经 browseText 读文案`() {
        val markdown = source("../feature-browse/src/main/java/com/branchbase/ui/repository/MarkdownBody.kt")
        assertFalse("模块不许 import :app 的 R 类", markdown.contains("com.branchbase.R"))
        assertFalse("页面文件不许直接引用资源（要走 browseText）", markdown.contains("R.string."))
        assertTrue(
            "两处文案都要走模块的读文案入口（共享键 STATE_COMPLETED / 独占键 ACTION_COPY）",
            markdown.contains("browseText(BrowseTextKey.STATE_COMPLETED)") &&
                markdown.contains("browseText(BrowseOwnedKey.ACTION_COPY)"),
        )
    }

    @Test
    fun `模块里只有独占键映射那一个文件碰资源`() {
        val root = File("../feature-browse/src/main/java")
        assertTrue("找不到模块源码目录：${root.absolutePath}", root.isDirectory)
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "BrowseOwnedText.kt" }
            .filter { it.readText().contains("R.string.") }
            .map { it.path }
            .toList()
        assertTrue("模块里除了 BrowseOwnedText.kt 之外不许直接引用资源：$hits", hits.isEmpty())

        val owned = source("../feature-browse/src/main/java/com/branchbase/browse/BrowseOwnedText.kt")
        assertFalse("独占键映射读的是模块自己的 R，不是 :app 的", owned.contains("com.branchbase.R"))
        assertTrue("独占键 → 模块资源的映射要收在这一处", owned.contains("internal val BrowseOwnedKey.res: Int"))
    }
}
