package com.branchbase.ui.repository

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.uikit.rail.RailHintCard
import com.branchbase.uikit.rail.RailOverlayActions
import com.branchbase.uikit.rail.RailOverlayAnchor
import com.branchbase.uikit.rail.RailOverlayCard
import com.branchbase.uikit.rail.RailOverlayGeometry
import com.branchbase.uikit.rail.RailOverlayTextRow
import com.branchbase.uikit.rail.RailOverlayTitle
import kotlinx.coroutines.delay

/**
 * Git 宿主的**根层覆盖物**：提示条 + 「组织禁用复刻」的原因弹层 + 推送链路的两个弹窗。
 *
 * 556：从 `GitRailContribution` 里拆出来，由根层宿主（`ui/rail/SideRailHost.kt`）自己调 ——
 * 贡献声明（组件 / 动作 / 状态牌）与覆盖物是两件事，宿主要分别决定它们画在哪一层。
 *
 * 559：改由宿主经容器的 `hostOverlay` 槽调用 —— 槽在容器根 Box 的**最后**组合，所以覆盖物画在**正文之上**
 * （此前在正文之前组合，提示条自 482 起一直被正文的不透明底色盖住）。[geometry] 由容器量好：
 * 提示条贴侧轨内侧、抬在同一条让位线上，不再自己读让位 local。
 *
 * 562：三个弹窗全部是根层自绘的贴轨弹窗卡（`RailOverlayCard(modal = true)`），这一层不再有独立窗口。
 */
@Composable
internal fun BoxScope.GitRailOverlays(host: GitRailHost, geometry: RailOverlayGeometry) {
    val hint = host.hint
    if (hint != null) {
        LaunchedEffect(hint) {
            val ms = hint.autoDismissMs
            if (ms != null) {
                delay(ms)
                host.dismissHint()
            }
        }
        RailHintCard(
            geometry = geometry,
            text = hint.text,
            actionLabel = hint.actionLabel,
            onAction = hint.onAction,
            onDismiss = host::dismissHint,
            maxLines = 3,
        )
    }
    val disabled = host.disabledReason
    if (disabled != null) {
        GitRailDisabledCard(reason = disabled, onDismiss = host::dismissDisabled, geometry = geometry)
    }
    host.pushFlow?.let { GitRailPushDialogs(it, geometry) }
}

/**
 * 「组织禁用复刻」的原因弹层（562）：一句原因 + 一枚「取消」，**不给假出口**。
 *
 * 此前是 `AlertDialog`（独立窗口）；现在与推送链路的两个弹窗同一套载体。返回键由根层宿主交给
 * `GitRailHost.onModalBack()`；弹层打开时焦点落在唯一的按钮上。
 */
@Composable
private fun BoxScope.GitRailDisabledCard(
    reason: String,
    onDismiss: () -> Unit,
    geometry: RailOverlayGeometry,
) {
    val title = stringResource(R.string.state_fork_disabled)
    val dismissFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { dismissFocus.requestFocus() } }
    RailOverlayCard(
        geometry = geometry,
        anchor = RailOverlayAnchor.Bottom,
        paneTitle = title,
        onDismiss = onDismiss,
        modal = true,
    ) {
        RailOverlayTitle(title)
        RailOverlayTextRow(reason, divider = false)
        RailOverlayActions {
            TextButton(onClick = onDismiss, modifier = Modifier.focusRequester(dismissFocus)) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}
