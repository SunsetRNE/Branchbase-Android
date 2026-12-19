package com.branchbase.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 个人页子页返回栈单测。
 *
 * 旧规则：层级 ≥ 2 的下级页按返回先回「设置」子页，一级子页才回主页 —— 缺陷是
 * 「设置 → 关于」页按系统返回键直接跳回了个人主页，而左上角箭头是回设置，两条路径两个结果。
 *
 * 现在「设置」是底栏的一个 Tab、不再是子页：所有子页的返回都由栈回答（弹一层；栈空 = 回到
 * 个人主页，Tab 停在哪由 `tab` 决定）。这里钉住换规则之后的三条：
 *  - 初始深链接不再往栈里补「设置」那一层；
 *  - 设置的下级页都登记在 [subPageDepth] 里（深链接落点要用）；
 *  - 深链接落进设置的下级页时，底层 Tab 是「设置」；落进其余子页时不动 Tab。
 */
class ProfileSubPageStackTest {

    private val settingsPages = listOf(
        SubPage.LocalRepo, SubPage.About, SubPage.Log, SubPage.General, SubPage.Storage,
        SubPage.Device, SubPage.Privilege, SubPage.Translate, SubPage.Accounts, SubPage.CommitMode,
        SubPage.MessageStream, SubPage.AppFrameRate,
    )

    @Test
    fun `初始深链接只有它自己`() {
        // 「设置」不是子页，栈里补不出那一层；返回 = 弹栈，栈空就是个人主页。
        assertEquals(listOf(SubPage.Accounts), initialProfileStack(SubPage.Accounts))
        assertEquals(listOf(SubPage.LocalRepo), initialProfileStack(SubPage.LocalRepo))
        assertEquals(listOf(SubPage.Projects), initialProfileStack(SubPage.Projects))
        assertEquals(listOf(SubPage.Tasks), initialProfileStack(SubPage.Tasks))
        assertEquals(emptyList<SubPage>(), initialProfileStack(null))
    }

    @Test
    fun `设置的下级页都登记为 2`() {
        settingsPages.forEach { page ->
            assertEquals("$page 住在设置下面，层级应为 2", 2, subPageDepth(page))
        }
    }

    @Test
    fun `深链接落进设置的下级页时底层 Tab 是设置`() {
        settingsPages.forEach { page ->
            assertEquals("$page 深链接进来时底层 Tab 应落在设置", ProfileTab.Settings, profileTabForSubPage(page))
        }
    }

    @Test
    fun `其余子页不动 Tab`() {
        listOf(
            SubPage.Projects, SubPage.Tasks, SubPage.EditProfile, SubPage.Followers, SubPage.Following,
        ).forEach { page ->
            assertEquals("$page 不是设置开的页，层级应为 1", 1, subPageDepth(page))
            assertNull("$page 深链接进来时不该改底层 Tab", profileTabForSubPage(page))
        }
        assertNull(profileTabForSubPage(null))
    }

    @Test
    fun `层级与深链接落点同源`() {
        // 两处各写一份 when，改一处漏一处：落点必须从层级取，不另写一份清单。
        SubPage.entries.forEach { page ->
            val depth = subPageDepth(page)
            if (depth >= 2) {
                assertEquals("层级 $depth 的页面深链接进来时底层 Tab 必须是设置", ProfileTab.Settings, profileTabForSubPage(page))
            } else {
                assertNull("一级子页不该改底层 Tab", profileTabForSubPage(page))
            }
        }
    }
}
