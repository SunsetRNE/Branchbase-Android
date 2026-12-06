package com.branchbase.uikit.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily

/**
 * 把 [Typography] 的**每个角色**都换成同一套字体。
 *
 * 为什么必须逐个 `copy` 而不是只改 `LocalTextStyle`：Material3 的 `MaterialTheme`
 * 会把 `LocalTextStyle` 设为 `typography.bodyLarge`，而按钮 / 菜单 / 对话框里的文字
 * 走 `ProvideTextStyle(typography.labelLarge)` 这类**角色样式** —— 只改
 * `LocalTextStyle` 的话，正文变了、按钮还是系统字体。逐个角色 copy 之后，
 * 「正文 + 控件」一次收口，调用点零改动（全仓 0 处 `MaterialTheme.typography`，
 * 1150 处 `fontSize =` 都吃 `LocalTextStyle` 的家族）。
 *
 * 字号 / 行高 / 字重一概不动：这是**换字体**，不是换版式。
 *
 * ## 为什么单独一个文件（B4c2）
 *
 * 它原本与「档位 → 家族」的解析同住一个文件；解析那一半要读字体文件（在壳那一侧），
 * 这一半是纯 Compose。函数级拆出后**换了文件名** —— 两个模块里同包同名的文件会各生成
 * 一个同 FQN 的 facade 类，dex 阶段撞重复类。
 */
fun Typography.withFamily(family: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)
