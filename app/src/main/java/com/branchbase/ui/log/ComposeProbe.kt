package com.branchbase.ui.log

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/**
 * **临时诊断**：页面「体重跑了几次」（定稿后删）。
 *
 * ## 解决的问题
 *
 * 真机日志里反复出现一种帧：切 Tab 时 **动画段（= 重组）100–200ms**，但不确定是谁在重组 ——
 * 是进入的那一页？被盖住的那一页？还是切换器自己？帧日志只能给到「段」和「页面标签」，
 * 而页面标签取的是**最近一条 UI 日志**，分不清这三者。
 *
 * 这个探针在页面体首行记一条 `[重组] 动态 第 N 次`，于是**帧的时间线与 `第 N 次` 对齐**：
 * 某帧是重组，就必然能在同一毫秒附近找到对应页面的第 N 次记录；没有记录 ⇒ 该页**被跳过**了。
 * 用它验证过「`SpringCoverSwitcher` 的参数稳定性」与「页面读 `LocalPageActive` 会不会导致整页重组」。
 *
 * ## 为什么要 `@NonRestartableComposable`
 *
 * 普通 `@Composable` 函数在参数不变时会被**跳过**（Compose 的 skip）—— 而这里要的恰恰是
 * 「父页面体重跑时我一定也跟着跑」。`@NonRestartableComposable` 让这个函数不可重启、
 * 直接内联进调用方的作用域，于是**只有页面体真的重跑，才会记一条**。这一点是探针有效的前提：
 * 换成普通 composable，探针自己会被跳过，读数会变成「一次都没有」，看起来像「页面也没重组」。
 *
 * ## 开销
 *
 * 关闭时只有组合期一次常量判断；开启时每次页面体重跑写一行 DEBUG 日志（量等于页面体重跑次数，
 * 不是每帧）。所以它可以在诊断包里一直开着，但**不要**留在正式包里。
 */
object ComposeProbe {
    /**
     * 诊断开关。**当前关闭**（2026-11-29 那一轮诊断已收尾，读数见
     * `review/log-2026-11-29-perf.md` 与 `docs/archive/VERSION-NOTES-2.0.0.md` 的 ⑰⑱
     * （versionCode 376 / 377））。下次要查「谁在重组」时：置 `true`
     * 并在目标页面体首行加回 `RecomposeProbe("页面短名")`，两次构建即可出读数。
     */
    const val ENABLED = false
}

/**
 * 在页面体首行调用（[ComposeProbe] 有完整说明）。[tag] 用页面短名，和帧日志里的页面标签对得上。
 */
@NonRestartableComposable
@Composable
fun RecomposeProbe(tag: String) {
    if (!ComposeProbe.ENABLED) return
    val hits = remember { intArrayOf(0) }
    SideEffect {
        hits[0]++
        Logger.debug(LogCategory.UI_RENDER, "重组", "$tag 第 ${hits[0]} 次")
    }
}
