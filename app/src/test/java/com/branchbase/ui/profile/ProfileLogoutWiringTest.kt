package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 个人主页右上角「登出」浮层图标卡的**结构性钉子**（源码级，套路同 `SettingsSpecTest`）。
 *
 * 登出是破坏性动作，而这张卡只有一枚图标、没有文字 —— 位置、提示、确认框任何一环被改掉，
 * 表现都是「点了就把自己登出」或「不知道点的是哪颗」。这里把机械可判定的几条钉住：
 *
 * | # | 钉子 | 为什么 |
 * |---|---|---|
 * | 1 | 登出卡接在顶栏右侧动作槽 | 位置是用户要求的一部分（右上角，不是面板里） |
 * | 2 | 登出卡传了 `hint` | 长按 = 「退出当前登录账号」提示 |
 * | 3 | 提示气泡只有一份实现 | 浮层小卡与 `HintTooltip` 共用锚点，不许自己再开窗口 |
 */
class ProfileLogoutWiringTest {

    private fun source(path: String) = File(path).readText()

    private val profilePath = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"
    private val floatingCardPath = "../ui-kit/src/main/java/com/branchbase/uikit/FloatingCard.kt"
    private val hintPath = "../ui-kit/src/main/java/com/branchbase/uikit/HintTooltip.kt"

    /** `ProfileLogoutButton` 的函数体（到第一个顶格 `}` 为止）。 */
    private fun logoutButton(): String {
        val src = source(profilePath)
        val start = src.indexOf("private fun ProfileLogoutButton(")
        assertTrue("找不到 ProfileLogoutButton（锚点写歪了）", start >= 0)
        return src.substring(start, src.indexOf("\n}\n", start))
    }

    // ── ① 位置：顶栏右侧动作 ─────────────────────────────────────────────

    @Test
    fun `登出卡在顶栏右侧动作里`() {
        val src = source(profilePath)
        assertTrue(
            "登出卡必须接在 PageHeaderCards 的 actions 槽（右上角），不是别处",
            src.contains("actions = { ProfileLogoutButton("),
        )
        assertFalse(
            "登出又回到 More 面板的条目里：面板是「去哪」的目录，登出是「离开」",
            src.contains("R.string.action_sign_out_alt,\n"),
        )
    }

    // ── ② 长按提示 ───────────────────────────────────────────────────────

    @Test
    fun `登出卡长按出提示气泡`() {
        val body = logoutButton()
        assertTrue(
            "登出卡必须给 FloatingCardButton 传 hint（长按 = 提示）",
            body.contains("hint = stringResource(R.string.hint_sign_out_current_account)"),
        )
    }

    // ── ③ 提示气泡只有一份实现 ───────────────────────────────────────────

    @Test
    fun `提示气泡只有一份实现`() {
        val card = source(floatingCardPath)
        assertTrue("浮层小卡的长按提示必须与 HintTooltip 共用锚点", card.contains("rememberHintAnchor("))
        assertFalse("浮层小卡不许自己再开一个窗口画气泡", card.contains("Popup("))
        val hint = source(hintPath)
        assertTrue("气泡必须交给根层宿主", hint.contains("LocalBubbleHost.current"))
        assertTrue("锚点必须上报自己在窗口里的包围盒", hint.contains("boundsInWindow()"))
    }
}
