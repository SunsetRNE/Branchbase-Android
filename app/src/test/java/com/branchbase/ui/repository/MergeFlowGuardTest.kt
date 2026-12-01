package com.branchbase.ui.repository

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 合并运行闸（`runMergeGuarded`）的钉子：`flow.running` 必须在**任何出口**复位。
 *
 * 为什么必须钉：`running` 是界面上「合并中」的唯一依据（分叉页的合并按钮、面板的
 * 「继续 / 放弃」、合并页的分支清单都读它）。它卡在 `true` 的样子不是崩溃，而是
 * 「按钮全灰、仓库明明停在合并中却什么都点不动」—— 只有杀进程才能恢复，
 * 单测之外没有任何东西会报警（issue #2 P0-3 的「合并中止自取消」）。
 *
 * 用 `Dispatchers.Unconfined` 是为了让状态迁移在用例里**同步可见**：
 * 不引入调度器、不 sleep，断言的就是 `launch` 里那一小段控制流本身。
 */
class MergeFlowGuardTest {

    @Test
    fun `runningIsTrueWhileBodyRuns`() {
        val flow = MergeFlowState()
        var seenInsideBody = false
        CoroutineScope(Dispatchers.Unconfined).runMergeGuarded(flow) {
            seenInsideBody = flow.running
        }
        assertTrue("正文执行期间 running 必须是 true（否则同一个仓库能被合并两次）", seenInsideBody)
        assertFalse("正文正常返回后必须复位", flow.running)
    }

    @Test
    fun `secondCallIsIgnoredWhileRunning`() {
        val flow = MergeFlowState()
        var calls = 0
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.runMergeGuarded(flow) { calls++; awaitCancellation() }
        assertTrue("第一次合并应已在跑", flow.running)

        scope.runMergeGuarded(flow) { calls++ }
        assertEquals("第一次还没结束时的第二次合并不该执行", 1, calls)

        // 取消（用户退页 / 换仓库 / scope 被销毁）走的就是这条路
        scope.cancel()
        assertFalse("取消之后必须复位，否则按钮永远点不动", flow.running)
    }

    @Test
    fun `bodyThrowingStillResetsRunning`() {
        val flow = MergeFlowState()
        val boom = IllegalStateException("引擎抛了")
        var caught: Throwable? = null
        val handler = CoroutineExceptionHandler { _, e -> caught = e }
        CoroutineScope(Dispatchers.Unconfined + handler).runMergeGuarded(flow) { throw boom }

        assertSame("异常要原样交出去（不吞）", boom, caught)
        assertFalse("抛异常也必须复位", flow.running)
    }
}
