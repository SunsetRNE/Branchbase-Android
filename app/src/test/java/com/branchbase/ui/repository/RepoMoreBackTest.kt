package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「更多」子页的返回（694）的接线钉子。
 *
 * 691 把 PR / 提交 / 设置 搬进「更多」页时，它们仍是三个并列的 Tab：系统返回在仓库页这一层没有处理器，
 * 直接落到宿主、把整个仓库页关掉；手势返回拖走的也是整个仓库页。694 把它们改成「更多」这一格里的
 * 子页（[MoreRoute]），返回落在列表上。这几条都是「接错了编译不报、只有真机按返回才看出来」的接线。
 */
class RepoMoreBackTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `子页在「更多」页里有自己的层级切换器`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        assertTrue(
            "「更多」页里要再套一层 PageSwitcher（子页才有覆盖动画与预测性返回）",
            Regex("""PageSwitcher\(\s*state = moreRoute,\s*onBack = ::leaveMore""").containsMatchIn(repo),
        )
        assertTrue(
            "子页的层级：列表 0、子页 1",
            repo.contains("data object List : MoreRoute") &&
                repo.contains("data class Child(override val page: RepoPage) : MoreRoute"),
        )
    }

    @Test
    fun `返回键与左上角箭头在子页里都回到「更多」`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        assertTrue(
            "左上角箭头：子页里先回「更多」，列表上才退出仓库页",
            repo.contains("onBack = { if (moreChild != null) leaveMore() else onBack() }"),
        )
        assertTrue(
            "切 Tab 要清掉子页（留着会继续注册返回处理器、抢返回键）",
            Regex("""onSelect = \{\s*pageState = it\s*moreChild = null""").containsMatchIn(repo),
        )
    }
}
