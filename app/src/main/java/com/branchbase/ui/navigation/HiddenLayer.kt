package com.branchbase.ui.navigation

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * 保活层里**不是当前页**的那些层：语义 / 指针 / 焦点三路一起隔离（issue #3 P1-9）。
 *
 * ## 为什么需要它：视觉隐藏 ≠ 交互隐藏
 *
 * [TabSwitcher] 与 [SpringCoverSwitcher] 都是**保活**的：访问过的页面留在组合树里，
 * 切换只改可见性。隐藏层此前只做了一件事 —— `drawWithContent { if (alpha > …) drawContent() }`
 * （[KeepAliveTab] / `CoverLayer` 的「隐藏后不再绘制」）。于是隐藏页仍然：
 *
 * 1. **在无障碍树里**：读屏顺着节点树能读到别的 Tab 的按钮、标题、列表项，
 *    用户听到的是一屏并不存在的内容；
 * 2. **在命中测试里**：隐藏层与当前页是同尺寸的兄弟。当前页在这一点的子树上**没有**触碰节点时
 *    （大片背景、页内留白、骨架），命中测试会落到它下面的隐藏层 —— 点一下就触发了
 *    另一个 Tab 里的按钮；滑动会滚另一个 Tab 的列表。
 * 3. **在焦点系统里**：键盘 / 辅助设备的焦点遍历按布局树走，隐藏页里的 `clickable` / 输入框
 *    照样能被聚焦；切走时若输入框还持有焦点，键盘会留在没有内容的页面上。
 *
 * ## 三条隔离各管一段，缺一条就漏
 *
 * | 通道 | 手段 | 为什么是这个手段 |
 * |---|---|---|
 * | 读屏 | `clearAndSetSemantics { }` | 把这层子树的语义**整棵清掉**（不是加个说明），读屏读到的是「这里什么都没有」；隐藏页自己的 `semantics` / `selectable` / 输入框语义一并消失，恢复可见时按同一条件还原 |
 * | 指针 | `pointerInput` 在 **`PointerEventPass.Initial`**（根 → 叶，先于任何子节点识别器）把每个 `change` 标记为已消费 | `clickable` / `detectTapGestures` 的 `awaitFirstDown(requireUnconsumed = true)` 会跳过已消费的按下；`scrollable` / `draggable` 的 `awaitPointerSlopOrCancellation` 看到 `isConsumed` 直接取消 —— 点按与滑动一起挡住。**不能只拦降下的那一下**：拖动识别器不看按下、只看位移有没有被消费 |
 * | 焦点 | `focusProperties { canFocus = false }` | Compose 的焦点目标沿祖先链收集 `FocusProperties`，直到最近的 `focusTarget`；于是这层里的每个焦点目标读到的 `canFocus` 都是 false，既拿不到新焦点（`requestFocus` / 遍历都跳不过去），已在焦点上的也会被清掉（`grantFocus` 观察这个读，翻转即清焦） |
 *
 * ## 为什么不是「隐藏页 uncompose」
 *
 * 保活的全部价值就是**不重建**：组合、`remember`、滚动位置、已解析的数据都原地留着
 * （见 [TabSwitcher] 的类注释）。`if (active) content()` 会把它们连同滚动位置一起丢掉，
 * 切回来就是「重进一次页面」—— 那正是 1.0.57 之前的老问题。所以隔离必须在**同一棵组合树**里做，
 * 只摘交互，不摘组合。
 *
 * ## 边界
 *
 * - 只在**非当前层**上加；当前层原样返回，不引入任何额外节点（命中测试、语义、焦点一律不动）；
 * - 指针拦截只在本层被命中时才有机会消费 —— 当前页在该点的子树上真有触碰节点时，命中测试
 *   根本不会走到下面这层（Compose 默认不共享指针：`sharePointerInputWithSiblings = false`）；
 * - 覆盖过渡期间被盖住的那一页（`visible = true`）同样按非当前层处理：它已经在退场，
 *   不该再接受新的点按（这正是「退场旧页抢返回键」在指针通道上的同一条纪律）。
 */
internal fun Modifier.hiddenLayerIsolation(isCurrent: Boolean): Modifier =
    if (isCurrent) {
        this
    } else {
        this
            .clearAndSetSemantics { }
            .focusProperties { canFocus = false }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
    }
