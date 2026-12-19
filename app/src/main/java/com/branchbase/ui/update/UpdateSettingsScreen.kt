package com.branchbase.ui.update

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.core.root.RootAccess
import com.branchbase.core.update.ChannelOption
import com.branchbase.core.update.InstallMethod
import com.branchbase.core.update.STABLE_APPLICATION_ID
import com.branchbase.core.update.TRACK_STABLE
import com.branchbase.core.update.UpdateAuto
import com.branchbase.core.update.UpdateInstall
import com.branchbase.core.update.UpdateInterval
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.ShizukuInstaller
import com.branchbase.core.update.UpdateWorker
import com.branchbase.core.update.UpdateTrackChoice
import com.branchbase.core.update.channelOptions
import com.branchbase.core.update.currentChannel
import com.branchbase.core.update.installOrder
import com.branchbase.downloader.NotificationPermission
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.settings.ActionRow
import com.branchbase.ui.settings.ChoiceRow
import com.branchbase.ui.settings.InfoRow
import com.branchbase.ui.settings.NavRow
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.ui.settings.SwitchRow
import com.branchbase.ui.settings.UpdateInstallRuntime
import com.branchbase.ui.settings.setUpdateCheckInterval
import com.branchbase.ui.settings.setUpdateEventsPush
import com.branchbase.ui.settings.setUpdateFollow
import com.branchbase.ui.settings.setUpdateTrack
import com.branchbase.ui.settings.updateCheckInterval
import com.branchbase.ui.settings.updateEventsPush
import com.branchbase.ui.settings.updateFollow
import com.branchbase.ui.settings.updateTrack
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 设置 → 更新（规格 `docs/specs/update-feed-design.md` §5.4）。
 *
 * 追更关掉时，依赖它的行**不出现**（不是置灰）：关掉后入口消失、开关行留着是正常的
 * （`modules-design.md` §0.7）。
 *
 * ## 这一页不画行间分隔线
 *
 * 2026-12-16 真机验收，用户裁决「干脆保持第二张图」：行与行之间不画线，整页是一张干净的卡。
 * （原先按「最后一行不画」计数，被状态变化单独重组后计数不归零，线会整页消失 —— 现在直接不画。）
 */
@Composable
fun UpdateSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var follow by remember { mutableStateOf(updateFollow(context)) }
    var track by remember { mutableStateOf(updateTrack(context)) }
    var interval by remember { mutableStateOf(updateCheckInterval(context)) }
    // 自动更新走运行时真源：静默安装开关在「设备特权」页也有一份，自动更新在这里被关掉时那一行要立刻变成不可用
    val auto by UpdateInstallRuntime.auto.collectAsState()
    val silent by UpdateInstallRuntime.silent.collectAsState()
    // 「安装方式」卡片槽（settings-design §二十七）：自动档落在当前可用的最高一档，手动档以用户选的为准
    val method by UpdateInstallRuntime.method.collectAsState()
    // 「应用不在前台时直接拉起安装器」（规格 §6.3，2026-12-19 用户裁决）：默认关
    val backgroundDirect by UpdateInstallRuntime.backgroundDirect.collectAsState()
    // 全屏通知有没有授予：从授权页返回（ON_RESUME）时重新读一次，否则用户授权了回来这里还写着「未授予」
    var canFullScreen by remember { mutableStateOf(UpdateInstallNotifications.canUseFullScreenIntent(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canFullScreen = UpdateInstallNotifications.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val rootEnabled by RootAccess.enabled.collectAsState()
    val rootState by RootAccess.state.collectAsState()
    val shizuku by ShizukuInstaller.state.collectAsState()
    var showMethods by remember { mutableStateOf(false) }
    val effectiveMethod = installOrder(
        preferred = method,
        rootUsable = rootEnabled && rootState == RootAccess.State.GRANTED,
        adbReady = shizuku == ShizukuInstaller.State.READY,
    ).first()
    val effectiveLabel = stringResource(effectiveMethod.labelRes)
    var eventsPush by remember { mutableStateOf(updateEventsPush(context)) }
    var showIntervals by remember { mutableStateOf(false) }
    // 通知权限只在用户主动表态时申请一次（规格 §5.3）：这里就是「打开重大事件推送」那一刻。
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var showChannels by remember { mutableStateOf(false) }
    val manual by UpdateRuntime.manual.collectAsState()
    val eventsManual by UpdateRuntime.eventsManual.collectAsState()
    val feed by UpdateRuntime.feed.collectAsState()
    val isStable = context.packageName == STABLE_APPLICATION_ID

    // 这一程还没拉过清单时，通道一行先读缓存。
    LaunchedEffect(Unit) { UpdateRuntime.loadCached(context) }
    // root 的被动检测（**不执行 su**）：「安装方式」那一行要知道 root 此刻算不算可用
    LaunchedEffect(Unit) { RootAccess.refresh(context) }
    // 上次「检查更新」的结论只在这一页有效：离开就清掉，回来时那一行是干净的。
    DisposableEffect(Unit) { onDispose { UpdateRuntime.resetManual() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.settings_update), onBack) { pv ->
            Column(Modifier.fillMaxSize().padding(pv)) {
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
                            // 周期任务跟着总闸走：开 → 按当前间隔排上，关 → 撤掉（规格 §7）。
                            UpdateWorker.schedule(context)
                            // 刚打开就按现有清单出一次结论，别等下一次冷启动。
                            if (it) UpdateRuntime.refreshIfDue(context)
                        },
                        divider = false,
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
                                divider = false,
                            )
                        }
                        NavRow(
                            icon = BranchbaseIcons.Filled.Schedule,
                            name = stringResource(R.string.label_update_interval),
                            value = stringResource(interval.labelRes),
                            onClick = { showIntervals = true },
                            divider = false,
                        )
                        SwitchRow(
                            icon = BranchbaseIcons.Filled.Notifications,
                            name = stringResource(R.string.label_update_events_push),
                            sub = stringResource(R.string.note_update_events_push),
                            checked = eventsPush,
                            onCheckedChange = { enabled ->
                                eventsPush = enabled
                                setUpdateEventsPush(context, enabled)
                                // 没授权就静默不发，也不反复问（规格 §5.3）。
                                if (enabled && NotificationPermission.canRequest(context)) {
                                    runCatching { notificationPermission.launch(NotificationPermission.PERMISSION) }
                                }
                            },
                            divider = false,
                        )
                        // 事件有自己的检查入口（规格 §5.4）：只查事件，有就直接弹详情；「检查更新」不再弹事件。
                        ActionRow(
                            icon = BranchbaseIcons.Filled.Sync,
                            name = stringResource(R.string.label_check_events),
                            // 反馈贴着操作发生（规范 settings-design.md §6.4）：结果就显示在这一行。
                            hint = when (eventsManual) {
                                UpdateRuntime.EventsManualState.CHECKING -> stringResource(R.string.state_update_checking)
                                UpdateRuntime.EventsManualState.NONE -> stringResource(R.string.state_events_none)
                                UpdateRuntime.EventsManualState.FAILED -> stringResource(R.string.state_update_fetch_failed)
                                UpdateRuntime.EventsManualState.IDLE -> null
                            },
                            onClick = { UpdateRuntime.checkEventsNow(context) },
                            divider = false,
                        )
                        ChoiceRow(
                            icon = BranchbaseIcons.Filled.Download,
                            name = stringResource(R.string.label_update_auto),
                            options = listOf(
                                UpdateAuto.OFF to stringResource(R.string.option_update_auto_off),
                                UpdateAuto.WIFI_ONLY to stringResource(R.string.option_update_auto_wifi),
                                UpdateAuto.ALWAYS to stringResource(R.string.option_update_auto_always),
                            ),
                            selected = auto,
                            onSelect = { UpdateInstallRuntime.setAuto(context, it) },
                            divider = false,
                        )
                        // 静默安装只挂在自动更新下面（规格 §5.4）：自动更新关着时没有「不弹窗」的安装可言。
                        if (auto != UpdateAuto.OFF) {
                            SilentInstallRow()
                        }
                    }
                    NavRow(
                        icon = BranchbaseIcons.Filled.Lock,
                        name = stringResource(R.string.label_update_channel),
                        // 通道是「状态」不是「配置」：跟着安装包走，不落盘（规格 §5.6）。
                        statusChip = {
                            ChannelChip(stringResource(currentChannel(feed, context.packageName).channelLabelRes))
                        },
                        onClick = { showChannels = true },
                        divider = false,
                    )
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
                        divider = false,
                    )
                    InfoRow(
                        icon = BranchbaseIcons.Filled.Info,
                        name = stringResource(R.string.label_current_version),
                        value = BuildConfig.STANDARD_VERSION,
                        divider = false,
                        onCopy = { copyToClipboard(context, it) },
                    )
                }

            // 「安装方式」卡片槽（§二十七）：静默安装开着才出现；单独一张卡
            if (follow && auto != UpdateAuto.OFF && silent) {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Tune,
                        name = stringResource(R.string.label_install_method),
                        value = if (method == InstallMethod.AUTO) {
                            stringResource(R.string.value_install_method_auto, effectiveLabel)
                        } else {
                            effectiveLabel
                        },
                        onClick = { showMethods = true },
                        divider = false,
                    )
                }
            }
            }
        }
    }

    if (showIntervals) {
        IntervalSheet(
            selected = interval,
            onSelect = {
                interval = it
                setUpdateCheckInterval(context, it)
                // 改档 → 按新间隔重排周期任务（规格 §7）。
                UpdateWorker.schedule(context)
                showIntervals = false
            },
            onDismiss = { showIntervals = false },
        )
    }

    if (showChannels) {
        ChannelSheet(
            options = channelOptions(feed, context.packageName),
            onInstall = { option ->
                showChannels = false
                val target = option.track ?: return@ChannelSheet
                val installed = installedVersionCode(context, option.applicationId)
                if (installed != null && installed >= target.versionCode) {
                    Toast.makeText(context, R.string.note_channel_up_to_date, Toast.LENGTH_SHORT).show()
                } else {
                    // 跨通道 = 并排安装：下载、校验（目标通道那把钥匙）、拉起系统安装器（规格 §5.6 / §6）。
                    UpdateInstall.download(
                        context,
                        option.applicationId,
                        target,
                        context.getString(R.string.update_download_title, target.versionName, target.versionCode),
                    )
                }
            },
            onDismiss = { showChannels = false },
        )
    }

    if (showMethods) {
        InstallMethodSheet(
            selected = method,
            effectiveLabel = effectiveLabel,
            backgroundDirect = backgroundDirect,
            canFullScreen = canFullScreen,
            onBackgroundDirect = { UpdateInstallRuntime.setBackgroundDirect(context, it) },
            onGrantFullScreen = {
                UpdateInstallNotifications.fullScreenIntentSettings(context)?.let { intent ->
                    runCatching { context.startActivity(intent) }
                }
            },
            onSelect = {
                UpdateInstallRuntime.setMethod(context, it)
                showMethods = false
            },
            onDismiss = { showMethods = false },
        )
    }
}

/** 「安装方式」面板：四档单选 + 「应用不在前台时直接拉起安装器」（规格 §5.4 / §6.3；与间隔 / 通道同一套底部面板）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstallMethodSheet(
    selected: InstallMethod,
    effectiveLabel: String,
    backgroundDirect: Boolean,
    canFullScreen: Boolean,
    onBackgroundDirect: (Boolean) -> Unit,
    onGrantFullScreen: () -> Unit,
    onSelect: (InstallMethod) -> Unit,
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
            ModeOptionRow(
                label = stringResource(R.string.option_install_method_auto, effectiveLabel),
                desc = stringResource(R.string.note_install_method_auto),
                selected = selected == InstallMethod.AUTO,
                onClick = { onSelect(InstallMethod.AUTO) },
            )
            listOf(InstallMethod.ROOT, InstallMethod.ADB, InstallMethod.INSTALLER).forEach { method ->
                ModeOptionRow(
                    label = stringResource(method.labelRes),
                    desc = stringResource(method.noteRes),
                    selected = selected == method,
                    onClick = { onSelect(method) },
                )
            }
            // 2026-12-19（§6.3）：应用不在前台时怎么拉起安装器。默认关 —— 横幅 + 「安装」按钮。
            SwitchRow(
                name = stringResource(R.string.label_install_background_direct),
                sub = stringResource(R.string.note_install_background_direct),
                checked = backgroundDirect,
                onCheckedChange = onBackgroundDirect,
            )
            if (backgroundDirect && !canFullScreen) {
                // 开关开着但没授予「全屏通知」：全屏意图只会退化成横幅，等于没开 —— 如实说，并给去授权的入口
                ActionRow(
                    icon = BranchbaseIcons.Filled.Notifications,
                    name = stringResource(R.string.note_full_screen_intent_missing),
                    hint = stringResource(R.string.action_grant),
                    onClick = onGrantFullScreen,
                    divider = false,
                )
            }
        }
    }
}

private val InstallMethod.labelRes: Int
    get() = when (this) {
        InstallMethod.AUTO -> R.string.option_install_method_auto
        InstallMethod.ROOT -> R.string.option_install_method_root
        InstallMethod.ADB -> R.string.option_install_method_adb
        InstallMethod.INSTALLER -> R.string.option_install_method_installer
    }

private val InstallMethod.noteRes: Int
    get() = when (this) {
        InstallMethod.AUTO -> R.string.note_install_method_auto
        InstallMethod.ROOT -> R.string.note_install_method_root
        InstallMethod.ADB -> R.string.note_install_method_adb
        InstallMethod.INSTALLER -> R.string.note_install_method_installer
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

/** 通道面板：正式 + Beta 两行（规格 §5.6）。当前通道选中并带锁；另一个通道的动作是并排安装。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelSheet(
    options: List<ChannelOption>,
    onInstall: (ChannelOption) -> Unit,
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
            options.forEach { option ->
                ModeOptionRow(
                    label = stringResource(option.channel.channelLabelRes),
                    desc = when {
                        option.current -> stringResource(R.string.note_channel_locked)
                        option.track == null -> stringResource(R.string.note_channel_unavailable)
                        else -> stringResource(
                            R.string.note_channel_side_by_side,
                            option.track.versionName,
                            option.track.versionCode,
                        )
                    },
                    selected = option.current,
                    trailing = if (option.current) {
                        {
                            Icon(
                                BranchbaseIcons.Filled.Lock,
                                contentDescription = null,
                                tint = Primer.TextTertiary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = { if (!option.current) onInstall(option) },
                )
            }
        }
    }
}

/** 通道行的值列：小锁 + 通道名（与 [com.branchbase.ui.settings.StatusChip] 的中性档同一套配色）。 */
@Composable
private fun ChannelChip(text: String) {
    Row(
        Modifier
            .background(Primer.Gray150, RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            BranchbaseIcons.Filled.Lock,
            contentDescription = null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(11.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextTertiary,
            maxLines = 1,
        )
    }
}

private val String?.channelLabelRes: Int
    get() = when (this) {
        TRACK_STABLE -> R.string.channel_stable
        "beta" -> R.string.channel_beta
        "dev" -> R.string.channel_dev
        "test" -> R.string.channel_test
        "perf" -> R.string.channel_perf
        else -> R.string.channel_unknown
    }

/** 另一个通道在本机已装的版本码；没装或读不到返回 null。 */
private fun installedVersionCode(context: Context, applicationId: String): Int? = runCatching {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(applicationId, 0).versionCode
}.getOrNull()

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
