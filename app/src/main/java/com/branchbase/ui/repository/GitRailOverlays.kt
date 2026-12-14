package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.cardShadow
import kotlinx.coroutines.delay

/**
 * Git 宿主的**根层覆盖物**：提示条 + 「组织禁用复刻」的原因弹层 + 推送链路的两个弹窗。
 *
 * 556：从 `GitRailContribution` 里拆出来，由根层宿主（`ui/rail/SideRailHost.kt`）自己调 ——
 * 贡献声明（组件 / 动作 / 状态牌）与覆盖物是两件事，宿主要分别决定它们画在哪一层。
 */
@Composable
internal fun GitRailOverlays(host: GitRailHost) {
    val hint = host.hint
    if (hint != null) {
        LaunchedEffect(hint) {
            val ms = hint.autoDismissMs
            if (ms != null) {
                delay(ms)
                host.dismissHint()
            }
        }
        GitRailHintBar(hint = hint, onDismiss = host::dismissHint)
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
    host.pushFlow?.let { GitRailPushDialogs(it) }
}

/** 提示条与侧栏 / 组件页之间的留白（具名，不散落数字）。 */
private val HintGap = 12.dp

/**
 * 根层提示条：一句原因 + 可选的一枚主动作，点一下收起。
 *
 * 让位读根层那份 [LocalFloatingBarReservedHeight]（与侧栏 / 组件页同一条让位线，**不写死 dp**）。
 * 覆盖层的容器不挂指针（只有提示条本身可点），不会吃掉正文的触摸。
 */
@Composable
private fun GitRailHintBar(hint: GitRailHint, onDismiss: () -> Unit) {
    val reserved = LocalFloatingBarReservedHeight.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .padding(bottom = reserved + HintGap),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .cardShadow(level = CardShadowLevel.Float, shape = shape)
                .clip(shape)
                .background(Primer.Gray900)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                hint.text,
                fontSize = 12.5.sp,
                color = Primer.OnEmphasis,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val actionLabel = hint.actionLabel
            val onAction = hint.onAction
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onAction) {
                    Text(actionLabel, fontSize = 12.5.sp, color = Primer.Blue400)
                }
            }
        }
    }
}
