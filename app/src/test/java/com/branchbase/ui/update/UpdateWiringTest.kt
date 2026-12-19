package com.branchbase.ui.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新提示接线的钉子（规格 `docs/specs/update-feed-design.md` §10）。
 *
 * 这一串（设置入口 → 二级页 → 引导页 → 宿主 → 公告条）全是「忘了接也照样编译」的环节：
 * 少接一处，界面不报错，只是更新页进不去 / 引导页不出现 / 公告条不显示 / 通知发不出去 / 静默安装装不上。所以按源码钉住。
 * 周期任务与通知（批次 5）、静默安装（批次 6）也在这一串里。
 */
class UpdateWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    private val gate = "src/main/java/com/branchbase/ui/auth/CommitModeGuide.kt"
    private val host = "src/main/java/com/branchbase/ui/update/UpdateHost.kt"
    private val settings = "src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt"
    private val runtime = "src/main/java/com/branchbase/core/update/UpdateRuntime.kt"
    private val worker = "src/main/java/com/branchbase/core/update/UpdateWorker.kt"
    private val notifications = "src/main/java/com/branchbase/ui/update/UpdateNotifications.kt"
    private val decide = "src/main/java/com/branchbase/core/update/UpdateDecide.kt"

    @Test
    fun `更新宿主挂在门的整层且按是否进主界面分流`() {
        val text = source(gate)
        assertTrue(
            "UpdateHost 在 PageSwitcher 之后（同一层），不挂在某一格里",
            Regex("""PageSwitcher\([\s\S]*?\n        UpdateHost\(""").containsMatchIn(text),
        )
        assertTrue("普通更新与公告条要等进了主界面", text.contains("mainActive = route == GateRoute.Main"))
        assertTrue("宿主按当前该不该画分流", source(host).contains("visibleSurfaces(surfaces, mainActive)"))
    }

    @Test
    fun `追更引导夹在提交模式引导与主界面之间`() {
        val text = source(gate)
        assertTrue(
            "路由顺序：提交模式没配 → 追更没问 → 主界面",
            Regex("""!configured -> GateRoute\.Guide[\s\S]{0,80}?!followAsked -> GateRoute\.UpdateGuide[\s\S]{0,80}?else -> GateRoute\.Main""")
                .containsMatchIn(text),
        )
        assertTrue("三格各有深度", text.contains("data object UpdateGuide : GateRoute"))
        assertTrue(
            "引导页也有「再按一次退出」",
            Regex("""GateRoute\.UpdateGuide -> \{[\s\S]{0,160}?PageBackHandler\(enabled = true\)""").containsMatchIn(text),
        )
    }

    @Test
    fun `引导页两张卡都把追更与已问过落盘`() {
        val text = source(gate)
        // 只看引导页那一格：O1 的补记也写「已问过」，但不在这一格里。
        val guide = text.substringAfter("GateRoute.UpdateGuide -> {").substringBefore("GateRoute.Main ->")
        assertTrue(guide.contains("setUpdateFollow(context, true)"))
        assertTrue(guide.contains("setUpdateFollow(context, false)"))
        assertEquals("两张卡各写一次「已问过」", 2, Regex("""setUpdateFollowAsked\(context\)""").findAll(guide).count())
    }

    @Test
    fun `老用户不补问且判据不是品牌时刻`() {
        val text = source(gate)
        assertTrue(text.contains("installedBeforeUpdateGuide(context)"))
        assertTrue(
            "品牌时刻在首次安装的第一次启动就播完，不能当老用户的判据",
            !text.contains("brandMomentPlayed"),
        )
    }

    @Test
    fun `公告条在切换器之上占位`() {
        val text = source(gate)
        val banner = text.indexOf("AnnouncementBanner(banner.item")
        val switcher = text.indexOf("PageSwitcher(")
        assertTrue("公告条要放在切换器上面", banner in 0 until switcher)
        assertTrue("公告条垫掉状态栏后，下面不再重复让位", text.contains("consumeWindowInsets(WindowInsets.statusBars)"))
    }

    @Test
    fun `设置页的入口与二级页都接上了`() {
        val sub = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
        assertTrue(
            "设置页应有「更新」入口",
            sub.contains("onOpenUpdate: () -> Unit") && sub.contains("onClick = onOpenUpdate"),
        )
        val profile = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue(
            "二级页要能打开",
            profile.contains("SubPage.Update -> com.branchbase.ui.update.UpdateSettingsScreen(onBack = { backSubPage() })"),
        )
        assertTrue("入口要能跳过去", profile.contains("onOpenUpdate = { openSubPage(SubPage.Update) }"))
        assertTrue(
            "「设置」下面的页要在 subPageDepth 里登记",
            // 两页之间允许夹着别的登记项（674 起多了 `SubPage.MessageStream`）：钉的是「这两页都在 depth 2 那一档」，
            // 不是它们在清单里相邻 —— `SettingsSpecTest` 另有从路由反推的钉子管「谁漏登记」。
            Regex("""SubPage\.DefaultBehavior,[\s\S]*?SubPage\.Update,\s*-> 2""").containsMatchIn(profile),
        )
    }

    @Test
    fun `立即更新走应用内下载_强制更新留去下载页`() {
        val text = source(host)
        assertTrue(
            "「立即更新」应发起应用内下载",
            text.contains("UpdateInstall.download(context, prompt.build.applicationId, prompt.track, downloadTitle)"),
        )
        assertTrue(
            "强制更新要留「去下载页」",
            Regex("""if \(prompt\.forced\) \{[\s\S]{0,200}?action_open_download_page""").containsMatchIn(text),
        )
        assertTrue("正文末尾给「查看完整说明」", text.contains("R.string.action_view_release_notes"))
    }

    @Test
    fun `安装前再查一遍包名与签名`() {
        val install = source("src/main/java/com/branchbase/core/update/UpdateInstall.kt")
        assertTrue(install.contains("archiveIdentity(app, file)"))
        assertTrue(install.contains("identity.packageName != applicationId"))
        assertTrue("同包更新比本机指纹", install.contains("signatureFingerprint(app)"))
        assertTrue("跨通道比目标通道的钥匙", install.contains("channelFingerprint(applicationId)"))
        assertTrue("校验不过就删包", Regex("""if \(!ok\) \{[\s\S]{0,120}?file\.delete\(\)""").containsMatchIn(install))
        assertTrue("只在下载完成那一刻拉起安装器", install.contains("DownloadStatus.COMPLETED"))
    }

    @Test
    fun `设置页有自动更新与通道两行`() {
        val screen = source("src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt")
        assertTrue(screen.contains("R.string.label_update_auto"))
        assertTrue(screen.contains("R.string.label_update_channel"))
        assertTrue("通道面板两行由纯函数给", screen.contains("channelOptions(feed, context.packageName)"))
        assertTrue("另一个通道走并排安装的同一条下载链路", screen.contains("UpdateInstall.download("))
    }

    @Test
    fun `七个键集中声明`() {
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        listOf(
            "UPDATE_FOLLOW",
            "UPDATE_TRACK",
            "UPDATE_CHECK_INTERVAL",
            "UPDATE_FOLLOW_ASKED",
            "UPDATE_AUTO",
            "UPDATE_EVENTS_PUSH",
            "UPDATE_SILENT_INSTALL",
        ).forEach {
            assertTrue("缺键：$it", keys.contains("const val $it"))
        }
    }

    @Test
    fun `手动检查与进主界面的检查走同一份真源`() {
        val screen = source("src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt")
        assertTrue("「检查更新」交给 UpdateRuntime", screen.contains("UpdateRuntime.checkNow(context)"))
        assertTrue("结果贴着那一行显示", screen.contains("UpdateRuntime.manual.collectAsState()"))
        assertTrue("9 档间隔逐个列出", screen.contains("UpdateInterval.entries.forEach"))
        assertTrue("进主界面按间隔节流拉一次", source(host).contains("UpdateRuntime.refreshIfDue(context)"))
        assertTrue("事件有独立的检查入口", screen.contains("UpdateRuntime.checkEventsNow(context)"))
        assertTrue("事件检查的结论贴着那一行显示", screen.contains("UpdateRuntime.eventsManual.collectAsState()"))
        assertTrue("离开页面时两行都清掉", source(runtime).contains("_eventsManual.value = EventsManualState.IDLE"))
    }

    @Test
    fun `检查更新不推事件_事件只由自己的按钮与自动检查推`() {
        val runtime = source(this.runtime)
        assertTrue(
            "「检查更新」不推事件",
            runtime.contains("val events = if (manual) emptyList() else surfaces.filterIsInstance<UpdateSurface.EventPush>()") &&
                runtime.contains("val toNotify = if (visible || manual) surfaces.filterNot { it is UpdateSurface.EventPush } else surfaces"),
        )
        assertTrue(
            "事件检查用纯函数筛时间窗与包名",
            runtime.contains("activeEvents(feed, BuildConfig.APPLICATION_ID, System.currentTimeMillis())"),
        )
    }

    @Test
    fun `紧急事件走 HIGH 渠道_普通事件走 DEFAULT`() {
        val text = source(notifications)
        assertTrue("紧急事件有自己的渠道", text.contains("""const val CHANNEL_EVENTS_URGENT = "branchbase_events_urgent""""))
        assertTrue(
            "紧急渠道是 HIGH",
            Regex("""CHANNEL_EVENTS_URGENT,\s*context\.getString\(R\.string\.update_channel_events_urgent_name\),\s*NotificationManager\.IMPORTANCE_HIGH""")
                .containsMatchIn(text),
        )
        assertTrue(
            "普通渠道仍是 DEFAULT",
            Regex("""CHANNEL_EVENTS,\s*context\.getString\(R\.string\.update_channel_events_name\),\s*NotificationManager\.IMPORTANCE_DEFAULT""")
                .containsMatchIn(text),
        )
        assertTrue(
            "按 level 选渠道",
            text.contains("if (surface.item.isCritical) CHANNEL_EVENTS_URGENT else CHANNEL_EVENTS"),
        )
        assertTrue("API 26 以下用单条优先级兜底", text.contains("NotificationCompat.PRIORITY_HIGH"))
    }

    @Test
    fun `周期任务在启动时排一次_追更开关与改间隔时重排`() {
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue("启动时按当前设置排一次", app.contains("UpdateWorker.schedule(this)"))
        val screen = source(settings)
        assertEquals(
            "设置页两处重排：追更开关、改间隔",
            2,
            Regex("""UpdateWorker\.schedule\(context\)""").findAll(screen).count(),
        )
        val text = source(worker)
        assertTrue(
            "追更关掉就撤掉",
            Regex("""!updateFollow\(context\)[\s\S]{0,160}?cancelUniqueWork""").containsMatchIn(text),
        )
        assertTrue("间隔没变不顶掉正在跑的那一轮", text.contains("ExistingPeriodicWorkPolicy.KEEP"))
        assertTrue("间隔变了才重排", text.contains("ExistingPeriodicWorkPolicy.UPDATE"))
        assertTrue("要联网才跑", text.contains("NetworkType.CONNECTED"))
        assertTrue(
            "后台只发通知，不自动下载",
            source(runtime).contains("apply(context, UpdateStore.fetch(context), manual = false, auto = false)"),
        )
    }

    @Test
    fun `通知权限只在用户主动表态时申请`() {
        val guide = source(gate).substringAfter("GateRoute.UpdateGuide -> {").substringBefore("GateRoute.Main ->")
        assertTrue("引导页选「追更」时申请一次", guide.contains("NotificationPermission.canRequest(context)"))
        val screen = source(settings)
        assertTrue("设置里打开事件推送时申请一次", screen.contains("NotificationPermission.canRequest(context)"))
        assertTrue("事件推送一行只在追更开时出现", screen.contains("R.string.label_update_events_push"))
        val text = source(notifications)
        assertTrue("通知层自己不申请权限", !text.contains("RequestPermission"))
        assertTrue("两条渠道", text.contains("branchbase_updates") && text.contains("branchbase_events"))
        assertTrue("没授权就不发", text.contains("NotificationPermission.isGranted(context)"))
    }

    @Test
    fun `事件通知点开进 App 看详情`() {
        val activity = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue("App 已在运行时点通知走 onNewIntent", activity.contains("override fun onNewIntent"))
        assertEquals(
            "冷启动与已在运行各接一次",
            2,
            Regex("""UpdateRuntime\.openEvent\(""").findAll(activity).count(),
        )
        assertTrue("宿主把详情画出来", source(host).contains("UpdateRuntime.openedEvents.collectAsState()"))
        assertTrue("通知带上事件 id", source(notifications).contains("EXTRA_EVENT_ID"))
    }

    @Test
    fun `事件前台直接弹详情_后台才发通知`() {
        val runtime = source(this.runtime)
        // 两句各钉各的，再钉先后：前台的事件先从通知名单里剔掉，再排进详情队列。
        val excludeAt = runtime.indexOf("val toNotify = if (visible || manual) surfaces.filterNot { it is UpdateSurface.EventPush } else surfaces")
        val queueAt = runtime.indexOf("if (visible) events.forEach { queueEvent(it.item) }")
        assertTrue("前台的事件不进通知", excludeAt >= 0)
        assertTrue("前台的事件排进详情队列", queueAt > excludeAt)
        assertTrue(
            "详情真的画出来才记「已推过」",
            source(host).contains("UpdateRuntime.markEventShown(context, event.id)") &&
                runtime.contains("UpdateStore.markEventsPushed(context, setOf(id))"),
        )
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue(
            "界面可见性由 Activity 生命周期维护",
            app.contains("registerActivityLifecycleCallbacks") &&
                app.contains("UpdateRuntime.onActivityStarted()") &&
                app.contains("UpdateRuntime.onActivityStopped()"),
        )
        assertTrue(
            "追更关掉后不推事件",
            source(decide).contains("if (local.follow && local.eventsPush)"),
        )
    }

    @Test
    fun `静默安装按 root 到 adb 到系统安装器顺延_校验在前`() {
        val install = source("src/main/java/com/branchbase/core/update/UpdateInstall.kt")
        assertTrue("开着才走静默安装", install.contains("if (updateSilentInstall(app))"))
        assertTrue(
            "校验在前：包名与签名不对的包不交给 root / shell",
            Regex("""verify\(app, file, applicationId\)[\s\S]{0,400}?updateSilentInstall\(app\)""").containsMatchIn(install),
        )
        assertTrue("通道顺序由纯函数给（root > adb > 系统安装器）", install.contains("installOrder("))
        assertTrue("root 一档", install.contains("RootInstaller.install(file)"))
        assertTrue("adb 一档", install.contains("ShizukuInstaller.install(app, file)"))
        assertTrue(
            "每一档失败都只是顺延，最后落到系统安装器",
            Regex("""is ShizukuInstaller\.Result\.Failed[\s\S]{0,900}?installDownloadedApk\(app, file\)""").containsMatchIn(install),
        )
        val service = source("src/main/java/com/branchbase/core/update/ShizukuUserService.kt")
        val rootInstaller = source("src/main/java/com/branchbase/core/update/RootInstaller.kt")
        val installCommand = source("src/main/java/com/branchbase/core/update/SilentInstallCommand.kt")
        assertTrue(
            "两档共用同一条命令（各拼各的，迟早又只改一档）",
            service.contains("silentInstallCommand(apkPath, apk.length())") &&
                rootInstaller.contains("silentInstallCommand(file.absolutePath, file.length())"),
        )
        assertTrue("adb 通道经 sh -c 起这条命令", service.contains("\"/system/bin/sh\", \"-c\""))
        assertTrue(
            "包经管道交给 pm：不再把安装包重定向成 pm 的标准输入（FUSE 上的 fd 经 binder 交给 system_server 会被内核按 SELinux 拒）",
            !service.contains("redirectInput("),
        )
        assertTrue("两档都固定装到 0 号用户", installCommand.contains("pm install -r --user 0"))
        assertTrue("包经管道交给 pm", installCommand.contains("| /system/bin/pm install -r --user 0 -S \$sizeBytes"))
        assertTrue("root 安装也认 pm 的 Success 那一行", rootInstaller.contains("pmInstallSucceeded(result.output)"))
        val installer = source("src/main/java/com/branchbase/core/update/ShizukuInstaller.kt")
        assertTrue("绑定与解绑都在主线程", installer.contains("Dispatchers.Main.immediate"))
        assertTrue("阻塞的那一段在 IO", installer.contains("withContext(Dispatchers.IO)"))
        assertTrue("用用户服务，不用已弃用的 newProcess", !installer.contains("newProcess"))
        assertTrue("绑定有超时", installer.contains("withTimeoutOrNull"))
        assertTrue(
            "用户服务参数要带进程名后缀：API 13.1.5 的 bindUserService 要求它非空，漏设每次绑定都抛 NPE、静默安装永远退回系统安装器",
            installer.contains(".processNameSuffix("),
        )
        assertTrue(
            "绑不上有三条路（被拒 / 连上之前断开 / 本地超时），各有一行日志：原因只在服务端日志里，客户端不写就永远查不出",
            installer.contains("绑定用户服务失败") &&
                installer.contains("连上之前就断开") &&
                installer.contains("绑定用户服务超时"),
        )
    }

    @Test
    fun `系统安装器的三种结局都写日志`() {
        val release = source("src/main/java/com/branchbase/ui/repository/ReleaseScreens.kt")
        val fn = release.substringAfter("internal fun installDownloadedApk(").substringBefore("\n}")
        assertTrue("已交给系统安装器", fn.contains("已交给系统安装器"))
        assertTrue("拉起失败", fn.contains("拉起系统安装器失败"))
        assertTrue("没有「安装未知应用」授权", fn.contains("没有「安装未知应用」授权"))
        assertTrue("授权页拉不起来也写一行", fn.contains("拉起「安装未知应用」授权页失败"))
        assertTrue("tag 固定", release.contains("\"SystemInstaller\""))
    }

    @Test
    fun `授权页从非 Activity 的 context 拉起要带 NEW_TASK`() {
        // 2026-12-19（versionCode 705）：更新链路传的是 application context（`UpdateInstall.finish`），
        // 不带 NEW_TASK 时 startActivity 当场抛 AndroidRuntimeException，授权页从来没开过。
        val release = source("src/main/java/com/branchbase/ui/repository/ReleaseScreens.kt")
        val fn = release.substringAfter("internal fun installDownloadedApk(").substringBefore("\n}")
        assertTrue(
            "拿不到 Activity 时要补 NEW_TASK",
            fn.contains("context.findActivity() != null") &&
                fn.contains("if (!fromActivity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)"),
        )
        assertTrue(
            "从 Activity 拉时不加：设置页要叠在本应用的任务上，按返回直接回到这里",
            fn.contains("val fromActivity = context.findActivity() != null"),
        )
        assertTrue("拆 wrapper 的辅助函数在", release.contains("private tailrec fun Context.findActivity()"))
        val install = source("src/main/java/com/branchbase/core/update/UpdateInstall.kt")
        assertTrue("更新链路确实传的是 application context", install.contains("installDownloadedApk(app, file)"))
    }

    @Test
    fun `切到后台的下载横幅有防抖_弹不弹由模块决定`() {
        // 2026-12-19（versionCode 706）：有下载在跑、应用切到后台、且实际没上岛时弹一次横幅。
        val notice = source("src/main/java/com/branchbase/core/update/BackgroundDownloadNotice.kt")
        assertTrue("等 1 秒再确认", notice.contains("SETTLE_MS = 1_000L") && notice.contains("delay(SETTLE_MS)"))
        assertTrue("1 秒内又回来就不算切后台", notice.contains("if (UpdateRuntime.foreground) return@launch"))
        assertTrue("最后一个 Activity 不可见才开始计时", notice.contains("if (UpdateRuntime.foreground) return"))
        assertTrue("弹不弹交给 :downloader", notice.contains("DownloaderRuntime.onAppBackgrounded(context.applicationContext)"))
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue(
            "生命周期回调两头都接上",
            app.contains("BackgroundDownloadNotice.onActivityStarted()") &&
                app.contains("BackgroundDownloadNotice.onActivityStopped(this@BranchbaseApp)"),
        )
        val runtime = source("../downloader/src/main/java/com/branchbase/downloader/DownloaderRuntime.kt")
        assertTrue("每个任务只弹一次", runtime.contains("backgroundNoticed.add(it.id)"))
        val strings = source("../downloader/src/main/res/values/strings.xml")
        listOf(
            "downloader_background_title", "downloader_background_item",
            "downloader_background_multi", "downloader_background_queued",
        ).forEach { assertTrue("模块文案缺 $it", strings.contains("name=\"$it\"")) }
    }

    @Test
    fun `更新包在后台完成时发通知_前台照旧直接拉起`() {
        // 2026-12-19（versionCode 707）：应用在后台时直接拉起会被系统静默拦下、Toast 也没人收。
        val install = source("src/main/java/com/branchbase/core/update/UpdateInstall.kt")
        val fn = install.substringAfter("private suspend fun finish(").substringBefore("\n    }\n")
        assertTrue("前台照旧直接拉起", fn.contains("if (UpdateRuntime.foreground) {") && fn.contains("_messages.emit(installDownloadedApk(app, file))"))
        assertTrue("后台发通知", fn.contains("UpdateInstallNotifications.ready(app, file, direct = updateInstallBackgroundDirect(app))"))
        assertTrue("校验失败在后台也要有通知", fn.contains("UpdateInstallNotifications.verifyFailed(app)"))
        assertTrue("静默安装成功在后台也要有通知", fn.contains("UpdateInstallNotifications.installed(app)"))
        assertTrue("任务 id 前缀是接管完成通知的判据", install.contains("const val TASK_PREFIX = \"update:\""))
    }

    @Test
    fun `更新包的完成通知由 App 接管`() {
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue(
            "壳按任务 id 前缀认出更新包",
            app.contains("takeOverFinishedNotification = { task -> task.id.startsWith(UpdateInstall.TASK_PREFIX) }"),
        )
        val notifications = source("../downloader/src/main/java/com/branchbase/downloader/DownloadNotifications.kt")
        val finished = notifications.substringAfter("fun finished(task: DownloadTask, ok: Boolean)").substringBefore("\n    }\n")
        assertTrue(
            "只在成功时让出，失败通知照发",
            finished.contains("if (ok && DownloaderRuntime.config.takeOverFinishedNotification(task))"),
        )
    }

    @Test
    fun `安装方式抽屉里的后台直接拉起_默认关_未授权给去授权`() {
        val screen = source(settings)
        assertTrue(
            "开关在抽屉里",
            screen.contains("R.string.label_install_background_direct") &&
                screen.contains("checked = backgroundDirect,"),
        )
        assertTrue(
            "未授予全屏通知时给去授权入口",
            screen.contains("if (backgroundDirect && !canFullScreen)") &&
                screen.contains("R.string.note_full_screen_intent_missing"),
        )
        assertTrue("从授权页返回要重读", screen.contains("Lifecycle.Event.ON_RESUME"))
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        assertTrue(
            "默认关",
            keys.contains("getBoolean(SettingsKeys.UPDATE_INSTALL_BACKGROUND_DIRECT, false)"),
        )
        val notifications = source("src/main/java/com/branchbase/ui/update/UpdateInstallNotifications.kt")
        assertTrue(
            "全屏意图只在开关开着且已授权时挂",
            notifications.contains("val fullScreen = direct && canUseFullScreenIntent(context)") &&
                notifications.contains("if (fullScreen) builder.setFullScreenIntent(launch, true)"),
        )
        assertTrue(
            "安装按钮用普通 PendingIntent",
            notifications.contains("PendingIntent.getActivity(\n            context,\n            REQ_READY,"),
        )
        assertTrue(
            "没有安装未知应用授权时按钮先跳授权页",
            notifications.contains("DownloadActions.unknownSourcesSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)"),
        )
        assertTrue("通知发不出去只记日志", notifications.contains("但通知发不出去"))
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android.permission.USE_FULL_SCREEN_INTENT"))
        val actions = source("../downloader/src/main/java/com/branchbase/downloader/DownloadActions.kt")
        assertTrue("安装器 Intent 单独拿得出来", actions.contains("fun installIntent(context: Context, file: File): Intent?"))
    }

    @Test
    fun `静默安装一行只在自动更新开着时出现_三种状态各有出路`() {
        val screen = source(settings)
        assertTrue(
            "自动更新关着时不出现",
            Regex("""auto != UpdateAuto\.OFF[\s\S]{0,80}?SilentInstallRow\(\)""").containsMatchIn(screen),
        )
        // 2026-12-17（settings-design §二十七）：这一行抽成共用组件，「更新」与「设备特权」两页各画一次
        val row = source("src/main/java/com/branchbase/ui/update/SilentInstallRow.kt")
        assertTrue(row.contains("R.string.label_update_silent_install"))
        assertTrue("没运行 → 打开管理器", row.contains("openShizukuManager(context)"))
        assertTrue("没授权 → 申请", row.contains("ShizukuInstaller.requestPermission()"))
        assertTrue(
            "自动更新关着时，设备特权页那一行画成禁用行并给去更新页的出路",
            row.contains("note_silent_install_auto_off") && row.contains("onOpenUpdate"),
        )
        val privilege = source("src/main/java/com/branchbase/ui/settings/PrivilegeSettingsScreen.kt")
        assertTrue("设备特权页也画这一行", privilege.contains("SilentInstallRow("))
        assertTrue(
            "两页是同一个开关：只有运行时真源写盘，没有第二个落盘口",
            row.contains("UpdateInstallRuntime.setSilent(context, it)") && !row.contains("setUpdateSilentInstall"),
        )
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        assertTrue(
            "自动更新关掉后不留一个看不见的开关继续生效",
            Regex("""fun updateSilentInstall\([\s\S]{0,260}?UpdateAuto\.OFF""").containsMatchIn(keys),
        )
    }

    @Test
    fun `用户服务按类名加载_类名不被 R8 改掉`() {
        val rules = source("proguard-rules.pro")
        assertTrue("缺 keep 规则", rules.contains("-keep class com.branchbase.core.update.ShizukuUserService "))
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue("Binder 入口", manifest.contains("rikka.shizuku.ShizukuProvider"))
        val service = source("src/main/java/com/branchbase/core/update/ShizukuUserService.kt")
        assertTrue("无参与带 Context 的两个构造都要留着", service.contains("class ShizukuUserService()") && service.contains("constructor(context: Context)"))
        assertTrue(
            "用户服务进程里 App 的单例没有初始化",
            !service.contains("Logger") && !service.contains("LocalPrefs") && !service.contains("UpdateStore"),
        )
        val binder = source("src/main/java/com/branchbase/core/update/UpdateInstallerBinder.kt")
        assertTrue("接口令牌两端一致", binder.contains("com.branchbase.core.update.IUpdateInstaller"))
        assertTrue("销毁事务两个码都认", service.contains("16777114") && service.contains("16777115"))
    }
}
