package com.branchbase.uikit.rail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * 侧栏的语义入口（TalkBack）。
 *
 * ## 为什么单独一个文件
 *
 * 语义是「读屏读到的是什么」，与版式、动效是两件事；放一处，改一处不会顺手动到另一处。
 * 全部入口都在这里，容器与各宿主不各自拼 `semantics {}`。
 *
 * ## 三类按钮读法不同
 *
 * | 类型 | 语义 | 读屏读到什么 |
 * |---|---|---|
 * | 组件型（② 段） | [railTab]（`Role.Tab` + selected） | 「已选中 / 未选中」—— 与「选中 = 该组件页正开着」是同一句话 |
 * | 动作型（③ 段） | [railActionClick]（不加 selected） | 只有名字与「点按」 |
 * | 开关型（① 段） | [railSwitch]（`Role.Switch` + toggleable） | 「开 / 关」，与选中态读法不同 |
 *
 * tablist 的语义由容器在 ② 段那一层挂 `Modifier.selectableGroup()`（`Role` 里没有 tablist 这个角色）。
 */

/** 组件型按钮：一枚 tab，选中态由 `selectable` 的 selected 语义表达。 */
fun Modifier.railTab(selected: Boolean, onClick: () -> Unit): Modifier =
    this.selectable(selected = selected, role = Role.Tab, onClick = onClick)

/** 动作型按钮：只有名字与「点按」，**不加** selected 语义。 */
fun Modifier.railActionClick(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/** 开关型固定件：读屏读「开 / 关」。 */
fun Modifier.railSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit): Modifier =
    this.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)

/**
 * 握柄：能拖动的按钮。
 *
 * 读屏下拖动不可用，所以**激活**走语义动作（[onActivate]）；换边的非拖动出口在设置项里，由宿主提供。
 * [description] 随状态换（展开 / 收起），并把收起态的徽标说明折进来。
 */
fun Modifier.railHandleSemantics(description: String, onActivate: () -> Unit): Modifier =
    this.semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = description
        onClick { onActivate(); true }
    }

/**
 * 不可用的项（`available = false` / `enabled = false`）：读屏**必须能读到原因**。
 *
 * 配合「点击必须有事发生」：容器按下不可用的项时给一条瞬时提示，不做成静默的死按钮。
 */
fun Modifier.railUnavailableReason(reason: String): Modifier =
    if (reason.isBlank()) this else this.semantics { stateDescription = reason }

/** 组件页：语义上是一个带标题的区域（焦点不逃到正文由宿主隔离）。 */
fun Modifier.railPaneTitle(title: String): Modifier =
    if (title.isBlank()) this else this.semantics { paneTitle = title }

/** 把一整块内容合并成一个读屏节点，并给它一个完整的读屏名（状态胶囊用）。 */
fun Modifier.railDescription(description: String): Modifier =
    if (description.isBlank()) this else this.semantics(mergeDescendants = true) { contentDescription = description }

/** 纯装饰内容：整棵子树不进无障碍树（状态胶囊里的图标与两行字，完整状态由读屏名给出）。 */
fun Modifier.railDecorative(): Modifier = this.clearAndSetSemantics { }
