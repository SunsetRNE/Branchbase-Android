package com.branchbase.uikit.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity

/**
 * 全仓**唯一**在组合期读 IME 的地方（B4c1：从 `:app` 的 `ImeInsets.kt` 函数级拆出搬进 `:ui-kit`）。
 *
 * 「键盘可见 → 收底栏」是一个二值决策，必须进组合。直接写
 * `WindowInsets.ime.getBottom(density) > 0` 会让读它的 composable 在键盘升起/落下的
 * **每一帧**都重组（inset 高度逐帧变化）。这里用 `derivedStateOf` 把依赖收窄成
 * 一个 Boolean：只有可见性真的翻转时才重组一次。
 *
 * 为什么搬：`CardDrawer` 在 B4c1 搬进 `:ui-kit`，它要读键盘可见性。包名与签名都没变
 * （`:app` 的 `ImeContentHost` / `NavigationShell` / `RepoRelationSheets` 一行未改）；
 * 文件名换了（`ImeVisibility.kt`）—— 同包同名文件会在两个模块里各生成一个同 FQN 的 facade 类。
 */
@Composable
fun rememberImeVisible(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val visible by remember(ime, density) {
        // 只把「底边 > 0」暴露出去；中间值全部留在 derivedStateOf 内部。
        derivedStateOf { ime.getBottom(density) > 0 }
    }
    return visible
}
