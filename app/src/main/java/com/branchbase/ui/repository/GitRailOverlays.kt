package com.branchbase.ui.repository

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.uikit.rail.RailHintCard
import com.branchbase.uikit.rail.RailOverlayGeometry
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
        AlertDialog(
            onDismissRequest = host::dismissDisabled,
            title = { Text(stringResource(R.string.state_fork_disabled)) },
            text = { Text(disabled) },
            confirmButton = {
                TextButton(onClick = host::dismissDisabled) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    host.pushFlow?.let { GitRailPushDialogs(it, geometry) }
}
