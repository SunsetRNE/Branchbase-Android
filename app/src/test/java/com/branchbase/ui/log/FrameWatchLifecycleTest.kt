package com.branchbase.ui.log

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 慢帧守望的**生命周期与线程归属**钉子（工单 413 / review #4 P0-7）。
 *
 * 这三条都是「改完功能完全正常、只有真机日志才看得出来」的接线：
 *  1. 监听器不注销 → 进程级单例持有旧 Activity 的 `window` 与 `DisplayManager` 回调；
 *  2. 窗口被系统重建（改语言 / 改密度）后不重挂 → 新窗口的帧永远不进日志（静默停摆）；
 *  3. 回调挂在主 Looper → 每帧读 9 个 metric + 拼字符串，测量工具本身参与卡顿。
 *
 * 与 `FrameWatchFormatTest` / `FrameWatchThrottleTest` 分工：那两份钉**文案与限流**，
 * 这份钉**接线**。
 */
class FrameWatchLifecycleTest {

    private val frameWatch = File("src/main/java/com/branchbase/ui/log/FrameWatch.kt")
    private val activity = File("src/main/java/com/branchbase/MainActivity.kt")

    private fun frameWatchSrc(): String {
        assertTrue("源文件不在这里（单测工作目录应为 app 模块根）", frameWatch.isFile)
        return frameWatch.readText()
    }

    @Test
    fun `窗口与显示监听都必须能注销`() {
        val src = frameWatchSrc()
        assertTrue(
            "缺少 removeOnFrameMetricsAvailableListener：监听器会把旧窗口挂到进程结束",
            src.contains("removeOnFrameMetricsAvailableListener("),
        )
        assertTrue(
            "缺少 unregisterDisplayListener：DisplayManager 的回调捕获了 Activity",
            src.contains("unregisterDisplayListener("),
        )
    }

    @Test
    fun `回调不在主 Looper`() {
        val src = frameWatchSrc()
        assertFalse(
            "慢帧回调又挂回了主 Looper —— 测量工具会和被测帧抢同一个线程",
            src.contains("addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))"),
        )
        assertTrue("需要专属回调线程", src.contains("HandlerThread(\"FrameWatch\")"))
        assertTrue(
            "注册时必须把回调交给 HandlerThread 的 looper",
            src.contains("addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))"),
        )
    }

    @Test
    fun `换窗口时先摘旧监听再重挂`() {
        val src = frameWatchSrc()
        // install 的窗口身份判断之后必须 detach 一次：重建时旧窗口的监听不能留下
        assertTrue("install 里缺少「窗口变了就 detach」", src.contains("if (window === w && frameListener != null) return"))
        assertTrue(src.contains("detach()"))
    }

    @Test
    fun `每帧不再分配分段数组`() {
        val src = frameWatchSrc()
        assertTrue(
            "分段缓冲应复用 frameParts（每帧 DoubleArray(9) 是白给的 GC 压力）",
            src.contains("val parts = frameParts"),
        )
    }

    @Test
    fun `Activity 销毁时摘掉监听`() {
        assertTrue("MainActivity 源文件不存在", activity.isFile)
        val src = activity.readText()
        assertTrue("缺少 FrameWatch.detach() 调用", src.contains("FrameWatch.detach()"))
        assertTrue("必须放在 onDestroy 里（与 onCreate 的 install 配对）", src.contains("override fun onDestroy()"))
    }
}
