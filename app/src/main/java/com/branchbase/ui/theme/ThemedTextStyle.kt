package com.branchbase.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit

/**
 * 主题字体下的文字样式（versionCode 810）。
 *
 * `Text` 的 `style` 与输入框的 `textStyle` 默认是 `LocalTextStyle.current`，它带着 App 的字体档位（内置文楷 / 导入字体）。
 * 调用方**显式**传一个不带 `fontFamily` 的 [TextStyle] 时默认样式整个被换掉，主题字体跟着丢，文字回落系统字体
 * （2026-12-28 真机：系统字体被换成 OPPO Serif 之后，文件页副栏与各处输入框里的字都成了宋体）。
 *
 * 这里把调用方给的样式并到默认样式上：没写的属性（字体家族、字重、字距）沿用默认的，写了的按调用方的来。
 * 与「不传 `style`、只传 `fontSize` / `color`」是同一条渲染路径。
 */
@Composable
fun themedTextStyle(style: TextStyle): TextStyle = LocalTextStyle.current.merge(style)

/** [themedTextStyle] 的常用形态：只改字号、颜色、行高，字体家族沿用主题。 */
@Composable
fun themedTextStyle(
    fontSize: TextUnit = TextUnit.Unspecified,
    color: Color = Color.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextStyle = themedTextStyle(TextStyle(fontSize = fontSize, color = color, lineHeight = lineHeight))
