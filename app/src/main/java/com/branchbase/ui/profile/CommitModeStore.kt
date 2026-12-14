package com.branchbase.ui.profile

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.settings.SettingsKeys
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.uikit.theme.CardShadowLevel

/**
 * 提交模式统一封装（对齐 commit-mode-decision-tree.md）。
 *
 * - `commitMode` / `saveCommitMode`：统一读取/保存（消除各处重复 prefs 读取）。
 * - `CommitModePickerDialog`：可复用「提交模式」选择弹窗，供「提交时」（跳过后的延迟决定）使用。
 */

/** 读取当前提交模式（null = 未配置） */
internal fun commitMode(context: Context): CommitMode? =
    SettingsKeys.prefs(context)
        .getString(SettingsKeys.COMMIT_MODE, null)
        ?.let { name -> runCatching { CommitMode.valueOf(name) }.getOrNull() }

/** 保存提交模式（固化到本地配置） */
internal fun saveCommitMode(context: Context, mode: CommitMode) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.COMMIT_MODE, mode.name).apply()
    CommitModeStore.bump()
}

/**
 * 进程级修订号（567）：每次 [saveCommitMode] 自增。
 *
 * 页面把模式读进自己的 `remember` 之后，**别处**改了模式（文件页的选择器 / 设置页 / 提交准备页）它不知道 ——
 * 回到这一页时还在用旧值（侧栏按旧模式亮起或置灰）。页面按这个修订号重读一次。
 */
internal object CommitModeStore {
    var revision by mutableIntStateOf(0)
        private set

    fun bump() {
        revision++
    }
}

/**
 * 「本地仓库」快捷入口的出现条件（2026-11-27 决策二）。
 *
 * 三条产品口径合成一个判据：**本地管理开着，或者盘上还留着仓库**。
 *
 * - 没开本地管理、盘上也没有仓库 → 不出现（此时点进去只有空态「暂无本地仓库」，
 *   而「先选提交模式」才是当前该做的事，提前给一条空页只是噪音）；
 * - 本地管理开着 → 出现，哪怕还没拉过仓库 —— 这个入口本身就是「去拉一份」的路；
 * - 关掉了本地管理、但仓库还在 → 仍然出现：关模式不删仓库，
 *   没有入口等于把用户已经拉下来的副本藏起来。
 *
 * 纯函数（不碰 Context），单测见 `LocalRepoShortcutTest`。
 */
internal fun showLocalRepoShortcut(mode: CommitMode?, repoCount: Int): Boolean =
    mode == CommitMode.LOCAL_REPO || repoCount > 0

/**
 * 可复用「提交模式」选择面板（提交时用；2026-11-29 起与设置页同一套卡面，D-t）。
 *
 * 原来是 `AlertDialog` + 单选圆点 —— 同一个概念在三个地方三张脸。现在换成
 * `ModalBottomSheet` + 与设置页相同的浮层卡（选中 = 该档色描边、圆点同色），
 * 调用点一行不用改（签名不变）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommitModePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (CommitMode) -> Unit,
) {
    var selected by remember { mutableStateOf<CommitMode?>(null) }
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.label_choose_commit_mode),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))

            CommitMode.entries.forEach { m ->
                val accent = when (m) {
                    CommitMode.SINGLE_FILE -> Primer.Blue500
                    CommitMode.MULTI_FILE -> Primer.Purple500
                    CommitMode.LOCAL_REPO -> Primer.Green500
                }
                val shape = RoundedCornerShape(12.dp)
                val isOn = selected == m
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                        .cardShadow(level = CardShadowLevel.Subtle, shape = shape)
                        .clip(shape)
                        .background(Primer.BackgroundPrimary)
                        .border(
                            width = if (isOn) 1.5.dp else 1.dp,
                            color = if (isOn) accent else Color.Transparent,
                            shape = shape,
                        ),
                ) {
                    ModeOptionRow(
                        label = stringResource(m.titleRes),
                        desc = stringResource(m.descRes),
                        selected = isOn,
                        drawSelectionBackground = false,
                        pressFeedback = false,
                        selectedDot = accent,
                        onClick = { selected = m },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { selected?.let(onConfirm) },
                    enabled = selected != null,
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.action_ok)) }
            }
        }
    }
}
