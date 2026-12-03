package com.branchbase.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 420（M2 415 后台唤醒）的接线钉子。
 *
 * 这一单的三处改动都**只在真机上**才表现出效果（退后台后不再每秒唤醒主线程 / 不再每 2 秒读库），
 * JVM 单测里既没有真 Looper 也没有真实生命周期，所以把「谁调了谁」按源码钉住：
 *
 * - `HangWatch` 的探针线程必须有前后台开关，且**阻塞等待**（不能 `sleep` 轮询 —— 轮询本身
 *   就是周期唤醒）；`MainActivity` 必须在 `onStart` / `onStop` 翻转这个开关。
 * - 任务中心的 2 秒刷新、运行详情页的 1 秒耗时都必须包在 `repeatOnLifecycle(STARTED)` 里。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class BackstageWakeSourceTest {

    private fun read(relative: String): String {
        val file = File("src/main/java/com/branchbase/$relative")
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `HangWatch 退后台阻塞等待，不做周期轮询`() {
        val source = read("ui/log/HangWatch.kt")
        assertTrue("要有前后台开关", source.contains("fun setForeground(value: Boolean)"))
        assertTrue("要用条件变量等回前台", source.contains("foregroundChanged.await()"))
        assertTrue("循环开头就要跳过后台", source.contains("if (!foreground) {"))
        assertFalse(
            "后台不许用 sleep 轮询（那等于把 1Hz 换成 2Hz，门禁上仍是周期唤醒）",
            Regex("""if \(!foreground\) \{[\s\S]{0,400}?Thread\.sleep\(""").containsMatchIn(source),
        )
        // 前后台切换各留一行日志，真机验收才能确认探针确实停了
        assertTrue("退后台要记一行日志", source.contains("主线程守望暂停"))
        assertTrue("回前台要记一行日志", source.contains("主线程守望恢复"))
    }

    @Test
    fun `MainActivity 在 onStart 与 onStop 翻转守望开关`() {
        val source = read("MainActivity.kt")
        val onStart = source.substringAfter("override fun onStart()").substringBefore("override fun onStop()")
        val onStop = source.substringAfter("override fun onStop()").substringBefore("override fun onResume()")
        assertTrue("onStart 必须恢复守望", onStart.contains("HangWatch.setForeground(true)"))
        assertTrue("onStop 必须暂停守望", onStop.contains("HangWatch.setForeground(false)"))
    }

    @Test
    fun `任务中心 2 秒刷新只在 STARTED 时跑`() {
        val source = read("ui/task/TaskScreen.kt")
        val effect = source.substringAfter("LaunchedEffect(lifecycleOwner, context)")
            .substringBefore("// 唯一路由")
        assertTrue("要接 repeatOnLifecycle", effect.contains("repeatOnLifecycle(Lifecycle.State.STARTED)"))
        assertTrue("循环本体仍在（每 2 秒刷新）", effect.contains("delay(2000)"))
        assertFalse(
            "不许再有无门控的 LaunchedEffect(Unit) 常驻 2 秒循环",
            source.contains("LaunchedEffect(Unit) {\n        tasks = TaskStore.list(context)\n        // 运行中任务短时更新"),
        )
    }

    @Test
    fun `运行详情页的 1 秒计时器只在 STARTED 时走，且计时读取收在头部卡里`() {
        val source = read("ui/repository/WorkflowRunDetailScreen.kt")
        assertTrue("要有独立的计时 helper", source.contains("private fun rememberRunningClock(active: Boolean): Long"))
        val helper = source.substringAfter("private fun rememberRunningClock(active: Boolean): Long")
        assertTrue("计时器必须接 repeatOnLifecycle", helper.contains("repeatOnLifecycle(Lifecycle.State.STARTED)"))
        assertFalse(
            "根组合不许再有 nowMs 状态（每秒会把整页重组）",
            source.contains("var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }"),
        )
        val at = source.indexOf("val nowMs = rememberRunningClock(running)")
        assertTrue("找不到头部的计时读取", at > 0)
        val prefix = source.substring(maxOf(0, at - 600), at)
        assertTrue("计时读取必须在 lazy item 里（重组范围收在头部卡）", prefix.contains("item {"))
        assertTrue("先判定是否运行中", prefix.contains("val running = r.status == RunPollPolicy.RUNNING"))
    }
}
