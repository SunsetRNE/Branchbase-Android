package com.branchbase.ui.rail

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.branchbase.ui.settings.SettingsKeys
import com.branchbase.uikit.rail.RailSide

/**
 * 侧边工作栏**停靠边**的落盘（设置 → 侧边工作栏 → 停靠边，与根层宿主同一份）。
 *
 * 落盘存 `name`（`Left` / `Right`）而不是 `ordinal` —— 顺序一变就串档（`settings-design.md` §8.2）。
 * 缺键 = 默认右（§2.4「停靠默认右」）。纵向位置不落盘：它跟着窗口高度走，记在会话里。
 */
fun sideRailDockSide(context: Context): RailSide {
    val saved = SettingsKeys.prefs(context).getString(SettingsKeys.SIDE_RAIL_DOCK, null)
    return RailSide.entries.firstOrNull { it.name == saved } ?: RailSide.Right
}

/** 写入停靠边（握柄换边与设置项共用这一条写入路径）+ 同步进程级 state。 */
fun setSideRailDockSide(context: Context, side: RailSide) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.SIDE_RAIL_DOCK, side.name).apply()
    SideRailDockRuntime.side = side
}

/**
 * 进程级的停靠边（照 [FloatingBarReservedRuntime] 的先例）。
 *
 * ## 为什么需要它
 *
 * 根层宿主原先只在**首次组合**读一次 prefs；设置页只写盘 —— 于是「设置 → 侧边工作栏 → 停靠边」
 * 改完在同一进程内**不生效**，要重启才换边。而这一行是 TalkBack 用户**唯一**的换边出口
 * （握柄拖动在读屏下不可用，第二轮裁决第 14 条），点了没反应等于没有出口。
 *
 * 现在：设置页与握柄换边都走 [setSideRailDockSide]（落盘 + 写这个 state），根层宿主读 state。
 */
object SideRailDockRuntime {

    /** 当前停靠边；初值 = 默认右，[init] 之后是落盘值。 */
    var side: RailSide by mutableStateOf(RailSide.Right)

    private var loaded = false

    /** 首次读盘（幂等；根层宿主在组合里 `remember` 一次）。 */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        side = sideRailDockSide(context)
    }
}
