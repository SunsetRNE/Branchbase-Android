package com.branchbase.core.update

import android.content.Context
import com.branchbase.R
import com.branchbase.core.root.RootAccess
import com.branchbase.downloader.DownloadRequest
import com.branchbase.downloader.DownloadStatus
import com.branchbase.downloader.DownloaderRuntime
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.archiveIdentity
import com.branchbase.ui.profile.channelFingerprint
import com.branchbase.ui.profile.signatureFingerprint
import com.branchbase.ui.repository.installDownloadedApk
import com.branchbase.ui.settings.updateInstallBackgroundDirect
import com.branchbase.ui.settings.updateInstallMethod
import com.branchbase.ui.settings.updateSilentInstall
import com.branchbase.ui.update.UpdateInstallNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/**
 * 下载、校验与安装（规格 `docs/specs/update-feed-design.md` §6）。
 *
 * 下载交给 `:downloader`（进度、通知、断点续传、按 sha256 校验都在那边）；这里只补两件事：
 * 安装前**再查一遍包名与签名**（信任锚是 App 里钉死的两把钥匙，清单本身不可信），
 * 然后拉起系统安装器；开着「静默安装」且 Shizuku / Stellar 这一刻可用时先走静默安装，不成再退回系统安装器。
 */
object UpdateInstall {

    private const val TAG = "UpdateInstall"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val watching = Collections.synchronizedSet(mutableSetOf<String>())

    /** 安装环节要给用户看的一句话（Toast）；下载失败由下载器自己的通知说。 */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** 任务 id 的前缀：壳靠它认出「这条是更新包」，接管它的完成通知（见 `UpdateInstallNotifications`）。 */
    const val TASK_PREFIX = "update:"

    /** 任务 id：同一个包的同一个版本重复点「立即更新」是幂等的。 */
    fun taskId(applicationId: String, versionCode: Int): String = "$TASK_PREFIX$applicationId:$versionCode"

    /** 落盘文件名：取下载地址的最后一段；不是 `.apk` 就用包名与版本码兜底（下载器还会再净化一遍）。 */
    fun fileName(applicationId: String, track: UpdateTrack): String =
        track.url.substringAfterLast('/').substringBefore('?').takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "Branchbase-$applicationId-${track.versionCode}.apk"

    /** 清单里的摘要（`sha256:…` 或裸 hex）→ 下载器要的裸 hex；没有就 null（不校验）。 */
    fun digest(sha256: String): String? =
        sha256.removePrefix("sha256:").trim().lowercase().takeIf { it.isNotEmpty() }

    /**
     * 下载一个构建。
     *
     * @param title 下载通知的标题（界面按语言给）。
     */
    fun download(context: Context, applicationId: String, track: UpdateTrack, title: String) {
        val app = context.applicationContext
        val id = taskId(applicationId, track.versionCode)
        DownloaderRuntime.enqueue(
            app,
            DownloadRequest(
                id = id,
                url = track.url,
                fileName = fileName(applicationId, track),
                title = title,
                mimeType = APK_MIME,
                sizeHint = track.size,
                sha256 = digest(track.sha256),
            ),
        )
        watch(app, id, applicationId)
    }

    /**
     * 盯着这条任务：只在「下载完成」那一刻校验并拉起安装器（规格 §6.5）。
     * 失败 / 取消不处理 —— 下载器的通知已经写了原因。
     */
    private fun watch(app: Context, id: String, applicationId: String) {
        if (!watching.add(id)) return
        scope.launch {
            try {
                // 任务被移出列表（等于取消）时也要收手，别一直挂着。
                val task = DownloaderRuntime.tasks
                    .map { list -> list.firstOrNull { it.id == id } }
                    .first { it == null || !it.isActive }
                if (task?.status == DownloadStatus.COMPLETED) task.file?.let { finish(app, it, applicationId) }
            } finally {
                watching.remove(id)
            }
        }
    }

    private suspend fun finish(app: Context, file: File, applicationId: String) {
        val ok = withContext(Dispatchers.IO) { verify(app, file, applicationId) }
        if (!ok) {
            file.delete()
            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "安装包校验失败，已删除：$applicationId")
            if (UpdateRuntime.foreground) {
                _messages.emit(app.getString(R.string.update_install_verify_failed))
            } else {
                UpdateInstallNotifications.verifyFailed(app)
            }
            return
        }
        if (updateSilentInstall(app)) {
            // 通道顺序 root → adb → 系统安装器（规格 §6.1）：自动档取可用的最高一档，
            // 手动档以用户选的为准、不可用时顺延。每一档失败都只是「换下一档」，不中止。
            RootAccess.refresh(app)
            val order = installOrder(
                preferred = updateInstallMethod(app),
                rootUsable = RootAccess.isUsable(),
                adbReady = ShizukuInstaller.state.value == ShizukuInstaller.State.READY,
            )
            for (method in order) {
                when (method) {
                    InstallMethod.ROOT -> when (val result = RootInstaller.install(file)) {
                        RootInstaller.Result.Installed -> {
                            if (UpdateRuntime.foreground) {
                                _messages.emit(app.getString(R.string.update_install_silent_ok))
                            } else {
                                UpdateInstallNotifications.installed(app)
                            }
                            return
                        }

                        RootInstaller.Result.Unavailable ->
                            Logger.remote("root 静默安装此刻不可用，顺延到下一档", TAG)

                        is RootInstaller.Result.Failed -> {
                            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "root 静默安装失败，顺延到下一档：${result.output.take(300)}")
                            _messages.emit(app.getString(R.string.update_install_silent_fallback))
                        }
                    }

                    InstallMethod.ADB -> when (val result = ShizukuInstaller.install(app, file)) {
                        ShizukuInstaller.Result.Installed -> {
                            if (UpdateRuntime.foreground) {
                                _messages.emit(app.getString(R.string.update_install_silent_ok))
                            } else {
                                UpdateInstallNotifications.installed(app)
                            }
                            return
                        }

                        ShizukuInstaller.Result.Unavailable ->
                            Logger.remote("静默安装此刻不可用，改用系统安装器", TAG)

                        is ShizukuInstaller.Result.Failed -> {
                            Logger.warn(LogCategory.REMOTE_EXEC, TAG, "静默安装失败，改用系统安装器：${result.output.take(300)}")
                            _messages.emit(app.getString(R.string.update_install_silent_fallback))
                        }
                    }

                    // 链尾：落到下面的系统安装器。AUTO 不会出现在这里（installOrder 一开始就把它换成链头）。
                    InstallMethod.INSTALLER, InstallMethod.AUTO -> Unit
                }
            }
        }
        if (UpdateRuntime.foreground) {
            // 「安装未知应用」的授权引导全 App 只有一份（发布附件 / 工作流产物也走它）。
            _messages.emit(installDownloadedApk(app, file))
        } else {
            // 应用在后台：直接拉起会被系统静默拦下（API 29+），Toast 也没人收 —— 改发通知
            // （横幅 + 「安装」按钮，或全屏意图；规格 §6.3）。
            UpdateInstallNotifications.ready(app, file, direct = updateInstallBackgroundDirect(app))
        }
    }

    /**
     * 包名与签名都要对（规格 §6.2）：
     * - 同包更新：指纹必须等于本机；
     * - 跨通道并排安装：必须等于目标通道那把钥匙（正式 → release，其余 → beta）。
     */
    private fun verify(app: Context, file: File, applicationId: String): Boolean {
        val identity = archiveIdentity(app, file) ?: return false
        if (identity.packageName != applicationId) return false
        val expected = if (applicationId == app.packageName) {
            signatureFingerprint(app)
        } else {
            channelFingerprint(applicationId)
        }
        return expected.isNotBlank() && identity.fingerprint.equals(expected, ignoreCase = true)
    }
}
