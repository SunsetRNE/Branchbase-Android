package com.branchbase.ui.update

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.core.update.STABLE_APPLICATION_ID
import com.branchbase.core.update.UpdateInterval
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.UpdateTrackChoice
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.settings.ActionRow
import com.branchbase.ui.settings.ChoiceRow
import com.branchbase.ui.settings.InfoRow
import com.branchbase.ui.settings.NavRow
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.ui.settings.SwitchRow
import com.branchbase.ui.settings.setUpdateCheckInterval
import com.branchbase.ui.settings.setUpdateFollow
import com.branchbase.ui.settings.setUpdateTrack
import com.branchbase.ui.settings.updateCheckInterval
import com.branchbase.ui.settings.updateFollow
import com.branchbase.ui.settings.updateTrack
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 设置 → 更新（规格 `docs/specs/update-feed-design.md` §5.4）。
 *
 * 追更关掉时，依赖它的行**不出现**（不是置灰）：关掉后入口消失、开关行留着是正常的
 * （`modules-design.md` §0.7）。这一页只放已经落地的能力 —— 事件推送 / 自动更新 / 静默安装 /
 * 通道各自随批次进来（规格 §11）。
 */
@Composable
fun UpdateSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var follow by remember { mutableStateOf(updateFollow(context)) }
    var track by remember { mutableStateOf(updateTrack(context)) }
    var interval by remember { mutableStateOf(updateCheckInterval(context)) }
    var showIntervals by remember { mutableStateOf(false) }
    val manual by UpdateRuntime.manual.collectAsState()
    val isStable = context.packageName == STABLE_APPLICATION_ID

    // 上次「检查更新」的结论只在这一页有效：离开就清掉，回来时那一行是干净的。
    DisposableEffect(Unit) { onDispose { UpdateRuntime.resetManual() } }

    // 行数：追更 / [节奏] / [定时] / 检查更新 / 当前版本 —— 最后一行不画分隔线。
    val rowCount = 3 + (if (follow) (if (isStable) 1 else 2) else 0)
    var row = 0

    Column(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.settings_update), onBack)
        SettingsSection {
            SwitchRow(
                icon = BranchbaseIcons.Filled.NewReleases,
                tint = TintRole.ACCENT,
                name = stringResource(R.string.label_update_follow),
                sub = stringResource(R.string.note_update_follow),
                checked = follow,
                onCheckedChange = {
                    follow = it
                    setUpdateFollow(context, it)
                },
                divider = ++row < rowCount,
            )
            if (follow) {
                // 正式包只有一条轨道，没有节奏可选。
                if (!isStable) {
                    ChoiceRow(
                        icon = BranchbaseIcons.Filled.History,
                        name = stringResource(R.string.label_update_track),
                        options = listOf(
                            UpdateTrackChoice.EVERY_COMMIT to
                                stringResource(R.string.option_update_track_every_commit),
                            UpdateTrackChoice.FORMAL_RELEASE to
                                stringResource(R.string.option_update_track_formal_release),
                        ),
                        selected = track,
                        onSelect = {
                            track = it
                            setUpdateTrack(context, it)
                        },
                        divider = ++row < rowCount,
                    )
                }
                NavRow(
                    icon = BranchbaseIcons.Filled.Schedule,
                    name = stringResource(R.string.label_update_interval),
                    value = stringResource(interval.labelRes),
                    onClick = { showIntervals = true },
                    divider = ++row < rowCount,
                )
            }
            ActionRow(
                icon = BranchbaseIcons.Filled.Sync,
                name = stringResource(R.string.label_check_update),
                // 反馈贴着操作发生（规范 settings-design.md §6.4）：结果就显示在这一行。
                hint = when (manual) {
                    UpdateRuntime.ManualState.CHECKING -> stringResource(R.string.state_update_checking)
                    UpdateRuntime.ManualState.UP_TO_DATE -> stringResource(R.string.state_update_up_to_date)
                    UpdateRuntime.ManualState.FAILED -> stringResource(R.string.state_update_fetch_failed)
                    UpdateRuntime.ManualState.IDLE -> null
                },
                onClick = { UpdateRuntime.checkNow(context) },
                divider = ++row < rowCount,
            )
            InfoRow(
                icon = BranchbaseIcons.Filled.Info,
                name = stringResource(R.string.label_current_version),
                value = BuildConfig.STANDARD_VERSION,
                divider = ++row < rowCount,
                onCopy = { copyToClipboard(context, it) },
            )
        }
    }

    if (showIntervals) {
        IntervalSheet(
            selected = interval,
            onSelect = {
                interval = it
                setUpdateCheckInterval(context, it)
                showIntervals = false
            },
            onDismiss = { showIntervals = false },
        )
    }
}

/** 9 档间隔：设置只有两级，L2 不能再挂 L3，所以用底部面板承载（规格 §5.4）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntervalSheet(
    selected: UpdateInterval,
    onSelect: (UpdateInterval) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            UpdateInterval.entries.forEach { option ->
                ModeOptionRow(
                    label = stringResource(option.labelRes),
                    desc = null,
                    selected = option == selected,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

private val UpdateInterval.labelRes: Int
    get() = when (this) {
        UpdateInterval.MIN_30 -> R.string.option_update_interval_30m
        UpdateInterval.HOUR_1 -> R.string.option_update_interval_1h
        UpdateInterval.HOUR_3 -> R.string.option_update_interval_3h
        UpdateInterval.HOUR_6 -> R.string.option_update_interval_6h
        UpdateInterval.HOUR_12 -> R.string.option_update_interval_12h
        UpdateInterval.HOUR_24 -> R.string.option_update_interval_24h
        UpdateInterval.HOUR_72 -> R.string.option_update_interval_72h
        UpdateInterval.WEEK_1 -> R.string.option_update_interval_week
        UpdateInterval.MONTH_1 -> R.string.option_update_interval_month
    }

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("version", text))
    Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
}
