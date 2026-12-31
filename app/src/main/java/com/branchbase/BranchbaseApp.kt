package com.branchbase

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.branchbase.core.AccountRenewal
import com.branchbase.core.AccountStore
import com.branchbase.core.AuthGate
import com.branchbase.core.CredentialVault
import com.branchbase.core.authorizationFor
import com.branchbase.core.NetworkWatch
import com.branchbase.core.RustRuntime
import com.branchbase.core.SupersededTokens
import com.branchbase.core.update.BackgroundDownloadNotice
import com.branchbase.core.update.UpdateInstall
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.UpdateWorker
import com.branchbase.downloader.AuthProvider
import com.branchbase.messages.MessageShell
import com.branchbase.downloader.DownloaderConfig
import com.branchbase.downloader.DownloadLogLevel
import com.branchbase.downloader.DownloaderRuntime
import com.branchbase.downloader.VendorIslandExtensions
import com.branchbase.translate.AppTranslatePrefs
import com.branchbase.translate.TranslateRuntime
import com.branchbase.translate.allTranslateBackends
import com.branchbase.translate.TranslateSecretStore
import com.branchbase.ui.log.CrashCapture
import com.branchbase.ui.navigation.BackCachePressure
import com.branchbase.ui.log.ExitWatch
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.LogManager
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.NotificationPrefsRuntime
import com.branchbase.ui.task.TerminalContract
import com.branchbase.ui.theme.AppNightMode
import com.branchbase.ui.theme.AppThemeSettings
import com.branchbase.ui.update.UpdateNotifications
import com.branchbase.translate.TranslateSettings

/**
 * 应用级配置与应用级组件的装配点。
 *
 * ## Coil 配置
 *
 * Coil 默认配置对头像这类小图其实够用，这里显式化的目的是把几个关键项固定下来：
 * 1. **crossfade 淡入（180ms）** —— 配合 `Avatar` 的首字母占位，图片是淡入而不是突变
 * 2. **磁盘缓存 100MB / 独立目录 `cacheDir/image_cache`** —— 贡献者头像、README 内图片都走这里，
 *    二次访问零网络；独立目录也便于用户「清理缓存」时一并处理
 * 3. **内存缓存 25%**（Coil 默认值，写出来便于后续调优）
 *
 * 注意：**当前账号头像不走 Coil** —— 它由 [com.branchbase.core.AvatarCache] 落在
 * `filesDir/avatars/{login}.png`，登录时预热、按账号隔离，渲染时零网络、零闪烁。
 *
 * ## 沉浸式翻译的装配
 *
 * [TranslateRuntime] 需要「后端引擎 + 缓存目录 + 设置」三样东西，其中只有引擎来自 App
 * （Rust 侧实现）。装配收在这里一行，正文页（`ReadmeWebView`）就只负责用，
 * 不需要知道缓存放在哪、用哪家翻译服务。
 */
class BranchbaseApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // 消息逻辑层的单例（`MessageShell`）**最先**建：守护的快照 / 窗口 / 本地状态都挂在它身上，
        // 页面侧的薄封装（`NotifSnapshot` / `MessageGuardian` / 四个 store）只转手，不各自持状态。
        // 这里只建端口，不发请求、不读设置、不碰磁盘。
        MessageShell.init(this)
        // 日志管理器**最先**起：`LogManager.init` 里的建目录 / 清历史是启动路径上第一笔磁盘 IO，
        // 而它此前在 `MainActivity.onCreate` 里 —— Application 阶段的日志只进内存环形缓冲、
        // 永远进不了文件（导出读的是文件）。真机证据：`NetworkWatch.install` 每次启动都会打一行
        // 基线，而整份 907 行日志里 `[Reach]` 只出现过 1 次。init 幂等，`MainActivity` 那次是兜底。
        Logger.startupOnce("log-init", "启动 ▸ 日志初始化（建目录 / 清历史）")
        LogManager.init(this)

        // 终端会话 ↔ 任务记录的接线（`app/src/terminal/java`，只有带 `:terminal` 的通道才有这个类）。
        // 按**类名**装：不带终端的包里类不存在，装配静默跳过 —— 能力缺席不留痕；
        // 类在却装不上（方法签名变了 / 被混淆）时记一条日志，否则终端会话会不进任务页。
        runCatching {
            Class.forName(TerminalContract.GLUE_CLASS).getMethod("install", Context::class.java).invoke(null, this)
        }.onFailure { error ->
            if (error !is ClassNotFoundException) {
                Logger.warn(LogCategory.LOCAL_TASK, "启动", "终端接线安装失败：${error.javaClass.simpleName}")
            }
        }

        // 应用级夜间模式（API 31+）：把已存档位同步给系统，**下一次**冷启动的启动窗口才会
        // 按 App 档位解析。深色档 + 系统浅色时，旧行为是 system splash 与 App 交接帧一起白 ≈1.8 s
        // （2026-12-05 录屏）；本行让系统在下一个启动窗口就取到深色主题。
        AppNightMode.apply(this, AppThemeSettings.read(this))
        Logger.startupOnce("app-night-mode", "启动 ▸ 应用级夜间模式（API 31+，按已存档位）")

        // Rust 引擎（`.so` 10.74 MiB + CA 186 KiB + 代理重放）在后台单飞启动：
        // 416 里这一串同步压在 MainActivity 的首帧前，任何一次慢 IO 都会直接推迟首帧。
        // 需要 CA / 代理就位的 git 网络操作会 `RustBridge.awaitReady()` 等它，不靠时序碰运气。
        Logger.startupOnce("jni-and-cert", "启动 ▸ JNI 库与 git 证书（后台单飞：loadLibrary + CA）")
        RustRuntime.start(this)

        // 凭据闸门（AuthGate）的续期端口：带令牌的调用撞 401 时，按 (host, token) 找到账号，
        // 交给按账号单飞的 AccountRenewal 换一枚新的再重试。找不到账号就不续 —— 仓库级凭据、
        // 已删账号的令牌都不是账号会话，不该被换成别人的令牌。
        AuthGate.install { host, token ->
            val app = applicationContext
            val accounts = AccountStore.accounts(app)
            val exact = accounts.firstOrNull { it.token == token && (host == null || it.host == host) }
            if (exact != null) return@install AccountRenewal.renew(app, exact)
            // 这枚是本进程刚换掉的旧令牌（界面里 remember 住的那一份）：直接给账号表现在那枚
            val replaced = SupersededTokens.accountIdOf(token)?.let { id -> accounts.firstOrNull { it.id == id } }
            replaced?.token?.takeIf { it.isNotBlank() && it != token }
        }

        // 本进程崩了要留下带栈的现场：系统的退出记录（下面那段）在这台机器上只给原因、
        // **不给 Java 崩溃的栈**（真机证据：10:51:35.210「原因码 4」+「系统没有留下栈」）。
        // 钩子必须早装：晚于任何一次崩溃就等于没装。装好之后照样转交系统那套，两条通道并行。
        CrashCapture.install()

        // 上一程是怎么结束的：闪退时进程往往一句话都来不及说（被 LMK 杀 / 被信号杀 / 未捕获异常
        // 时还没有 handler），日志里就只剩一段空白 —— 2026-09-27 那次真机闪退就是这样：最后一条
        // `09:12:24 切到「发布」` 之后直接是 `09:12:28 启动`，4.7 秒里什么都没留下。
        // 系统替我们记着最后一次进程退出的原因、时间与栈（`ApplicationExitInfo`，API 30+），
        // 所以在写盘线程就绪之后立刻补一次：用户下次复现（或这次已经发生过的闪退）就会进日志。
        Logger.startupOnce("exit-report", "启动 ▸ 异常退出上报（读系统留的退出记录）")
        ExitWatch.report(this)

        // 远端可达性守望：盯默认网络（含 VPN 接入 / 断开），跃迁时丢连接池并重探远端。
        // 必须**最先**装：晚于任何一次网络请求的话，基线就落在旧网络上，
        // 「先没开 VPN 打开 App、之后才接入 VPN」这一档会被漏掉（见 NetworkWatch 类注释）。
        // 这行「启动 ▸」是给慢帧注脚用的阶段标记：启动段本来就是「主线程被谁占住」的黑盒，
        // 唯一的归因通道是「最近一条 UI 类日志」，见 frame-perf-design.md §8/§9。
        Logger.startupOnce("app-assemble", "启动 ▸ 应用装配（Application.onCreate）")
        NetworkWatch.install(this)

        // 凭据库预热：把旧版明文（账号 / 仓库凭据 / Cookie / 代理 / LLM Key）迁进
        // AndroidKeyStore 密文库。放后台线程，不压启动；读路径本身也会懒迁移，这里只是抢在
        // 用户第一次打开账号页/翻译页之前搬完。
        Thread { CredentialVault.warmUp(applicationContext) }.start()

        // 沉浸式翻译：后端用 Rust（core/src/translate/：MyMemory 或用户自备的外部模型），
        // 缓存落 filesDir。引擎拿到的是「取设置的函数」而不是设置快照 ——
        // 用户在设置页改 Key / 换后端之后，下一页就生效，不需要重启 App。
        // API Key 走密文库（:translate 只定义接口，不依赖 AndroidKeyStore 实现）
        // 其余设置键走 `ui_settings.xml`：模块原先自带旧文件名，壳 417 迁移后每次启动清旧键，
        // 两边各认一个文件，升级后设置回默认、改动也在下次启动被清掉（见 AppTranslatePrefs）
        TranslateSettings.installPrefs(AppTranslatePrefs)
        TranslateSettings.installSecretStore(object : TranslateSecretStore {
            override fun read(context: android.content.Context): String? =
                CredentialVault.get(context, CredentialVault.ID_TRANSLATE_KEY)

            override fun write(context: android.content.Context, key: String) {
                CredentialVault.put(context, CredentialVault.ID_TRANSLATE_KEY, key)
            }

            override fun clear(context: android.content.Context) {
                CredentialVault.remove(context, CredentialVault.ID_TRANSLATE_KEY)
            }
        })
        TranslateRuntime.install(
            this,
            // B2：注册表 = 网络两档（壳）+ 本地一档（flavor 源集；标准版为空）。
            // 引擎是路由层，按最新设置选后端；本地码绝不进 Rust。
            allTranslateBackends(this),
            // 每批一行汇总（命中 / 未命中 / 变体）：翻译缓存「有没有在干活」此前完全不可见 ——
            // 命中率低说明键对不上（后端 / 模型 / 保护开关变了，或原文归一化不一致），
            // 而不是「缓存没生效」。按批记一行，不按段落刷屏。
            log = { Logger.net(it, "翻译") },
        )
        // 「用户正看着界面」的进程级真源（规格 docs/specs/update-feed-design.md §5.3）：
        // 重大事件在前台直接弹详情，后台才发通知。周期任务单独把进程拉起来时没有 Activity，自然算后台。
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                UpdateRuntime.onActivityStarted()
                BackgroundDownloadNotice.onActivityStarted()
            }
            override fun onActivityStopped(activity: Activity) {
                UpdateRuntime.onActivityStopped()
                BackgroundDownloadNotice.onActivityStopped(this@BranchbaseApp)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        // 更新清单的周期拉取（规格 docs/specs/update-feed-design.md §7）：按当前设置排一次 ——
        // 追更开着就保证有周期任务，开关或间隔改过就按新值重排；追更关着就撤掉。
        UpdateWorker.schedule(this)

        // 内建下载：注入「凭据」与「通知小图标」两样 App 侧才知道的东西。
        DownloaderRuntime.install(
            this,
            DownloaderConfig(
                smallIconRes = R.drawable.ic_stat_download,
                auth = AuthProvider { url -> authorizationForHost(url) },
                // 下载进度除了通知栏，再尝试投到厂商的「灵动岛 / 实时活动」：
                // 谷歌实时更新（Android 16）/ 小米超级岛 / OPPO 实况通知。
                // Android 16 走公开实时更新 API；厂商专有扩展不可用时保持普通通知。
                islandExtensions = VendorIslandExtensions.defaults(),
                // 四个通知偏好（锁屏 / 横幅 / 上岛 / 静默）由壳注入：模块不依赖 :app 的偏好真源。
                notificationPolicy = { NotificationPrefsRuntime.policy() },
                notificationLog = { Logger.local(it, "下载通知") },
                // 下载行为（入队 / 开始 / 进度 / 完成 / 失败 / 取消 / 跳转 / 响应）由壳落日志，tag「下载」：
                // 模块不能反过来依赖 :app 的 Logger。任务 id 拼在行首，grep 一个任务用；
                // 级别只有两档，失败与被拒走 WARN。
                downloadLog = { line ->
                    val text = "${line.id} ▸ ${line.message}"
                    when (line.level) {
                        DownloadLogLevel.INFO -> Logger.net(text, "下载")
                        DownloadLogLevel.WARN -> Logger.warn(LogCategory.NETWORK, "下载", text)
                    }
                },
                // 更新包的「下载完成」通知由 App 接管（2026-12-19 用户裁决，versionCode 707）：
                // 安装按钮要等包名与签名校验通过才能出现，模块那条通知在服务里发得太早。
                takeOverFinishedNotification = { task -> task.id.startsWith(UpdateInstall.TASK_PREFIX) },
            ),
        )
        // 通知渠道一开始就建好（建渠道不发通知）：用户在系统设置里立刻就能看到并调它们，
        // 「设备与权限」探测锁屏 / 横幅 / 静默也才有读数。
        DownloaderRuntime.ensureNotificationChannels(this)
        UpdateNotifications.ensureChannels(this)
    }

    /**
     * 只给 GitHub 自有域名附带 token。
     *
     * 引擎在**每一跳重定向**都会回调这里，所以「GitHub 附件 302 到对象存储」时
     * token 不会跟着过去 —— 这正是把策略放在 provider 而不是引擎里的原因。
     */
    private fun authorizationForHost(url: String): String? {
        val account = AccountStore.current(this) ?: return null
        // 纯函数：强制 https + 受控域名；下载引擎在**每一跳重定向**都会回调这里，
        // 所以 GitHub 附件 302 到对象存储时 token 不会跟过去。
        return authorizationFor(url, account.host, account.token)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        // SVG 不是 Coil 的默认格式：依赖在（`coil-svg`）但没注册解码器，README / 文件页里的
        // `.svg` 一律加载失败。`SvgDecoder.Factory()` 必须在 components 里显式加。
        .components { add(SvgDecoder.Factory()) }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(100L * 1024 * 1024)
                .build()
        }
        .crossfade(180)
        .build()

    /**
     * 系统内存压力：返回缓存收到只留紧邻上一页（见 [BackCachePressure]）。
     * 放宽由它自己按时间处理，这里只转发。
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        BackCachePressure.onTrimMemory(level)
    }

    /** 旧版「内存极低」回调（`onTrimMemory` 的前身）：按最重一档处理。 */
    override fun onLowMemory() {
        super.onLowMemory()
        BackCachePressure.onTrimMemory(TRIM_MEMORY_COMPLETE)
    }
}
