package com.branchbase.ui.rail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 「侧边轨道默认停靠位置」的两枚图标：**贴左 / 贴右**（598）。
 *
 * ## 为什么是自绘的，不进 `BranchbaseIcons`
 *
 * `BranchbaseIcons.kt` 是 `tools/icons/generate.py` 从 AndroidX 逐字搬来的生成文件（文件头写明
 * 「不要手工编辑」），而上游的 Material 图标里**没有**「轨道贴左 / 贴右」这一对：
 * `BorderLeft` / `BorderRight` 是虚线边框，11dp 下只剩噪点；`ArrowBack` / `ArrowForward`
 * 是 RTL 自动镜像的箭头，阿拉伯语下「左侧」会画成朝右。所以这一对单独画在这里，
 * 只给提交模式页那一行用，不动生成文件、也不进图标清单。
 *
 * ## 形状
 *
 * 一个圆角矩形（屏幕）+ 贴住一侧的实心竖条（侧栏本体：贴屏幕边一侧直角、朝正文一侧圆角，
 * 与 `SideRail` 的本体容器同一套，§2.7）。竖条与外框**并成一条粗边**而不是留缝 ——
 * 11dp 下一条 1 单位的缝不到半个 dp，画出来只是糊。
 *
 * 两条路径（外框顺时针 + 内框逆时针挖空 + 竖条顺时针）共用一个 `NonZero` 填充，
 * 所以右停靠那枚只是把 x 换成 `24 - x`、弧的扫描方向取反 —— 几何是严格镜像，
 * `RailDockRowWiringTest` 逐节点钉住这一点。
 */
object RailDockIcons {

    /** 侧栏贴屏幕左边。 */
    val Left: ImageVector by lazy { dockIcon("RailDock.Left", mirror = false) }

    /** 侧栏贴屏幕右边（[Left] 的严格镜像）。 */
    val Right: ImageVector by lazy { dockIcon("RailDock.Right", mirror = true) }

    private fun dockIcon(name: String, mirror: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black)) { dockPath(mirror) }.build()

    /** 24×24 视口里的三段轮廓；`mirror` 只改 x 与弧的扫描方向，不改任何尺寸。 */
    private fun PathBuilder.dockPath(mirror: Boolean) {
        fun x(v: Float) = if (mirror) 24f - v else v
        fun sweep(positive: Boolean) = positive != mirror

        // ① 外框：顺时针。
        moveTo(x(5f), 4f)
        horizontalLineTo(x(19f))
        arcTo(2f, 2f, 0f, false, sweep(true), x(21f), 6f)
        verticalLineTo(18f)
        arcTo(2f, 2f, 0f, false, sweep(true), x(19f), 20f)
        horizontalLineTo(x(5f))
        arcTo(2f, 2f, 0f, false, sweep(true), x(3f), 18f)
        verticalLineTo(6f)
        arcTo(2f, 2f, 0f, false, sweep(true), x(5f), 4f)
        close()

        // ② 内框：逆时针 —— 与外框反向，NonZero 下挖成 2 单位的框线。
        moveTo(x(5f), 6f)
        verticalLineTo(18f)
        horizontalLineTo(x(19f))
        verticalLineTo(6f)
        close()

        // ③ 侧栏本体：贴边一侧与外框同圆角、朝正文一侧 1 单位圆角，x 占 3..8（与框线并成 5 单位粗边）。
        moveTo(x(5f), 4f)
        horizontalLineTo(x(7f))
        arcTo(1f, 1f, 0f, false, sweep(true), x(8f), 5f)
        verticalLineTo(19f)
        arcTo(1f, 1f, 0f, false, sweep(true), x(7f), 20f)
        horizontalLineTo(x(5f))
        arcTo(2f, 2f, 0f, false, sweep(true), x(3f), 18f)
        verticalLineTo(6f)
        arcTo(2f, 2f, 0f, false, sweep(true), x(5f), 4f)
        close()
    }
}
