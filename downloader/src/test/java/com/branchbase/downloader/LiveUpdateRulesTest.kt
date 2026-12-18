package com.branchbase.downloader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「实时更新」要不要请求 `colorized` —— 两个小版本的规则相反，只能实测。
 *
 * 钉住的是「不带 colorized 就可提升时绝不能再加」这条：加错了是静默的（通知照常显示，只是不上岛），
 * 而本机 ColorOS 16.1 报 36.0、行为却按 36.1 的规则 —— 看版本号会判反。
 */
class LiveUpdateRulesTest {

    @Test
    fun `不带colorized就可提升时_不加`() {
        // 36.1 起的规则（本机实测：不带 colorized → true，带上 → false）
        assertFalse(LiveUpdateRules.colorize { colorized -> !colorized })
    }

    @Test
    fun `只有带上colorized才可提升时_才加`() {
        // 36.0 的规则
        assertTrue(LiveUpdateRules.colorize { colorized -> colorized })
    }

    @Test
    fun `两种都不可提升时_按老规则带上`() {
        assertTrue(LiveUpdateRules.colorize { false })
    }
}
