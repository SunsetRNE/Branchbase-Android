/*
 * 常用图标的本地集中定义（**不要手工编辑**，由 `tools/icons/generate.py` 生成）。
 *
 * ## 为什么有这份文件
 *
 * 上游 `androidx.compose.material:material-icons-extended` 为一份「图标全家桶」把
 * **11,105 个类**塞进 dex：每个图标一个 `XxxKt` 类 + 一个私有的 `_xxx` 缓存字段。
 * App 实际只用到其中一百来个，其余全部是死代码 —— 而且因为每个图标是**独立类**，
 * R8 之外的 debug 包里它们一个都不会被裁掉（M1 门禁：icons 类 < 100）。
 *
 * 这里改为「用到什么就搬什么」：几何数据逐字取自 AndroidX 的同一份源码
 * （material-icons-core / material-icons-extended 1.7.8），只是把「每个图标一个类」
 * 换成「一个文件里的 object 属性」。`by lazy` 保留了上游的进程级缓存语义：
 * 同一个档位重复组合拿到的是**同一个** `ImageVector` 实例，Compose 能按引用跳过。
 *
 * ## 调用方式不变
 *
 * 上游是扩展属性（`Icons.Filled.Check`），这里换成同名成员（`BranchbaseIcons.Filled.Check`），
 * 结构照抄（`Filled` / `Outlined` / `AutoMirrored.Filled` …）：
 * 调用点只改接收者，`AutoMirrored` 的 RTL 镜像开关原样保留（`autoMirror = true`）。
 *
 * ## 许可
 *
 * Material Design icons：Apache License 2.0（Copyright The Android Open Source Project）。
 * 原样保留几何数据、未做子集化或重绘；声明在 `THIRD-PARTY-NOTICES.md`。
 * 图标清单由 `BranchbaseIconsInventoryTest` 钉住：新增/删除图标必须同步那份名单。
 */
package com.branchbase.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.DefaultFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 本 App 用到的全部 Material 图标（几何取自 AndroidX 1.7.8，见文件头）。
 *
 * 只放**实际被引用**的图标；加图标 = 重新跑生成脚本，并同步
 * `BranchbaseIconsInventoryTest` 的冻结名单。
 */
object BranchbaseIcons {
    object Filled {
        val AccountTree: ImageVector by lazy {
            materialIcon(name = "Filled.AccountTree") {
                materialPath {
                    moveTo(22.0f, 11.0f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(-7.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(9.0f)
                    verticalLineTo(3.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(10.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineToRelative(-8.0f)
                    horizontalLineToRelative(-7.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    close()
                }
            }
        }
        val Add: ImageVector by lazy {
            materialIcon(name = "Filled.Add") {
                materialPath {
                    moveTo(19.0f, 13.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val Adjust: ImageVector by lazy {
            materialIcon(name = "Filled.Adjust") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.49f, 2.0f, 2.0f, 6.49f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.49f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.49f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.51f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
                    close()
                    moveTo(15.0f, 12.0f)
                    curveToRelative(0.0f, 1.66f, -1.34f, 3.0f, -3.0f, 3.0f)
                    reflectiveCurveToRelative(-3.0f, -1.34f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(1.34f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.34f, 3.0f, 3.0f)
                    close()
                }
            }
        }
        val Android: ImageVector by lazy {
            materialIcon(name = "Filled.Android") {
                materialPath {
                    moveTo(17.6f, 9.48f)
                    lineToRelative(1.84f, -3.18f)
                    curveToRelative(0.16f, -0.31f, 0.04f, -0.69f, -0.26f, -0.85f)
                    curveToRelative(-0.29f, -0.15f, -0.65f, -0.06f, -0.83f, 0.22f)
                    lineToRelative(-1.88f, 3.24f)
                    curveToRelative(-2.86f, -1.21f, -6.08f, -1.21f, -8.94f, 0.0f)
                    lineTo(5.65f, 5.67f)
                    curveToRelative(-0.19f, -0.29f, -0.58f, -0.38f, -0.87f, -0.2f)
                    curveTo(4.5f, 5.65f, 4.41f, 6.01f, 4.56f, 6.3f)
                    lineTo(6.4f, 9.48f)
                    curveTo(3.3f, 11.25f, 1.28f, 14.44f, 1.0f, 18.0f)
                    horizontalLineToRelative(22.0f)
                    curveTo(22.72f, 14.44f, 20.7f, 11.25f, 17.6f, 9.48f)
                    close()
                    moveTo(7.0f, 15.25f)
                    curveToRelative(-0.69f, 0.0f, -1.25f, -0.56f, -1.25f, -1.25f)
                    curveToRelative(0.0f, -0.69f, 0.56f, -1.25f, 1.25f, -1.25f)
                    reflectiveCurveTo(8.25f, 13.31f, 8.25f, 14.0f)
                    curveTo(8.25f, 14.69f, 7.69f, 15.25f, 7.0f, 15.25f)
                    close()
                    moveTo(17.0f, 15.25f)
                    curveToRelative(-0.69f, 0.0f, -1.25f, -0.56f, -1.25f, -1.25f)
                    curveToRelative(0.0f, -0.69f, 0.56f, -1.25f, 1.25f, -1.25f)
                    reflectiveCurveToRelative(1.25f, 0.56f, 1.25f, 1.25f)
                    curveTo(18.25f, 14.69f, 17.69f, 15.25f, 17.0f, 15.25f)
                    close()
                }
            }
        }
        val Archive: ImageVector by lazy {
            materialIcon(name = "Filled.Archive") {
                materialPath {
                    moveTo(20.54f, 5.23f)
                    lineToRelative(-1.39f, -1.68f)
                    curveTo(18.88f, 3.21f, 18.47f, 3.0f, 18.0f, 3.0f)
                    horizontalLineTo(6.0f)
                    curveToRelative(-0.47f, 0.0f, -0.88f, 0.21f, -1.16f, 0.55f)
                    lineTo(3.46f, 5.23f)
                    curveTo(3.17f, 5.57f, 3.0f, 6.02f, 3.0f, 6.5f)
                    verticalLineTo(19.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(6.5f)
                    curveToRelative(0.0f, -0.48f, -0.17f, -0.93f, -0.46f, -1.27f)
                    close()
                    moveTo(12.0f, 17.5f)
                    lineTo(6.5f, 12.0f)
                    horizontalLineTo(10.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.5f)
                    lineTo(12.0f, 17.5f)
                    close()
                    moveTo(5.12f, 5.0f)
                    lineToRelative(0.81f, -1.0f)
                    horizontalLineToRelative(12.0f)
                    lineToRelative(0.94f, 1.0f)
                    horizontalLineTo(5.12f)
                    close()
                }
            }
        }
        val ArrowDownward: ImageVector by lazy {
            materialIcon(name = "Filled.ArrowDownward") {
                materialPath {
                    moveTo(20.0f, 12.0f)
                    lineToRelative(-1.41f, -1.41f)
                    lineTo(13.0f, 16.17f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(12.17f)
                    lineToRelative(-5.58f, -5.59f)
                    lineTo(4.0f, 12.0f)
                    lineToRelative(8.0f, 8.0f)
                    lineToRelative(8.0f, -8.0f)
                    close()
                }
            }
        }
        val ArrowUpward: ImageVector by lazy {
            materialIcon(name = "Filled.ArrowUpward") {
                materialPath {
                    moveTo(4.0f, 12.0f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(11.0f, 7.83f)
                    verticalLineTo(20.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(5.58f, 5.59f)
                    lineTo(20.0f, 12.0f)
                    lineToRelative(-8.0f, -8.0f)
                    lineToRelative(-8.0f, 8.0f)
                    close()
                }
            }
        }
        val Article: ImageVector by lazy {
            materialIcon(name = "Filled.Article") {
                materialPath {
                    moveTo(19.0f, 3.0f)
                    lineTo(5.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(14.0f, 17.0f)
                    lineTo(7.0f, 17.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 13.0f)
                    lineTo(7.0f, 13.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 9.0f)
                    lineTo(7.0f, 9.0f)
                    lineTo(7.0f, 7.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val AutoAwesome: ImageVector by lazy {
            materialIcon(name = "Filled.AutoAwesome") {
                materialPath {
                    moveTo(19.0f, 9.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 5.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 1.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 5.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 9.0f)
                    close()
                    moveTo(11.5f, 9.5f)
                    lineTo(9.0f, 4.0f)
                    lineTo(6.5f, 9.5f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(5.5f, 2.5f)
                    lineTo(9.0f, 20.0f)
                    lineToRelative(2.5f, -5.5f)
                    lineTo(17.0f, 12.0f)
                    lineToRelative(-5.5f, -2.5f)
                    close()
                    moveTo(19.0f, 15.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 19.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 23.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 19.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 15.0f)
                    close()
                }
            }
        }
        val Book: ImageVector by lazy {
            materialIcon(name = "Filled.Book") {
                materialPath {
                    moveTo(18.0f, 2.0f)
                    horizontalLineTo(6.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(16.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(6.0f, 4.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(8.0f)
                    lineToRelative(-2.5f, -1.5f)
                    lineTo(6.0f, 12.0f)
                    verticalLineTo(4.0f)
                    close()
                }
            }
        }
        val Bookmark: ImageVector by lazy {
            materialIcon(name = "Filled.Bookmark") {
                materialPath {
                    moveTo(17.0f, 3.0f)
                    horizontalLineTo(7.0f)
                    curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                    lineTo(5.0f, 21.0f)
                    lineToRelative(7.0f, -3.0f)
                    lineToRelative(7.0f, 3.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }
        }
        val BrightnessAuto: ImageVector by lazy {
            materialIcon(name = "Filled.BrightnessAuto") {
                materialPath {
                    moveTo(10.85f, 12.65f)
                    horizontalLineToRelative(2.3f)
                    lineTo(12.0f, 9.0f)
                    lineToRelative(-1.15f, 3.65f)
                    close()
                    moveTo(20.0f, 8.69f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(-4.69f)
                    lineTo(12.0f, 0.69f)
                    lineTo(8.69f, 4.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(4.69f)
                    lineTo(0.69f, 12.0f)
                    lineTo(4.0f, 15.31f)
                    verticalLineTo(20.0f)
                    horizontalLineToRelative(4.69f)
                    lineTo(12.0f, 23.31f)
                    lineTo(15.31f, 20.0f)
                    horizontalLineTo(20.0f)
                    verticalLineToRelative(-4.69f)
                    lineTo(23.31f, 12.0f)
                    lineTo(20.0f, 8.69f)
                    close()
                    moveTo(14.3f, 16.0f)
                    lineToRelative(-0.7f, -2.0f)
                    horizontalLineToRelative(-3.2f)
                    lineToRelative(-0.7f, 2.0f)
                    horizontalLineTo(7.8f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    lineToRelative(3.2f, 9.0f)
                    horizontalLineToRelative(-1.9f)
                    close()
                }
            }
        }
        val BugReport: ImageVector by lazy {
            materialIcon(name = "Filled.BugReport") {
                materialPath {
                    moveTo(20.0f, 8.0f)
                    horizontalLineToRelative(-2.81f)
                    curveToRelative(-0.45f, -0.78f, -1.07f, -1.45f, -1.82f, -1.96f)
                    lineTo(17.0f, 4.41f)
                    lineTo(15.59f, 3.0f)
                    lineToRelative(-2.17f, 2.17f)
                    curveTo(12.96f, 5.06f, 12.49f, 5.0f, 12.0f, 5.0f)
                    curveToRelative(-0.49f, 0.0f, -0.96f, 0.06f, -1.41f, 0.17f)
                    lineTo(8.41f, 3.0f)
                    lineTo(7.0f, 4.41f)
                    lineToRelative(1.62f, 1.63f)
                    curveTo(7.88f, 6.55f, 7.26f, 7.22f, 6.81f, 8.0f)
                    lineTo(4.0f, 8.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.09f)
                    curveToRelative(-0.05f, 0.33f, -0.09f, 0.66f, -0.09f, 1.0f)
                    verticalLineToRelative(1.0f)
                    lineTo(4.0f, 12.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(1.0f)
                    curveToRelative(0.0f, 0.34f, 0.04f, 0.67f, 0.09f, 1.0f)
                    lineTo(4.0f, 16.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.81f)
                    curveToRelative(1.04f, 1.79f, 2.97f, 3.0f, 5.19f, 3.0f)
                    reflectiveCurveToRelative(4.15f, -1.21f, 5.19f, -3.0f)
                    lineTo(20.0f, 18.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.09f)
                    curveToRelative(0.05f, -0.33f, 0.09f, -0.66f, 0.09f, -1.0f)
                    verticalLineToRelative(-1.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-1.0f)
                    curveToRelative(0.0f, -0.34f, -0.04f, -0.67f, -0.09f, -1.0f)
                    lineTo(20.0f, 10.0f)
                    lineTo(20.0f, 8.0f)
                    close()
                    moveTo(14.0f, 16.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(14.0f, 12.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val CallSplit: ImageVector by lazy {
            materialIcon(name = "Filled.CallSplit") {
                materialPath {
                    moveTo(14.0f, 4.0f)
                    lineToRelative(2.29f, 2.29f)
                    lineToRelative(-2.88f, 2.88f)
                    lineToRelative(1.42f, 1.42f)
                    lineToRelative(2.88f, -2.88f)
                    lineTo(20.0f, 10.0f)
                    lineTo(20.0f, 4.0f)
                    close()
                    moveTo(10.0f, 4.0f)
                    lineTo(4.0f, 4.0f)
                    verticalLineToRelative(6.0f)
                    lineToRelative(2.29f, -2.29f)
                    lineToRelative(4.71f, 4.7f)
                    lineTo(11.0f, 20.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-8.41f)
                    lineToRelative(-5.29f, -5.3f)
                    close()
                }
            }
        }
        val Check: ImageVector by lazy {
            materialIcon(name = "Filled.Check") {
                materialPath {
                    moveTo(9.0f, 16.17f)
                    lineTo(4.83f, 12.0f)
                    lineToRelative(-1.42f, 1.41f)
                    lineTo(9.0f, 19.0f)
                    lineTo(21.0f, 7.0f)
                    lineToRelative(-1.41f, -1.41f)
                    close()
                }
            }
        }
        val CheckCircle: ImageVector by lazy {
            materialIcon(name = "Filled.CheckCircle") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(10.0f, 17.0f)
                    lineToRelative(-5.0f, -5.0f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(10.0f, 14.17f)
                    lineToRelative(7.59f, -7.59f)
                    lineTo(19.0f, 8.0f)
                    lineToRelative(-9.0f, 9.0f)
                    close()
                }
            }
        }
        val Checklist: ImageVector by lazy {
            materialIcon(name = "Filled.Checklist") {
                materialPath {
                    moveTo(22.0f, 7.0f)
                    horizontalLineToRelative(-9.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(9.0f)
                    verticalLineTo(7.0f)
                    close()
                    moveTo(22.0f, 15.0f)
                    horizontalLineToRelative(-9.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(9.0f)
                    verticalLineTo(15.0f)
                    close()
                    moveTo(5.54f, 11.0f)
                    lineTo(2.0f, 7.46f)
                    lineToRelative(1.41f, -1.41f)
                    lineToRelative(2.12f, 2.12f)
                    lineToRelative(4.24f, -4.24f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(5.54f, 11.0f)
                    close()
                    moveTo(5.54f, 19.0f)
                    lineTo(2.0f, 15.46f)
                    lineToRelative(1.41f, -1.41f)
                    lineToRelative(2.12f, 2.12f)
                    lineToRelative(4.24f, -4.24f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(5.54f, 19.0f)
                    close()
                }
            }
        }
        val ChevronRight: ImageVector by lazy {
            materialIcon(name = "Filled.ChevronRight") {
                materialPath {
                    moveTo(10.0f, 6.0f)
                    lineTo(8.59f, 7.41f)
                    lineTo(13.17f, 12.0f)
                    lineToRelative(-4.58f, 4.59f)
                    lineTo(10.0f, 18.0f)
                    lineToRelative(6.0f, -6.0f)
                    close()
                }
            }
        }
        val Circle: ImageVector by lazy {
            materialIcon(name = "Filled.Circle") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.47f, 2.0f, 2.0f, 6.47f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.47f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.53f, 2.0f, 12.0f, 2.0f)
                    close()
                }
            }
        }
        val Clear: ImageVector by lazy {
            materialIcon(name = "Filled.Clear") {
                materialPath {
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
                }
            }
        }
        val Close: ImageVector by lazy {
            materialIcon(name = "Filled.Close") {
                materialPath {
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
                }
            }
        }
        val CloudDone: ImageVector by lazy {
            materialIcon(name = "Filled.CloudDone") {
                materialPath {
                    moveTo(19.35f, 10.04f)
                    curveTo(18.67f, 6.59f, 15.64f, 4.0f, 12.0f, 4.0f)
                    curveTo(9.11f, 4.0f, 6.6f, 5.64f, 5.35f, 8.04f)
                    curveTo(2.34f, 8.36f, 0.0f, 10.91f, 0.0f, 14.0f)
                    curveToRelative(0.0f, 3.31f, 2.69f, 6.0f, 6.0f, 6.0f)
                    horizontalLineToRelative(13.0f)
                    curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    curveToRelative(0.0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                    close()
                    moveTo(10.0f, 17.0f)
                    lineToRelative(-3.5f, -3.5f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(10.0f, 14.17f)
                    lineTo(15.18f, 9.0f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(10.0f, 17.0f)
                    close()
                }
            }
        }
        val Code: ImageVector by lazy {
            materialIcon(name = "Filled.Code") {
                materialPath {
                    moveTo(9.4f, 16.6f)
                    lineTo(4.8f, 12.0f)
                    lineToRelative(4.6f, -4.6f)
                    lineTo(8.0f, 6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(1.4f, -1.4f)
                    close()
                    moveTo(14.6f, 16.6f)
                    lineToRelative(4.6f, -4.6f)
                    lineToRelative(-4.6f, -4.6f)
                    lineTo(16.0f, 6.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(-1.4f, -1.4f)
                    close()
                }
            }
        }
        val Commit: ImageVector by lazy {
            materialIcon(name = "Filled.Commit") {
                materialPath {
                    moveTo(16.9f, 11.0f)
                    lineTo(16.9f, 11.0f)
                    curveToRelative(-0.46f, -2.28f, -2.48f, -4.0f, -4.9f, -4.0f)
                    reflectiveCurveToRelative(-4.44f, 1.72f, -4.9f, 4.0f)
                    horizontalLineToRelative(0.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(5.1f)
                    horizontalLineToRelative(0.0f)
                    curveToRelative(0.46f, 2.28f, 2.48f, 4.0f, 4.9f, 4.0f)
                    reflectiveCurveToRelative(4.44f, -1.72f, 4.9f, -4.0f)
                    horizontalLineToRelative(0.0f)
                    horizontalLineTo(22.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(16.9f)
                    close()
                    moveTo(12.0f, 15.0f)
                    curveToRelative(-1.66f, 0.0f, -3.0f, -1.34f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(1.34f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.34f, 3.0f, 3.0f)
                    reflectiveCurveTo(13.66f, 15.0f, 12.0f, 15.0f)
                    close()
                }
            }
        }
        val CompareArrows: ImageVector by lazy {
            materialIcon(name = "Filled.CompareArrows") {
                materialPath {
                    moveTo(9.01f, 14.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(7.01f)
                    verticalLineToRelative(3.0f)
                    lineTo(13.0f, 15.0f)
                    lineToRelative(-3.99f, -4.0f)
                    verticalLineTo(14.0f)
                    close()
                    moveTo(14.99f, 13.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(22.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(-7.01f)
                    verticalLineTo(5.0f)
                    lineTo(11.0f, 9.0f)
                    lineTo(14.99f, 13.0f)
                    close()
                }
            }
        }
        val ConfirmationNumber: ImageVector by lazy {
            materialIcon(name = "Filled.ConfirmationNumber") {
                materialPath {
                    moveTo(22.0f, 10.0f)
                    verticalLineTo(6.0f)
                    curveToRelative(0.0f, -1.11f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 4.0f, 2.01f, 4.89f, 2.01f, 6.0f)
                    verticalLineToRelative(4.0f)
                    curveTo(3.11f, 10.0f, 4.0f, 10.9f, 4.0f, 12.0f)
                    reflectiveCurveToRelative(-0.89f, 2.0f, -2.0f, 2.0f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-4.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveTo(20.9f, 10.0f, 22.0f, 10.0f)
                    close()
                    moveTo(13.0f, 17.5f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(17.5f)
                    close()
                    moveTo(13.0f, 13.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(13.0f)
                    close()
                    moveTo(13.0f, 8.5f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(8.5f)
                    close()
                }
            }
        }
        val ContentCopy: ImageVector by lazy {
            materialIcon(name = "Filled.ContentCopy") {
                materialPath {
                    moveTo(16.0f, 1.0f)
                    lineTo(4.0f, 1.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(4.0f, 3.0f)
                    horizontalLineToRelative(12.0f)
                    lineTo(16.0f, 1.0f)
                    close()
                    moveTo(19.0f, 5.0f)
                    lineTo(8.0f, 5.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(11.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(19.0f, 21.0f)
                    lineTo(8.0f, 21.0f)
                    lineTo(8.0f, 7.0f)
                    horizontalLineToRelative(11.0f)
                    verticalLineToRelative(14.0f)
                    close()
                }
            }
        }
        val ContentPaste: ImageVector by lazy {
            materialIcon(name = "Filled.ContentPaste") {
                materialPath {
                    moveTo(19.0f, 2.0f)
                    horizontalLineToRelative(-4.18f)
                    curveTo(14.4f, 0.84f, 13.3f, 0.0f, 12.0f, 0.0f)
                    curveToRelative(-1.3f, 0.0f, -2.4f, 0.84f, -2.82f, 2.0f)
                    lineTo(5.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(16.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(-0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1.0f, -1.0f)
                    close()
                    moveTo(19.0f, 20.0f)
                    lineTo(5.0f, 20.0f)
                    lineTo(5.0f, 4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(10.0f)
                    lineTo(17.0f, 4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(16.0f)
                    close()
                }
            }
        }
        val DarkMode: ImageVector by lazy {
            materialIcon(name = "Filled.DarkMode") {
                materialPath {
                    moveTo(12.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
                    reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                    curveToRelative(0.0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
                    curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f)
                    curveToRelative(-2.98f, 0.0f, -5.4f, -2.42f, -5.4f, -5.4f)
                    curveToRelative(0.0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f)
                    curveTo(12.92f, 3.04f, 12.46f, 3.0f, 12.0f, 3.0f)
                    lineTo(12.0f, 3.0f)
                    close()
                }
            }
        }
        val Dashboard: ImageVector by lazy {
            materialIcon(name = "Filled.Dashboard") {
                materialPath {
                    moveTo(3.0f, 13.0f)
                    horizontalLineToRelative(8.0f)
                    lineTo(11.0f, 3.0f)
                    lineTo(3.0f, 3.0f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(3.0f, 21.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-6.0f)
                    lineTo(3.0f, 15.0f)
                    verticalLineToRelative(6.0f)
                    close()
                    moveTo(13.0f, 21.0f)
                    horizontalLineToRelative(8.0f)
                    lineTo(21.0f, 11.0f)
                    horizontalLineToRelative(-8.0f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(13.0f, 3.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(8.0f)
                    lineTo(21.0f, 3.0f)
                    horizontalLineToRelative(-8.0f)
                    close()
                }
            }
        }
        val DataObject: ImageVector by lazy {
            materialIcon(name = "Filled.DataObject") {
                materialPath {
                    moveTo(4.0f, 7.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(1.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 1.65f, 1.35f, 3.0f, 3.0f, 3.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(7.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -1.3f, -0.84f, -2.42f, -2.0f, -2.83f)
                    verticalLineToRelative(-0.34f)
                    curveTo(5.16f, 11.42f, 6.0f, 10.3f, 6.0f, 9.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineTo(4.0f)
                    horizontalLineTo(7.0f)
                    curveTo(5.35f, 4.0f, 4.0f, 5.35f, 4.0f, 7.0f)
                    close()
                }
                materialPath {
                    moveTo(21.0f, 10.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0.0f, -1.65f, -1.35f, -3.0f, -3.0f, -3.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 1.3f, 0.84f, 2.42f, 2.0f, 2.83f)
                    verticalLineToRelative(0.34f)
                    curveToRelative(-1.16f, 0.41f, -2.0f, 1.52f, -2.0f, 2.83f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.0f)
                    curveToRelative(1.65f, 0.0f, 3.0f, -1.35f, 3.0f, -3.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    horizontalLineToRelative(1.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineTo(21.0f)
                    close()
                }
            }
        }
        val Delete: ImageVector by lazy {
            materialIcon(name = "Filled.Delete") {
                materialPath {
                    moveTo(6.0f, 19.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(7.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(12.0f)
                    close()
                    moveTo(19.0f, 4.0f)
                    horizontalLineToRelative(-3.5f)
                    lineToRelative(-1.0f, -1.0f)
                    horizontalLineToRelative(-5.0f)
                    lineToRelative(-1.0f, 1.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineTo(4.0f)
                    close()
                }
            }
        }
        val Description: ImageVector by lazy {
            materialIcon(name = "Filled.Description") {
                materialPath {
                    moveTo(14.0f, 2.0f)
                    lineTo(6.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                    lineTo(4.0f, 20.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
                    lineTo(18.0f, 22.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(20.0f, 8.0f)
                    lineToRelative(-6.0f, -6.0f)
                    close()
                    moveTo(16.0f, 18.0f)
                    lineTo(8.0f, 18.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(16.0f, 14.0f)
                    lineTo(8.0f, 14.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(13.0f, 9.0f)
                    lineTo(13.0f, 3.5f)
                    lineTo(18.5f, 9.0f)
                    lineTo(13.0f, 9.0f)
                    close()
                }
            }
        }
        val Deselect: ImageVector by lazy {
            materialIcon(name = "Filled.Deselect") {
                materialPath {
                    moveTo(3.0f, 13.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(3.0f)
                    verticalLineTo(13.0f)
                    close()
                    moveTo(7.0f, 21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(7.0f)
                    verticalLineTo(21.0f)
                    close()
                    moveTo(13.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(3.0f)
                    close()
                    moveTo(19.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    curveTo(21.0f, 3.9f, 20.1f, 3.0f, 19.0f, 3.0f)
                    close()
                    moveTo(5.0f, 21.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(3.0f)
                    curveTo(3.0f, 20.1f, 3.9f, 21.0f, 5.0f, 21.0f)
                    close()
                    moveTo(3.0f, 17.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(3.0f)
                    verticalLineTo(17.0f)
                    close()
                    moveTo(11.0f, 21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(21.0f)
                    close()
                    moveTo(19.0f, 13.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(13.0f)
                    close()
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(9.0f)
                    close()
                    moveTo(15.0f, 5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(5.0f)
                    close()
                    moveTo(7.83f, 5.0f)
                    lineTo(7.0f, 4.17f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(7.83f)
                    close()
                    moveTo(19.83f, 17.0f)
                    lineTo(19.0f, 16.17f)
                    verticalLineTo(15.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(19.83f)
                    close()
                    moveTo(21.19f, 21.19f)
                    lineTo(2.81f, 2.81f)
                    lineTo(1.39f, 4.22f)
                    lineTo(4.17f, 7.0f)
                    horizontalLineTo(3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(2.0f, 2.0f)
                    verticalLineTo(17.0f)
                    horizontalLineToRelative(7.17f)
                    lineToRelative(2.0f, 2.0f)
                    horizontalLineTo(15.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-1.17f)
                    lineToRelative(2.78f, 2.78f)
                    lineTo(21.19f, 21.19f)
                    close()
                    moveTo(9.0f, 15.0f)
                    verticalLineToRelative(-3.17f)
                    lineTo(12.17f, 15.0f)
                    horizontalLineTo(9.0f)
                    close()
                    moveTo(15.0f, 12.17f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(-3.17f)
                    lineToRelative(-2.0f, -2.0f)
                    horizontalLineTo(17.0f)
                    verticalLineToRelative(7.17f)
                    lineTo(15.0f, 12.17f)
                    close()
                }
            }
        }
        val Done: ImageVector by lazy {
            materialIcon(name = "Filled.Done") {
                materialPath {
                    moveTo(9.0f, 16.2f)
                    lineTo(4.8f, 12.0f)
                    lineToRelative(-1.4f, 1.4f)
                    lineTo(9.0f, 19.0f)
                    lineTo(21.0f, 7.0f)
                    lineToRelative(-1.4f, -1.4f)
                    lineTo(9.0f, 16.2f)
                    close()
                }
            }
        }
        val DoneAll: ImageVector by lazy {
            materialIcon(name = "Filled.DoneAll") {
                materialPath {
                    moveTo(18.0f, 7.0f)
                    lineToRelative(-1.41f, -1.41f)
                    lineToRelative(-6.34f, 6.34f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(18.0f, 7.0f)
                    close()
                    moveTo(22.24f, 5.59f)
                    lineTo(11.66f, 16.17f)
                    lineTo(7.48f, 12.0f)
                    lineToRelative(-1.41f, 1.41f)
                    lineTo(11.66f, 19.0f)
                    lineToRelative(12.0f, -12.0f)
                    lineToRelative(-1.42f, -1.41f)
                    close()
                    moveTo(0.41f, 13.41f)
                    lineTo(6.0f, 19.0f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(1.83f, 12.0f)
                    lineTo(0.41f, 13.41f)
                    close()
                }
            }
        }
        val Download: ImageVector by lazy {
            materialIcon(name = "Filled.Download") {
                materialPath {
                    moveTo(5.0f, 20.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(20.0f)
                    close()
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineTo(3.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineTo(5.0f)
                    lineToRelative(7.0f, 7.0f)
                    lineTo(19.0f, 9.0f)
                    close()
                }
            }
        }
        val Edit: ImageVector by lazy {
            materialIcon(name = "Filled.Edit") {
                materialPath {
                    moveTo(3.0f, 17.25f)
                    verticalLineTo(21.0f)
                    horizontalLineToRelative(3.75f)
                    lineTo(17.81f, 9.94f)
                    lineToRelative(-3.75f, -3.75f)
                    lineTo(3.0f, 17.25f)
                    close()
                    moveTo(20.71f, 7.04f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0.0f, -1.41f)
                    lineToRelative(-2.34f, -2.34f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-1.83f, 1.83f)
                    lineToRelative(3.75f, 3.75f)
                    lineToRelative(1.83f, -1.83f)
                    close()
                }
            }
        }
        val ErrorOutline: ImageVector by lazy {
            materialIcon(name = "Filled.ErrorOutline") {
                materialPath {
                    moveTo(11.0f, 15.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-2.0f)
                    close()
                    moveTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(-2.0f)
                    close()
                    moveTo(11.99f, 2.0f)
                    curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                    curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
                    close()
                }
            }
        }
        val ExpandMore: ImageVector by lazy {
            materialIcon(name = "Filled.ExpandMore") {
                materialPath {
                    moveTo(16.59f, 8.59f)
                    lineTo(12.0f, 13.17f)
                    lineTo(7.41f, 8.59f)
                    lineTo(6.0f, 10.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(6.0f, -6.0f)
                    close()
                }
            }
        }
        val FilterList: ImageVector by lazy {
            materialIcon(name = "Filled.FilterList") {
                materialPath {
                    moveTo(10.0f, 18.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(3.0f, 6.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(18.0f)
                    lineTo(21.0f, 6.0f)
                    lineTo(3.0f, 6.0f)
                    close()
                    moveTo(6.0f, 13.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(6.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val Fingerprint: ImageVector by lazy {
            materialIcon(name = "Filled.Fingerprint") {
                materialPath {
                    moveTo(17.81f, 4.47f)
                    curveToRelative(-0.08f, 0.0f, -0.16f, -0.02f, -0.23f, -0.06f)
                    curveTo(15.66f, 3.42f, 14.0f, 3.0f, 12.01f, 3.0f)
                    curveToRelative(-1.98f, 0.0f, -3.86f, 0.47f, -5.57f, 1.41f)
                    curveToRelative(-0.24f, 0.13f, -0.54f, 0.04f, -0.68f, -0.2f)
                    curveToRelative(-0.13f, -0.24f, -0.04f, -0.55f, 0.2f, -0.68f)
                    curveTo(7.82f, 2.52f, 9.86f, 2.0f, 12.01f, 2.0f)
                    curveToRelative(2.13f, 0.0f, 3.99f, 0.47f, 6.03f, 1.52f)
                    curveToRelative(0.25f, 0.13f, 0.34f, 0.43f, 0.21f, 0.67f)
                    curveToRelative(-0.09f, 0.18f, -0.26f, 0.28f, -0.44f, 0.28f)
                    close()
                    moveTo(3.5f, 9.72f)
                    curveToRelative(-0.1f, 0.0f, -0.2f, -0.03f, -0.29f, -0.09f)
                    curveToRelative(-0.23f, -0.16f, -0.28f, -0.47f, -0.12f, -0.7f)
                    curveToRelative(0.99f, -1.4f, 2.25f, -2.5f, 3.75f, -3.27f)
                    curveTo(9.98f, 4.04f, 14.0f, 4.03f, 17.15f, 5.65f)
                    curveToRelative(1.5f, 0.77f, 2.76f, 1.86f, 3.75f, 3.25f)
                    curveToRelative(0.16f, 0.22f, 0.11f, 0.54f, -0.12f, 0.7f)
                    curveToRelative(-0.23f, 0.16f, -0.54f, 0.11f, -0.7f, -0.12f)
                    curveToRelative(-0.9f, -1.26f, -2.04f, -2.25f, -3.39f, -2.94f)
                    curveToRelative(-2.87f, -1.47f, -6.54f, -1.47f, -9.4f, 0.01f)
                    curveToRelative(-1.36f, 0.7f, -2.5f, 1.7f, -3.4f, 2.96f)
                    curveToRelative(-0.08f, 0.14f, -0.23f, 0.21f, -0.39f, 0.21f)
                    close()
                    moveTo(9.75f, 21.79f)
                    curveToRelative(-0.13f, 0.0f, -0.26f, -0.05f, -0.35f, -0.15f)
                    curveToRelative(-0.87f, -0.87f, -1.34f, -1.43f, -2.01f, -2.64f)
                    curveToRelative(-0.69f, -1.23f, -1.05f, -2.73f, -1.05f, -4.34f)
                    curveToRelative(0.0f, -2.97f, 2.54f, -5.39f, 5.66f, -5.39f)
                    reflectiveCurveToRelative(5.66f, 2.42f, 5.66f, 5.39f)
                    curveToRelative(0.0f, 0.28f, -0.22f, 0.5f, -0.5f, 0.5f)
                    reflectiveCurveToRelative(-0.5f, -0.22f, -0.5f, -0.5f)
                    curveToRelative(0.0f, -2.42f, -2.09f, -4.39f, -4.66f, -4.39f)
                    curveToRelative(-2.57f, 0.0f, -4.66f, 1.97f, -4.66f, 4.39f)
                    curveToRelative(0.0f, 1.44f, 0.32f, 2.77f, 0.93f, 3.85f)
                    curveToRelative(0.64f, 1.15f, 1.08f, 1.64f, 1.85f, 2.42f)
                    curveToRelative(0.19f, 0.2f, 0.19f, 0.51f, 0.0f, 0.71f)
                    curveToRelative(-0.11f, 0.1f, -0.24f, 0.15f, -0.37f, 0.15f)
                    close()
                    moveTo(16.92f, 19.94f)
                    curveToRelative(-1.19f, 0.0f, -2.24f, -0.3f, -3.1f, -0.89f)
                    curveToRelative(-1.49f, -1.01f, -2.38f, -2.65f, -2.38f, -4.39f)
                    curveToRelative(0.0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
                    reflectiveCurveToRelative(0.5f, 0.22f, 0.5f, 0.5f)
                    curveToRelative(0.0f, 1.41f, 0.72f, 2.74f, 1.94f, 3.56f)
                    curveToRelative(0.71f, 0.48f, 1.54f, 0.71f, 2.54f, 0.71f)
                    curveToRelative(0.24f, 0.0f, 0.64f, -0.03f, 1.04f, -0.1f)
                    curveToRelative(0.27f, -0.05f, 0.53f, 0.13f, 0.58f, 0.41f)
                    curveToRelative(0.05f, 0.27f, -0.13f, 0.53f, -0.41f, 0.58f)
                    curveToRelative(-0.57f, 0.11f, -1.07f, 0.12f, -1.21f, 0.12f)
                    close()
                    moveTo(14.91f, 22.0f)
                    curveToRelative(-0.04f, 0.0f, -0.09f, -0.01f, -0.13f, -0.02f)
                    curveToRelative(-1.59f, -0.44f, -2.63f, -1.03f, -3.72f, -2.1f)
                    curveToRelative(-1.4f, -1.39f, -2.17f, -3.24f, -2.17f, -5.22f)
                    curveToRelative(0.0f, -1.62f, 1.38f, -2.94f, 3.08f, -2.94f)
                    curveToRelative(1.7f, 0.0f, 3.08f, 1.32f, 3.08f, 2.94f)
                    curveToRelative(0.0f, 1.07f, 0.93f, 1.94f, 2.08f, 1.94f)
                    reflectiveCurveToRelative(2.08f, -0.87f, 2.08f, -1.94f)
                    curveToRelative(0.0f, -3.77f, -3.25f, -6.83f, -7.25f, -6.83f)
                    curveToRelative(-2.84f, 0.0f, -5.44f, 1.58f, -6.61f, 4.03f)
                    curveToRelative(-0.39f, 0.81f, -0.59f, 1.76f, -0.59f, 2.8f)
                    curveToRelative(0.0f, 0.78f, 0.07f, 2.01f, 0.67f, 3.61f)
                    curveToRelative(0.1f, 0.26f, -0.03f, 0.55f, -0.29f, 0.64f)
                    curveToRelative(-0.26f, 0.1f, -0.55f, -0.04f, -0.64f, -0.29f)
                    curveToRelative(-0.49f, -1.31f, -0.73f, -2.61f, -0.73f, -3.96f)
                    curveToRelative(0.0f, -1.2f, 0.23f, -2.29f, 0.68f, -3.24f)
                    curveToRelative(1.33f, -2.79f, 4.28f, -4.6f, 7.51f, -4.6f)
                    curveToRelative(4.55f, 0.0f, 8.25f, 3.51f, 8.25f, 7.83f)
                    curveToRelative(0.0f, 1.62f, -1.38f, 2.94f, -3.08f, 2.94f)
                    reflectiveCurveToRelative(-3.08f, -1.32f, -3.08f, -2.94f)
                    curveToRelative(0.0f, -1.07f, -0.93f, -1.94f, -2.08f, -1.94f)
                    reflectiveCurveToRelative(-2.08f, 0.87f, -2.08f, 1.94f)
                    curveToRelative(0.0f, 1.71f, 0.66f, 3.31f, 1.87f, 4.51f)
                    curveToRelative(0.95f, 0.94f, 1.86f, 1.46f, 3.27f, 1.85f)
                    curveToRelative(0.27f, 0.07f, 0.42f, 0.35f, 0.35f, 0.61f)
                    curveToRelative(-0.05f, 0.23f, -0.26f, 0.38f, -0.47f, 0.38f)
                    close()
                }
            }
        }
        val Folder: ImageVector by lazy {
            materialIcon(name = "Filled.Folder") {
                materialPath {
                    moveTo(10.0f, 4.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                    lineTo(2.0f, 18.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(8.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-8.0f)
                    lineToRelative(-2.0f, -2.0f)
                    close()
                }
            }
        }
        val Groups: ImageVector by lazy {
            materialIcon(name = "Filled.Groups") {
                materialPath {
                    moveTo(12.0f, 12.75f)
                    curveToRelative(1.63f, 0.0f, 3.07f, 0.39f, 4.24f, 0.9f)
                    curveToRelative(1.08f, 0.48f, 1.76f, 1.56f, 1.76f, 2.73f)
                    lineTo(18.0f, 18.0f)
                    horizontalLineTo(6.0f)
                    lineToRelative(0.0f, -1.61f)
                    curveToRelative(0.0f, -1.18f, 0.68f, -2.26f, 1.76f, -2.73f)
                    curveTo(8.93f, 13.14f, 10.37f, 12.75f, 12.0f, 12.75f)
                    close()
                    moveTo(4.0f, 13.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    curveTo(2.0f, 12.1f, 2.9f, 13.0f, 4.0f, 13.0f)
                    close()
                    moveTo(5.13f, 14.1f)
                    curveTo(4.76f, 14.04f, 4.39f, 14.0f, 4.0f, 14.0f)
                    curveToRelative(-0.99f, 0.0f, -1.93f, 0.21f, -2.78f, 0.58f)
                    curveTo(0.48f, 14.9f, 0.0f, 15.62f, 0.0f, 16.43f)
                    verticalLineTo(18.0f)
                    lineToRelative(4.5f, 0.0f)
                    verticalLineToRelative(-1.61f)
                    curveTo(4.5f, 15.56f, 4.73f, 14.78f, 5.13f, 14.1f)
                    close()
                    moveTo(20.0f, 13.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    curveTo(18.0f, 12.1f, 18.9f, 13.0f, 20.0f, 13.0f)
                    close()
                    moveTo(24.0f, 16.43f)
                    curveToRelative(0.0f, -0.81f, -0.48f, -1.53f, -1.22f, -1.85f)
                    curveTo(21.93f, 14.21f, 20.99f, 14.0f, 20.0f, 14.0f)
                    curveToRelative(-0.39f, 0.0f, -0.76f, 0.04f, -1.13f, 0.1f)
                    curveToRelative(0.4f, 0.68f, 0.63f, 1.46f, 0.63f, 2.29f)
                    verticalLineTo(18.0f)
                    lineToRelative(4.5f, 0.0f)
                    verticalLineTo(16.43f)
                    close()
                    moveTo(12.0f, 6.0f)
                    curveToRelative(1.66f, 0.0f, 3.0f, 1.34f, 3.0f, 3.0f)
                    curveToRelative(0.0f, 1.66f, -1.34f, 3.0f, -3.0f, 3.0f)
                    reflectiveCurveToRelative(-3.0f, -1.34f, -3.0f, -3.0f)
                    curveTo(9.0f, 7.34f, 10.34f, 6.0f, 12.0f, 6.0f)
                    close()
                }
            }
        }
        val History: ImageVector by lazy {
            materialIcon(name = "Filled.History") {
                materialPath {
                    moveTo(13.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(3.89f, 3.89f)
                    lineToRelative(0.07f, 0.14f)
                    lineTo(9.0f, 12.0f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 8.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(4.28f, 2.54f)
                    lineToRelative(0.72f, -1.21f)
                    lineToRelative(-3.5f, -2.08f)
                    lineTo(13.5f, 8.0f)
                    lineTo(12.0f, 8.0f)
                    close()
                }
            }
        }
        val Home: ImageVector by lazy {
            materialIcon(name = "Filled.Home") {
                materialPath {
                    moveTo(10.0f, 20.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-8.0f)
                    horizontalLineToRelative(3.0f)
                    lineTo(12.0f, 3.0f)
                    lineTo(2.0f, 12.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(8.0f)
                    close()
                }
            }
        }
        val Info: ImageVector by lazy {
            materialIcon(name = "Filled.Info") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(13.0f, 17.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    close()
                    moveTo(13.0f, 9.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val Key: ImageVector by lazy {
            materialIcon(name = "Filled.Key") {
                materialPath {
                    moveTo(21.0f, 10.0f)
                    horizontalLineToRelative(-8.35f)
                    curveTo(11.83f, 7.67f, 9.61f, 6.0f, 7.0f, 6.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, 2.69f, -6.0f, 6.0f)
                    reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
                    curveToRelative(2.61f, 0.0f, 4.83f, -1.67f, 5.65f, -4.0f)
                    horizontalLineTo(13.0f)
                    lineToRelative(2.0f, 2.0f)
                    lineToRelative(2.0f, -2.0f)
                    lineToRelative(2.0f, 2.0f)
                    lineToRelative(4.0f, -4.04f)
                    lineTo(21.0f, 10.0f)
                    close()
                    moveTo(7.0f, 15.0f)
                    curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f)
                    curveToRelative(0.0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.35f, 3.0f, 3.0f)
                    curveTo(10.0f, 13.65f, 8.65f, 15.0f, 7.0f, 15.0f)
                    close()
                }
            }
        }
        val KeyboardArrowDown: ImageVector by lazy {
            materialIcon(name = "Filled.KeyboardArrowDown") {
                materialPath {
                    moveTo(7.41f, 8.59f)
                    lineTo(12.0f, 13.17f)
                    lineToRelative(4.59f, -4.58f)
                    lineTo(18.0f, 10.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(-6.0f, -6.0f)
                    lineToRelative(1.41f, -1.41f)
                    close()
                }
            }
        }
        val KeyboardArrowRight: ImageVector by lazy {
            materialIcon(name = "Filled.KeyboardArrowRight") {
                materialPath {
                    moveTo(8.59f, 16.59f)
                    lineTo(13.17f, 12.0f)
                    lineTo(8.59f, 7.41f)
                    lineTo(10.0f, 6.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(-1.41f, -1.41f)
                    close()
                }
            }
        }
        val KeyboardArrowUp: ImageVector by lazy {
            materialIcon(name = "Filled.KeyboardArrowUp") {
                materialPath {
                    moveTo(7.41f, 15.41f)
                    lineTo(12.0f, 10.83f)
                    lineToRelative(4.59f, 4.58f)
                    lineTo(18.0f, 14.0f)
                    lineToRelative(-6.0f, -6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    close()
                }
            }
        }
        val Language: ImageVector by lazy {
            materialIcon(name = "Filled.Language") {
                materialPath {
                    moveTo(11.99f, 2.0f)
                    curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                    curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                    close()
                    moveTo(18.92f, 8.0f)
                    horizontalLineToRelative(-2.95f)
                    curveToRelative(-0.32f, -1.25f, -0.78f, -2.45f, -1.38f, -3.56f)
                    curveToRelative(1.84f, 0.63f, 3.37f, 1.91f, 4.33f, 3.56f)
                    close()
                    moveTo(12.0f, 4.04f)
                    curveToRelative(0.83f, 1.2f, 1.48f, 2.53f, 1.91f, 3.96f)
                    horizontalLineToRelative(-3.82f)
                    curveToRelative(0.43f, -1.43f, 1.08f, -2.76f, 1.91f, -3.96f)
                    close()
                    moveTo(4.26f, 14.0f)
                    curveTo(4.1f, 13.36f, 4.0f, 12.69f, 4.0f, 12.0f)
                    reflectiveCurveToRelative(0.1f, -1.36f, 0.26f, -2.0f)
                    horizontalLineToRelative(3.38f)
                    curveToRelative(-0.08f, 0.66f, -0.14f, 1.32f, -0.14f, 2.0f)
                    curveToRelative(0.0f, 0.68f, 0.06f, 1.34f, 0.14f, 2.0f)
                    lineTo(4.26f, 14.0f)
                    close()
                    moveTo(5.08f, 16.0f)
                    horizontalLineToRelative(2.95f)
                    curveToRelative(0.32f, 1.25f, 0.78f, 2.45f, 1.38f, 3.56f)
                    curveToRelative(-1.84f, -0.63f, -3.37f, -1.9f, -4.33f, -3.56f)
                    close()
                    moveTo(8.03f, 8.0f)
                    lineTo(5.08f, 8.0f)
                    curveToRelative(0.96f, -1.66f, 2.49f, -2.93f, 4.33f, -3.56f)
                    curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8.0f)
                    close()
                    moveTo(12.0f, 19.96f)
                    curveToRelative(-0.83f, -1.2f, -1.48f, -2.53f, -1.91f, -3.96f)
                    horizontalLineToRelative(3.82f)
                    curveToRelative(-0.43f, 1.43f, -1.08f, 2.76f, -1.91f, 3.96f)
                    close()
                    moveTo(14.34f, 14.0f)
                    lineTo(9.66f, 14.0f)
                    curveToRelative(-0.09f, -0.66f, -0.16f, -1.32f, -0.16f, -2.0f)
                    curveToRelative(0.0f, -0.68f, 0.07f, -1.35f, 0.16f, -2.0f)
                    horizontalLineToRelative(4.68f)
                    curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2.0f)
                    curveToRelative(0.0f, 0.68f, -0.07f, 1.34f, -0.16f, 2.0f)
                    close()
                    moveTo(14.59f, 19.56f)
                    curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f)
                    horizontalLineToRelative(2.95f)
                    curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f)
                    close()
                    moveTo(16.36f, 14.0f)
                    curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2.0f)
                    curveToRelative(0.0f, -0.68f, -0.06f, -1.34f, -0.14f, -2.0f)
                    horizontalLineToRelative(3.38f)
                    curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2.0f)
                    reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2.0f)
                    horizontalLineToRelative(-3.38f)
                    close()
                }
            }
        }
        val LightMode: ImageVector by lazy {
            materialIcon(name = "Filled.LightMode") {
                materialPath {
                    moveTo(12.0f, 7.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                    reflectiveCurveToRelative(5.0f, -2.24f, 5.0f, -5.0f)
                    reflectiveCurveTo(14.76f, 7.0f, 12.0f, 7.0f)
                    lineTo(12.0f, 7.0f)
                    close()
                    moveTo(2.0f, 13.0f)
                    lineToRelative(2.0f, 0.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineToRelative(-2.0f, 0.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveTo(1.45f, 13.0f, 2.0f, 13.0f)
                    close()
                    moveTo(20.0f, 13.0f)
                    lineToRelative(2.0f, 0.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineToRelative(-2.0f, 0.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveTo(19.45f, 13.0f, 20.0f, 13.0f)
                    close()
                    moveTo(11.0f, 2.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineTo(2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveTo(11.0f, 1.45f, 11.0f, 2.0f)
                    close()
                    moveTo(11.0f, 20.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    curveTo(11.45f, 19.0f, 11.0f, 19.45f, 11.0f, 20.0f)
                    close()
                    moveTo(5.99f, 4.58f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    lineToRelative(1.06f, 1.06f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                    reflectiveCurveToRelative(0.39f, -1.03f, 0.0f, -1.41f)
                    lineTo(5.99f, 4.58f)
                    close()
                    moveTo(18.36f, 16.95f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    lineToRelative(1.06f, 1.06f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    lineTo(18.36f, 16.95f)
                    close()
                    moveTo(19.42f, 5.99f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-1.06f, 1.06f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                    lineTo(19.42f, 5.99f)
                    close()
                    moveTo(7.05f, 18.36f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-1.06f, 1.06f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                    lineTo(7.05f, 18.36f)
                    close()
                }
            }
        }
        val Link: ImageVector by lazy {
            materialIcon(name = "Filled.Link") {
                materialPath {
                    moveTo(3.9f, 12.0f)
                    curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
                    horizontalLineToRelative(4.0f)
                    lineTo(11.0f, 7.0f)
                    lineTo(7.0f, 7.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-1.9f)
                    lineTo(7.0f, 15.1f)
                    curveToRelative(-1.71f, 0.0f, -3.1f, -1.39f, -3.1f, -3.1f)
                    close()
                    moveTo(8.0f, 13.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(8.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 7.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(1.9f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(1.71f, 0.0f, 3.1f, 1.39f, 3.1f, 3.1f)
                    reflectiveCurveToRelative(-1.39f, 3.1f, -3.1f, 3.1f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(13.0f, 17.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
                    close()
                }
            }
        }
        val LocalOffer: ImageVector by lazy {
            materialIcon(name = "Filled.LocalOffer") {
                materialPath {
                    moveTo(21.41f, 11.58f)
                    lineToRelative(-9.0f, -9.0f)
                    curveTo(12.05f, 2.22f, 11.55f, 2.0f, 11.0f, 2.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(7.0f)
                    curveToRelative(0.0f, 0.55f, 0.22f, 1.05f, 0.59f, 1.42f)
                    lineToRelative(9.0f, 9.0f)
                    curveToRelative(0.36f, 0.36f, 0.86f, 0.58f, 1.41f, 0.58f)
                    curveToRelative(0.55f, 0.0f, 1.05f, -0.22f, 1.41f, -0.59f)
                    lineToRelative(7.0f, -7.0f)
                    curveToRelative(0.37f, -0.36f, 0.59f, -0.86f, 0.59f, -1.41f)
                    curveToRelative(0.0f, -0.55f, -0.23f, -1.06f, -0.59f, -1.42f)
                    close()
                    moveTo(5.5f, 7.0f)
                    curveTo(4.67f, 7.0f, 4.0f, 6.33f, 4.0f, 5.5f)
                    reflectiveCurveTo(4.67f, 4.0f, 5.5f, 4.0f)
                    reflectiveCurveTo(7.0f, 4.67f, 7.0f, 5.5f)
                    reflectiveCurveTo(6.33f, 7.0f, 5.5f, 7.0f)
                    close()
                }
            }
        }
        val Lock: ImageVector by lazy {
            materialIcon(name = "Filled.Lock") {
                materialPath {
                    moveTo(18.0f, 8.0f)
                    horizontalLineToRelative(-1.0f)
                    lineTo(17.0f, 6.0f)
                    curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
                    reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(6.0f, 8.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(20.0f, 10.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 17.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
                    close()
                    moveTo(15.1f, 8.0f)
                    lineTo(8.9f, 8.0f)
                    lineTo(8.9f, 6.0f)
                    curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
                    curveToRelative(1.71f, 0.0f, 3.1f, 1.39f, 3.1f, 3.1f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val MarkEmailRead: ImageVector by lazy {
            materialIcon(name = "Filled.MarkEmailRead") {
                materialPath {
                    moveTo(12.0f, 19.0f)
                    curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    curveToRelative(1.08f, 0.0f, 2.09f, 0.25f, 3.0f, 0.68f)
                    verticalLineTo(6.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 4.0f, 2.0f, 4.9f, 2.0f, 6.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(8.08f)
                    curveTo(12.03f, 19.67f, 12.0f, 19.34f, 12.0f, 19.0f)
                    close()
                    moveTo(4.0f, 6.0f)
                    lineToRelative(8.0f, 5.0f)
                    lineToRelative(8.0f, -5.0f)
                    verticalLineToRelative(2.0f)
                    lineToRelative(-8.0f, 5.0f)
                    lineTo(4.0f, 8.0f)
                    verticalLineTo(6.0f)
                    close()
                    moveTo(17.34f, 22.0f)
                    lineToRelative(-3.54f, -3.54f)
                    lineToRelative(1.41f, -1.41f)
                    lineToRelative(2.12f, 2.12f)
                    lineToRelative(4.24f, -4.24f)
                    lineTo(23.0f, 16.34f)
                    lineTo(17.34f, 22.0f)
                    close()
                }
            }
        }
        val MarkEmailUnread: ImageVector by lazy {
            materialIcon(name = "Filled.MarkEmailUnread") {
                materialPath {
                    moveTo(22.0f, 8.98f)
                    verticalLineTo(18.0f)
                    curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                    horizontalLineTo(4.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    verticalLineTo(6.0f)
                    curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                    horizontalLineToRelative(10.1f)
                    curveTo(14.04f, 4.32f, 14.0f, 4.66f, 14.0f, 5.0f)
                    curveToRelative(0.0f, 1.48f, 0.65f, 2.79f, 1.67f, 3.71f)
                    lineTo(12.0f, 11.0f)
                    lineTo(4.0f, 6.0f)
                    verticalLineToRelative(2.0f)
                    lineToRelative(8.0f, 5.0f)
                    lineToRelative(5.3f, -3.32f)
                    curveTo(17.84f, 9.88f, 18.4f, 10.0f, 19.0f, 10.0f)
                    curveTo(20.13f, 10.0f, 21.16f, 9.61f, 22.0f, 8.98f)
                    close()
                    moveTo(16.0f, 5.0f)
                    curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(3.0f, -1.34f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(-1.34f, -3.0f, -3.0f, -3.0f)
                    reflectiveCurveTo(16.0f, 3.34f, 16.0f, 5.0f)
                    close()
                }
            }
        }
        val Memory: ImageVector by lazy {
            materialIcon(name = "Filled.Memory") {
                materialPath {
                    moveTo(15.0f, 9.0f)
                    lineTo(9.0f, 9.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(6.0f)
                    lineTo(15.0f, 9.0f)
                    close()
                    moveTo(13.0f, 13.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(21.0f, 11.0f)
                    lineTo(21.0f, 9.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(19.0f, 7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(15.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(11.0f, 3.0f)
                    lineTo(9.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(7.0f, 5.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(3.0f, 9.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(3.0f, 13.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 17.0f)
                    lineTo(7.0f, 17.0f)
                    lineTo(7.0f, 7.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(10.0f)
                    close()
                }
            }
        }
        val Merge: ImageVector by lazy {
            materialIcon(name = "Filled.Merge") {
                materialPath {
                    moveTo(6.41f, 21.0f)
                    lineTo(5.0f, 19.59f)
                    lineToRelative(4.83f, -4.83f)
                    curveToRelative(0.75f, -0.75f, 1.17f, -1.77f, 1.17f, -2.83f)
                    verticalLineToRelative(-5.1f)
                    lineTo(9.41f, 8.41f)
                    lineTo(8.0f, 7.0f)
                    lineToRelative(4.0f, -4.0f)
                    lineToRelative(4.0f, 4.0f)
                    lineToRelative(-1.41f, 1.41f)
                    lineTo(13.0f, 6.83f)
                    verticalLineToRelative(5.1f)
                    curveToRelative(0.0f, 1.06f, 0.42f, 2.08f, 1.17f, 2.83f)
                    lineTo(19.0f, 19.59f)
                    lineTo(17.59f, 21.0f)
                    lineTo(12.0f, 15.41f)
                    lineTo(6.41f, 21.0f)
                    close()
                }
            }
        }
        val MoreHoriz: ImageVector by lazy {
            materialIcon(name = "Filled.MoreHoriz") {
                materialPath {
                    moveTo(6.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(18.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }
        }
        val MoreVert: ImageVector by lazy {
            materialIcon(name = "Filled.MoreVert") {
                materialPath {
                    moveTo(12.0f, 8.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(12.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 16.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }
        }
        val NewReleases: ImageVector by lazy {
            materialIcon(name = "Filled.NewReleases") {
                materialPath {
                    moveTo(23.0f, 12.0f)
                    lineToRelative(-2.44f, -2.78f)
                    lineToRelative(0.34f, -3.68f)
                    lineToRelative(-3.61f, -0.82f)
                    lineToRelative(-1.89f, -3.18f)
                    lineTo(12.0f, 3.0f)
                    lineTo(8.6f, 1.54f)
                    lineTo(6.71f, 4.72f)
                    lineToRelative(-3.61f, 0.81f)
                    lineToRelative(0.34f, 3.68f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(2.44f, 2.78f)
                    lineToRelative(-0.34f, 3.69f)
                    lineToRelative(3.61f, 0.82f)
                    lineToRelative(1.89f, 3.18f)
                    lineTo(12.0f, 21.0f)
                    lineToRelative(3.4f, 1.46f)
                    lineToRelative(1.89f, -3.18f)
                    lineToRelative(3.61f, -0.82f)
                    lineToRelative(-0.34f, -3.68f)
                    lineTo(23.0f, 12.0f)
                    close()
                    moveTo(13.0f, 17.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(13.0f, 13.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    close()
                }
            }
        }
        val Notifications: ImageVector by lazy {
            materialIcon(name = "Filled.Notifications") {
                materialPath {
                    moveTo(12.0f, 22.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(18.0f, 16.0f)
                    verticalLineToRelative(-5.0f)
                    curveToRelative(0.0f, -3.07f, -1.64f, -5.64f, -4.5f, -6.32f)
                    lineTo(13.5f, 4.0f)
                    curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
                    reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
                    verticalLineToRelative(0.68f)
                    curveTo(7.63f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(-2.0f, 2.0f)
                    verticalLineToRelative(1.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(-1.0f)
                    lineToRelative(-2.0f, -2.0f)
                    close()
                }
            }
        }
        val OpenInBrowser: ImageVector by lazy {
            materialIcon(name = "Filled.OpenInBrowser") {
                materialPath {
                    moveTo(19.0f, 4.0f)
                    lineTo(5.0f, 4.0f)
                    curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(5.0f, 18.0f)
                    lineTo(5.0f, 8.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(10.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 6.0f)
                    curveToRelative(0.0f, -1.1f, -0.89f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 10.0f)
                    lineToRelative(-4.0f, 4.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(3.0f)
                    lineToRelative(-4.0f, -4.0f)
                    close()
                }
            }
        }
        val OpenInNew: ImageVector by lazy {
            materialIcon(name = "Filled.OpenInNew") {
                materialPath {
                    moveTo(19.0f, 19.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(3.0f)
                    horizontalLineTo(5.0f)
                    curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(7.0f)
                    close()
                    moveTo(14.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.59f)
                    lineToRelative(-9.83f, 9.83f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(19.0f, 6.41f)
                    verticalLineTo(10.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(-7.0f)
                    close()
                }
            }
        }
        val Palette: ImageVector by lazy {
            materialIcon(name = "Filled.Palette") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.49f, 2.0f, 2.0f, 6.49f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.49f, 10.0f, 10.0f, 10.0f)
                    curveToRelative(1.38f, 0.0f, 2.5f, -1.12f, 2.5f, -2.5f)
                    curveToRelative(0.0f, -0.61f, -0.23f, -1.2f, -0.64f, -1.67f)
                    curveToRelative(-0.08f, -0.1f, -0.13f, -0.21f, -0.13f, -0.33f)
                    curveToRelative(0.0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
                    horizontalLineTo(16.0f)
                    curveToRelative(3.31f, 0.0f, 6.0f, -2.69f, 6.0f, -6.0f)
                    curveTo(22.0f, 6.04f, 17.51f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(17.5f, 13.0f)
                    curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    curveToRelative(0.0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
                    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                    curveTo(19.0f, 12.33f, 18.33f, 13.0f, 17.5f, 13.0f)
                    close()
                    moveTo(14.5f, 9.0f)
                    curveTo(13.67f, 9.0f, 13.0f, 8.33f, 13.0f, 7.5f)
                    curveTo(13.0f, 6.67f, 13.67f, 6.0f, 14.5f, 6.0f)
                    reflectiveCurveTo(16.0f, 6.67f, 16.0f, 7.5f)
                    curveTo(16.0f, 8.33f, 15.33f, 9.0f, 14.5f, 9.0f)
                    close()
                    moveTo(5.0f, 11.5f)
                    curveTo(5.0f, 10.67f, 5.67f, 10.0f, 6.5f, 10.0f)
                    reflectiveCurveTo(8.0f, 10.67f, 8.0f, 11.5f)
                    curveTo(8.0f, 12.33f, 7.33f, 13.0f, 6.5f, 13.0f)
                    reflectiveCurveTo(5.0f, 12.33f, 5.0f, 11.5f)
                    close()
                    moveTo(11.0f, 7.5f)
                    curveTo(11.0f, 8.33f, 10.33f, 9.0f, 9.5f, 9.0f)
                    reflectiveCurveTo(8.0f, 8.33f, 8.0f, 7.5f)
                    curveTo(8.0f, 6.67f, 8.67f, 6.0f, 9.5f, 6.0f)
                    reflectiveCurveTo(11.0f, 6.67f, 11.0f, 7.5f)
                    close()
                }
            }
        }
        val Password: ImageVector by lazy {
            materialIcon(name = "Filled.Password") {
                materialPath {
                    moveTo(2.0f, 17.0f)
                    horizontalLineToRelative(20.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(2.0f)
                    verticalLineTo(17.0f)
                    close()
                    moveTo(3.15f, 12.95f)
                    lineTo(4.0f, 11.47f)
                    lineToRelative(0.85f, 1.48f)
                    lineToRelative(1.3f, -0.75f)
                    lineTo(5.3f, 10.72f)
                    horizontalLineTo(7.0f)
                    verticalLineToRelative(-1.5f)
                    horizontalLineTo(5.3f)
                    lineToRelative(0.85f, -1.47f)
                    lineTo(4.85f, 7.0f)
                    lineTo(4.0f, 8.47f)
                    lineTo(3.15f, 7.0f)
                    lineToRelative(-1.3f, 0.75f)
                    lineTo(2.7f, 9.22f)
                    horizontalLineTo(1.0f)
                    verticalLineToRelative(1.5f)
                    horizontalLineToRelative(1.7f)
                    lineTo(1.85f, 12.2f)
                    lineTo(3.15f, 12.95f)
                    close()
                    moveTo(9.85f, 12.2f)
                    lineToRelative(1.3f, 0.75f)
                    lineTo(12.0f, 11.47f)
                    lineToRelative(0.85f, 1.48f)
                    lineToRelative(1.3f, -0.75f)
                    lineToRelative(-0.85f, -1.48f)
                    horizontalLineTo(15.0f)
                    verticalLineToRelative(-1.5f)
                    horizontalLineToRelative(-1.7f)
                    lineToRelative(0.85f, -1.47f)
                    lineTo(12.85f, 7.0f)
                    lineTo(12.0f, 8.47f)
                    lineTo(11.15f, 7.0f)
                    lineToRelative(-1.3f, 0.75f)
                    lineToRelative(0.85f, 1.47f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(1.5f)
                    horizontalLineToRelative(1.7f)
                    lineTo(9.85f, 12.2f)
                    close()
                    moveTo(23.0f, 9.22f)
                    horizontalLineToRelative(-1.7f)
                    lineToRelative(0.85f, -1.47f)
                    lineTo(20.85f, 7.0f)
                    lineTo(20.0f, 8.47f)
                    lineTo(19.15f, 7.0f)
                    lineToRelative(-1.3f, 0.75f)
                    lineToRelative(0.85f, 1.47f)
                    horizontalLineTo(17.0f)
                    verticalLineToRelative(1.5f)
                    horizontalLineToRelative(1.7f)
                    lineToRelative(-0.85f, 1.48f)
                    lineToRelative(1.3f, 0.75f)
                    lineTo(20.0f, 11.47f)
                    lineToRelative(0.85f, 1.48f)
                    lineToRelative(1.3f, -0.75f)
                    lineToRelative(-0.85f, -1.48f)
                    horizontalLineTo(23.0f)
                    verticalLineTo(9.22f)
                    close()
                }
            }
        }
        val Person: ImageVector by lazy {
            materialIcon(name = "Filled.Person") {
                materialPath {
                    moveTo(12.0f, 12.0f)
                    curveToRelative(2.21f, 0.0f, 4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    reflectiveCurveToRelative(-4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    close()
                    moveTo(12.0f, 14.0f)
                    curveToRelative(-2.67f, 0.0f, -8.0f, 1.34f, -8.0f, 4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -2.66f, -5.33f, -4.0f, -8.0f, -4.0f)
                    close()
                }
            }
        }
        val PersonAdd: ImageVector by lazy {
            materialIcon(name = "Filled.PersonAdd") {
                materialPath {
                    moveTo(15.0f, 12.0f)
                    curveToRelative(2.21f, 0.0f, 4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    reflectiveCurveToRelative(-4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    close()
                    moveTo(6.0f, 10.0f)
                    lineTo(6.0f, 7.0f)
                    lineTo(4.0f, 7.0f)
                    verticalLineToRelative(3.0f)
                    lineTo(1.0f, 10.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(6.0f, 10.0f)
                    close()
                    moveTo(15.0f, 14.0f)
                    curveToRelative(-2.67f, 0.0f, -8.0f, 1.34f, -8.0f, 4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -2.66f, -5.33f, -4.0f, -8.0f, -4.0f)
                    close()
                }
            }
        }
        val PlayArrow: ImageVector by lazy {
            materialIcon(name = "Filled.PlayArrow") {
                materialPath {
                    moveTo(8.0f, 5.0f)
                    verticalLineToRelative(14.0f)
                    lineToRelative(11.0f, -7.0f)
                    close()
                }
            }
        }
        val PlayCircle: ImageVector by lazy {
            materialIcon(name = "Filled.PlayCircle") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(9.5f, 16.5f)
                    verticalLineToRelative(-9.0f)
                    lineToRelative(7.0f, 4.5f)
                    lineTo(9.5f, 16.5f)
                    close()
                }
            }
        }
        val PriorityHigh: ImageVector by lazy {
            materialIcon(name = "Filled.PriorityHigh") {
                materialPath {
                    moveTo(12.0f, 19.0f)
                    moveToRelative(-2.0f, 0.0f)
                    arcToRelative(2.0f, 2.0f, 0.0f, true, true, 4.0f, 0.0f)
                    arcToRelative(2.0f, 2.0f, 0.0f, true, true, -4.0f, 0.0f)
                }
                materialPath {
                    moveTo(10.0f, 3.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(12.0f)
                    horizontalLineToRelative(-4.0f)
                    close()
                }
            }
        }
        val Public: ImageVector by lazy {
            materialIcon(name = "Filled.Public") {
                materialPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(11.0f, 19.93f)
                    curveToRelative(-3.95f, -0.49f, -7.0f, -3.85f, -7.0f, -7.93f)
                    curveToRelative(0.0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
                    lineTo(9.0f, 15.0f)
                    verticalLineToRelative(1.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    verticalLineToRelative(1.93f)
                    close()
                    moveTo(17.9f, 17.39f)
                    curveToRelative(-0.26f, -0.81f, -1.0f, -1.39f, -1.9f, -1.39f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(8.0f, 12.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-0.41f)
                    curveToRelative(2.93f, 1.19f, 5.0f, 4.06f, 5.0f, 7.41f)
                    curveToRelative(0.0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
                    close()
                }
            }
        }
        val PushPin: ImageVector by lazy {
            materialIcon(name = "Filled.PushPin") {
                materialPath(pathFillType = PathFillType.EvenOdd) {
                    moveTo(16.0f, 9.0f)
                    verticalLineTo(4.0f)
                    lineToRelative(1.0f, 0.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(0.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(7.0f)
                    curveTo(6.45f, 2.0f, 6.0f, 2.45f, 6.0f, 3.0f)
                    verticalLineToRelative(0.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    lineToRelative(1.0f, 0.0f)
                    verticalLineToRelative(5.0f)
                    curveToRelative(0.0f, 1.66f, -1.34f, 3.0f, -3.0f, 3.0f)
                    horizontalLineToRelative(0.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(5.97f)
                    verticalLineToRelative(7.0f)
                    lineToRelative(1.0f, 1.0f)
                    lineToRelative(1.0f, -1.0f)
                    verticalLineToRelative(-7.0f)
                    horizontalLineTo(19.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(0.0f)
                    curveTo(17.34f, 12.0f, 16.0f, 10.66f, 16.0f, 9.0f)
                    close()
                }
            }
        }
        val RateReview: ImageVector by lazy {
            materialIcon(name = "Filled.RateReview") {
                materialPath {
                    moveTo(20.0f, 2.0f)
                    lineTo(4.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                    lineTo(2.0f, 22.0f)
                    lineToRelative(4.0f, -4.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(22.0f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(6.0f, 14.0f)
                    verticalLineToRelative(-2.47f)
                    lineToRelative(6.88f, -6.88f)
                    curveToRelative(0.2f, -0.2f, 0.51f, -0.2f, 0.71f, 0.0f)
                    lineToRelative(1.77f, 1.77f)
                    curveToRelative(0.2f, 0.2f, 0.2f, 0.51f, 0.0f, 0.71f)
                    lineTo(8.47f, 14.0f)
                    lineTo(6.0f, 14.0f)
                    close()
                    moveTo(18.0f, 14.0f)
                    horizontalLineToRelative(-7.5f)
                    lineToRelative(2.0f, -2.0f)
                    lineTo(18.0f, 12.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val Refresh: ImageVector by lazy {
            materialIcon(name = "Filled.Refresh") {
                materialPath {
                    moveTo(17.65f, 6.35f)
                    curveTo(16.2f, 4.9f, 14.21f, 4.0f, 12.0f, 4.0f)
                    curveToRelative(-4.42f, 0.0f, -7.99f, 3.58f, -7.99f, 8.0f)
                    reflectiveCurveToRelative(3.57f, 8.0f, 7.99f, 8.0f)
                    curveToRelative(3.73f, 0.0f, 6.84f, -2.55f, 7.73f, -6.0f)
                    horizontalLineToRelative(-2.08f)
                    curveToRelative(-0.82f, 2.33f, -3.04f, 4.0f, -5.65f, 4.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                    reflectiveCurveToRelative(2.69f, -6.0f, 6.0f, -6.0f)
                    curveToRelative(1.66f, 0.0f, 3.14f, 0.69f, 4.22f, 1.78f)
                    lineTo(13.0f, 11.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(4.0f)
                    lineToRelative(-2.35f, 2.35f)
                    close()
                }
            }
        }
        val Remove: ImageVector by lazy {
            materialIcon(name = "Filled.Remove") {
                materialPath {
                    moveTo(19.0f, 13.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
        val Schedule: ImageVector by lazy {
            materialIcon(name = "Filled.Schedule") {
                materialPath {
                    moveTo(11.99f, 2.0f)
                    curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                    curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
                    close()
                }
                materialPath {
                    moveTo(12.5f, 7.0f)
                    horizontalLineTo(11.0f)
                    verticalLineToRelative(6.0f)
                    lineToRelative(5.25f, 3.15f)
                    lineToRelative(0.75f, -1.23f)
                    lineToRelative(-4.5f, -2.67f)
                    close()
                }
            }
        }
        val Search: ImageVector by lazy {
            materialIcon(name = "Filled.Search") {
                materialPath {
                    moveTo(15.5f, 14.0f)
                    horizontalLineToRelative(-0.79f)
                    lineToRelative(-0.28f, -0.27f)
                    curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                    curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                    reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                    reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                    curveToRelative(1.61f, 0.0f, 3.09f, -0.59f, 4.23f, -1.57f)
                    lineToRelative(0.27f, 0.28f)
                    verticalLineToRelative(0.79f)
                    lineToRelative(5.0f, 4.99f)
                    lineTo(20.49f, 19.0f)
                    lineToRelative(-4.99f, -5.0f)
                    close()
                    moveTo(9.5f, 14.0f)
                    curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                    reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                    reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                    reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                    close()
                }
            }
        }
        val SelectAll: ImageVector by lazy {
            materialIcon(name = "Filled.SelectAll") {
                materialPath {
                    moveTo(3.0f, 5.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(5.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    close()
                    moveTo(3.0f, 13.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(3.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(7.0f, 21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(7.0f, 19.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(3.0f, 9.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(5.0f, 7.0f)
                    lineTo(3.0f, 7.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(13.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(13.0f, 3.0f)
                    close()
                    moveTo(19.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(5.0f, 21.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(3.0f, 19.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(3.0f, 17.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(3.0f, 15.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(9.0f, 3.0f)
                    lineTo(7.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(9.0f, 3.0f)
                    close()
                    moveTo(11.0f, 21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(19.0f, 13.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(19.0f, 21.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(21.0f, 7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(19.0f, 17.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(15.0f, 21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(15.0f, 5.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(17.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(7.0f, 17.0f)
                    horizontalLineToRelative(10.0f)
                    lineTo(17.0f, 7.0f)
                    lineTo(7.0f, 7.0f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(9.0f, 9.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(6.0f)
                    lineTo(9.0f, 15.0f)
                    lineTo(9.0f, 9.0f)
                    close()
                }
            }
        }
        val Sell: ImageVector by lazy {
            materialIcon(name = "Filled.Sell") {
                materialPath {
                    moveTo(21.41f, 11.41f)
                    lineToRelative(-8.83f, -8.83f)
                    curveTo(12.21f, 2.21f, 11.7f, 2.0f, 11.17f, 2.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 2.0f, 2.0f, 2.9f, 2.0f, 4.0f)
                    verticalLineToRelative(7.17f)
                    curveToRelative(0.0f, 0.53f, 0.21f, 1.04f, 0.59f, 1.41f)
                    lineToRelative(8.83f, 8.83f)
                    curveToRelative(0.78f, 0.78f, 2.05f, 0.78f, 2.83f, 0.0f)
                    lineToRelative(7.17f, -7.17f)
                    curveTo(22.2f, 13.46f, 22.2f, 12.2f, 21.41f, 11.41f)
                    close()
                    moveTo(6.5f, 8.0f)
                    curveTo(5.67f, 8.0f, 5.0f, 7.33f, 5.0f, 6.5f)
                    reflectiveCurveTo(5.67f, 5.0f, 6.5f, 5.0f)
                    reflectiveCurveTo(8.0f, 5.67f, 8.0f, 6.5f)
                    reflectiveCurveTo(7.33f, 8.0f, 6.5f, 8.0f)
                    close()
                }
            }
        }
        val Send: ImageVector by lazy {
            materialIcon(name = "Filled.Send") {
                materialPath {
                    moveTo(2.01f, 21.0f)
                    lineTo(23.0f, 12.0f)
                    lineTo(2.01f, 3.0f)
                    lineTo(2.0f, 10.0f)
                    lineToRelative(15.0f, 2.0f)
                    lineToRelative(-15.0f, 2.0f)
                    close()
                }
            }
        }
        val Settings: ImageVector by lazy {
            materialIcon(name = "Filled.Settings") {
                materialPath {
                    moveTo(19.14f, 12.94f)
                    curveToRelative(0.04f, -0.3f, 0.06f, -0.61f, 0.06f, -0.94f)
                    curveToRelative(0.0f, -0.32f, -0.02f, -0.64f, -0.07f, -0.94f)
                    lineToRelative(2.03f, -1.58f)
                    curveToRelative(0.18f, -0.14f, 0.23f, -0.41f, 0.12f, -0.61f)
                    lineToRelative(-1.92f, -3.32f)
                    curveToRelative(-0.12f, -0.22f, -0.37f, -0.29f, -0.59f, -0.22f)
                    lineToRelative(-2.39f, 0.96f)
                    curveToRelative(-0.5f, -0.38f, -1.03f, -0.7f, -1.62f, -0.94f)
                    lineTo(14.4f, 2.81f)
                    curveToRelative(-0.04f, -0.24f, -0.24f, -0.41f, -0.48f, -0.41f)
                    horizontalLineToRelative(-3.84f)
                    curveToRelative(-0.24f, 0.0f, -0.43f, 0.17f, -0.47f, 0.41f)
                    lineTo(9.25f, 5.35f)
                    curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
                    lineTo(5.24f, 5.33f)
                    curveToRelative(-0.22f, -0.08f, -0.47f, 0.0f, -0.59f, 0.22f)
                    lineTo(2.74f, 8.87f)
                    curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
                    lineToRelative(2.03f, 1.58f)
                    curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12.0f)
                    reflectiveCurveToRelative(0.02f, 0.64f, 0.07f, 0.94f)
                    lineToRelative(-2.03f, 1.58f)
                    curveToRelative(-0.18f, 0.14f, -0.23f, 0.41f, -0.12f, 0.61f)
                    lineToRelative(1.92f, 3.32f)
                    curveToRelative(0.12f, 0.22f, 0.37f, 0.29f, 0.59f, 0.22f)
                    lineToRelative(2.39f, -0.96f)
                    curveToRelative(0.5f, 0.38f, 1.03f, 0.7f, 1.62f, 0.94f)
                    lineToRelative(0.36f, 2.54f)
                    curveToRelative(0.05f, 0.24f, 0.24f, 0.41f, 0.48f, 0.41f)
                    horizontalLineToRelative(3.84f)
                    curveToRelative(0.24f, 0.0f, 0.44f, -0.17f, 0.47f, -0.41f)
                    lineToRelative(0.36f, -2.54f)
                    curveToRelative(0.59f, -0.24f, 1.13f, -0.56f, 1.62f, -0.94f)
                    lineToRelative(2.39f, 0.96f)
                    curveToRelative(0.22f, 0.08f, 0.47f, 0.0f, 0.59f, -0.22f)
                    lineToRelative(1.92f, -3.32f)
                    curveToRelative(0.12f, -0.22f, 0.07f, -0.47f, -0.12f, -0.61f)
                    lineTo(19.14f, 12.94f)
                    close()
                    moveTo(12.0f, 15.6f)
                    curveToRelative(-1.98f, 0.0f, -3.6f, -1.62f, -3.6f, -3.6f)
                    reflectiveCurveToRelative(1.62f, -3.6f, 3.6f, -3.6f)
                    reflectiveCurveToRelative(3.6f, 1.62f, 3.6f, 3.6f)
                    reflectiveCurveTo(13.98f, 15.6f, 12.0f, 15.6f)
                    close()
                }
            }
        }
        val Share: ImageVector by lazy {
            materialIcon(name = "Filled.Share") {
                materialPath {
                    moveTo(18.0f, 16.08f)
                    curveToRelative(-0.76f, 0.0f, -1.44f, 0.3f, -1.96f, 0.77f)
                    lineTo(8.91f, 12.7f)
                    curveToRelative(0.05f, -0.23f, 0.09f, -0.46f, 0.09f, -0.7f)
                    reflectiveCurveToRelative(-0.04f, -0.47f, -0.09f, -0.7f)
                    lineToRelative(7.05f, -4.11f)
                    curveToRelative(0.54f, 0.5f, 1.25f, 0.81f, 2.04f, 0.81f)
                    curveToRelative(1.66f, 0.0f, 3.0f, -1.34f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(-1.34f, -3.0f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(-3.0f, 1.34f, -3.0f, 3.0f)
                    curveToRelative(0.0f, 0.24f, 0.04f, 0.47f, 0.09f, 0.7f)
                    lineTo(8.04f, 9.81f)
                    curveTo(7.5f, 9.31f, 6.79f, 9.0f, 6.0f, 9.0f)
                    curveToRelative(-1.66f, 0.0f, -3.0f, 1.34f, -3.0f, 3.0f)
                    reflectiveCurveToRelative(1.34f, 3.0f, 3.0f, 3.0f)
                    curveToRelative(0.79f, 0.0f, 1.5f, -0.31f, 2.04f, -0.81f)
                    lineToRelative(7.12f, 4.16f)
                    curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f)
                    curveToRelative(0.0f, 1.61f, 1.31f, 2.92f, 2.92f, 2.92f)
                    curveToRelative(1.61f, 0.0f, 2.92f, -1.31f, 2.92f, -2.92f)
                    reflectiveCurveToRelative(-1.31f, -2.92f, -2.92f, -2.92f)
                    close()
                }
            }
        }
        val Shield: ImageVector by lazy {
            materialIcon(name = "Filled.Shield") {
                materialPath {
                    moveTo(12.0f, 1.0f)
                    lineTo(3.0f, 5.0f)
                    verticalLineToRelative(6.0f)
                    curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
                    curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
                    verticalLineTo(5.0f)
                    lineToRelative(-9.0f, -4.0f)
                    close()
                }
            }
        }
        val Speed: ImageVector by lazy {
            materialIcon(name = "Filled.Speed") {
                materialPath {
                    moveTo(20.38f, 8.57f)
                    lineToRelative(-1.23f, 1.85f)
                    arcToRelative(8.0f, 8.0f, 0.0f, false, true, -0.22f, 7.58f)
                    lineTo(5.07f, 18.0f)
                    arcTo(8.0f, 8.0f, 0.0f, false, true, 15.58f, 6.85f)
                    lineToRelative(1.85f, -1.23f)
                    arcTo(10.0f, 10.0f, 0.0f, false, false, 3.35f, 19.0f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.72f, 1.0f)
                    horizontalLineToRelative(13.85f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.74f, -1.0f)
                    arcToRelative(10.0f, 10.0f, 0.0f, false, false, -0.27f, -10.44f)
                    close()
                    moveTo(10.59f, 15.41f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 2.83f, 0.0f)
                    lineToRelative(5.66f, -8.49f)
                    lineToRelative(-8.49f, 5.66f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 0.0f, 2.83f)
                    close()
                }
            }
        }
        val Star: ImageVector by lazy {
            materialIcon(name = "Filled.Star") {
                materialPath {
                    moveTo(12.0f, 17.27f)
                    lineTo(18.18f, 21.0f)
                    lineToRelative(-1.64f, -7.03f)
                    lineTo(22.0f, 9.24f)
                    lineToRelative(-7.19f, -0.61f)
                    lineTo(12.0f, 2.0f)
                    lineTo(9.19f, 8.63f)
                    lineTo(2.0f, 9.24f)
                    lineToRelative(5.46f, 4.73f)
                    lineTo(5.82f, 21.0f)
                    close()
                }
            }
        }
        val StarBorder: ImageVector by lazy {
            materialIcon(name = "Filled.StarBorder") {
                materialPath {
                    moveTo(22.0f, 9.24f)
                    lineToRelative(-7.19f, -0.62f)
                    lineTo(12.0f, 2.0f)
                    lineTo(9.19f, 8.63f)
                    lineTo(2.0f, 9.24f)
                    lineToRelative(5.46f, 4.73f)
                    lineTo(5.82f, 21.0f)
                    lineTo(12.0f, 17.27f)
                    lineTo(18.18f, 21.0f)
                    lineToRelative(-1.63f, -7.03f)
                    lineTo(22.0f, 9.24f)
                    close()
                    moveTo(12.0f, 15.4f)
                    lineToRelative(-3.76f, 2.27f)
                    lineToRelative(1.0f, -4.28f)
                    lineToRelative(-3.32f, -2.88f)
                    lineToRelative(4.38f, -0.38f)
                    lineTo(12.0f, 6.1f)
                    lineToRelative(1.71f, 4.04f)
                    lineToRelative(4.38f, 0.38f)
                    lineToRelative(-3.32f, 2.88f)
                    lineToRelative(1.0f, 4.28f)
                    lineTo(12.0f, 15.4f)
                    close()
                }
            }
        }
        val SwapHoriz: ImageVector by lazy {
            materialIcon(name = "Filled.SwapHoriz") {
                materialPath {
                    moveTo(6.99f, 11.0f)
                    lineTo(3.0f, 15.0f)
                    lineToRelative(3.99f, 4.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(14.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(6.99f)
                    verticalLineToRelative(-3.0f)
                    close()
                    moveTo(21.0f, 9.0f)
                    lineToRelative(-3.99f, -4.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(10.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(7.01f)
                    verticalLineToRelative(3.0f)
                    lineTo(21.0f, 9.0f)
                    close()
                }
            }
        }
        val Sync: ImageVector by lazy {
            materialIcon(name = "Filled.Sync") {
                materialPath {
                    moveTo(12.0f, 4.0f)
                    lineTo(12.0f, 1.0f)
                    lineTo(8.0f, 5.0f)
                    lineToRelative(4.0f, 4.0f)
                    lineTo(12.0f, 6.0f)
                    curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
                    curveToRelative(0.0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
                    lineToRelative(1.46f, 1.46f)
                    curveTo(19.54f, 15.03f, 20.0f, 13.57f, 20.0f, 12.0f)
                    curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
                    close()
                    moveTo(12.0f, 18.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                    curveToRelative(0.0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
                    lineTo(5.24f, 7.74f)
                    curveTo(4.46f, 8.97f, 4.0f, 10.43f, 4.0f, 12.0f)
                    curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
                    verticalLineToRelative(3.0f)
                    lineToRelative(4.0f, -4.0f)
                    lineToRelative(-4.0f, -4.0f)
                    verticalLineToRelative(3.0f)
                    close()
                }
            }
        }
        val Tag: ImageVector by lazy {
            materialIcon(name = "Filled.Tag") {
                materialPath {
                    moveTo(20.0f, 10.0f)
                    lineTo(20.0f, 8.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(16.0f, 4.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(10.0f, 4.0f)
                    lineTo(8.0f, 4.0f)
                    verticalLineToRelative(4.0f)
                    lineTo(4.0f, 8.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    lineTo(4.0f, 14.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    close()
                    moveTo(14.0f, 14.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    close()
                }
            }
        }
        val Terminal: ImageVector by lazy {
            materialIcon(name = "Filled.Terminal") {
                materialPath {
                    moveTo(20.0f, 4.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.89f, 4.0f, 2.0f, 4.9f, 2.0f, 6.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(6.0f)
                    curveTo(22.0f, 4.9f, 21.11f, 4.0f, 20.0f, 4.0f)
                    close()
                    moveTo(20.0f, 18.0f)
                    horizontalLineTo(4.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineTo(18.0f)
                    close()
                    moveTo(18.0f, 17.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineTo(17.0f)
                    close()
                    moveTo(7.5f, 17.0f)
                    lineToRelative(-1.41f, -1.41f)
                    lineTo(8.67f, 13.0f)
                    lineToRelative(-2.59f, -2.59f)
                    lineTo(7.5f, 9.0f)
                    lineToRelative(4.0f, 4.0f)
                    lineTo(7.5f, 17.0f)
                    close()
                }
            }
        }
        val Timeline: ImageVector by lazy {
            materialIcon(name = "Filled.Timeline") {
                materialPath {
                    moveTo(23.0f, 8.0f)
                    curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                    curveToRelative(-0.18f, 0.0f, -0.35f, -0.02f, -0.51f, -0.07f)
                    lineToRelative(-3.56f, 3.55f)
                    curveTo(16.98f, 13.64f, 17.0f, 13.82f, 17.0f, 14.0f)
                    curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
                    curveToRelative(0.0f, -0.18f, 0.02f, -0.36f, 0.07f, -0.52f)
                    lineToRelative(-2.55f, -2.55f)
                    curveTo(10.36f, 10.98f, 10.18f, 11.0f, 10.0f, 11.0f)
                    reflectiveCurveToRelative(-0.36f, -0.02f, -0.52f, -0.07f)
                    lineToRelative(-4.55f, 4.56f)
                    curveTo(4.98f, 15.65f, 5.0f, 15.82f, 5.0f, 16.0f)
                    curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
                    curveToRelative(0.18f, 0.0f, 0.35f, 0.02f, 0.51f, 0.07f)
                    lineToRelative(4.56f, -4.55f)
                    curveTo(8.02f, 9.36f, 8.0f, 9.18f, 8.0f, 9.0f)
                    curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                    curveToRelative(0.0f, 0.18f, -0.02f, 0.36f, -0.07f, 0.52f)
                    lineToRelative(2.55f, 2.55f)
                    curveTo(14.64f, 12.02f, 14.82f, 12.0f, 15.0f, 12.0f)
                    reflectiveCurveToRelative(0.36f, 0.02f, 0.52f, 0.07f)
                    lineToRelative(3.55f, -3.56f)
                    curveTo(19.02f, 8.35f, 19.0f, 8.18f, 19.0f, 8.0f)
                    curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                    reflectiveCurveTo(23.0f, 6.9f, 23.0f, 8.0f)
                    close()
                }
            }
        }
        val Tune: ImageVector by lazy {
            materialIcon(name = "Filled.Tune") {
                materialPath {
                    moveTo(3.0f, 17.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(3.0f, 17.0f)
                    close()
                    moveTo(3.0f, 5.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(10.0f)
                    lineTo(13.0f, 5.0f)
                    lineTo(3.0f, 5.0f)
                    close()
                    moveTo(13.0f, 21.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-8.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(2.0f)
                    close()
                    moveTo(7.0f, 9.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(3.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(9.0f, 9.0f)
                    lineTo(7.0f, 9.0f)
                    close()
                    moveTo(21.0f, 13.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(11.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(10.0f)
                    close()
                    moveTo(15.0f, 9.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(17.0f, 7.0f)
                    horizontalLineToRelative(4.0f)
                    lineTo(21.0f, 5.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(17.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(6.0f)
                    close()
                }
            }
        }
        val Upload: ImageVector by lazy {
            materialIcon(name = "Filled.Upload") {
                materialPath {
                    moveTo(5.0f, 20.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(20.0f)
                    close()
                    moveTo(5.0f, 10.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(4.0f)
                    lineToRelative(-7.0f, -7.0f)
                    lineTo(5.0f, 10.0f)
                    close()
                }
            }
        }
        val VerifiedUser: ImageVector by lazy {
            materialIcon(name = "Filled.VerifiedUser") {
                materialPath {
                    moveTo(12.0f, 1.0f)
                    lineTo(3.0f, 5.0f)
                    verticalLineToRelative(6.0f)
                    curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
                    curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
                    lineTo(21.0f, 5.0f)
                    lineToRelative(-9.0f, -4.0f)
                    close()
                    moveTo(10.0f, 17.0f)
                    lineToRelative(-4.0f, -4.0f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(10.0f, 14.17f)
                    lineToRelative(6.59f, -6.59f)
                    lineTo(18.0f, 9.0f)
                    lineToRelative(-8.0f, 8.0f)
                    close()
                }
            }
        }
        val Visibility: ImageVector by lazy {
            materialIcon(name = "Filled.Visibility") {
                materialPath {
                    moveTo(12.0f, 4.5f)
                    curveTo(7.0f, 4.5f, 2.73f, 7.61f, 1.0f, 12.0f)
                    curveToRelative(1.73f, 4.39f, 6.0f, 7.5f, 11.0f, 7.5f)
                    reflectiveCurveToRelative(9.27f, -3.11f, 11.0f, -7.5f)
                    curveToRelative(-1.73f, -4.39f, -6.0f, -7.5f, -11.0f, -7.5f)
                    close()
                    moveTo(12.0f, 17.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, -2.24f, -5.0f, -5.0f)
                    reflectiveCurveToRelative(2.24f, -5.0f, 5.0f, -5.0f)
                    reflectiveCurveToRelative(5.0f, 2.24f, 5.0f, 5.0f)
                    reflectiveCurveToRelative(-2.24f, 5.0f, -5.0f, 5.0f)
                    close()
                    moveTo(12.0f, 9.0f)
                    curveToRelative(-1.66f, 0.0f, -3.0f, 1.34f, -3.0f, 3.0f)
                    reflectiveCurveToRelative(1.34f, 3.0f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(3.0f, -1.34f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(-1.34f, -3.0f, -3.0f, -3.0f)
                    close()
                }
            }
        }
        val VisibilityOff: ImageVector by lazy {
            materialIcon(name = "Filled.VisibilityOff") {
                materialPath {
                    moveTo(12.0f, 7.0f)
                    curveToRelative(2.76f, 0.0f, 5.0f, 2.24f, 5.0f, 5.0f)
                    curveToRelative(0.0f, 0.65f, -0.13f, 1.26f, -0.36f, 1.83f)
                    lineToRelative(2.92f, 2.92f)
                    curveToRelative(1.51f, -1.26f, 2.7f, -2.89f, 3.43f, -4.75f)
                    curveToRelative(-1.73f, -4.39f, -6.0f, -7.5f, -11.0f, -7.5f)
                    curveToRelative(-1.4f, 0.0f, -2.74f, 0.25f, -3.98f, 0.7f)
                    lineToRelative(2.16f, 2.16f)
                    curveTo(10.74f, 7.13f, 11.35f, 7.0f, 12.0f, 7.0f)
                    close()
                    moveTo(2.0f, 4.27f)
                    lineToRelative(2.28f, 2.28f)
                    lineToRelative(0.46f, 0.46f)
                    curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1.0f, 12.0f)
                    curveToRelative(1.73f, 4.39f, 6.0f, 7.5f, 11.0f, 7.5f)
                    curveToRelative(1.55f, 0.0f, 3.03f, -0.3f, 4.38f, -0.84f)
                    lineToRelative(0.42f, 0.42f)
                    lineTo(19.73f, 22.0f)
                    lineTo(21.0f, 20.73f)
                    lineTo(3.27f, 3.0f)
                    lineTo(2.0f, 4.27f)
                    close()
                    moveTo(7.53f, 9.8f)
                    lineToRelative(1.55f, 1.55f)
                    curveToRelative(-0.05f, 0.21f, -0.08f, 0.43f, -0.08f, 0.65f)
                    curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
                    curveToRelative(0.22f, 0.0f, 0.44f, -0.03f, 0.65f, -0.08f)
                    lineToRelative(1.55f, 1.55f)
                    curveToRelative(-0.67f, 0.33f, -1.41f, 0.53f, -2.2f, 0.53f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, -2.24f, -5.0f, -5.0f)
                    curveToRelative(0.0f, -0.79f, 0.2f, -1.53f, 0.53f, -2.2f)
                    close()
                    moveTo(11.84f, 9.02f)
                    lineToRelative(3.15f, 3.15f)
                    lineToRelative(0.02f, -0.16f)
                    curveToRelative(0.0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
                    lineToRelative(-0.17f, 0.01f)
                    close()
                }
            }
        }
        val VolumeOff: ImageVector by lazy {
            materialIcon(name = "Filled.VolumeOff") {
                materialPath {
                    moveTo(16.5f, 12.0f)
                    curveToRelative(0.0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
                    verticalLineToRelative(2.21f)
                    lineToRelative(2.45f, 2.45f)
                    curveToRelative(0.03f, -0.2f, 0.05f, -0.41f, 0.05f, -0.63f)
                    close()
                    moveTo(19.0f, 12.0f)
                    curveToRelative(0.0f, 0.94f, -0.2f, 1.82f, -0.54f, 2.64f)
                    lineToRelative(1.51f, 1.51f)
                    curveTo(20.63f, 14.91f, 21.0f, 13.5f, 21.0f, 12.0f)
                    curveToRelative(0.0f, -4.28f, -2.99f, -7.86f, -7.0f, -8.77f)
                    verticalLineToRelative(2.06f)
                    curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
                    close()
                    moveTo(4.27f, 3.0f)
                    lineTo(3.0f, 4.27f)
                    lineTo(7.73f, 9.0f)
                    lineTo(3.0f, 9.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(4.0f)
                    lineToRelative(5.0f, 5.0f)
                    verticalLineToRelative(-6.73f)
                    lineToRelative(4.25f, 4.25f)
                    curveToRelative(-0.67f, 0.52f, -1.42f, 0.93f, -2.25f, 1.18f)
                    verticalLineToRelative(2.06f)
                    curveToRelative(1.38f, -0.31f, 2.63f, -0.95f, 3.69f, -1.81f)
                    lineTo(19.73f, 21.0f)
                    lineTo(21.0f, 19.73f)
                    lineToRelative(-9.0f, -9.0f)
                    lineTo(4.27f, 3.0f)
                    close()
                    moveTo(12.0f, 4.0f)
                    lineTo(9.91f, 6.09f)
                    lineTo(12.0f, 8.18f)
                    lineTo(12.0f, 4.0f)
                    close()
                }
            }
        }
        val Warning: ImageVector by lazy {
            materialIcon(name = "Filled.Warning") {
                materialPath {
                    moveTo(1.0f, 21.0f)
                    horizontalLineToRelative(22.0f)
                    lineTo(12.0f, 2.0f)
                    lineTo(1.0f, 21.0f)
                    close()
                    moveTo(13.0f, 18.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(13.0f, 14.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(4.0f)
                    close()
                }
            }
        }
    }
    object Outlined {
        val Balance: ImageVector by lazy {
            materialIcon(name = "Outlined.Balance") {
                materialPath {
                    moveTo(13.0f, 7.83f)
                    curveToRelative(0.85f, -0.3f, 1.53f, -0.98f, 1.83f, -1.83f)
                    horizontalLineTo(18.0f)
                    lineToRelative(-3.0f, 7.0f)
                    curveToRelative(0.0f, 1.66f, 1.57f, 3.0f, 3.5f, 3.0f)
                    reflectiveCurveToRelative(3.5f, -1.34f, 3.5f, -3.0f)
                    lineToRelative(-3.0f, -7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(-6.17f)
                    curveTo(14.42f, 2.83f, 13.31f, 2.0f, 12.0f, 2.0f)
                    reflectiveCurveTo(9.58f, 2.83f, 9.17f, 4.0f)
                    lineTo(3.0f, 4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    lineToRelative(-3.0f, 7.0f)
                    curveToRelative(0.0f, 1.66f, 1.57f, 3.0f, 3.5f, 3.0f)
                    reflectiveCurveTo(9.0f, 14.66f, 9.0f, 13.0f)
                    lineTo(6.0f, 6.0f)
                    horizontalLineToRelative(3.17f)
                    curveToRelative(0.3f, 0.85f, 0.98f, 1.53f, 1.83f, 1.83f)
                    verticalLineTo(19.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(20.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-9.0f)
                    verticalLineTo(7.83f)
                    close()
                    moveTo(20.37f, 13.0f)
                    horizontalLineToRelative(-3.74f)
                    lineToRelative(1.87f, -4.36f)
                    lineTo(20.37f, 13.0f)
                    close()
                    moveTo(7.37f, 13.0f)
                    horizontalLineTo(3.63f)
                    lineTo(5.5f, 8.64f)
                    lineTo(7.37f, 13.0f)
                    close()
                    moveTo(12.0f, 6.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(1.0f, 0.45f, 1.0f, 1.0f)
                    curveTo(13.0f, 5.55f, 12.55f, 6.0f, 12.0f, 6.0f)
                    close()
                }
            }
        }
        val Code: ImageVector by lazy {
            materialIcon(name = "Outlined.Code") {
                materialPath {
                    moveTo(9.4f, 16.6f)
                    lineTo(4.8f, 12.0f)
                    lineToRelative(4.6f, -4.6f)
                    lineTo(8.0f, 6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(1.4f, -1.4f)
                    close()
                    moveTo(14.6f, 16.6f)
                    lineToRelative(4.6f, -4.6f)
                    lineToRelative(-4.6f, -4.6f)
                    lineTo(16.0f, 6.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(-1.4f, -1.4f)
                    close()
                }
            }
        }
        val Link: ImageVector by lazy {
            materialIcon(name = "Outlined.Link") {
                materialPath {
                    moveTo(17.0f, 7.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(1.65f, 0.0f, 3.0f, 1.35f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
                    close()
                    moveTo(11.0f, 15.0f)
                    lineTo(7.0f, 15.0f)
                    curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
                    horizontalLineToRelative(4.0f)
                    lineTo(11.0f, 7.0f)
                    lineTo(7.0f, 7.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-2.0f)
                    close()
                    moveTo(8.0f, 11.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(8.0f, 13.0f)
                    close()
                }
            }
        }
        val People: ImageVector by lazy {
            materialIcon(name = "Outlined.People") {
                materialPath {
                    moveTo(9.0f, 13.75f)
                    curveToRelative(-2.34f, 0.0f, -7.0f, 1.17f, -7.0f, 3.5f)
                    lineTo(2.0f, 19.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(-1.75f)
                    curveToRelative(0.0f, -2.33f, -4.66f, -3.5f, -7.0f, -3.5f)
                    close()
                    moveTo(4.34f, 17.0f)
                    curveToRelative(0.84f, -0.58f, 2.87f, -1.25f, 4.66f, -1.25f)
                    reflectiveCurveToRelative(3.82f, 0.67f, 4.66f, 1.25f)
                    lineTo(4.34f, 17.0f)
                    close()
                    moveTo(9.0f, 12.0f)
                    curveToRelative(1.93f, 0.0f, 3.5f, -1.57f, 3.5f, -3.5f)
                    reflectiveCurveTo(10.93f, 5.0f, 9.0f, 5.0f)
                    reflectiveCurveTo(5.5f, 6.57f, 5.5f, 8.5f)
                    reflectiveCurveTo(7.07f, 12.0f, 9.0f, 12.0f)
                    close()
                    moveTo(9.0f, 7.0f)
                    curveToRelative(0.83f, 0.0f, 1.5f, 0.67f, 1.5f, 1.5f)
                    reflectiveCurveTo(9.83f, 10.0f, 9.0f, 10.0f)
                    reflectiveCurveToRelative(-1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveTo(8.17f, 7.0f, 9.0f, 7.0f)
                    close()
                    moveTo(16.04f, 13.81f)
                    curveToRelative(1.16f, 0.84f, 1.96f, 1.96f, 1.96f, 3.44f)
                    lineTo(18.0f, 19.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-1.75f)
                    curveToRelative(0.0f, -2.02f, -3.5f, -3.17f, -5.96f, -3.44f)
                    close()
                    moveTo(15.0f, 12.0f)
                    curveToRelative(1.93f, 0.0f, 3.5f, -1.57f, 3.5f, -3.5f)
                    reflectiveCurveTo(16.93f, 5.0f, 15.0f, 5.0f)
                    curveToRelative(-0.54f, 0.0f, -1.04f, 0.13f, -1.5f, 0.35f)
                    curveToRelative(0.63f, 0.89f, 1.0f, 1.98f, 1.0f, 3.15f)
                    reflectiveCurveToRelative(-0.37f, 2.26f, -1.0f, 3.15f)
                    curveToRelative(0.46f, 0.22f, 0.96f, 0.35f, 1.5f, 0.35f)
                    close()
                }
            }
        }
        val Person: ImageVector by lazy {
            materialIcon(name = "Outlined.Person") {
                materialPath {
                    moveTo(12.0f, 6.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, 0.9f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
                    moveToRelative(0.0f, 10.0f)
                    curveToRelative(2.7f, 0.0f, 5.8f, 1.29f, 6.0f, 2.0f)
                    lineTo(6.0f, 18.0f)
                    curveToRelative(0.23f, -0.72f, 3.31f, -2.0f, 6.0f, -2.0f)
                    moveToRelative(0.0f, -12.0f)
                    curveTo(9.79f, 4.0f, 8.0f, 5.79f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    close()
                    moveTo(12.0f, 14.0f)
                    curveToRelative(-2.67f, 0.0f, -8.0f, 1.34f, -8.0f, 4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -2.66f, -5.33f, -4.0f, -8.0f, -4.0f)
                    close()
                }
            }
        }
        val Work: ImageVector by lazy {
            materialIcon(name = "Outlined.Work") {
                materialPath {
                    moveTo(20.0f, 6.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(16.0f, 4.0f)
                    curveToRelative(0.0f, -1.11f, -0.89f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(-1.11f, 0.0f, -2.0f, 0.89f, -2.0f, 2.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(4.0f, 6.0f)
                    curveToRelative(-1.11f, 0.0f, -1.99f, 0.89f, -1.99f, 2.0f)
                    lineTo(2.0f, 19.0f)
                    curveToRelative(0.0f, 1.11f, 0.89f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.11f, 0.0f, 2.0f, -0.89f, 2.0f, -2.0f)
                    lineTo(22.0f, 8.0f)
                    curveToRelative(0.0f, -1.11f, -0.89f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(14.0f, 6.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(10.0f, 4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }
        }
    }
    object AutoMirrored {
        object Filled {
            val ArrowBack: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.ArrowBack", autoMirror = true) {
                    materialPath {
                        moveTo(20.0f, 11.0f)
                        horizontalLineTo(7.83f)
                        lineToRelative(5.59f, -5.59f)
                        lineTo(12.0f, 4.0f)
                        lineToRelative(-8.0f, 8.0f)
                        lineToRelative(8.0f, 8.0f)
                        lineToRelative(1.41f, -1.41f)
                        lineTo(7.83f, 13.0f)
                        horizontalLineTo(20.0f)
                        verticalLineToRelative(-2.0f)
                        close()
                    }
                }
            }
            val ArrowForward: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.ArrowForward", autoMirror = true) {
                    materialPath {
                        moveTo(12.0f, 4.0f)
                        lineToRelative(-1.41f, 1.41f)
                        lineTo(16.17f, 11.0f)
                        horizontalLineTo(4.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(12.17f)
                        lineToRelative(-5.58f, 5.59f)
                        lineTo(12.0f, 20.0f)
                        lineToRelative(8.0f, -8.0f)
                        close()
                    }
                }
            }
            val Article: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.Article", autoMirror = true) {
                    materialPath {
                        moveTo(19.0f, 3.0f)
                        lineTo(5.0f, 3.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(21.0f, 5.0f)
                        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                        close()
                        moveTo(14.0f, 17.0f)
                        lineTo(7.0f, 17.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(7.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(17.0f, 13.0f)
                        lineTo(7.0f, 13.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(10.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(17.0f, 9.0f)
                        lineTo(7.0f, 9.0f)
                        lineTo(7.0f, 7.0f)
                        horizontalLineToRelative(10.0f)
                        verticalLineToRelative(2.0f)
                        close()
                    }
                }
            }
            val CallMerge: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.CallMerge", autoMirror = true) {
                    materialPath {
                        moveTo(17.0f, 20.41f)
                        lineTo(18.41f, 19.0f)
                        lineTo(15.0f, 15.59f)
                        lineTo(13.59f, 17.0f)
                        lineTo(17.0f, 20.41f)
                        close()
                        moveTo(7.5f, 8.0f)
                        horizontalLineTo(11.0f)
                        verticalLineToRelative(5.59f)
                        lineTo(5.59f, 19.0f)
                        lineTo(7.0f, 20.41f)
                        lineToRelative(6.0f, -6.0f)
                        verticalLineTo(8.0f)
                        horizontalLineToRelative(3.5f)
                        lineTo(12.0f, 3.5f)
                        lineTo(7.5f, 8.0f)
                        close()
                    }
                }
            }
            val CallSplit: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.CallSplit", autoMirror = true) {
                    materialPath {
                        moveTo(14.0f, 4.0f)
                        lineToRelative(2.29f, 2.29f)
                        lineToRelative(-2.88f, 2.88f)
                        lineToRelative(1.42f, 1.42f)
                        lineToRelative(2.88f, -2.88f)
                        lineTo(20.0f, 10.0f)
                        lineTo(20.0f, 4.0f)
                        close()
                        moveTo(10.0f, 4.0f)
                        lineTo(4.0f, 4.0f)
                        verticalLineToRelative(6.0f)
                        lineToRelative(2.29f, -2.29f)
                        lineToRelative(4.71f, 4.7f)
                        lineTo(11.0f, 20.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-8.41f)
                        lineToRelative(-5.29f, -5.3f)
                        close()
                    }
                }
            }
            val Comment: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.Comment", autoMirror = true) {
                    materialPath {
                        moveTo(21.99f, 4.0f)
                        curveToRelative(0.0f, -1.1f, -0.89f, -2.0f, -1.99f, -2.0f)
                        lineTo(4.0f, 2.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(12.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        lineToRelative(4.0f, 4.0f)
                        lineToRelative(-0.01f, -18.0f)
                        close()
                        moveTo(18.0f, 14.0f)
                        lineTo(6.0f, 14.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(18.0f, 11.0f)
                        lineTo(6.0f, 11.0f)
                        lineTo(6.0f, 9.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(18.0f, 8.0f)
                        lineTo(6.0f, 8.0f)
                        lineTo(6.0f, 6.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(2.0f)
                        close()
                    }
                }
            }
            val CompareArrows: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.CompareArrows", autoMirror = true) {
                    materialPath {
                        moveTo(9.01f, 14.0f)
                        horizontalLineTo(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(7.01f)
                        verticalLineToRelative(3.0f)
                        lineTo(13.0f, 15.0f)
                        lineToRelative(-3.99f, -4.0f)
                        verticalLineTo(14.0f)
                        close()
                        moveTo(14.99f, 13.0f)
                        verticalLineToRelative(-3.0f)
                        horizontalLineTo(22.0f)
                        verticalLineTo(8.0f)
                        horizontalLineToRelative(-7.01f)
                        verticalLineTo(5.0f)
                        lineTo(11.0f, 9.0f)
                        lineTo(14.99f, 13.0f)
                        close()
                    }
                }
            }
            val InsertDriveFile: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.InsertDriveFile", autoMirror = true) {
                    materialPath {
                        moveTo(6.0f, 2.0f)
                        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                        lineTo(4.0f, 20.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
                        lineTo(18.0f, 22.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        lineTo(20.0f, 8.0f)
                        lineToRelative(-6.0f, -6.0f)
                        lineTo(6.0f, 2.0f)
                        close()
                        moveTo(13.0f, 9.0f)
                        lineTo(13.0f, 3.5f)
                        lineTo(18.5f, 9.0f)
                        lineTo(13.0f, 9.0f)
                        close()
                    }
                }
            }
            val KeyboardArrowRight: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.KeyboardArrowRight", autoMirror = true) {
                    materialPath {
                        moveTo(8.59f, 16.59f)
                        lineTo(13.17f, 12.0f)
                        lineTo(8.59f, 7.41f)
                        lineTo(10.0f, 6.0f)
                        lineToRelative(6.0f, 6.0f)
                        lineToRelative(-6.0f, 6.0f)
                        lineToRelative(-1.41f, -1.41f)
                        close()
                    }
                }
            }
            val Logout: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.Logout", autoMirror = true) {
                    materialPath {
                        moveTo(17.0f, 7.0f)
                        lineToRelative(-1.41f, 1.41f)
                        lineTo(18.17f, 11.0f)
                        horizontalLineTo(8.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(10.17f)
                        lineToRelative(-2.58f, 2.58f)
                        lineTo(17.0f, 17.0f)
                        lineToRelative(5.0f, -5.0f)
                        close()
                        moveTo(4.0f, 5.0f)
                        horizontalLineToRelative(8.0f)
                        verticalLineTo(3.0f)
                        horizontalLineTo(4.0f)
                        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(8.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineTo(4.0f)
                        verticalLineTo(5.0f)
                        close()
                    }
                }
            }
            val OpenInNew: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.OpenInNew", autoMirror = true) {
                    materialPath {
                        moveTo(19.0f, 19.0f)
                        horizontalLineTo(5.0f)
                        verticalLineTo(5.0f)
                        horizontalLineToRelative(7.0f)
                        verticalLineTo(3.0f)
                        horizontalLineTo(5.0f)
                        curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-7.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(7.0f)
                        close()
                        moveTo(14.0f, 3.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(3.59f)
                        lineToRelative(-9.83f, 9.83f)
                        lineToRelative(1.41f, 1.41f)
                        lineTo(19.0f, 6.41f)
                        verticalLineTo(10.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineTo(3.0f)
                        horizontalLineToRelative(-7.0f)
                        close()
                    }
                }
            }
            val Sort: ImageVector by lazy {
                materialIcon(name = "AutoMirrored.Filled.Sort", autoMirror = true) {
                    materialPath {
                        moveTo(3.0f, 18.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineToRelative(-2.0f)
                        lineTo(3.0f, 16.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(3.0f, 6.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(18.0f)
                        lineTo(21.0f, 6.0f)
                        lineTo(3.0f, 6.0f)
                        close()
                        moveTo(3.0f, 13.0f)
                        horizontalLineToRelative(12.0f)
                        verticalLineToRelative(-2.0f)
                        lineTo(3.0f, 11.0f)
                        verticalLineToRelative(2.0f)
                        close()
                    }
                }
            }
        }
    }
}

// ── 与上游 material-icon 生成器等价的构建工具（行为照抄，字面量已核对） ──
//
// 上游这两个内联函数在 `material-icons-core` 的源码里没有随 sources jar 发布，
// 但它们的字节码在 AAR 中可见（`ImageVector.Builder(name, 24dp, 24dp, 24f, 24f, autoMirror)` +
// `path(fill = SolidColor(Color.Black), stroke = null, strokeLineWidth = 0f,
// strokeLineCap = Butt, strokeLineJoin = Bevel, strokeLineMiter = 1f)`）。
//
// 2026-12-02 的搬迁做了逐字段对照：119 个图标与上游 `Icons.*` 的 name / viewport /
// autoMirror / 每个 PathNode 全部相等（一次性 parity 测试，用完即删）。

private fun materialIcon(
    name: String,
    autoMirror: Boolean = false,
    block: ImageVector.Builder.() -> ImageVector.Builder,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror,
).block().build()

private fun ImageVector.Builder.materialPath(
    fillAlpha: Float = 1.0f,
    strokeAlpha: Float = 1.0f,
    pathFillType: PathFillType = DefaultFillType,
    pathBuilder: PathBuilder.() -> Unit,
): ImageVector.Builder = path(
    fill = SolidColor(Color.Black),
    fillAlpha = fillAlpha,
    stroke = null,
    strokeAlpha = strokeAlpha,
    strokeLineWidth = 0f,
    strokeLineCap = StrokeCap.Butt,
    strokeLineJoin = StrokeJoin.Bevel,
    strokeLineMiter = 1f,
    pathFillType = pathFillType,
    pathBuilder = pathBuilder,
)
