package com.branchbase.theme

import androidx.compose.ui.graphics.Color

/**
 * 高对比色板（`-PuiProfile=accessible` 时由 `:ui-kit` 的宿主主题 `BranchbaseTheme` 选中）。
 *
 * ## 只抬「读」的角色，不改品牌/语义填充
 *
 * 高对比要解决的是**文字、图标、控件边界**在浅色/深色下不够清楚的问题，不是把整个 App 染成
 * 黑白。所以这里只覆盖：
 * - `textSecondary` / `textTertiary`：次级文字抬到接近正文；
 * - `iconSecondary`：未选中/次要图标不再发灰；
 * - `border` / `borderControl` / `borderEmphasis` / `neutralBorder`：控件边界更实；
 * - `neutralText*`：中性文字三档一起抬。
 *
 * 品牌色（accent/link）与语义色（success/danger/warning）**不动**：它们的填充/文字角色已经
 * 过了 AA，随意加深会让「品牌色」与「危险色」在观感上分不开。真正的对比度回归由
 * `HighContrastPaletteTest` 用 WCAG 公式钉住。
 *
 * ## 为什么单独一个文件
 *
 * `ThemeContrastTest` 会按源码区间解析 `ThemePalette.kt` 里的 `LightPrimerPalette` /
 * `DarkPrimerPalette`；把 `.copy(...)` 塞进同一个文件会污染那段解析。高对比板与基础板分文件，
 * 解析器与色板各自独立演进。
 */
val LightHighContrastPalette: PrimerPalette = LightPrimerPalette.copy(
    textSecondary = LightPrimerPalette.textPrimary,
    textTertiary = Color(0xFF30363D),
    iconSecondary = Color(0xFF30363D),
    border = Color(0xFF30363D),
    borderControl = Color(0xFF000000),
    borderEmphasis = Color(0xFF000000),
    neutralBorder = Color(0xFF30363D),
    neutralTextLight = Color(0xFF30363D),
    neutralText = LightPrimerPalette.textPrimary,
    neutralTextStrong = LightPrimerPalette.textPrimary,
    // 文件树的 muted（文件图标 / 右列时间）按「次级文字」同法抬到正文；分隔线按中性描边同法压实
    treeMuted = LightPrimerPalette.textPrimary,
    treeDivider = Color(0xFF30363D),
)

val DarkHighContrastPalette: PrimerPalette = DarkPrimerPalette.copy(
    textSecondary = DarkPrimerPalette.textPrimary,
    textTertiary = Color(0xFFC9D1D9),
    iconSecondary = Color(0xFFC9D1D9),
    border = Color(0xFF8B949E),
    borderControl = Color(0xFFC9D1D9),
    borderEmphasis = Color(0xFF8B949E),
    neutralBorder = Color(0xFF8B949E),
    neutralTextLight = Color(0xFFC9D1D9),
    neutralText = DarkPrimerPalette.textPrimary,
    neutralTextStrong = Color(0xFFFFFFFF),
    treeMuted = Color(0xFFC9D1D9),
    treeDivider = Color(0xFF8B949E),
)
