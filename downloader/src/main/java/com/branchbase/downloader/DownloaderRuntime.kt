package com.branchbase.downloader

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import java.util.Collections
import kotlinx.coroutines.flow.StateFlow

/**
 * 模块装配配置（由 :app 注入；模块内不引用任何 App 类型）。
 */
data class DownloaderConfig(
    /**
     * 通知小图标。
     *
     * 状态栏图标要求**单色小图**，把 launcher 图标塞进去会显示成一块白方块；
     * 不注入时用系统自带的下载图标兜底（保证模块单独可跑）。
     */
    val smallIconRes: Int = android.R.drawable.stat_sys_download,
    /**
     * 凭据提供者：按 URL 决定是否附带 `Authorization`。
     * 引擎在**每一跳重定向**都会重新问一次，调用方只需按 host 判断（见 [AuthProvider]）。
     */
    val auth: AuthProvider = AuthProvider { null },
    /** User-Agent（GitHub 对无 UA 的请求会 403）。 */
    val userAgent: String = "Branchbase/0.1",
    /**
     * 「上岛」扩展（小米超级岛 / 谷歌实时更新 / OPPO）。
     *
     * 传 [VendorIslandExtensions.defaults] 即可启用三家内置实现；不传 = 只走标准通知栏，
     * 一个厂商字段都不写（企业定制 / 排障时用得上）。第三方或厂商 SDK 也能运行时注册
     * （[DownloaderRuntime.registerIslandExtension]）。
     */
    val islandExtensions: List<DownloadIslandExtension> = emptyList(),
    /** App 侧的通知偏好（锁屏 / 横幅 / 上岛 / 静默）；不传 = 全默认。 */
    val notificationPolicy: () -> NotificationPolicy = { NotificationPolicy() },
    /** 中文通知诊断，由 App 接入现有日志；不得影响下载。 */
    val notificationLog: (String) -> Unit = {},
    /**
     * 下载行为（入队 / 开始 / 进度 / 完成 / 失败 / 取消 / 跳转 / 响应），由 App 接入现有日志；不得影响下载。
     *
     * 2026-12-19 用户裁决补上：此前这个模块一条日志都不写 —— 38 MB 的更新包下了 11 分钟，
     * 是网络慢还是应用慢，日志里无从判断。
     */
    val downloadLog: (DownloadLogLine) -> Unit = {},
    /**
     * 这条任务**成功**完成时，模块要不要发「下载完成」通知；返回 true = App 自己发，模块不发。
     *
     * 更新包走它：安装按钮要等 App 校验完包名与签名才能出现（2026-12-19 用户裁决，versionCode 707）。
     * 失败通知不受它管 —— 下载失败的原因只有模块知道。
     */
    val takeOverFinishedNotification: (DownloadTask) -> Boolean = { false },
)

/**
 * 内建下载的装配点与门面。
 *
 * 依赖方向：`:app → :downloader`。App 侧只需要三件事：
 * 1. `Application.onCreate` 里 [install] 一次（注入凭据、小图标与「上岛」扩展）；
 * 2. 下载时 [enqueue] 一条 [DownloadRequest]；
 * 3. UI 侧 `collect` [tasks] 画进度（与系统通知同源，不会出现两个进度）。
 *
 * 失败 / 取消 / 重试都**不依赖返回值**：状态一律通过 [tasks] 回流，
 * 这样「退到后台再回来」也能看到正确状态。
 *
 * 通知栏进度由服务侧维护（见 [DownloadService] / [DownloadNotifications]）；
 * 需要把进度再投到厂商的灵动岛时，走 [DownloaderConfig.islandExtensions] 或
 * [registerIslandExtension] —— 模块本身不引任何厂商 SDK。
 */
object DownloaderRuntime {

    @Volatile
    internal var config: DownloaderConfig = DownloaderConfig()
        private set

    /**
     * 应用上下文（只有「上岛」扩展需要它：取消 / 移除时去收厂商侧的卡片）。
     * 存 `applicationContext` 而不是传入的 Context —— 后者可能是 Activity，按住会泄漏。
     */
    @Volatile
    internal var appContext: Context? = null
        private set

    /** 由 `Application.onCreate` 调用一次。 */
    fun install(context: Context, config: DownloaderConfig = DownloaderConfig()) {
        this.config = config
        appContext = context.applicationContext
        // 装配「上岛」扩展：同一进程内 install 只应发生一次，用配置清单整体覆盖注册表
        DownloadIslandExtensions.replaceAll(config.islandExtensions)
    }

    /**
     * 提前建好下载的两条通知渠道（进度 / 完成提醒）。
     *
     * 建渠道不会发任何通知，但建完用户在系统设置里就能看到并调这两条渠道，
     * 设置页探测「横幅 / 静默」也才有读数 —— 不然要等第一次下载才「读得到」。
     */
    fun ensureNotificationChannels(context: Context) {
        runCatching {
            DownloadNotifications(context, config.smallIconRes, config.notificationPolicy).ensureChannel()
        }
    }

    /**
     * 运行时注册一个「上岛」扩展（同 id 覆盖）。
     *
     * 场景：官方 SDK 只能在 `:app` 里初始化（模块不引厂商依赖），初始化完成后把适配器注册进来；
     * 第三方模块也可以通过它替换内置实现。不传 [DownloaderConfig.islandExtensions] 时也能用。
     */
    fun registerIslandExtension(extension: DownloadIslandExtension): Boolean =
        DownloadIslandExtensions.install(extension)

    /** 注销扩展（返回 false = 本来就没注册）。 */
    fun unregisterIslandExtension(id: String): Boolean = DownloadIslandExtensions.uninstall(id)

    /** 当前已注册的扩展（排查「为什么没上岛」时先看这里）。 */
    fun islandExtensions(): List<DownloadIslandExtension> = DownloadIslandExtensions.all()

    /** 全部任务（新任务在前）。 */
    val tasks: StateFlow<List<DownloadTask>> get() = DownloadStore.tasks

    /** 切到后台时已经弹过横幅的任务 id：每个任务只弹一次（重新入队算新的一次，见 [enqueue]）。 */
    private val backgroundNoticed: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * 应用从前台切到了后台（App 侧防抖之后调它）：有任务在跑、且**实际没上岛**时弹一次横幅。
     *
     * 2026-12-19 用户裁决（versionCode 706）。每个任务只弹一次；上岛已生效、横幅 / 静默开关关着、
     * 通知发不出去这三种情况都只记一行日志、不弹 —— 弹不弹的判断全在这里，App 侧不碰通知。
     */
    fun onAppBackgrounded(context: Context) {
        val active = DownloadStore.tasks.value.filter { it.isActive }
        if (active.isEmpty()) return
        val base = "切到后台 ▸ 在跑 ${active.size} 个任务"
        val fresh = active.filter { !backgroundNoticed.contains(it.id) }
        if (fresh.isEmpty()) {
            config.notificationLog("$base，都提示过，不重复弹")
            return
        }
        val prefs = config.notificationPolicy()
        if (islandEffective(context, prefs)) {
            config.notificationLog("$base，上岛已生效，不弹横幅")
            return
        }
        if (!prefs.banner || prefs.silent) {
            config.notificationLog("$base，横幅或静默开关关着，不弹")
            return
        }
        if (!NotificationPermission.isGranted(context) || !NotificationPermission.notificationsEnabled(context)) {
            config.notificationLog("$base，通知发不出去（权限未授予或总开关被关）")
            return
        }
        val notice = backgroundNoticeOf(fresh) ?: return
        val channel = NotificationCapabilities.readChannel(context, NotificationCapabilities.DOWNLOAD_DONE_CHANNEL_ID)
        DownloadNotifications(context, config.smallIconRes, config.notificationPolicy).background(notice)
        fresh.forEach { backgroundNoticed.add(it.id) }
        val via = if (channel.exists) "渠道重要度 ${channel.importance}" else "渠道还没建"
        config.notificationLog("$base，已弹横幅（$via）")
    }

    fun task(id: String): DownloadTask? = DownloadStore.task(id)

    /**
     * 入队下载。
     *
     * **幂等**：同一 [DownloadRequest.id] 已在队列 / 进行中时直接返回，不会重复下载
     * （用户在发布页连点两下「下载」是常态）。
     *
     * @return 任务 id（等于 `request.id`）。
     */
    fun enqueue(context: Context, request: DownloadRequest): String {
        CancelRegistry.clear(request.id)
        val existing = DownloadStore.task(request.id)
        if (existing != null && existing.isActive) {
            emitDownloadLog(
                DownloadLogLine(
                    request.id,
                    DownloadLogLevel.INFO,
                    "重复入队忽略 ▸ 已在队列中（${existing.status}，已下 ${DownloadPaths.formatBytes(existing.downloadedBytes)}）",
                ),
            )
            return request.id
        }
        DownloadStore.put(DownloadTask(id = request.id, request = request, status = DownloadStatus.QUEUED))
        // 重新入队（重试）算新的一次任务：切到后台时还要再提示一次
        backgroundNoticed.remove(request.id)
        emitDownloadLog(
            DownloadLogLine(
                request.id,
                DownloadLogLevel.INFO,
                "入队 ▸ ${DownloadPaths.sanitize(request.fileName)}" +
                    "（${if (request.sizeHint > 0L) DownloadPaths.formatBytes(request.sizeHint) else "大小未知"}，" +
                    "sha256 ${if (request.sha256.isNullOrBlank()) "无" else "有"}）host=${hostOf(request.url)}",
            ),
        )
        val intent = Intent(context, DownloadService::class.java)
            .setAction(DownloadService.ACTION_ENQUEUE)
            .putExtra(DownloadService.EXTRA_ID, request.id)
        ContextCompat.startForegroundService(context, intent)
        return request.id
    }

    /**
     * 取消。
     *
     * 本地状态**立刻**改成 CANCELED（UI 不等服务），真正的 I/O 打断由服务侧的
     * [CancelRegistry] 轮询完成；已下载的 `.part` 保留，重试时走断点续传。
     */
    fun cancel(id: String) {
        CancelRegistry.cancel(id)
        var canceled: DownloadTask? = null
        DownloadStore.update(id) {
            if (it.isActive) {
                canceled = it
                it.copy(status = DownloadStatus.CANCELED, updatedAtMs = System.currentTimeMillis())
            } else {
                it
            }
        }
        // 只在真的从「在跑」落到「已取消」时写一行：已结束的任务再点取消什么都不改
        canceled?.let { task ->
            emitDownloadLog(
                DownloadLogLine(
                    id,
                    DownloadLogLevel.INFO,
                    "用户取消 ▸ 已下 ${DownloadPaths.formatBytes(task.downloadedBytes)}" +
                        (if (task.totalBytes > 0L) " / ${DownloadPaths.formatBytes(task.totalBytes)}" else "") +
                        "（.part 保留，重试走续传）",
                ),
            )
        }
    }

    /** 重试：清掉旧记录后走同一条入队链路（`.part` 还在就续传）。 */
    fun retry(context: Context, id: String) {
        val task = DownloadStore.task(id) ?: return
        DownloadStore.remove(id)
        emitDownloadLog(
            DownloadLogLine(id, DownloadLogLevel.INFO, "重试 ▸ ${DownloadPaths.sanitize(task.request.fileName)}（.part 还在就续传）"),
        )
        enqueue(context, task.request)
    }

    /** 从列表里移除一条记录（不动已落盘的文件）。 */
    fun dismiss(id: String) {
        CancelRegistry.clear(id)
        DownloadStore.remove(id)
        appContext?.let { DownloadIslandExtensions.removed(it, id) }
    }

    /** 清掉所有已结束的记录。 */
    fun clearFinished() = DownloadStore.clearFinished()
}
