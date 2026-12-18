/*
 * Lucide 图标 —— ISC License，Copyright (c) 2026 Lucide Icons and Contributors。
 * 许可证原文见 `THIRD-PARTY-NOTICES.md` §一。
 *
 * ## 为什么单独一个文件
 *
 * [BranchbaseIcons] 是 `tools/icons/generate.py` 从 AndroidX 的 Material 图标逐字搬出来的，
 * 清一色**纯填充**；Lucide 是**描边**图标（2 单位线宽、圆头、圆角），画法与来源都不同，
 * 放进那份生成产物会把它的前提弄脏。
 *
 * 几何逐字取自上游 `icons/house.svg`（2026-12-19 取），未做改动。
 */
package com.branchbase.uikit.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object LucideIcons {

    /** 房子（上游 `house`）：仓库页底栏第一格「项目页」。 */
    val House: ImageVector by lazy {
        ImageVector.Builder(
            name = "Lucide.House",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
            // 门
            .path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15f, 21f)
                verticalLineToRelative(-8f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, -1f)
                horizontalLineToRelative(-4f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, 1f)
                verticalLineToRelative(8f)
            }
            // 屋顶与外墙
            .path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 10f)
                arcToRelative(2f, 2f, 0f, false, true, 0.709f, -1.528f)
                lineToRelative(7f, -6f)
                arcToRelative(2f, 2f, 0f, false, true, 2.582f, 0f)
                lineToRelative(7f, 6f)
                arcTo(2f, 2f, 0f, false, true, 21f, 10f)
                verticalLineToRelative(9f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                close()
            }
            .build()
    }
}
