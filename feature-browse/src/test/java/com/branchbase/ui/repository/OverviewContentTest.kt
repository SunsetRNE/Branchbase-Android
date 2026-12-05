package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 仓库概览只读内容的模块侧钉子（versionCode 457 / B6a）。
 *
 * 这一批搬进来的是 15 个组合函数（整页框 / 身份卡 / 三连动作卡 / README 三态 / 许可证 /
 * 贡献者 / 语言比例条）加一个纯函数 [formatCount]。组合函数在 JVM 上画不出来，
 * 所以这里只钉纯函数的口径；「模块不许碰取数与写链路符号」「壳必须把两个插槽与写入口接回来」
 * 那两条按源码钉在 `:app` 的 `OverviewShellWiringTest`（写在被扫的模块里会自触发）。
 */
class OverviewContentTest {

    @Test
    fun `计数一千起折成一位小数的 k`() {
        assertEquals("999", formatCount(999))
        assertEquals("1.0k", formatCount(1000))
        assertEquals("1.5k", formatCount(1500))
        assertEquals("12.3k", formatCount(12345))
    }

    @Test
    fun `一千以下原样输出`() {
        assertEquals("0", formatCount(0))
        assertEquals("7", formatCount(7))
        assertEquals("42", formatCount(42))
    }
}
