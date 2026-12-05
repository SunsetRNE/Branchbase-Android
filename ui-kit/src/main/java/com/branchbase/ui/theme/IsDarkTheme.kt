package com.branchbase.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 当前是否深色：给 WebView 这类「Compose 之外」的渲染用（注入深色 CSS），
 * 也给阴影引擎选色与压不透明度。
 *
 * ## 为什么声明在 `:ui-kit`（B2b）
 *
 * 它原本声明在 `:app` 的 `Theme.kt`。B2b 把阴影引擎（`CardShadow.kt` / `CardShadowModifier.kt`）
 * 搬进 `:ui-kit` 之后，引擎要读它 —— 深色下阴影换成 `ShadowTintDark` 并按
 * `CardShadowLevel.DARK_ALPHA_SCALE` 压一档不透明度（深色里阴影本来就看不见，不压会脏），
 * 而跨模块读不到 `:app` 的声明。所以把**声明**搬到这里：
 *
 * - 包名（`com.branchbase.ui.theme`）、默认值（`false`）与 FQN 都没变；
 * - `:app` 的 provide 点（`Theme.kt` 里的 `LocalIsDarkTheme provides dark`）、6 个 `:app` 文件与
 *   2 个测试的引用**一行都不用改**（跨模块 split package，B7 收敛）；
 * - `:app` 侧只删掉 `Theme.kt` 里那一行声明，`staticCompositionLocalOf` 的 import 仍被
 *   `LocalThemeMode` 用着。
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }
