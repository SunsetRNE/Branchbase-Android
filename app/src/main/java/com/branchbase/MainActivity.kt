package com.branchbase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.branchbase.ui.adaptive.ProvideAdaptiveLayout
import com.branchbase.ui.translate.LocalTranslateBubbleHost
import com.branchbase.ui.translate.TranslateBubble
import com.branchbase.ui.translate.TranslateBubbleHost
import com.branchbase.ui.notification.NotifLayoutRuntime
import com.branchbase.ui.theme.LocalUiProfile
import com.branchbase.ui.theme.MotionRuntime
import com.branchbase.ui.theme.ThemeRuntime
import com.branchbase.ui.theme.UiProfileRuntime
import com.branchbase.core.RustBridge
import com.branchbase.core.NetworkWatch
import com.branchbase.ui.auth.LoginFlow
import com.branchbase.ui.navigation.ImeContentHost
import com.branchbase.ui.log.DeviceProfile
import com.branchbase.ui.log.FrameWatch
import com.branchbase.ui.log.HangWatch
import com.branchbase.ui.log.LogManager
import com.branchbase.core.fonts.BuiltinFont
import com.branchbase.ui.settings.FontPick
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.ui.settings.fontPreference
import com.branchbase.ui.settings.frameWatchEnabled
import com.branchbase.ui.settings.gitProxy
import com.branchbase.ui.log.Logger
import com.branchbase.ui.theme.BranchbaseTheme

/**
 * 应用入口 Activity。
 *
 * OAuth 走 Device Flow（`core/src/auth/oauth.rs`）：没有浏览器回跳、没有授权码深链，
 * 因此这里不再注册 `branchbase://oauth/callback`，也不再暴露任何接收授权码的入口。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 日志管理器已在 BranchbaseApp.onCreate 里起过（那里才是启动路径的第一笔磁盘 IO）；
        // 这里留一次幂等兜底：万一 Application 的初始化被换掉，日志也不会整个丢掉。
        LogManager.init(applicationContext)
        Logger.ui("App 启动", "System")

        // 设备档案：机型 / 屏幕与刷新率 / 内存核数 / 动画缩放 / 不保留活动 / 省电模式 …
        // 别人发日志过来时，「同样的 120ms 慢帧」在旗舰机与低端机上结论完全不同 ——
        // 这几项直接决定怎么读那些数字（阈值按 60Hz 写死、动画被调小会让动效验收失真）。
        // 只进日志、不加设置页行；每次启动记一组。
        DeviceProfile.log(this)

        // 慢帧守望：把系统每帧下发的 FrameMetrics（与 `dumpsys gfxinfo framestats` 同源）
        // 里挑出的慢帧写进日志 —— 「切页那一下卡了多少毫秒、卡在哪一段」从此不用另开终端敲
        // dumpsys（那个 120 帧窗口 + dump 自身跑在主线程的两个硬伤见 FrameWatch 类注释）
        FrameWatch.install(this)
        // 默认值随编译通道（Beta 开、正式版关），用户可在「设置 → 关于与诊断 → 慢帧日志」改
        Logger.startupOnce("prefs-first-load", "启动 ▸ 首选项首次加载（整份 XML 在主线程解析）")
        FrameWatch.setEnabled(frameWatchEnabled(applicationContext))

        // 主线程卡顿守望：后台每秒投一枚探针，卡住时**从守望线程**写下主线程的调用栈。
        // 慢帧守望抓不到「那一帧根本没画完」的情形 —— 用户报的两次闪退正是如此（切到「发布」
        // Tab 后进程静默消失、日志里一个 ERROR 都没有），见 HangWatch 类注释。
        HangWatch.install()

        // 清理超期短任务记录（后台，不阻塞启动）
        Thread {
            kotlinx.coroutines.runBlocking { com.branchbase.ui.task.TaskStore.prune(applicationContext) }
        }.start()

        // 本地仓库目录迁移：外部存储 → 内部存储（1.0.91 的兼容处理，理由见 LocalRepos.base 的说明）。
        // 后台线程：跨文件系统时要把整棵树复制一遍，可能几百 MB —— 不能压在启动路径上。
        // 结果落一行日志：下一次日志包能直接看出仓库现在落在哪、这次搬迁搬了几个。
        Thread {
            val ctx = applicationContext
            val migration = com.branchbase.core.LocalRepos.migrateFromExternal(ctx)
            val root = com.branchbase.core.LocalRepos.base(ctx).absolutePath
            Logger.local(
                when {
                    migration.failed > 0 ->
                        "本地仓库迁移未完成：成功 ${migration.moved} / 失败 ${migration.failed}（下次启动继续）；根目录 $root"
                    migration.alreadyDone -> "本地仓库根目录 $root（已迁移过）"
                    else -> "本地仓库已迁到内部存储：${migration.moved} 个；根目录 $root"
                },
                "Repos",
            )
        }.start()

        // 账号健康检查（启动后跑一次；之后由用户在「设置 → 账号管理」手动检查）
        Thread {
            kotlinx.coroutines.runBlocking { com.branchbase.core.AccountChecks.checkAll(applicationContext) }
        }.start()

        // 当前账号头像预热：本地没有才拉（老用户升级后首次启动补齐，之后渲染零网络）。
        // 用 `avatarUrl`（快照缺失时回落会话里的 user.avatar_url）而不是裸 `avatar` ——
        // 老版本迁移来的账号只有会话、没有快照，用裸 avatar 会永远跳过预热。
        Thread {
            val ctx = applicationContext
            com.branchbase.core.AccountStore.current(ctx)?.let { acc ->
                val url = acc.avatarUrl
                if (url != null && !com.branchbase.core.AvatarCache.has(ctx, acc.login)) {
                    kotlinx.coroutines.runBlocking {
                        com.branchbase.core.AvatarCache.refresh(ctx, acc.login, url)
                    }
                }
            }
        }.start()

        // 初始化 git 引擎 TLS 证书信任（主线程同步：写 CA bundle + 交给 libgit2 的
        // GIT_OPT_SET_SSL_CERT_LOCATIONS；**不再**改环境变量 —— 多线程下那是 UB，
        // 而且旧写法里真正生效的只有 SSL_CERT_FILE，config 的 sslCAInfo 从未被读取）
        // 这一行也是阶段标记：`gitInitSsl` 会首次触碰 RustBridge → 类初始化 → 加载 11MB .so，
        // 而上面的后台线程（AccountChecks / 头像预热）可能正拿着同一把类初始化锁。
        Logger.startupOnce("jni-and-cert", "启动 ▸ JNI 库与 git 证书（loadLibrary + 190KB CA）")
        val sslOk = RustBridge.gitInitSsl(cacheDir.absolutePath)
        Logger.ui(if (sslOk) "git TLS 证书初始化完成" else "git TLS 证书初始化失败", "SSL")
        // 代理不落明文文件（旧版写在 cacheDir 的 gitconfig 里，可能含 user:pass@）：
        // 值在密文库，启动时重放一次到 Rust 的进程内槽位；用户改代理时由
        // `GitProxyScreen` 立即再调一次 `setGitProxy`。
        val savedProxy = gitProxy(applicationContext)
        if (savedProxy.isNotBlank() && !RustBridge.setGitProxy(cacheDir.absolutePath, savedProxy)) {
            Logger.ui("git 代理恢复失败（本次将直连）", "Proxy")
        }

        // 主题档位在启动时同步一次；之后由 ThemeRuntime 驱动（开关无需层层传参）
        ThemeRuntime.init(applicationContext)
        // 深色冷启动白闪（2026-11-24）：系统启动窗口用 manifest 主题画，里面是浅色底；
        // 首帧之前先把 decor 底色改成**已存档位**对应的底色，避免深色用户看到一帧白。
        // 真正兜住首帧的是 `Theme.kt` 的 SideEffect（Compose 一上屏就同步）；这里只是让
        // 「从窗口创建到首帧」这段尽量短。values-night 的主题负责系统深色那一档的启动窗口。
        run {
            val systemDark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val dark = ThemeRuntime.mode.value.resolveDark(systemDark)
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    (if (dark) com.branchbase.ui.theme.DarkPrimerPalette
                    else com.branchbase.ui.theme.LightPrimerPalette).canvas.toArgb(),
                ),
            )
        }
        com.branchbase.ui.settings.GlassNavigationRuntime.init(applicationContext)
        // 通知显示模式同理：消息页与「设置 → 通知」是两个入口，靠同一份运行时状态收口。
        // 与主题一样要在 setContent **之前**同步 —— 否则存了「按仓库分组」的用户会先闪一帧平铺
        NotifLayoutRuntime.init(applicationContext)
        // UI profile 是**构建期**差异（standard / accessible），在 setContent 前同步一次；
        // 后续 `Modifier.iconTap` 等非 @Composable 路径也能读到它。
        UiProfileRuntime.init(BuildConfig.UI_PROFILE)
        // 字体档位同样在 setContent 前同步：否则首帧会先按系统字体渲染一遍再切成文楷，
        // 用户看到整屏字体闪一下（与主题、通知布局同一条理由）。
        FontRuntime.init(applicationContext)
        // 内置文楷按需下载：构建期默认（-PdefaultFont=wenkai）的验证包，或之前选过文楷的用户，
        // 启动后在后台补一次。**不在启动路径上等** —— 离线 / 慢网时先按系统字体渲染，
        // 设置页里随时可以重试（`BuiltinFont.status`）。已安装时 `ensure` 直接返回，不发请求。
        Thread {
            val ctx = applicationContext
            if (fontPreference(ctx) == FontPick.Wenkai && !BuiltinFont.isInstalled(ctx)) {
                kotlinx.coroutines.runBlocking { BuiltinFont.ensure(ctx) }
                // 下载完成且用户没有在这期间改成别的档位 → 立刻生效（丢掉了就不覆盖用户选择）
                if (BuiltinFont.isInstalled(ctx) && fontPreference(ctx) == FontPick.Wenkai) {
                    FontRuntime.set(ctx, FontPick.Wenkai)
                }
            }
        }.start()
        // 动效档位 + 系统动画缩放（ANIMATOR_DURATION_SCALE）。
        // 必须在 `UiProfileRuntime.init` **之后**：`effective` 要把构建期 profile 一起算进去。
        MotionRuntime.init(applicationContext)

        // 阶段标记：从这一行到首帧之间，跑的是「恢复会话 → 登记账号 → 首页首次组合 + 首帧取数」。
        // 真机数据（14 次启动）里，这一段与慢帧「等待」段的相关系数最高（r=0.957），
        // 所以它必须能出现在慢帧注脚里，否则下一轮还是只能猜。
        Logger.startupOnce("first-composition", "启动 ▸ 首次组合：恢复会话 / 登记账号 / 首页取数")
        setContent {
            val themeMode by ThemeRuntime.mode.collectAsState()
            BranchbaseTheme(mode = themeMode) {
                // UI profile 只改字体缩放（在系统 fontScale 之上再乘一档），不改 density；
                // accessible 的 1.25× 是「大字号」的第一刀，色板/动效/触控目标后续再接。
                val baseDensity = LocalDensity.current
                val profile = UiProfileRuntime.current
                val uiDensity = remember(baseDensity, profile) {
                    Density(
                        density = baseDensity.density,
                        fontScale = baseDensity.fontScale * profile.tokens.fontScaleMultiplier,
                    )
                }
                CompositionLocalProvider(
                    LocalDensity provides uiDensity,
                    LocalUiProfile provides profile,
                ) {
                    // 窗口尺寸在这里收敛成一份 LayoutPlan，下面所有页面/导航栏只消费它；
                    // 页面不再各自读 screenWidthDp 写断点（见 ui/adaptive/AdaptiveLayout.kt）。
                    ProvideAdaptiveLayout {
                        // 沉浸式翻译的悬浮球 / 工具面板是**原生覆盖层**（见 ui/translate/TranslateBubble.kt）：
                        // 会话在这里建一次，正文页（ReadmeWebView）通过 CompositionLocal 绑上来，
                        // 控件画在最上层 —— 位置锚定窗口，不受正文 WebView 高度影响。
                        val translateHost = remember { TranslateBubbleHost() }
                        CompositionLocalProvider(LocalTranslateBubbleHost provides translateHost) {
                            // 全仓唯一的 IME 宿主：键盘升降只改这里的布局 padding，
                            // 页面不必各自读 insets（理由见 ImeInsets.kt）。
                            ImeContentHost {
                                Box(Modifier.fillMaxSize()) {
                                    LoginFlow()
                                    TranslateBubble(translateHost)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 回到前台补一次远端可达性复核。
     *
     * 正常路径由 `NetworkWatch` 的网络回调覆盖；这里兜的是「回调没投到（后台冻结 / 平台差异）」
     * 的情况 —— 否则用户从 VPN 客户端切回来时，App 还带着接入前的结论。
     */
    override fun onResume() {
        super.onResume()
        NetworkWatch.refresh(applicationContext)
        // 用户可能刚在系统设置里改了「动画程序时长缩放 / 移除动画」；
        // 回到前台现读一次，下一次页面切换就按新值走（不重建 Activity）。
        MotionRuntime.refreshSystemScale(applicationContext)
    }


}
