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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.log.DeviceFields
import com.branchbase.ui.log.DeviceProfile
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.SystemNotificationState
import com.branchbase.ui.notification.rememberSystemNotificationState
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设备与权限（设置 → 设备与权限）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 两组：
 * - **系统通知**：权限行从原「通知」子页搬来。这一行**不是**开关：系统通知权限不是 App 的布尔值，
 *   App 只能申请或跳系统设置 —— 用导航行 + 状态胶囊，才不会让「开了但系统没授权」变成一个骗人的开关（规范 §4.3）。
 * - **设备信息**：机型 / 系统 / 屏幕 / 内存 / 存储五行**只读**（`InfoRow`），值可复制 —— 提 Issue 时要填的那些。
 *   数据来自 [DeviceProfile] 的同一份采集（启动时写日志的那一份），这里只是再采一次、不写日志。
 */
@Composable
fun DeviceSettingsScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入设备与权限页", "Compose") }
    val context = LocalContext.current
    val permission = rememberSystemNotificationState()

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
                    // 已开启 → 进系统设置（可关掉 / 改渠道）；未开启 → 能弹授权框就弹，否则去设置页。
                    // 两种形态**行型不同**（对齐「本地仓库」那一行）：
                    // - 已开启：导航行 + 状态胶囊，状态是「好」；
                    // - 未开启：禁用态（§6.3）—— 写清原因 + 给一条出路按钮，按钮的**动词随状态变**
                    //   （还能弹授权框＝「开启」，被系统关掉＝「去设置」）。写成固定「开启」的话，
                    //   系统里已关通知的用户点下去不会有任何反应。
                    if (permission.granted) {
                        NavRow(
                            icon = BranchbaseIcons.Filled.Notifications,
                            name = stringResource(R.string.label_allow_notifications),
                            sub = stringResource(permission.hintRes),
                            statusChip = {
                                StatusChip(
                                    stringResource(permission.labelRes),
                                    notificationPermissionTone(permission),
                                )
                            },
                            onClick = { permission.openSettings() },
                            divider = false,
                        )
                    } else {
                        DisabledNavRow(
                            icon = BranchbaseIcons.Filled.Notifications,
                            name = stringResource(R.string.label_allow_notifications),
                            reason = stringResource(permission.hintRes),
                            fixLabel = stringResource(permission.actionRes),
                            onFix = { permission.request() },
                            divider = false,
                        )
                    }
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
 * 系统通知状态 → 胶囊语气。
 *
 * 三档都要能一眼分开：开着 = OK；还能弹系统授权框 = WARN（差一步）；被系统关掉 = BAD
 * （App 里怎么点都没用，只能去系统设置）。全是 MUTE 的话，用户分不出「差一步」和「没救了」。
 */
private fun notificationPermissionTone(state: SystemNotificationState): StatusTone = when {
    state.granted -> StatusTone.OK
    state.canRequest -> StatusTone.WARN
    else -> StatusTone.BAD
}
