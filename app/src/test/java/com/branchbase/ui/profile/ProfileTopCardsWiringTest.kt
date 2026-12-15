package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 个人主页顶栏右上角「项目 / 任务」浮层图标卡的**结构性钉子**（源码级，套路同 `ProfileLogoutWiringTest`）。
 *
 * 这两页原先住在 More 面板里 —— 要先把 ⋮ 点开才看得见。现在各是一枚顶栏图标卡：
 * 只有图标、没有文字，所以位置、提示、落点任何一环被改掉，表现都是「点了不知道去哪」或
 * 「入口不见了」。这里把机械可判定的几条钉住：
 *
 * | # | 钉子 | 为什么 |
 * |---|---|---|
 * | 1 | 两枚卡都接在顶栏右侧动作槽、排在登出卡左边 | 位置是用户要求的一部分（右上角，与登出卡平齐，不是面板里） |
 * | 2 | 两枚卡都带 `hint` | 长按 = 「项目」/「任务」提示；只有图标的卡必须能问出它是干什么的 |
 * | 3 | 两枚卡都不在 More 面板的条目里 | 同一个去处不许有两个入口（面板 + 顶栏） |
 */
class ProfileTopCardsWiringTest {

    private fun source(path: String) = File(path).readText()

    private val profilePath = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"

    /** 顶栏右侧动作槽里的图标卡：函数名 → 标签资源。 */
    private val cards = listOf(
        "ProfileProjectsButton" to "nav_projects",
        "ProfileTasksButton" to "nav_tasks",
    )

    /** `anchor` 之后到**配平**的右花括号为止的那一段（锚点末尾的 `{` 算第一个）。 */
    private fun blockAfter(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
        var depth = 0
        var i = start + anchor.length - 1
        while (i < src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
            i++
        }
        throw AssertionError("$anchor 没有配平的右花括号")
    }

    /** 顶栏右侧动作槽里从左到右出现的卡片函数名。 */
    private fun actionsOrder(src: String): List<String> {
        val block = blockAfter(src, "actions = {")
        return Regex("""Profile(\w+)Button\(""").findAll(block).map { it.groupValues[1] }.toList()
    }

    // ── ① 位置：顶栏右侧动作，且顺序固定 ─────────────────────────────────

    @Test
    fun `项目与任务卡在顶栏右侧动作里且顺序固定`() {
        assertEquals(
            "顶栏右侧从左到右必须是 项目 → 任务 → 登出（用户裁决的顺序）",
            listOf("Projects", "Tasks", "Logout"),
            actionsOrder(source(profilePath)),
        )
    }

    // ── ② 长按提示 ───────────────────────────────────────────────────────

    @Test
    fun `图标卡长按出提示气泡`() {
        val src = source(profilePath)
        cards.forEach { (fn, res) ->
            val body = blockAfter(src, "private fun $fn(")
            assertTrue(
                "$fn 必须给 ProfileTopIconCard 传 labelRes = R.string.$res（图标 + 长按提示）",
                body.contains("labelRes = R.string.$res"),
            )
        }
        val card = blockAfter(src, "private fun ProfileTopIconCard(")
        assertTrue("图标卡必须给 FloatingCardButton 传 hint（长按 = 提示）", card.contains("hint = label"))
    }

    // ── ③ 个人页不再有 More 面板 ─────────────────────────────────────────

    @Test
    fun `个人页不再有 More 面板`() {
        // 项目、任务搬来顶栏、设置变成 Tab 之后，面板里没有任何东西可放：
        // ⋮ 手柄与条目清单一起删掉（MoreBubbleHandle 本身留着，仓库页还在用）。
        val src = source(profilePath)
        assertFalse("个人页又出现了 More 面板的条目清单", src.contains("profileMoreItems"))
        assertFalse("个人页底栏又挂上了 ⋮ 手柄", src.contains("MoreBubbleHandle("))
        cards.forEach { (fn, res) ->
            assertFalse("$fn 又回到了 More 面板的条目里：同一个去处不许有两个入口", src.contains("MoreBubbleItem(R.string.$res"))
        }
    }
}
