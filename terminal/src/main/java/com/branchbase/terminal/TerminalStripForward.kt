package com.branchbase.terminal

/**
 * 终端顶部留白里的触摸往哪里送（纯几何，JVM 可单测）。
 *
 * 选区起点在第 0 行时，termlib 把起点手柄（24dp 的圆盘）整个画在网格上方。页面给终端留了同样高的
 * 顶部留白让圆盘有地方画，但 termlib 的触摸节点从网格顶边才开始，落在留白里的触摸它收不到
 * （真机复现：按圆盘没反应，按圆盘正下方的文字能拖）。
 *
 * 办法：一次手势的落点要是在留白里，就把这根手指的纵坐标**夹在网格顶边**（`max(y, bottom)`）。
 * 留白里的每个位置都落在第 0 行顶边那一线上，离手柄圆心最近，整段圆盘都在命中范围里；
 * 网格顶边以下原样不动，所以手指一旦进了网格，行列照实际位置算；越往上（进了顶栏）也停在顶边。
 * 映射连续、没有跳变：留白里起手的滚动手势只是前 24dp 的竖向位移不起作用。
 *
 * 坐标都是窗口坐标（`LayoutCoordinates.positionInWindow()` 与 `MotionEvent` 同一套）。
 */
class TerminalStripForward(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
) {
    /** 留白是否真的存在（宽高都为正）。 */
    val isValid: Boolean get() = right > left && bottom > top

    /** 落点是否在留白里。 */
    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom

    /** 这根手指的纵坐标该是多少：网格顶边以下不动，以上一律停在顶边。 */
    fun mapY(y: Float): Float = if (y < bottom) bottom else y
}
