package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「滑到页面底部、再往上滑，自述文件整块白屏」的**接线钉子**（1.4.96 立的，这次复发后重写）。
 *
 * ## 现场
 *
 * 仓库页滚到底（许可证 / 贡献者 / 语言）再往回滚，README 那片区域**持久白屏**：
 * 同一份文档、同一个 WebView、同一个高度都在（[ReadmeViewHolder] 的职责没丢），只是**画不出来**。
 * 返回上一页再进来反而正常 —— 新 WebView 会重新 `loadDataWithBaseURL`。
 *
 * ## 机制（Chromium HWUI 渲染路径）
 *
 * WebView detach（`LazyColumn` 回收这一项）时 `ReleaseHardware()` 把「已渲染过帧」置 false，
 * 并把一帧 `drawColor(WHITE)` 塞进 DisplayList；re-attach 后 compositor 即使交还了新帧，
 * 也**没有新的 `OnDrawHardware` 被触发** —— DisplayList 里那帧白色就一直重放。
 * WebView 内部的修法是在 `ReturnUsedResources` 里 PostInvalidate（openwebview bugfix 114），
 * 应用侧只能自己补：挂回窗口后 invalidate 一次，让 `OnDrawHardware` 重跑。
 *
 * ## 为什么 1.4.96 那颗钉子没挡住复发
 *
 * 那一版只钉了「有监听器、监听器里 `v.post { v.invalidate() }`」—— 源码一个字没少，bug 照样复发：
 * item 就地组合时，Compose 先 `applyChanges`（视图已经挂上窗口）再派发 `DisposableEffect`
 * （监听器才注册），**attach 事件那时已经发过，监听器收不到**。重绘只挂在事件上，就漏了这种时机。
 *
 * ## 现在钉什么
 *
 * 1. 监听器仍在，且收到 attach 时补重绘；
 * 2. **效果开始时视图已经在窗口上，也必须补一次**（`redraw.onEntry()`）—— 上一版缺的就是这一条。
 *
 * 「补几次、排到哪一帧、没挂上不补」那几条是行为，在模块侧 `ReadmeRedrawTest` 里钉
 * （时机逻辑收在 `ReadmeRedrawScheduler`，不碰 Android 类型，JVM 上跑得动）。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class ReadmeReattachTest {

    private fun source(): String =
        File("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt").readText()

    @Test
    fun `挂回窗口必须监听并主动重绘`() {
        val src = source()
        assertTrue(
            "WebView 被 LazyColumn 回收后重新挂回窗口时，必须监听 attach 事件才有时机补重绘",
            src.contains("addOnAttachStateChangeListener"),
        )
        assertTrue(
            "attach 回调必须触发重绘（这是让 OnDrawHardware 重跑的唯一应用侧手段）",
            src.contains("override fun onViewAttachedToWindow(v: View)") && src.contains("redraw.onAttached()"),
        )
    }

    @Test
    fun `效果进入时视图已在窗口上也必须补重绘`() {
        val src = source()
        assertTrue(
            "attach 事件可能先于监听器注册（就地组合：applyChanges 先挂上视图，DisposableEffect 后注册监听器）" +
                "—— 那种情况下监听器收不到事件，效果体里必须自己补一次重绘（redraw.onEntry()）",
            src.contains("redraw.onEntry()"),
        )
    }
}
