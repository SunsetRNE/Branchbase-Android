package com.branchbase.ui.update

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.branchbase.R
import com.branchbase.downloader.DownloadActions
import com.branchbase.downloader.NotificationPermission
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.NotificationPrefsRuntime
import java.io.File

/**
 * 更新包在**后台**完成时的通知（2026-12-19 用户裁决，versionCode 707；规格 `docs/specs/update-feed-design.md` §6.3）。
 *
 * ## 为什么要有它
 *
 * 下载在后台完成时应用不在前台：直接拉起安装器会被系统静默拦下（API 29+ 的后台拉起限制），
 * Toast 也没有人收。所以这一段的三种结局都改发通知 —— 更新包已就绪（带「安装」按钮或全屏意图）、
 * 静默安装成功、包名校验失败。
 *
 * ## 更新包的「下载完成」通知由 App 接管
 *
 * `:downloader` 的完成通知在服务里立刻发，早于这里的包名与签名校验；安装按钮不能在校验之前出现。
 * 所以壳注入 `takeOverFinishedNotification`：更新任务成功时模块不发，校验之后由这里发。
 *
 * ## 全屏意图要用户单独授权
 *
 * API 34+ 上非电话 / 闹钟类应用默认没有「全屏通知」，没授予时 `setFullScreenIntent` 只会退化成横幅。
 * 所以开关开着但没授权时按「关闭」那套走，并在开关旁给去授权的入口（[fullScreenIntentSettings]）。
 */
object UpdateInstallNotifications {

    private const val TAG = "SystemInstaller"

    /** 更新包已就绪：整条替换（同一个包只会有一个待装的版本）。 */
    private const val ID_READY = 0x0F02

    /** 静默安装成功 / 校验失败：各发一条，不与「已就绪」互相顶掉。 */
    private const val ID_RESULT = 0x0F03

    /** 「安装」按钮与全屏意图共用的请求码（同一个 `PendingIntent`）。 */
    private const val REQ_READY = 0x0F82

    /** 这一刻能不能用全屏意图（API 34+ 要用户单独授予「全屏通知」；更早的系统声明即有）。 */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    /** 「全屏通知」的授权页；API 34 以下不需要这道授权（返回 null），系统没有该页面时退回应用通知设置。 */
    fun fullScreenIntentSettings(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Uri.fromParts("package", context.packageName, null),
        )
        return if (intent.resolveActivity(context.packageManager) != null) intent else NotificationPermission.settingsIntent(context)
    }

    /**
     * 更新包已就绪（包名与签名校验通过），应用此刻在后台。
     *
     * @param direct 「应用不在前台时直接拉起安装器」开着
     */
    fun ready(context: Context, file: File, direct: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null || !NotificationPermission.isGranted(context) || !NotificationPermission.notificationsEnabled(context)) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "更新包已就绪（应用在后台），但通知发不出去（权限未授予或总开关被关）")
            return
        }
        // 没有「安装未知应用」授权时，按钮与全屏意图都先跳授权页 —— 回来再点一次
        val canInstall = DownloadActions.canInstallPackages(context)
        val target = if (canInstall) {
            DownloadActions.installIntent(context, file)
        } else {
            DownloadActions.unknownSourcesSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (target == null) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "更新包已就绪（应用在后台），但安装包读不到（${file.name}）")
            return
        }
        UpdateNotifications.ensureChannels(context)
        val policy = NotificationPrefsRuntime.policy()
        // 普通 PendingIntent：点通知按钮属于用户操作，系统放行从后台拉起；全屏意图只在开关开着且已授权时另挂
        val launch = PendingIntent.getActivity(
            context,
            REQ_READY,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val fullScreen = direct && canUseFullScreenIntent(context)
        val body = when {
            fullScreen -> R.string.update_ready_body_direct
            canInstall -> R.string.update_ready_body_button
            else -> R.string.update_ready_body_auth
        }
        val builder = NotificationCompat.Builder(
            context,
            if (policy.banner) UpdateNotifications.CHANNEL_UPDATES_ALERT else UpdateNotifications.CHANNEL_UPDATES,
        )
            .setSmallIcon(R.drawable.ic_stat_download)
            .setAutoCancel(true)
            .setSilent(policy.silent)
            .setVisibility(visibility(policy.lockscreen))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentTitle(context.getString(R.string.update_ready_title))
            .setContentText(context.getString(body))
            .setContentIntent(launchIntent(context))
            .addAction(
                R.drawable.ic_stat_download,
                context.getString(if (canInstall) R.string.action_install else R.string.action_grant),
                launch,
            )
        if (fullScreen) builder.setFullScreenIntent(launch, true)
        val posted = runCatching { manager.notify(ID_READY, builder.build()) }.isSuccess
        val how = when {
            !posted -> "通知没发出去"
            fullScreen -> "全屏意图直接拉起"
            direct -> "开关开着但未授予「全屏通知」，按关闭那套：横幅 + 安装按钮"
            canInstall -> "横幅 + 安装按钮"
            else -> "横幅 + 按钮（没有「安装未知应用」授权，按钮先跳授权页）"
        }
        Logger.remote("更新包已就绪（应用在后台）：$how", TAG)
    }

    /** 静默安装成功（应用在后台）：Toast 没人收，改发一条。 */
    fun installed(context: Context) {
        result(context, R.string.update_install_silent_ok, R.string.update_installed_body, "静默安装成功（应用在后台）")
    }

    /** 包名或签名对不上（应用在后台）：文件已删。 */
    fun verifyFailed(context: Context) {
        result(context, R.string.update_verify_failed_title, R.string.update_install_verify_failed, "更新包校验失败（应用在后台）")
    }

    private fun result(context: Context, titleRes: Int, bodyRes: Int, what: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null || !NotificationPermission.isGranted(context) || !NotificationPermission.notificationsEnabled(context)) {
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "$what，但通知发不出去（权限未授予或总开关被关）")
            return
        }
        UpdateNotifications.ensureChannels(context)
        val policy = NotificationPrefsRuntime.policy()
        val notification = NotificationCompat.Builder(
            context,
            if (policy.banner) UpdateNotifications.CHANNEL_UPDATES_ALERT else UpdateNotifications.CHANNEL_UPDATES,
        )
            .setSmallIcon(R.drawable.ic_stat_download)
            .setAutoCancel(true)
            .setSilent(policy.silent)
            .setVisibility(visibility(policy.lockscreen))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(bodyRes))
            .setContentIntent(launchIntent(context))
            .build()
        val posted = runCatching { manager.notify(ID_RESULT, notification) }.isSuccess
        Logger.remote("$what，${if (posted) "已发通知" else "通知没发出去"}", TAG)
    }

    /** 锁屏可见性：开 = 锁屏上显示内容；关 = 锁屏上不显示（通知栏里照常）。 */
    private fun visibility(lockscreen: Boolean): Int =
        if (lockscreen) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_SECRET

    /** 点通知正文回应用（与 `UpdateNotifications` 同一套 `getLaunchIntentForPackage`）。 */
    private fun launchIntent(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
