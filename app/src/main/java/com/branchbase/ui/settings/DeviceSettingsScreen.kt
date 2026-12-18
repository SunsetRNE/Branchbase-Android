package com.branchbase.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.downloader.IslandVendor
import com.branchbase.downloader.NotificationCapabilities
import com.branchbase.downloader.NotificationCapability
import com.branchbase.downloader.NotificationCapabilityState
import com.branchbase.downloader.NotificationCapabilityStatus
import com.branchbase.downloader.NotificationChannels
import com.branchbase.theme.Primer
import com.branchbase.ui.log.DeviceFields
import com.branchbase.ui.log.DeviceProfile
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.rememberNotificationCapabilities
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.update.UpdateNotifications
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设备与权限（设置 → 设备与权限）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 两组：
 * - **系统通知**：五项能力各一行（通知栏 / 锁屏 / 横幅 / 灵动岛 / 静默），判定与出路在
 *   `:downloader` 的 `NotificationCapabilities`。这五行**都不是开关**：系统通知的开关全在系统手里，
 *   App 只能申请或跳系统设置 —— 用导航行 + 状态胶囊，才不会让「开了但系统没授权」变成一个骗人的开关（规范 §4.3）。
 * - **设备信息**：机型 / 系统 / 屏幕 / 内存 / 存储五行**只读**（`InfoRow`），值可复制 —— 提 Issue 时要填的那些。
 *   数据来自 [DeviceProfile] 的同一份采集（启动时写日志的那一份），这里只是再采一次、不写日志。
 */
@Composable
fun DeviceSettingsScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入设备与权限页", "Compose") }
    val context = LocalContext.current
    // 锁屏 / 横幅 / 静默是渠道属性：把 App 会发的六条渠道都纳入判定（没建过的渠道只是「读不到」）。
    // 横幅只看「本来就该弹」的提醒渠道，静默只看「本来就该响」的 —— 进度渠道按设计就是 LOW，不参与。
    val capabilities = rememberNotificationCapabilities(
        NotificationChannels(
            all = listOf(
                NotificationCapabilities.DOWNLOAD_CHANNEL_ID,
                NotificationCapabilities.DOWNLOAD_DONE_CHANNEL_ID,
                UpdateNotifications.CHANNEL_UPDATES,
                UpdateNotifications.CHANNEL_UPDATES_ALERT,
                UpdateNotifications.CHANNEL_EVENTS,
                UpdateNotifications.CHANNEL_EVENTS_URGENT,
            ),
            banner = listOf(
                NotificationCapabilities.DOWNLOAD_DONE_CHANNEL_ID,
                UpdateNotifications.CHANNEL_UPDATES_ALERT,
                UpdateNotifications.CHANNEL_EVENTS_URGENT,
            ),
            audible = listOf(
                NotificationCapabilities.DOWNLOAD_DONE_CHANNEL_ID,
                UpdateNotifications.CHANNEL_UPDATES_ALERT,
                UpdateNotifications.CHANNEL_EVENTS,
                UpdateNotifications.CHANNEL_EVENTS_URGENT,
            ),
        ),
    )
    // 四个 App 开关读运行时真源（不直接读盘）；通知那头读的也是这一份
    val lockscreen by NotificationPrefsRuntime.lockscreen.collectAsState()
    val banner by NotificationPrefsRuntime.banner.collectAsState()
    val island by NotificationPrefsRuntime.island.collectAsState()
    val silent by NotificationPrefsRuntime.silent.collectAsState()

    // 采集要读 Settings / ActivityManager / StatFs / sysfs，放 IO；量好之前那一组不画（不留空卡）
    var fields by remember { mutableStateOf<DeviceFields?>(null) }
    LaunchedEffect(Unit) {
        fields = withContext(Dispatchers.IO) { runCatching { DeviceProfile.snapshot(context) }.getOrNull() }
    }

    fun copy(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("device", text))
        Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.nav_settings_device), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection(stringResource(R.string.label_system_notifications)) {
                    // 五项能力各一行，**都不是开关**：系统通知的开关全在系统手里，App 只能申请或跳设置。
                    // 行型跟着状态走（对齐「本地仓库」那一行）：
                    // - 放行 / 部分放行 / 读不到 → 导航行 + 状态胶囊，点进去是对应的系统设置页；
                    // - 被关 / 不支持 → 禁用态（§6.3）：写清原因 + 给一条出路；
                    // - 还能弹系统授权框（只有通知栏会有）→ 禁用态 + 「开启」。写成固定「开启」的话，
                    //   系统里已关通知的用户点下去不会有任何反应。
                    capabilities.all.forEach { status ->
                        NotificationCapabilityRow(
                            status = status,
                            onRequest = { capabilities.request(status.capability) },
                            divider = status.capability != NotificationCapability.ISLAND,
                        )
                    }
                }

                // 四个 App 开关：落盘的是「意愿」，系统那边放不放行看上面那五行的状态 ——
                // 意愿开着、系统关着时在开关旁标一枚「系统已关」，不让它看起来像已经生效。
                SettingsSection(stringResource(R.string.label_notification_prefs)) {
                    NotificationPrefRow(
                        icon = BranchbaseIcons.Filled.Lock,
                        name = stringResource(R.string.label_notif_pref_lockscreen),
                        checked = lockscreen,
                        onCheckedChange = { NotificationPrefsRuntime.setLockscreen(context, it) },
                        systemState = capabilities[NotificationCapability.LOCKSCREEN].state,
                    )
                    NotificationPrefRow(
                        icon = BranchbaseIcons.Filled.Visibility,
                        name = stringResource(R.string.label_notif_pref_banner),
                        checked = banner,
                        onCheckedChange = { NotificationPrefsRuntime.setBanner(context, it) },
                        systemState = capabilities[NotificationCapability.BANNER].state,
                    )
                    NotificationPrefRow(
                        icon = BranchbaseIcons.Filled.Circle,
                        name = stringResource(R.string.label_notif_pref_island),
                        checked = island,
                        onCheckedChange = { NotificationPrefsRuntime.setIsland(context, it) },
                        systemState = capabilities[NotificationCapability.ISLAND].state,
                    )
                    NotificationPrefRow(
                        icon = BranchbaseIcons.Filled.VolumeOff,
                        name = stringResource(R.string.label_notif_pref_silent),
                        checked = silent,
                        onCheckedChange = { NotificationPrefsRuntime.setSilent(context, it) },
                        systemState = null,
                        divider = false,
                    )
                }

                // 只读：整行点击 = 复制（规范 §4.1 的唯一例外），不是换页
                fields?.let { f ->
                    SettingsSection(stringResource(R.string.label_device_info)) {
                        InfoRow(
                            icon = BranchbaseIcons.Filled.Android,
                            name = stringResource(R.string.label_device_model),
                            value = deviceModelText(f.brand, f.model),
                            divider = false,
                            onCopy = ::copy,
                        )
                        InfoRow(
                            icon = BranchbaseIcons.Filled.Settings,
                            name = stringResource(R.string.label_device_system),
                            value = stringResource(R.string.value_device_system, f.androidRelease, f.sdkInt.toString()),
                            onCopy = ::copy,
                        )
                        InfoRow(
                            icon = BranchbaseIcons.Filled.BrightnessAuto,
                            name = stringResource(R.string.label_device_screen),
                            value = deviceScreenText(f.widthPx, f.heightPx, f.densityDpi, f.refreshHz),
                            onCopy = ::copy,
                        )
                        InfoRow(
                            icon = BranchbaseIcons.Filled.Memory,
                            name = stringResource(R.string.label_device_memory),
                            value = stringResource(R.string.value_device_memory, formatGb(f.memTotalMb), formatGb(f.memAvailMb)),
                            onCopy = ::copy,
                        )
                        InfoRow(
                            icon = BranchbaseIcons.Filled.DataObject,
                            name = stringResource(R.string.label_storage),
                            value = stringResource(R.string.value_device_storage, f.storageFreeGb.toString(), f.storageTotalGb.toString()),
                            onCopy = ::copy,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * 一个通知偏好开关。
 *
 * 开关本身只说「App 会这么做」；[systemState] 是系统那边的读数 —— 被关 / 不支持时在开关旁标出来，
 * 出路在上面那五行状态行里（点进去是对应的系统设置页）。
 */
@Composable
private fun NotificationPrefRow(
    icon: ImageVector,
    name: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    systemState: NotificationCapabilityState?,
    divider: Boolean = true,
) {
    val chip: (@Composable () -> Unit)? = when (systemState) {
        NotificationCapabilityState.BLOCKED -> {
            { StatusChip(stringResource(R.string.state_system_off), StatusTone.BAD) }
        }

        NotificationCapabilityState.UNSUPPORTED -> {
            { StatusChip(stringResource(R.string.state_system_unsupported), StatusTone.MUTE) }
        }

        else -> null
    }
    SwitchRow(
        name = name,
        checked = checked,
        onCheckedChange = onCheckedChange,
        icon = icon,
        divider = divider,
        statusChip = chip,
    )
}

/**
 * 一项通知能力的状态行。
 *
 * 「静默」是五项里唯一**反过来**的：它的「放行」读作「现在就是静的」，所以不走禁用态 ——
 * 会响不是被拦下，只是当前不是静的，点进去仍然是系统设置。
 */
@Composable
private fun NotificationCapabilityRow(
    status: NotificationCapabilityStatus,
    onRequest: () -> Unit,
    divider: Boolean,
) {
    val name = stringResource(capabilityLabelRes(status.capability))
    val icon = capabilityIcon(status.capability)
    val silent = status.capability == NotificationCapability.SILENT
    when (status.state) {
        NotificationCapabilityState.GRANTED -> NavRow(
            icon = icon,
            name = name,
            statusChip = {
                StatusChip(
                    stringResource(if (silent) R.string.state_silent_on else R.string.state_notifications_on),
                    if (silent) StatusTone.INFO else StatusTone.OK,
                )
            },
            onClick = onRequest,
            divider = divider,
        )

        NotificationCapabilityState.PARTIAL -> NavRow(
            icon = icon,
            name = name,
            statusChip = {
                StatusChip(
                    stringResource(if (silent) R.string.state_silent_partial else R.string.state_notifications_partial),
                    StatusTone.WARN,
                )
            },
            onClick = onRequest,
            divider = divider,
        )

        // 读不到 ≠ 被关：渠道还没建、或厂商没公开读取方式，如实显示「跟随系统」，仍然给一条去设置的路。
        NotificationCapabilityState.UNKNOWN -> NavRow(
            icon = icon,
            name = name,
            statusChip = { StatusChip(stringResource(R.string.state_notifications_unset), StatusTone.MUTE) },
            onClick = onRequest,
            divider = divider,
        )

        NotificationCapabilityState.REQUESTABLE -> DisabledNavRow(
            icon = icon,
            name = name,
            reason = stringResource(R.string.note_notifications_need_grant),
            fixLabel = stringResource(R.string.action_enable),
            onFix = onRequest,
            divider = divider,
        )

        NotificationCapabilityState.BLOCKED -> if (silent) {
            NavRow(
                icon = icon,
                name = name,
                statusChip = { StatusChip(stringResource(R.string.state_silent_off), StatusTone.MUTE) },
                onClick = onRequest,
                divider = divider,
            )
        } else {
            DisabledNavRow(
                icon = icon,
                name = name,
                reason = stringResource(R.string.note_capability_blocked, name),
                fixLabel = stringResource(R.string.action_open_settings),
                onFix = onRequest,
                divider = divider,
            )
        }

        NotificationCapabilityState.UNSUPPORTED -> DisabledNavRow(
            icon = icon,
            name = name,
            reason = stringResource(R.string.note_capability_unsupported, name),
            onFix = onRequest,
            divider = divider,
        )
    }
}

/** 能力名；灵动岛按这台设备的厂商叫法显示（流体云 / 超级岛 / 原子岛），认不到才是通用叫法。 */
@StringRes
private fun capabilityLabelRes(capability: NotificationCapability): Int = when (capability) {
    NotificationCapability.SHADE -> R.string.label_notification_shade
    NotificationCapability.LOCKSCREEN -> R.string.label_notification_lockscreen
    NotificationCapability.BANNER -> R.string.label_notification_banner
    NotificationCapability.SILENT -> R.string.label_notification_silent
    NotificationCapability.ISLAND -> when (IslandVendor.ofDevice()) {
        IslandVendor.OPPO -> R.string.label_island_oppo
        IslandVendor.XIAOMI -> R.string.label_island_xiaomi
        IslandVendor.VIVO -> R.string.label_island_vivo
        IslandVendor.GOOGLE, IslandVendor.CUSTOM -> R.string.label_island_generic
    }
}

private fun capabilityIcon(capability: NotificationCapability): ImageVector = when (capability) {
    NotificationCapability.SHADE -> BranchbaseIcons.Filled.Notifications
    NotificationCapability.LOCKSCREEN -> BranchbaseIcons.Filled.Lock
    NotificationCapability.BANNER -> BranchbaseIcons.Filled.Visibility
    NotificationCapability.SILENT -> BranchbaseIcons.Filled.VolumeOff
    NotificationCapability.ISLAND -> BranchbaseIcons.Filled.Circle
}
