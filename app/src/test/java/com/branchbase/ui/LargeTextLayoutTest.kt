package com.branchbase.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 大字体（P1-10「固定高度裁切」）的钉子：**内容容器**只定下限，不把文字切掉。
 *
 * 判定标准（开工前逐条扫过，不是全仓替换）：
 * - **要改**：容器里放的是文案（按钮 / 输入框 / 筛选 chip / 多选条 / 统计卡 / 分段控件），
 *   行高由字体决定。`height(N.dp)` 在 `fontScale` 1.3~2.0 下会把文字上下切掉；
 * - **不改**：`Spacer`（间距）、骨架块、图标牌、头像、发丝线 —— 它们的高度是版式尺寸，
 *   跟着字体长高反而会把密度一起放大。
 *
 * 分段控件（`CardSegments` / `WorkflowTabSwitch`）是特例：滑动胶囊必须和文字行同高，
 * 所以不是直接改一个值。`CardSegments` 把胶囊放进 `matchParentSize()` 的包裹层、文字行改
 * `heightIn(min = …)`；`WorkflowTabSwitch` 按段名的实测尺寸排版，行高与收束态按钮高都只取下限 ——
 * 胶囊 / 按钮拿最终高度，字体放大时一起长。
 *
 * 为什么钉源码而不是 Compose 测试：本仓没有 instrumentation 测试，`fontScale` 属于
 * 窗口配置，JVM 单测里改不了；能自动守住的是「有没有退回定高」。
 */
class LargeTextLayoutTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val ui = "src/main/java/com/branchbase/ui"

    @Test
    fun `分段控件_胶囊用 matchParentSize_文字行用 heightIn`() {
        val segments = source("../ui-kit/src/main/java/com/branchbase/uikit/CardSegments.kt")
        assertTrue("CardSegments 的选中胶囊必须 matchParentSize（与文字行同高）", segments.contains("matchParentSize()"))
        // 486：命中区从 30dp 提到 48dp（Material 最小触控目标），仍然是**下限**不是定高。
        assertTrue("CardSegments 的文字行必须 heightIn(min = 48.dp)", segments.contains("heightIn(min = 48.dp)"))
        assertFalse("CardSegments 不许再退回定高胶囊 / 定高文字行", segments.contains(".height(48.dp)"))

        // 700：分段卡改成「展开态 ⇄ 收束态」的矩形插值，行高与收束态按钮高都按段名的实测尺寸算。
        // 钉的还是同一条：两处高度只取**下限**，没有退回会把字切掉的定高。
        val workflow = source("$ui/repository/RepositoryWorkflowScreens.kt")
        assertTrue(
            "WorkflowTabSwitch 的行高必须只定下限（34.dp）",
            workflow.contains("SegmentRowMinHeight = 34.dp") && workflow.contains("maxOf(SegmentRowMinHeight"),
        )
        assertTrue("收束态按钮的高度必须只定下限（与返回小卡同高）", workflow.contains("maxOf(FloatCardRowHeight"))
        assertFalse(
            "WorkflowTabSwitch 不许退回定高",
            Regex("""\.height\(\d+\.dp\)""").containsMatchIn(workflow.substringAfter("private fun WorkflowTabSwitch(")),
        )
    }

    @Test
    fun `按钮与输入框只定下限`() {
        val cases = listOf(
            "$ui/auth/LoginScreens.kt" to "heightIn(min = 44.dp)",
            "$ui/home/HomeScreen.kt" to "heightIn(min = 48.dp)",
            "../messages/src/main/java/com/branchbase/messages/ui/NotificationPanel.kt" to "heightIn(min = 54.dp)",
            "$ui/profile/ProfileScreen.kt" to "modifier.heightIn(min = 36.dp)",
            "$ui/repository/IssueDetailScreen.kt" to "heightIn(min = 34.dp)",
            "$ui/profile/LocalRepoUi.kt" to "heightIn(min = 34.dp)",
            "$ui/log/LogScreen.kt" to "heightIn(min = 28.dp)",
            // B6c（versionCode 459）起搜索选项抽屉搬进 :feature-browse（那一行在模块的 SearchOptionsContent.kt）
            "../feature-browse/src/main/java/com/branchbase/ui/search/SearchOptionsContent.kt" to "heightIn(min = 28.dp)",
            // 484：侧轨的 ① 段不再是文字胶囊（改成语义色图标牌 + 角标），那条「不许换行」的钉子随之作废；
            // 侧轨上现在只有图标牌（版式尺寸，不随字体长高）与浮层里的状态行（maxLines = 2 省略）。
        )
        cases.forEach { (path, expected) ->
            assertTrue("$path 缺 $expected（大字体下会裁字）", source(path).contains(expected))
        }
    }

    /**
     * 564：组件页里的行换成设置页那一套硬参数（48dp 下限的 `RailRow` / `RailNavRow` / `RailChoiceRow` /
     * `RailSwitchRow`）与 `:ui-kit` 的 `CardSegments` —— 行高只定**下限**（`defaultMinSize`），
     * 字体放大时行跟着长，不会切字。所以这里钉的是「有下限、没退回自制定高」，而不是某个字面量。
     */
    @Test
    fun `组件页里的行有下限且不定高`() {
        val rail = source("../translate/src/main/java/com/branchbase/translate/rail/TranslateRailContribution.kt")
        assertTrue("组件页的行必须是设置风格的行", rail.contains("RailRow(") && rail.contains("RailNavRow("))
        assertTrue("行高只定下限", rail.contains("defaultMinSize(minHeight = RailRowMinHeight)"))
        assertTrue("组件页的分段必须是 CardSegments", rail.contains("CardSegments("))
        assertFalse("组件页里的行不许退回自制定高（大字体下会裁字）", Regex("""\.height\(\d+\.dp\)""").containsMatchIn(rail))
    }

    @Test
    fun `头像与图标牌保持定高`() {
        // 反向钉子：这几处是「版式尺寸」，不该跟着 fontScale 长 ——
        // 有人做全仓替换时，这一条会红。
        val profileEdit = source("$ui/profile/ProfileEditScreen.kt")
        assertTrue(
            "头像 36dp 是版式尺寸（字号/行高才该改的地方不在本单）",
            profileEdit.contains(".size(36.dp)"),
        )
    }
}
