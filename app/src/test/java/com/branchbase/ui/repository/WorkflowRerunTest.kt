package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 重跑端点选择的钉子（旧实现错调 dispatch，点「重新运行」什么都不发生）。
 *
 * 只钉纯函数：真机上要一次真实重跑才能验，但「哪个结论走哪个端点」是编译期就能定死的约定。
 */
class WorkflowRerunTest {

    @Test
    fun `失败运行只重跑失败任务`() {
        assertEquals(
            "/repos/o/r/actions/runs/42/rerun-failed-jobs",
            rerunApiPath("o", "r", 42, "failure"),
        )
    }

    @Test
    fun `取消与超时整条重跑`() {
        assertEquals("/actions/runs/7/rerun", rerunPath(7, "cancelled"))
        assertEquals("/actions/runs/7/rerun", rerunPath(7, "timed_out"))
        assertEquals("/actions/runs/7/rerun", rerunPath(7, "success"))
        assertEquals("/actions/runs/7/rerun", rerunPath(7, null))
    }

    @Test
    fun `结论大小写与空白不影响判定`() {
        assertEquals("/actions/runs/9/rerun-failed-jobs", rerunPath(9, " FAILURE "))
        assertTrue(rerunApiPath("o", "r", 9, "Failure").endsWith("/rerun-failed-jobs"))
    }
}
