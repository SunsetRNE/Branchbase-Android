package com.branchbase

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.branchbase.browse.AppBrowseStrings
import com.branchbase.browse.LocalBrowseStrings
import com.branchbase.messages.ui.LocalNotifStrings
import com.branchbase.ui.notification.AppNotifStrings
import com.branchbase.uikit.adaptive.ProvideAdaptiveLayout
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.rail.FloatingBarReservedRuntime
import com.branchbase.ui.rail.SideRailHost
import com.branchbase.translate.rail.LocalTranslateRailHost
import com.branchbase.translate.rail.TranslateRailHost
import com.branchbase.ui.notification.NotifLayoutRuntime
import com.branchbase.ui.update.UpdateNotifications
import com.branchbase.theme.LocalUiProfile
import com.branchbase.ui.theme.AppMotionSettings
import com.branchbase.ui.theme.AppThemeFonts
import com.branchbase.ui.theme.AppThemeSettings
import com.branchbase.uikit.BubbleHost
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.uikit.theme.ThemeRuntime
import com.branchbase.theme.UiProfileRuntime
import com.branchbase.core.NetworkWatch
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.ui.auth.LoginFlow
import com.branchbase.ui.navigation.ImeContentHost
import com.branchbase.ui.log.FrameWatch
import com.branchbase.ui.log.HangWatch
import com.branchbase.ui.log.LogManager
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.ui.settings.HighlightCrashNoticeHost
import com.branchbase.ui.settings.frameWatchEnabled
import com.branchbase.ui.log.Logger
import com.branchbase.uikit.theme.BranchbaseTheme
import kotlinx.coroutines.flow.drop

/**
 * 应用入口 Activity。
 *
 * OAuth 走 Device Flow（`core/src/auth/oauth.rs`）：没有浏览器回跳、没有授权码深链，
 * 因此这里不再注册 `branchbase://oauth/callback`，也不再暴露任何接收授权码的入口。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 从「重大事件」通知点进来：把事件 id 交给更新真源，登录后的门会把详情画出来（规格 §5.3）。
        UpdateRuntime.openEvent(applicationContext, intent.getStringExtra(UpdateNotifications.EXTRA_EVENT_ID))

        // 日志管理器已在 BranchbaseApp.onCreate 里起过（那里才是启动路径的第一笔磁盘 IO）；
        // 这里留一次幂等兜底：万一 Application 的初始化被换掉，日志也不会整个丢掉。
        LogManager.init(applicationContext)
        Logger.ui("App 启动", "System")

        // 慢帧守望：把系统每帧下发的 FrameMetrics（与 `dumpsys gfxinfo framestats` 同源）
        // 里挑出的慢帧写进日志 —— 「切页那一下卡了多少毫秒、卡在哪一段」从此不用另开终端敲
        // dumpsys（那个 120 帧窗口 + dump 自身跑在主线程的两个硬伤见 FrameWatch 类注释）
        FrameWatch.install(this)
        // 默认值随编译通道（Beta 开、正式版关），用户可在「设置 → 关于与诊断 → 慢帧日志」改
        Logger.startupOnce("prefs-first-load", "启动 ▸ 首选项首次加载（ui_settings 纯标量）")
        FrameWatch.setEnabled(frameWatchEnabled(applicationContext))

        // 主线程卡顿守望：后台每秒投一枚探针，卡住时**从守望线程**写下主线程的调用栈。
        // 慢帧守望抓不到「那一帧根本没画完」的情形 —— 用户报的两次闪退正是如此（切到「发布」
        // Tab 后进程静默消失、日志里一个 ERROR 都没有），见 HangWatch 类注释。
        HangWatch.install()

        // 主题档位在启动时同步一次；之后由 ThemeRuntime 驱动（开关无需层层传参）。
        // B4c2：档位落盘与字体家族都是注入的（主题层搬进 `:ui-kit`，模块不碰偏好存储与字体字节），
        // 先装实现再 `init` —— 顺序错了不会崩，只会「设置不生效」。
        ThemeRuntime.settings = AppThemeSettings
        ThemeRuntime.fonts = AppThemeFonts
        ThemeRuntime.init(applicationContext)
        // 深色冷启动白闪：系统启动窗口用 manifest 主题画，而系统只知道「系统深色」。
        // `BranchbaseApp` 已把 App 档位同步成应用级夜间模式（`AppNightMode`，API 31+），
        // 下一次启动窗口会按 App 档位解析；这里再把 decor 底色改成**已存档位**对应的底色，
        // 让「窗口创建 → 首帧」这段尽量短。真正兜住首帧的是 `Theme.kt` 的 SideEffect。
        run {
            val systemDark = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val dark = ThemeRuntime.mode.value.resolveDark(systemDark)
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    (if (dark) com.branchbase.theme.DarkPrimerPalette
                    else com.branchbase.theme.LightPrimerPalette).canvas.toArgb(),
                ),
            )
        }
        com.branchbase.ui.settings.GlassNavigationRuntime.init(applicationContext)
        // 「仓库列表落在主 Tab」同理：主界面底栏与个人页底栏都读这一份运行时状态，
        // 开关在「设置 → 默认行为管理」里改，两处栏形要立刻跟着换。
        com.branchbase.ui.settings.ReposTabRuntime.init(applicationContext)
        // 通知显示模式同理：消息页与「设置 → 通知」是两个入口，靠同一份运行时状态收口。
        // 与主题一样要在 setContent **之前**同步 —— 否则存了「按仓库分组」的用户会先闪一帧平铺
        NotifLayoutRuntime.init(applicationContext)
        // 「自动更新」与「静默安装」同理：静默安装开关在「更新」与「设备特权」两页各显示一次，
        // 两页读的是这一份运行时状态（看似两个开关，实际是一个）。
        com.branchbase.ui.settings.UpdateInstallRuntime.init(applicationContext)
        // 通知偏好（锁屏 / 横幅 / 上岛 / 静默）同理：设置页的开关与后台发通知读的是这一份。
        com.branchbase.ui.settings.NotificationPrefsRuntime.init(applicationContext)
        // 应用帧率（设置 → 通用 → 应用帧率）：启动这一次要在窗口加进 WindowManager **之前**落好 ——
        // 晚一步，第一帧会先按系统刷新率画出来再切过去。之后的改动由下面 setContent 里的收集器接。
        com.branchbase.ui.settings.AppFrameRateRuntime.init(applicationContext)
        com.branchbase.ui.settings.applyAppFrameRate(this, com.branchbase.ui.settings.AppFrameRateRuntime.choice.value)
        // UI profile 是**构建期**差异（standard / accessible），在 setContent 前同步一次；
        // 后续 `Modifier.iconTap` 等非 @Composable 路径也能读到它。
        UiProfileRuntime.init(BuildConfig.UI_PROFILE)
        // 字体档位同样在 setContent 前同步：否则首帧会先按系统字体渲染一遍再切成文楷，
        // 用户看到整屏字体闪一下（与主题、通知布局同一条理由）。
        FontRuntime.init(applicationContext)
        // 动效档位 + 系统动画缩放（ANIMATOR_DURATION_SCALE）。
        // 必须在 `UiProfileRuntime.init` **之后**：`effective` 要把构建期 profile 一起算进去。
        // 档位的落盘读写是注入的（B4c1：枚举与运行时搬进 `:ui-kit`，模块不碰偏好存储），先装再读。
        MotionRuntime.settings = AppMotionSettings
        MotionRuntime.init(applicationContext)

        // 阶段标记：从这一行到首帧之间，跑的是「恢复会话 → 登记账号 → 首页首次组合 + 首帧取数」。
        // 真机数据（14 次启动）里，这一段与慢帧「等待」段的相关系数最高（r=0.957），
        // 所以它必须能出现在慢帧注脚里，否则下一轮还是只能猜。
        Logger.startupOnce("first-composition", "启动 ▸ 首次组合：恢复会话 / 登记账号 / 首页取数")
        setContent {
            val themeMode by ThemeRuntime.mode.collectAsState()
            // 应用帧率：设置页改完 `AppFrameRateRuntime` 就变，这里立刻落到窗口上。
            // 启动那一次已经在上面落过，所以只接变化（drop(1)）。
            LaunchedEffect(Unit) {
                com.branchbase.ui.settings.AppFrameRateRuntime.choice.drop(1).collect {
                    com.branchbase.ui.settings.applyAppFrameRate(this@MainActivity, it)
                }
            }
            // 模块组合函数的文案入口（B4a 起）：key → 本壳资源。B4c2 把主题层搬进 `:ui-kit` 之后，
            // 这处 provide 必须挑到 `:app` 的根 —— 放在这一层，登录引导里那两份嵌套的
            // `BranchbaseTheme`（主题揭示）也一样读得到。漏 provide = 进页面当场崩（不静默显示 key 名）。
            // `:messages` 的共享键入口（M6 起）：与 `LocalBrowseStrings` 同一处、同一理由 —— 漏 provide = 进页面当场崩。
            CompositionLocalProvider(
                LocalBrowseStrings provides AppBrowseStrings,
                LocalNotifStrings provides AppNotifStrings,
            ) {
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
                            // 根层气泡宿主（`HintTooltip` 的另一半）：气泡层画在内容之后 = 最上层，
                            // 所以要包在侧轨 / IME 宿主**外面** —— 侧轨按钮自己的长按提示也不能被侧轨盖住。
                            BubbleHost(Modifier.fillMaxSize()) {
                                // 沉浸式翻译的侧栏宿主是**原生覆盖层**（见 `:translate` 的 `rail/TranslateRailHost.kt`）：
                                // 会话在这里建一次，正文页（ReadmeWebView）通过 CompositionLocal 绑上来；
                                // 侧栏本体与组件页由 ui/rail/SideRailHost.kt 画在根层（遮罩要盖住悬浮底栏）。
                                val translateHost = remember { TranslateRailHost() }
                                CompositionLocalProvider(
                                    LocalTranslateRailHost provides translateHost,
                                    // 根层在壳子的 Provider 之外，读不到实测让位高度 —— 这里另下发一份
                                    // 同名 local（壳子把同一个合成值写进进程级运行时，见 FloatingBarReservedRuntime）。
                                    LocalFloatingBarReservedHeight provides FloatingBarReservedRuntime.reserved,
                                ) {
                                    // 全仓唯一的 IME 宿主：键盘升降只改这里的布局 padding，
                                    // 页面不必各自读 insets（理由见 ImeInsets.kt）。
                                    ImeContentHost {
                                        SideRailHost(translateHost, Modifier.fillMaxSize()) {
                                            LoginFlow()
                                        }
                                        // 上一程闪退归因到语法高亮时的开屏提示
                                        HighlightCrashNoticeHost()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 首帧之后：把启动后台工作（任务清理 / 仓库迁移 / 账号检查 / 头像与字体预取 /
        // 旧 prefs 数据迁移）收进一个结构化协程。首帧前只保留「读设置 → 同步运行时档位 →
        // setContent」这条真正需要同步的链；`.so`/CA 与密文库预热已在 Application 的后台单飞里。
        StartupWork.startAfterFirstFrame(this)
    }

    /**
     * `singleTask`：App 已在运行时点通知不会重建 Activity，而是走这里。
     *
     * 事件通知带事件 id（规格 §5.3「点开进 App 看详情」），其余入口不带 —— 读不到就走原来的路。
     * `setIntent` 让「当前 Intent」跟着换成这一条，进程被杀后从最近任务回来仍是它。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        UpdateRuntime.openEvent(applicationContext, intent.getStringExtra(UpdateNotifications.EXTRA_EVENT_ID))
    }

    /**
     * 回到前台补一次远端可达性复核。
     *
     * 正常路径由 `NetworkWatch` 的网络回调覆盖；这里兜的是「回调没投到（后台冻结 / 平台差异）」
     * 的情况 —— 否则用户从 VPN 客户端切回来时，App 还带着接入前的结论。
     */
    /**
     * 前 / 后台切换：主线程卡顿守望只在**看得见界面**时探。
     *
     * 探针是常驻 1Hz 的（见 [HangWatch]），退后台还继续投就是纯白干的周期唤醒 ——
     * M2 门禁「退桌面静置 60s 零周期唤醒」量的是这条。用 `onStart` / `onStop` 而不是
     * `onResume` / `onPause`：后者在弹窗、分屏失焦时也会触发，而那时界面仍可能在被画。
     */
    override fun onStart() {
        super.onStart()
        HangWatch.setForeground(true)
    }

    override fun onStop() {
        HangWatch.setForeground(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        NetworkWatch.refresh(applicationContext)
        // 用户可能刚在系统设置里改了「动画程序时长缩放 / 移除动画」；
        // 回到前台现读一次，下一次页面切换就按新值走（不重建 Activity）。
        MotionRuntime.refreshSystemScale(applicationContext)
    }

    /**
     * 慢帧监听与这个窗口 / Activity **同生共死**（工单 413 / review #4 P0-7）。
     *
     * `FrameWatch` 是进程级单例，监听器挂在 `window` 上、`DisplayManager` 的回调又捕获了
     * `Activity` —— 不在这里摘掉的话，被系统重建（改显示密度 / 字体缩放等）的旧 Activity
     * 会被一直持有，而新窗口的帧永远不进日志（日志静默停摆）。
     * 重建时旧实例的 `onDestroy` 先于新实例的 `onCreate`，所以「摘旧 → 挂新」不会打架。
     */
    override fun onDestroy() {
        FrameWatch.detach()
        super.onDestroy()
    }
}
