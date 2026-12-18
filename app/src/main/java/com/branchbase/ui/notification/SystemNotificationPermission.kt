package com.branchbase.ui.notification

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.branchbase.R
import com.branchbase.downloader.NotificationCapabilities
import com.branchbase.downloader.NotificationCapability
import com.branchbase.downloader.NotificationCapabilityRequest
import com.branchbase.downloader.NotificationCapabilityState
import com.branchbase.downloader.NotificationCapabilityStatus
import com.branchbase.downloader.NotificationChannels
import com.branchbase.downloader.NotificationPermission
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.Primer

/**
 * 系统通知权限（API 33+ 的 `POST_NOTIFICATIONS`）与通知总开关的 Compose 侧状态。
 *
 * 权限判定本身在 `:downloader` 模块里（[NotificationPermission]，下载通知与通知板块共用同一份），
 * 这里只补 UI 需要的两样：
 * 1. **授权结果回流**：`rememberLauncherForActivityResult` 拿到用户选择后立刻刷新状态；
 * 2. **从系统设置页返回时刷新**：用户可能在系统设置里开了/关了通知，不重新读就会显示旧状态。
 *
 * 通知页横幅要的只是「能不能收到通知」这一个布尔（两种「没通知」要分开：权限没给 = 还能弹授权框；
 * 权限给了但通知被关 = 只能去系统设置）。设置页要的是五项能力各自的读数与出路，走
 * [rememberNotificationCapabilities]。
 */
class SystemNotificationState(
    /** 权限与总开关都放行 = 真的能弹出通知。 */
    val granted: Boolean,
    /** 还能弹系统授权框（false = 只能去设置页）。 */
    val canRequest: Boolean,
    val request: () -> Unit,
)

/** 观察系统通知状态；返回的 [SystemNotificationState.request] 会自动在「申请」与「去设置」之间选择。 */
@Composable
fun rememberSystemNotificationState(): SystemNotificationState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(NotificationPermission.isGranted(context) && NotificationPermission.notificationsEnabled(context))
    }

    fun refresh() {
        granted = NotificationPermission.isGranted(context) && NotificationPermission.notificationsEnabled(context)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    // 从系统设置页返回（ON_RESUME）时重新读一次，否则用户开了通知回来还是「未开启」
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return SystemNotificationState(
        granted = granted,
        canRequest = NotificationPermission.canRequest(context),
        request = {
            if (NotificationPermission.canRequest(context)) {
                runCatching { launcher.launch(NotificationPermission.PERMISSION) }
            } else {
                runCatching { context.startActivity(NotificationPermission.settingsIntent(context)) }
            }
        },
    )
}

/**
 * 五项通知能力（通知栏 / 锁屏 / 横幅 / 静默 / 灵动岛）的 Compose 侧状态。
 *
 * 判定在 `:downloader` 的 [NotificationCapabilities]（与下载通知、通知板块共用同一份），
 * 这里只补 UI 要的两样：从系统设置页返回时刷新，以及一个会自己选「弹授权框 / 去设置」的申请入口。
 */
class NotificationCapabilitiesState(
    private val statuses: State<List<NotificationCapabilityStatus>>,
    private val onRequest: (NotificationCapabilityStatus) -> Unit,
) {
    /**
     * 五项能力的当前读数。
     *
     * 读它的是**调用方**的组合作用域（不是本函数）：状态变了调用方才会重画。
     * 返回一个普通对象的话，只有本函数重算、调用方手里的旧对象不会换 ——
     * 从系统设置页返回时，那一行就停在旧状态上。
     */
    val all: List<NotificationCapabilityStatus> get() = statuses.value

    operator fun get(capability: NotificationCapability): NotificationCapabilityStatus =
        all.first { it.capability == capability }

    fun request(capability: NotificationCapability) = onRequest(get(capability))
}

/**
 * 观察五项通知能力。
 *
 * @param channels 纳入判定的渠道（锁屏看全部、横幅 / 静默只看提醒渠道；没有渠道级读数就只能是「未知」）。
 */
@Composable
fun rememberNotificationCapabilities(channels: NotificationChannels): NotificationCapabilitiesState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val statuses = remember(channels) {
        mutableStateOf(NotificationCapabilities.probe(context, channels))
    }

    fun refresh() {
        statuses.value = NotificationCapabilities.probe(context, channels)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    // 与 [rememberSystemNotificationState] 同一条理由：用户可能在系统设置里改过，不重新读就是旧状态
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return NotificationCapabilitiesState(statuses) { status ->
        when (val request = NotificationCapabilities.request(context, status)) {
            is NotificationCapabilityRequest.Permission ->
                runCatching { launcher.launch(request.permission) }

            is NotificationCapabilityRequest.Settings ->
                runCatching { context.startActivity(request.intent) }
        }
    }
}

/** 通知页顶部的可关闭横幅（只在真的收不到通知时出现）。 */
@Composable
fun NotificationPermissionBanner(
    state: SystemNotificationState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Primer.InfoSurfaceSoft)
            .border(1.dp, Primer.Blue500.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.Filled.Notifications, stringResource(R.string.label_system_notifications), tint = Primer.Blue500, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.state_notifications_off), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
            Text(
                stringResource(R.string.note_enable_notifications),
                fontSize = 11.5.sp,
                color = Primer.TextTertiary,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (state.canRequest) stringResource(R.string.action_enable) else stringResource(R.string.action_open_settings),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Blue500,
            modifier = Modifier.clickable { state.request() },
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.action_dont_ask_again),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
            modifier = Modifier.clickable { onDismiss() },
        )
    }
}

// ── 横幅的「不再提示」（只影响通知页横幅，不影响通知设置页里的入口） ──

private const val PREFS = com.branchbase.core.AppPrefs.FILE
private const val KEY_BANNER_DISMISSED = "notif_permission_banner_dismissed"

fun isNotificationBannerDismissed(context: Context): Boolean =
    com.branchbase.core.AppPrefs.get(context).getBoolean(KEY_BANNER_DISMISSED, false)

fun dismissNotificationBanner(context: Context) {
    com.branchbase.core.AppPrefs.get(context)
        .edit().putBoolean(KEY_BANNER_DISMISSED, true).apply()
}
