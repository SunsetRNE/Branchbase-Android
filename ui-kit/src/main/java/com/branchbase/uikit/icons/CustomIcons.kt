/*
 * 手绘图标：上游 Material 图标库里没有对应物、由本项目自己画的那些。
 *
 * ## 为什么单独一个文件
 *
 * [BranchbaseIcons] 是 `tools/icons/generate.py` 从 AndroidX 的源码逐字搬出来的，文件头写着
 * 「不要手工编辑」—— 手改会被 `BranchbaseIconsInventoryTest` 当场抓到（节点数与冻结值对不上）。
 * 自己画的图标没有上游可搬，放进那份清单会把「逐字取自上游」这个前提弄脏，所以另起一份。
 *
 * 画法与上游保持一致：24×24 网格、纯填充、单条路径、`Color.Black`（着色由调用点的 `tint` 决定）。
 * 这里的几何**不是**第三方素材，不进 `THIRD-PARTY-NOTICES.md`。
 */
package com.branchbase.uikit.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object CustomIcons {

    /**
     * 包裹箱 —— 底栏第五格「更多」。
     *
     * 等轴测的纸箱：顶面被封箱胶带分成两半（那条留白就是胶带），胶带翻过前棱、在右面上留一截。
     * 四块互不相连的填充：顶面后半、顶面前半、左面、右面。
     *
     * 为什么不画成正面平视的「盖 + 胶带缺口」：22dp 下那条缺口会被读成投币口，整只箱子像一只带槽的盒子；
     * 等轴测的三个面加顶面胶带是「包裹」最通行的画法，也和图标库里那只带盖的 `Archive`（档案箱）拉开距离。
     *
     * 网格与画法跟 [BranchbaseIcons] 一致，着色交给调用点的 `tint`。几何由 `CustomIconsTest` 钉住。
     */
    val Parcel: ImageVector by lazy {
        ImageVector.Builder(
            name = "Custom.Parcel",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            // 顶面 · 后半（胶带靠里的那一侧）
            moveTo(12.0f, 2.2f)
            lineTo(21.0f, 7.2f)
            lineTo(17.48f, 9.16f)
            lineTo(8.48f, 4.16f)
            close()
            // 顶面 · 前半
            moveTo(3.0f, 7.2f)
            lineTo(6.52f, 5.24f)
            lineTo(15.52f, 10.24f)
            lineTo(12.0f, 12.2f)
            close()
            // 左面
            moveTo(3.0f, 8.5f)
            lineTo(11.5f, 13.2f)
            lineTo(11.5f, 21.6f)
            lineTo(3.0f, 16.9f)
            close()
            // 右面（顶上被胶带咬掉一截）
            moveTo(21.0f, 8.5f)
            lineTo(17.5f, 10.44f)
            lineTo(17.5f, 13.64f)
            lineTo(15.5f, 14.74f)
            lineTo(15.5f, 11.54f)
            lineTo(12.5f, 13.2f)
            lineTo(12.5f, 21.6f)
            lineTo(21.0f, 16.9f)
            close()
        }.build()
    }

    /**
     * PR 行为流程 ——「更多」列表里那一行的入口图标（另造，不复用图标库）。
     *
     * 一条分支线（上下各一枚节点），中间横向伸出一支箭头：从分支上走出一支 PR。
     * 与同一张列表里「拉取请求」的 `CallSplit`（分叉）分工：那枚说的是「分支」，这枚说的是「从分支往前走」。
     * 三个候选里用户选了这一版（分支线 + 箭头）。
     *
     * 网格与画法跟 [BranchbaseIcons] 一致（24×24、纯填充、单条路径），着色交给调用点的 `tint`。
     * 圆用四段三次贝塞尔画；四块的方向统一（屏幕坐标里都是顺时针），重叠处在非零环绕规则下并成一块、
     * 不会互相挖空。几何由 `CustomIconsTest` 钉住。
     */
    val PrFlow: ImageVector by lazy {
        ImageVector.Builder(
            name = "Custom.PrFlow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) {
            // 上节点（圆心 5.5,4.6 · 半径 2.6）
            moveTo(8.1f, 4.6f)
            curveTo(8.1f, 6.036f, 6.936f, 7.2f, 5.5f, 7.2f)
            curveTo(4.064f, 7.2f, 2.9f, 6.036f, 2.9f, 4.6f)
            curveTo(2.9f, 3.164f, 4.064f, 2.0f, 5.5f, 2.0f)
            curveTo(6.936f, 2.0f, 8.1f, 3.164f, 8.1f, 4.6f)
            close()
            // 下节点（圆心 5.5,19.4 · 半径 2.6）
            moveTo(8.1f, 19.4f)
            curveTo(8.1f, 20.836f, 6.936f, 22.0f, 5.5f, 22.0f)
            curveTo(4.064f, 22.0f, 2.9f, 20.836f, 2.9f, 19.4f)
            curveTo(2.9f, 17.964f, 4.064f, 16.8f, 5.5f, 16.8f)
            curveTo(6.936f, 16.8f, 8.1f, 17.964f, 8.1f, 19.4f)
            close()
            // 分支线：上下两枚节点之间（两端各伸进圆里一点，保证并成一块）
            moveTo(4.4f, 4.6f)
            lineTo(6.6f, 4.6f)
            lineTo(6.6f, 19.4f)
            lineTo(4.4f, 19.4f)
            close()
            // 横向伸出的连线 + 箭头
            moveTo(5.5f, 10.5f)
            lineTo(16.6f, 10.5f)
            lineTo(16.6f, 7.2f)
            lineTo(22.0f, 11.6f)
            lineTo(16.6f, 16.0f)
            lineTo(16.6f, 12.7f)
            lineTo(5.5f, 12.7f)
            close()
        }.build()
    }
}
