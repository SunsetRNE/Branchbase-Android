package com.branchbase.imageviewer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 查看器自己的图标（本模块不再依赖 `material-icons-core`）。
 *
 * ## 为什么搬进来
 *
 * 本模块只用过 `Icons.Filled.Close` 一枚。而 `:imageviewer` 是 `implementation` 依赖，
 * 它引的 `material-icons-core` 会**整包**（296 个类）跟着 APK 进 dex —— debug 包没有 R8，
 * 一个都不会被裁掉。M1 门禁要求 `androidx.compose.material.icons.*` 类数 < 100，
 * 主模块已经把 `material-icons-extended` 换成本地图标表（`ui/icons/BranchbaseIcons.kt`），
 * 剩下这 296 个就是本模块这一枚图标的代价，于是照主模块的做法就地搬一份。
 *
 * ## 几何
 *
 * Material Design `close`（filled，24×24）原样照抄：十段 `lineTo` + `close`，
 * 坐标与 AndroidX `material-icons-core:1.7.8` 的 `filled/Close.kt` 逐字一致，
 * 未重绘。许可 Apache-2.0（Copyright The Android Open Source Project），
 * 声明在 `THIRD-PARTY-NOTICES.md`。
 */
internal val ImageViewerCloseIcon: ImageVector = ImageVector.Builder(
    name = "Filled.Close",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).path(
    fill = SolidColor(Color.Black),
    fillAlpha = 1f,
    stroke = null,
    strokeAlpha = 1f,
    strokeLineWidth = 0f,
    strokeLineCap = StrokeCap.Butt,
    strokeLineJoin = StrokeJoin.Bevel,
    strokeLineMiter = 1f,
) {
    moveTo(19.0f, 6.41f)
    lineTo(17.59f, 5.0f)
    lineTo(12.0f, 10.59f)
    lineTo(6.41f, 5.0f)
    lineTo(5.0f, 6.41f)
    lineTo(10.59f, 12.0f)
    lineTo(5.0f, 17.59f)
    lineTo(6.41f, 19.0f)
    lineTo(12.0f, 13.41f)
    lineTo(17.59f, 19.0f)
    lineTo(19.0f, 17.59f)
    lineTo(13.41f, 12.0f)
    close()
}.build()
