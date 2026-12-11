package com.branchbase.messages.ui

import androidx.compose.runtime.Composable

/**
 * 消息页**必需**的壳能力（versionCode 513 / M6；形状照 `:feature-browse` 的 `BrowseServices`）。
 *
 * ## 为什么合成一组而不是五个参数
 *
 * 页面搬进模块前直接用 `:app` 的五个符号：页面级返回键链路、页面重新可见的 effect、系统通知权限横幅、
 * 两行本地日志。它们全部拆成参数的话，页面要多五个必填参数，而**壳实现**写错不会编译不过
 * （漏 provide / 漏接线都是运行期的事）。它们又都是「标准版必须有」的能力（不是可选增强），所以收成一组。
 * 每个方法都**只有一个调用方**（页面本体），没有为「以后可能用」预留的成员。
 *
 * 壳的实现见 `app/src/main/java/com/branchbase/ui/notification/NotificationScreenShell.kt`。
 */
interface NotifPageHost {

    /** 一行界面日志（进页面的那一条；壳决定类目与落盘）。 */
    fun logUi(line: String)

    /** 一行网络日志（首屏回源的结局；壳决定类目与落盘）。 */
    fun logNet(line: String)

    /**
     * 页面级返回键：多选态 / 快捷动作面板开着时先收那一层，而不是退出页面。
     *
     * 「是不是当前页」由壳的链路统一叠加（`PageBackHandler` + `LocalPageActive`），模块不关心。
     */
    @Composable
    fun PageBackKey(enabled: Boolean, onBack: () -> Unit)

    /** 页面重新可见（Tab 保活下切回来）时回调一次；壳决定「可见」的判据。 */
    @Composable
    fun ResumeEffect(onResume: () -> Unit)

    /**
     * 系统通知权限横幅（只在真的收不到通知、且用户没点过「不再提示」时出现）。
     *
     * 权限判定与「不再提示」的落盘是壳的事（`SystemNotificationPermission.kt` 与 `:downloader` 共用同一份），
     * 模块只在「不在多选态」时给它一个位置。
     */
    @Composable
    fun SystemNotificationBanner()
}
