package com.branchbase.browse

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块组合函数的文案接线钉子（versionCode 446 / B4a）。
 *
 * B4a 把 `MarkdownBody` 搬进 `:feature-browse` 之后，它的两处文案（任务清单的读屏文案、代码块的
 * 「复制」）不再直接 `stringResource(R.string.…)`，而是读 [LocalBrowseStrings] —— 模块只出 key，
 * 壳映射成自己的资源。这条链路**没有任何编译期约束**：忘了 provide 不会编译失败，
 * 漏映射一个 key 也不会（`BrowseTextShellTest` 只钉映射表本身）。
 *
 * 所以这里按源码钉两件事：
 * 1. `:app` 的根组合必须 provide `LocalBrowseStrings`（漏了 = 进页面当场崩）；
 *    B4c2 起它在 `MainActivity` 的 `setContent` 里 —— 主题层搬进 `:ui-kit` 之后不能再 provide
 *    上层模块的接口（那会让底座反过来依赖 `:feature-browse`），provide 挑到了 `:app` 的根；
 * 2. 模块里的 `MarkdownBody.kt` 不许再出现 `R` / `stringResource`（谁把资源直接写回模块，
 *    模块就又开始依赖 `:app` 的 R 类，`nonTransitiveRClass=true` 下迟早编不过或串资源）。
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
            "MainActivity 的根组合必须 provide LocalBrowseStrings（模块的组合函数靠它拿文案）",
            main.contains("LocalBrowseStrings provides AppBrowseStrings"),
        )
        // 主题层（:ui-kit）里不许再出现这处 provide：底座不能反过来依赖 :feature-browse。
        val theme = source("../ui-kit/src/main/java/com/branchbase/ui/theme/Theme.kt")
        assertFalse(
            "BranchbaseTheme 不许再 provide 模块的文案入口（:ui-kit 不能依赖 :feature-browse）",
            theme.contains("LocalBrowseStrings"),
        )
        val shell = source("src/main/java/com/branchbase/browse/BrowseStringsShell.kt")
        assertTrue(
            "壳实现必须把 key 映射到自己的资源",
            shell.contains("stringResource(key.res())"),
        )
    }

    @Test
    fun `模块的 MarkdownBody 不碰 R`() {
        val markdown = source("../feature-browse/src/main/java/com/branchbase/ui/repository/MarkdownBody.kt")
        assertFalse("模块不许 import :app 的 R 类", markdown.contains("com.branchbase.R"))
        assertFalse("模块不许直接 stringResource（要走 LocalBrowseStrings）", markdown.contains("stringResource("))
        assertTrue(
            "两处文案都要走模块的文案入口",
            markdown.contains("LocalBrowseStrings.current.text(BrowseTextKey.STATE_COMPLETED)") &&
                markdown.contains("LocalBrowseStrings.current.text(BrowseTextKey.ACTION_COPY)"),
        )
    }
}
