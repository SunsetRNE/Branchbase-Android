package com.branchbase.ui.repository

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.branchbase.ui.theme.Primer

/**
 * GitHub 的 `state` 字段 → 状态点的颜色（versionCode 455 / B5b）。
 *
 * ## 为什么从 `RepositoryListScreens.kt` 函数级拆出来
 *
 * PR 详情的页头（`PullHead`）要画状态点，而页头搬进了 `:feature-browse`；列表页（`RepositoryListScreens.kt`，
 * B6 才搬）也用同一个函数。纯映射、无 `R` / 无设置，只读 `:theme-api` 的 `Primer` —— 两侧都要，
 * 所以拆成独立文件放模块里，`internal` → **public**（`:app` 的 3 处调用点一行未改）。
 *
 * ## 为什么带 `@Composable`
 *
 * `Primer.*` 是 `@Composable` 取值（跟着主题板走），所以读它的函数必须带 `@Composable` ——
 * 函数级搬出来时最容易漏这一行（B5a 的 `statePillOf` 踩过）。
 *
 * 未知状态（后端新增的值）落到灰色：不猜、不吞。
 */
@Composable
fun stateColor(state: String): Color = when (state) {
    "open" -> Primer.Green500
    "closed" -> Primer.Red500
    "merged" -> Primer.Purple500
    else -> Primer.Gray500
}
