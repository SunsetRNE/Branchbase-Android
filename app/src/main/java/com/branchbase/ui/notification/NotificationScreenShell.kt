package com.branchbase.ui.notification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.branchbase.messages.MessageShell
import com.branchbase.messages.model.NotifLayout
import com.branchbase.messages.model.NotifTarget
import com.branchbase.messages.ui.NotifListRequest
import com.branchbase.messages.ui.NotifPageHost
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageResumeEffect

/**
 * 消息页的**壳薄封装**（M6）：页面本体搬进了 `:messages` 的 `ui/NotificationScreen.kt`，
 * 这里只把壳才知道的东西接上 —— 调用点（`MainScreen`）一个字都不用改。
 *
 * ## 为什么文件名不叫 `NotificationScreen.kt`
 *
 * 壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过，见 `branchbase-modules` skill）。
 *
 * ## 接了什么
 *
 * | 模块要的 | 壳给的 |
 * |---|---|
 * | `sources` | `MessageShell.sources(context)`（壳只建一个实例） |
 * | `filterPrefs` | `MessageShell.filterPrefs(context)`（筛选任务落在设置偏好，与 `notif_state` 不是同一份） |
 * | `layout` / `onLayout` | `NotifLayoutRuntime`（显示模式的单一真源，两个入口共享） |
 * | `barReserved` | `LocalFloatingBarReservedHeight.current`（悬浮栏实测高度） |
 * | `requestedList` | `MainScreen` 寄存的「首页跳进某个轨道列表」的请求（见 [NotifListRequest]） |
 * | `host` | [AppNotifPageHost]：返回键链路 / 重新可见 / 系统通知横幅 / 两行日志 |
 */
@Composable
fun NotificationScreen(
    sessionJson: String,
    onOpenTarget: (NotifTarget) -> Unit,
    onUnreadCountChange: (Int) -> Unit,
    /** 首页「我的工作」跳进某个轨道列表的请求；`null` = 没有请求。 */
    requestedList: NotifListRequest? = null,
) {
    val context = LocalContext.current
    val layout by NotifLayoutRuntime.layout.collectAsState()
    com.branchbase.messages.ui.NotificationScreen(
        sessionJson = sessionJson,
        onOpenTarget = onOpenTarget,
        onUnreadCountChange = onUnreadCountChange,
        sources = MessageShell.sources(context),
        filterPrefs = MessageShell.filterPrefs(context),
        layout = layout,
        onLayout = { NotifLayoutRuntime.set(context, it) },
        barReserved = LocalFloatingBarReservedHeight.current,
        host = remember(context) { AppNotifPageHost() },
        requestedList = requestedList,
    )
}

/** [NotifPageHost] 的壳实现：每个方法都只是把模块的请求转给壳里那一份真源。 */
private class AppNotifPageHost : NotifPageHost {

    override fun logUi(line: String) {
        Logger.ui(line, "Compose")
    }

    override fun logNet(line: String) {
        Logger.net(line, "GitHubAPI")
    }

    @Composable
    override fun PageBackKey(enabled: Boolean, onBack: () -> Unit) {
        PageBackHandler(enabled = enabled, onBack = onBack)
    }

    @Composable
    override fun ResumeEffect(onResume: () -> Unit) {
        PageResumeEffect { onResume() }
    }

    @Composable
    override fun SystemNotificationBanner() {
        val context = LocalContext.current
        val state = rememberSystemNotificationState()
        var dismissed by remember { mutableStateOf(isNotificationBannerDismissed(context)) }
        if (!state.granted && !dismissed) {
            NotificationPermissionBanner(
                state = state,
                onDismiss = {
                    dismissed = true
                    dismissNotificationBanner(context)
                },
            )
        }
    }
}
