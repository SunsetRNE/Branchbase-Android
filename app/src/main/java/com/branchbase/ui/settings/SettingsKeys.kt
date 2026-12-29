package com.branchbase.ui.settings

import android.content.Context
import android.content.SharedPreferences
import com.branchbase.BuildConfig
import com.branchbase.core.CredentialVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 设置项落盘键的**唯一声明处**（设计规范 `docs/specs/settings-design.md` §8.1）。
 *
 * 为什么要把 key 集中：这些键原先散在三个文件里（`commit_mode` 在 `SubPageScreens.kt`、
 * `git_proxy` 同文件、`notif_layout` 在 `NotificationPresentation.kt`），于是
 * 「这个键还有谁在写」只能靠全仓 grep 猜。集中之后，改一个键名只需要动这一个文件，
 * 也能被 `SettingsSpecTest` 钉住（「key 常量必须在唯一文件里声明」）。
 *
 * ## 命名规则（§8.1）
 * - `snake_case`、全小写；
 * - **不加模块前缀** —— 所有 App 级设置共用同一个 `branchbase` prefs，前缀只会让键变长；
 * - 枚举落盘存 `name`（如 `"LOCAL_REPO"`），**不存 `ordinal`** —— 顺序一变就串档（§8.2）。
 *
 * > 例外：主题走 `ThemeMode.storageKey`（小写短名 `system` / `light` / `dark`）。
 * > 那是历史约定，**不要**为了「统一」而迁移它 —— 迁移会让老用户的主题设置读不回来。
 */
object GlassNavigationRuntime {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun init(context: Context) {
        _enabled.value = glassNavigationEnabled(context)
    }

    fun set(context: Context, enabled: Boolean) {
        setGlassNavigationEnabled(context, enabled)
        _enabled.value = enabled
    }
}

/**
 * 「仓库列表落在主 Tab」的**运行时单一真源**（与 [GlassNavigationRuntime] 同一个模式）。
 *
 * 为什么要有它：开关在「设置 → 默认行为管理」，而读它的是**主界面底栏**与**个人页底栏**两处 ——
 * 各自 `remember { readPrefs() }` 的话，用户在设置里关掉、退回来看到的还是旧栏形
 * （「选了关，Tab 还在」）。设置页写盘时顺手把这份状态推一遍，两处栏立刻跟着换。
 */
object ReposTabRuntime {
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun init(context: Context) {
        _enabled.value = reposOnMainTab(context)
    }

    fun set(context: Context, enabled: Boolean) {
        setReposOnMainTab(context, enabled)
        _enabled.value = enabled
    }
}

/**
 * 「自动更新」与「静默安装」的**运行时单一真源**（与 [GlassNavigationRuntime] 同一个模式）。
 *
 * 为什么要有它：静默安装开关在「更新」与「设备特权」两页各显示一次 —— 看似两个开关，实际是同一个。
 * 两页各自 `remember` 一份的话，在一页改了、另一页要退出去再进来才对；而自动更新在更新页被关掉时，
 * 设备特权页那一行也得立刻变成「不可用」。
 *
 * [silent] 是**落盘值**，不含「自动更新关着就不生效」那条门禁 —— 那一层由界面按 [auto] 现算
 * （与 [updateSilentInstall] 同一个口径）。
 */
object UpdateInstallRuntime {
    private val _auto = MutableStateFlow(com.branchbase.core.update.UpdateAuto.OFF)
    val auto: StateFlow<com.branchbase.core.update.UpdateAuto> = _auto.asStateFlow()

    private val _silent = MutableStateFlow(false)
    val silent: StateFlow<Boolean> = _silent.asStateFlow()

    /** 「安装方式」卡片槽选的那一档（§二十七）：没手动调过就是 `AUTO`。 */
    private val _method = MutableStateFlow(com.branchbase.core.update.InstallMethod.AUTO)
    val method: StateFlow<com.branchbase.core.update.InstallMethod> = _method.asStateFlow()

    /** 「应用不在前台时直接拉起安装器」（2026-12-19 用户裁决，versionCode 707）：没手动调过就是关。 */
    private val _backgroundDirect = MutableStateFlow(false)
    val backgroundDirect: StateFlow<Boolean> = _backgroundDirect.asStateFlow()

    fun init(context: Context) {
        _auto.value = updateAuto(context)
        _silent.value = SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_SILENT_INSTALL, false)
        _method.value = updateInstallMethod(context)
        _backgroundDirect.value = updateInstallBackgroundDirect(context)
    }

    fun setAuto(context: Context, choice: com.branchbase.core.update.UpdateAuto) {
        setUpdateAuto(context, choice)
        _auto.value = choice
    }

    fun setSilent(context: Context, enabled: Boolean) {
        setUpdateSilentInstall(context, enabled)
        _silent.value = enabled
    }

    fun setMethod(context: Context, method: com.branchbase.core.update.InstallMethod) {
        setUpdateInstallMethod(context, method)
        _method.value = method
    }

    fun setBackgroundDirect(context: Context, enabled: Boolean) {
        setUpdateInstallBackgroundDirect(context, enabled)
        _backgroundDirect.value = enabled
    }
}

object SettingsKeys {

    /**
     * App 级设置共用的 SharedPreferences 文件名。
     *
     * 2.0.0 / 417 起是**纯设置**的 `ui_settings.xml`（旧 `branchbase` 由
     * [`AppPrefs`] 一次性迁移）。备份白名单只放行这一个文件，所以凭据、大 JSON
     * 缓存、通知归档都不许再写进来 —— 见 `core/AppPrefs.kt` 的拆分表。
     * 常量名保留 `PREFS` 是为了不动散落各处的引用（`SettingsSpecTest` 钉住键名）。
     */
    const val PREFS = com.branchbase.core.AppPrefs.FILE

    /** 提交模式，值为 [com.branchbase.ui.profile.CommitMode] 的 `name`；缺失 = 未配置。 */
    const val COMMIT_MODE = "commit_mode"

    /** 编辑器设置，一段带 `schema` 的 JSON（见 `com.branchbase.ui.repository.EditorSettings`）；缺失 = 默认。 */
    const val EDITOR_SETTINGS = "editor_settings"

    /** 工具弹窗里放哪些功能，一段带 `schema` 的 JSON（见 `com.branchbase.ui.repository.EditorToolMenuStore`）；缺失 = 默认。 */
    const val EDITOR_TOOL_MENU = "editor.tool_menu"
    const val EDITOR_SYMBOL_BAR = "editor.symbol_bar"

    /**
     * libgit2（本地仓库 clone / pull / push）的 HTTP 代理；空串 = 不使用代理。
     *
     * 值里可能带 `user:pass@`，所以落盘走 [CredentialVault]；这里只保留同一个槽位 id，
     * 避免「键名两处声明」。
     */
    const val GIT_PROXY = CredentialVault.ID_GIT_PROXY

    /** 通知列表显示模式，值为 [com.branchbase.messages.model.NotifLayout] 的 `name`。 */
    const val NOTIF_LAYOUT = "notif_layout"

    /**
     * 已丢弃的通知 thread id 集合（JSON 数组**保序**，见 `NotifDiscard`）。
     *
     * 「丢弃」只写本地：GitHub 没有「永久隐藏」接口，而用户要的是「别再让我看见它」。
     * 单独一份集合而不是直接删归档 —— 删了归档，远端仍会返回这条，它会在收件箱里**复活**。
     */
    const val NOTIF_DISCARDED = "notif_discarded"

    // ── 通知偏好（2026-12-18 用户裁决）：系统通知五项能力里，App 自己能定的四个 ──
    // 落盘的是**意愿**；系统那边放不放行由 `NotificationCapabilities` 探测，两者都要看。

    /** 锁屏显示通知（逐条通知 `setVisibility`）；缺键 = 开。 */
    const val NOTIF_LOCKSCREEN = "notif_lockscreen"

    /** 横幅提醒：下载完成 / 更新提醒走 HIGH 渠道；缺键 = 开。 */
    const val NOTIF_BANNER = "notif_banner"

    /** 上岛：请求 Android 16 实时更新提升并挂厂商扩展；缺键 = 开。 */
    const val NOTIF_ISLAND = "notif_island"

    /** 静默：提醒类通知不响不震、不弹横幅；缺键 = 关。 */
    const val NOTIF_SILENT = "notif_silent"

    /** 是否启用主界面的悬浮玻璃导航栏；缺失时保持传统底部导航栏。 */
    const val GLASS_NAVIGATION = "glass_navigation"

    /**
     * 应用帧率，值为 [AppFrameRate] 的 `name`（`FOLLOW_SYSTEM` / `HZ_120` / `HZ_90` / `HZ_60`）；缺失 = 跟随系统。
     *
     * 只存**用户选的那一档**：屏幕支不支持、系统最终给不给，都由 `applyAppFrameRate` 现算，不写进这里。
     */
    const val APP_FRAME_RATE = "app_frame_rate"

    /**
     * 动效档位，值为 [com.branchbase.uikit.theme.MotionLevel] 的 `storageKey`
     * （`standard` / `reduced` / `off`）；缺失 = 标准档。
     *
     * 只存**用户选的那一档**：系统「移除动画」与构建期 `accessible` profile 由
     * `MotionRuntime.effective` 现算收紧，不写进这里 —— 写进去就分不清
     * 「用户选了关闭」和「系统关着」。UI 展示的也是这一档（见 `ThemeScreen` 的说明行）。
     */
    const val MOTION_LEVEL = "motion_level"

    /** 工作流页（Actions）默认落在「运行历史」而不是「工作流列表」；缺失 = true（用户拍板默认开）。 */
    const val WORKFLOW_DEFAULT_HISTORY = "workflow_default_history"

    /**
     * 仓库列表是否落在**主 Tab**（主底栏多一枚「仓库」Tab）；缺失 = true（默认开）。
     *
     * 开 = 列表在主 Tab（个人页那枚 Tab 不出现 —— 同一能力只在一处）；
     * 关 = 恢复原状：主底栏没有这枚 Tab，列表回到个人页的「仓库」Tab。
     * 读它的两处（主界面底栏 / 个人页底栏）都走 [ReposTabRuntime]，不在组合期各自读盘。
     */
    const val REPOS_ON_MAIN_TAB = "repos_on_main_tab"

    /**
     * 慢帧日志开关（`FrameWatch`）。
     *
     * **只有用户动过开关才有这个键** —— 缺失时用编译通道的默认值
     * （[BuildConfig.FRAME_WATCH_DEFAULT]：Beta 开、正式版关）。
     */
    const val FRAME_WATCH = "frame_watch"

    /**
     * 正文字体档位，值为 [com.branchbase.ui.settings.FontPick.storeName]：
     * `SYSTEM` / `WENKAI` / `IMPORTED:<12 位十六进制 id>`；缺失 = 构建期默认。
     *
     * 只存档位、**不存字体路径**：字体是随 APK 打包的资产（`assets/fonts/`），
     * 路径由 `ui/theme/BranchbaseFonts.kt` 唯一声明 —— 存路径等于把「资产清单」
     * 复制一份进用户数据，换资产名就会读到不存在的文件。
     */
    const val FONT_CHOICE = "font_choice"

    /**
     * 首页「常用仓库」的**置顶选择**（JSON 对象，见 `FrequentRepoStore`）：
     * `{"<login>": ["owner/repo", …]}`，数组**保序** —— 顺序就是首页显示顺序，
     * 后选的在后面（用户点选先后即排序，见 `FrequentRepoRules`）。
     *
     * 为什么按账号分桶：同一台设备可以登多个账号（见 `docs/specs/features-design.md` §1），
     * 而「常用」天然是每个账号各一份。为什么是**整体 JSON** 而不是 `键_账号`：
     * 账号一多键就散，且读一次就能拿到全部桶。
     *
     * **缺键 ≠ 空数组**：缺键 = 用户从未自定义过，首页回落到接口顺序取前 5；
     * 存在但该账号为空数组 = 用户明确清空了置顶，首页显示空态。两者不能混。
     */
    const val HOME_FREQUENT_REPOS = "home_frequent_repos"

    /**
     * 首页「待处理」的折叠记忆（JSON 对象，见 `TodoFoldStore`）：`{"<login>": true/false}`。
     *
     * 按账号分桶，理由与 [HOME_FREQUENT_REPOS] 相同（一台设备可登多个账号）。
     * **缺该账号的键 = 没手动切过**，走状态默认（空 → 折叠，其余展开）；
     * 有值 = 用户切过，之后以记忆为准（失败态强制展开，见 `todoCollapsed`）。
     */
    const val HOME_TODO_COLLAPSED = "home_todo_collapsed"

    /**
     * 品牌时刻（首次安装时完整播放的那段启动动画）是否已经播完；缺失 = 没播过。
     *
     * 只在**播完**时落盘：中途被杀 / 闪退则下次启动重播。之后的冷启动不再播品牌时刻，
     * 从系统启动画面直接交到欢迎页终态（见 `ui/auth/BrandMoment.kt`）。
     */
    const val BRAND_MOMENT_PLAYED = "brand_moment_played"

    /**
     * 侧边工作栏的**停靠边**，值为 [com.branchbase.uikit.rail.RailSide] 的 `name`
     * （`Left` / `Right`）；缺失 = 默认右。
     *
     * 握柄换边与「设置 → 侧边工作栏 → 停靠边」写的是同一份（`ui/rail/SideRailDock.kt`）；
     * 纵向位置不落盘（它跟着窗口高度走，只记会话）。
     */
    const val SIDE_RAIL_DOCK = "side_rail_dock"

    /**
     * 追更（接收更新提醒的总闸）；缺键 = 关。
     *
     * 关掉 = 不弹更新、不推事件（规格 `docs/specs/update-feed-design.md` §5.4）。
     */
    const val UPDATE_FOLLOW = "update_follow"

    /** 更新节奏，值为 `com.branchbase.core.update.UpdateTrackChoice` 的 `name`；缺键 = 每次提交。 */
    const val UPDATE_TRACK = "update_track"

    /**
     * 定时检查间隔，值为 `com.branchbase.core.update.UpdateInterval` 的 `name`；
     * 缺键按包名回落（正式版 6 小时 / 测试版 1 小时）。
     */
    const val UPDATE_CHECK_INTERVAL = "update_check_interval"

    /**
     * 「要不要追更」的引导页是否已经问过；缺键 = 还没问。
     *
     * 设备级、不分账号：问过一次就不再问（规格 `docs/specs/update-feed-design.md` §5.5）。
     */
    const val UPDATE_FOLLOW_ASKED = "update_follow_asked"

    /**
     * 自动更新，值为 `com.branchbase.core.update.UpdateAuto` 的 `name`；缺键 = 关（O2）。
     *
     * 开着且网络满足时，判定出本包有更新就直接下载，不弹窗（规格 §6.6）。
     */
    const val UPDATE_AUTO = "update_auto"

    /**
     * 重大事件推送；缺键 = 关。
     *
     * 开着且追更开时，到点的重大事件发系统通知（规格 `docs/specs/update-feed-design.md` §5.3 / §5.4）。
     */
    const val UPDATE_EVENTS_PUSH = "update_events_push"

    /**
     * 静默安装（经 Shizuku / Stellar，不弹系统安装器）；缺键 = 关。
     *
     * 只在自动更新不是「关」时露出这一行（规格 `docs/specs/update-feed-design.md` §5.4）；
     * 开着但这一刻用不了（服务没运行 / 没授权 / 装失败）时退回系统安装器。
     */
    const val UPDATE_SILENT_INSTALL = "update_silent_install"

    /**
     * 「安装方式」卡片槽，值为 [com.branchbase.core.update.InstallMethod] 的 `name`；缺键 = `AUTO`。
     *
     * `AUTO` = 没手动调过：自动落在当前可用的最高一档（root > adb > 系统安装器）；
     * 手动调过就以用户选的为准，那一档不可用时顺延（规格 `docs/specs/update-feed-design.md` §6.1）。
     */
    const val UPDATE_INSTALL_METHOD = "update_install_method"

    /**
     * 「应用不在前台时直接拉起安装器」（「安装方式」面板里的开关）；缺键 = 关。
     *
     * 关 = 下载完成时发横幅 + 通知栏「安装」按钮，点按钮再拉起；开 = 全屏意图直接拉起
     * （要用户授予「全屏通知」，没授予时按关的那套走）。2026-12-19 用户裁决，
     * 规格 `docs/specs/update-feed-design.md` §6.3。
     */
    const val UPDATE_INSTALL_BACKGROUND_DIRECT = "update_install_background_direct"

    /**
     * root 总开关；缺键 = 关。
     *
     * 代表用户授权 App 整体使用 root，**不代表 root 实际可用**（还要设备有 root 且管理器已授权）。
     * 没有 root 的设备上整机只有这一个开关（2026-12-17 用户裁决，规范 `docs/specs/settings-design.md` §二十七）。
     */
    const val ROOT_ENABLED = "root_enabled"

    /**
     * root 管理器已经给过这个包授权；缺键 = 没授权。
     *
     * 授权是设备级事实、由管理器记住，进程重启不该忘掉它；真被吊销时下一次 `su` 会失败或重新弹框。
     */
    const val ROOT_GRANTED = "root_granted"

    /**
     * 统一的 SharedPreferences 句柄。
     *
     * 优先用 `applicationContext`：设置页可能在 Activity 重建的瞬间读写，
     * 持有 Activity Context 的引用会连带泄漏内存。
     */
    fun prefs(context: Context): SharedPreferences =
        com.branchbase.core.AppPrefs.get(context)
}

/** 工作流页是否默认打开运行历史；缺失 = true。 */
fun workflowDefaultHistory(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.WORKFLOW_DEFAULT_HISTORY, true)

/** 写入「工作流页默认打开运行历史」。 */
fun setWorkflowDefaultHistory(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.WORKFLOW_DEFAULT_HISTORY, enabled).apply()
}

/** 仓库列表是否落在主 Tab；缺失 = true（默认开）。 */
fun reposOnMainTab(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.REPOS_ON_MAIN_TAB, true)

/** 写入「仓库列表落在主 Tab」（调用方紧接着要同步 [ReposTabRuntime.set]）。 */
fun setReposOnMainTab(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.REPOS_ON_MAIN_TAB, enabled).apply()
}

/** 读取是否启用悬浮玻璃导航栏；默认关闭，保持旧版行为。 */
fun glassNavigationEnabled(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.GLASS_NAVIGATION, false)

/** 写入悬浮玻璃导航栏开关。 */
fun setGlassNavigationEnabled(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.GLASS_NAVIGATION, enabled).apply()
}

/** 读取应用帧率；缺失 = 跟随系统（脏值回落）。 */
fun appFrameRate(context: Context): AppFrameRate =
    AppFrameRate.fromName(SettingsKeys.prefs(context).getString(SettingsKeys.APP_FRAME_RATE, null))

/** 写入应用帧率（调用方紧接着要同步 [AppFrameRateRuntime.set]）。 */
fun setAppFrameRate(context: Context, choice: AppFrameRate) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.APP_FRAME_RATE, choice.name).apply()
}

/** 读取已保存的 Git 代理（空串 = 不使用代理）。键与读取口都在这里，避免第二个真源。 */
fun gitProxy(context: Context): String =
    CredentialVault.get(context, CredentialVault.ID_GIT_PROXY).orEmpty()

/**
 * 写入 Git 代理（可能含 `user:pass@`，走密文库）。
 *
 * 保留旧明文键的清理：老版本把它写在 `branchbase.xml`，迁移后必须删掉，
 * 否则「改完代理、旧密码还在明文里」。
 */
fun setGitProxy(context: Context, proxy: String) {
    CredentialVault.put(context, CredentialVault.ID_GIT_PROXY, proxy)
}

/**
 * 慢帧日志是否开启。
 *
 * 默认值来自**编译通道**：Beta（debug / perfBeta）默认开、正式版默认关（见
 * `app/build.gradle.kts` 的 `FRAME_WATCH_DEFAULT`）。用户可以在
 * 「设置 → 关于与诊断 → 慢帧日志」里覆盖 —— 所以这里存的是**显式选择**，
 * 缺键时才回落到通道默认值。
 *
 * 读它的地方有两处：[com.branchbase.ui.log.FrameWatch.setEnabled] 的调用方（启动时）
 * 与设置页那一行开关。**不要在组合期直接读**（`SharedPreferences` 首次加载会读盘）。
 */
fun frameWatchEnabled(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.FRAME_WATCH, BuildConfig.FRAME_WATCH_DEFAULT)

/** 写入慢帧日志开关（调用方紧接着要同步 [com.branchbase.ui.log.FrameWatch.setEnabled]）。 */
fun setFrameWatchEnabled(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.FRAME_WATCH, enabled).apply()
}

/** 读取动效档位；缺失 = 标准档（只读**用户选择**，系统 / 构建期的收紧由 `MotionRuntime` 现算）。 */
fun motionLevel(context: Context): com.branchbase.uikit.theme.MotionLevel =
    com.branchbase.uikit.theme.MotionLevel.fromKey(
        SettingsKeys.prefs(context).getString(SettingsKeys.MOTION_LEVEL, null),
    )

/** 写入动效档位（调用方紧接着要同步 `MotionRuntime.set`，它负责通知 UI）。 */
fun setMotionLevel(context: Context, level: com.branchbase.uikit.theme.MotionLevel) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.MOTION_LEVEL, level.storageKey).apply()
}

/**
 * 品牌时刻是否已经播完；缺失 = 没播过（首次安装）。
 *
 * **不要在组合期直接读**（`SharedPreferences` 首次加载会读盘）—— 欢迎页把它包在
 * `remember` 里，且首选项在 `MainActivity` 启动时已经加载过一次。
 */
fun brandMomentPlayed(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.BRAND_MOMENT_PLAYED, false)

/** 标记品牌时刻已播完（播完即落盘；中途被杀则下次重播）。 */
fun setBrandMomentPlayed(context: Context) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.BRAND_MOMENT_PLAYED, true).apply()
}

// ── 更新（规格 docs/specs/update-feed-design.md §5.4）─────────────────────────

/** 追更（接收更新提醒的总闸）；缺键 = 关。 */
fun updateFollow(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_FOLLOW, false)

/** 写入追更开关（立即生效）。 */
fun setUpdateFollow(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.UPDATE_FOLLOW, enabled).apply()
}

/** 追更引导页是否已经问过；缺键 = 还没问。 */
fun updateFollowAsked(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_FOLLOW_ASKED, false)

/** 标记追更引导页已问过。 */
fun setUpdateFollowAsked(context: Context) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.UPDATE_FOLLOW_ASKED, true).apply()
}

/** 更新节奏；缺键 = 每次提交（脏值回落）。只对测试包有意义。 */
fun updateTrack(context: Context): com.branchbase.core.update.UpdateTrackChoice {
    val raw = SettingsKeys.prefs(context).getString(SettingsKeys.UPDATE_TRACK, null)
    return com.branchbase.core.update.UpdateTrackChoice.entries.firstOrNull { it.name == raw }
        ?: com.branchbase.core.update.UpdateTrackChoice.EVERY_COMMIT
}

/** 写入更新节奏（枚举落盘存 `name`，不存 `ordinal`）。 */
fun setUpdateTrack(context: Context, choice: com.branchbase.core.update.UpdateTrackChoice) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.UPDATE_TRACK, choice.name).apply()
}

/** 定时检查间隔；缺键按包名回落：正式版 6 小时、测试版 1 小时。 */
fun updateCheckInterval(context: Context): com.branchbase.core.update.UpdateInterval =
    com.branchbase.core.update.UpdateInterval.fromName(
        SettingsKeys.prefs(context).getString(SettingsKeys.UPDATE_CHECK_INTERVAL, null),
    ) ?: defaultUpdateInterval(context)

/** 未配置时的默认间隔（正式版 6 小时 / 测试版 1 小时）。 */
fun defaultUpdateInterval(context: Context): com.branchbase.core.update.UpdateInterval =
    if (context.packageName == com.branchbase.core.update.STABLE_APPLICATION_ID) {
        com.branchbase.core.update.UpdateInterval.HOUR_6
    } else {
        com.branchbase.core.update.UpdateInterval.HOUR_1
    }

/** 自动更新；缺键 = 关（脏值回落）。 */
fun updateAuto(context: Context): com.branchbase.core.update.UpdateAuto =
    com.branchbase.core.update.UpdateAuto.fromName(
        SettingsKeys.prefs(context).getString(SettingsKeys.UPDATE_AUTO, null),
    ) ?: com.branchbase.core.update.UpdateAuto.OFF

/** 写入自动更新（枚举落盘存 `name`）。 */
fun setUpdateAuto(context: Context, choice: com.branchbase.core.update.UpdateAuto) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.UPDATE_AUTO, choice.name).apply()
}

/** 重大事件推送；缺键 = 关。 */
fun updateEventsPush(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_EVENTS_PUSH, false)

/** 写入重大事件推送开关（立即生效）。 */
fun setUpdateEventsPush(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.UPDATE_EVENTS_PUSH, enabled).apply()
}

/**
 * 静默安装；缺键 = 关。自动更新是「关」时恒为 false。
 *
 * 那一行本来就只在自动更新不是「关」时出现；关掉之后不该留一个看不见的开关继续影响「立即更新」。
 * 落盘的键不动 —— 重新打开自动更新时开关还是原来的样子。
 */
fun updateSilentInstall(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_SILENT_INSTALL, false) &&
        updateAuto(context) != com.branchbase.core.update.UpdateAuto.OFF

/** 写入静默安装开关（立即生效）。 */
fun setUpdateSilentInstall(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.UPDATE_SILENT_INSTALL, enabled).apply()
}

// ── root（2026-12-17 用户裁决，规范 docs/specs/settings-design.md §二十七）──────────

/** root 总开关；缺键 = 关。 */
fun rootEnabled(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.ROOT_ENABLED, false)

/** 写入 root 总开关（立即生效）。 */
fun setRootEnabled(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.ROOT_ENABLED, enabled).apply()
}

/** root 管理器是否给过授权；缺键 = 没授权。 */
fun rootGranted(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.ROOT_GRANTED, false)

/** 写入「已授权」标记（只在 `su -c id -u` 真的拿到 uid 0 时写 true；被拒 / 超时写 false）。 */
fun setRootGranted(context: Context, granted: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.ROOT_GRANTED, granted).apply()
}

/** 安装方式；缺键 = `AUTO`（脏值回落）。 */
fun updateInstallMethod(context: Context): com.branchbase.core.update.InstallMethod {
    val raw = SettingsKeys.prefs(context).getString(SettingsKeys.UPDATE_INSTALL_METHOD, null)
    return com.branchbase.core.update.InstallMethod.entries.firstOrNull { it.name == raw }
        ?: com.branchbase.core.update.InstallMethod.AUTO
}

/** 写入安装方式（枚举落盘存 `name`）。 */
fun setUpdateInstallMethod(context: Context, method: com.branchbase.core.update.InstallMethod) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.UPDATE_INSTALL_METHOD, method.name).apply()
}

/** 应用不在前台时是否直接拉起安装器；缺键 = 关（发通知，点「安装」再拉起）。 */
fun updateInstallBackgroundDirect(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.UPDATE_INSTALL_BACKGROUND_DIRECT, false)

/** 写入「后台直接拉起安装器」（调用方紧接着要同步 [UpdateInstallRuntime.setBackgroundDirect]）。 */
fun setUpdateInstallBackgroundDirect(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.UPDATE_INSTALL_BACKGROUND_DIRECT, enabled).apply()
}

/** 写入定时检查间隔。 */
fun setUpdateCheckInterval(context: Context, interval: com.branchbase.core.update.UpdateInterval) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.UPDATE_CHECK_INTERVAL, interval.name).apply()
}

// ── 通知偏好（2026-12-18 用户裁决）────────────────────────────────────────────

/** 锁屏显示通知；缺键 = 开。 */
fun notifLockscreen(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.NOTIF_LOCKSCREEN, true)

/** 写入锁屏显示（调用方紧接着要同步 [NotificationPrefsRuntime.setLockscreen]）。 */
fun setNotifLockscreen(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.NOTIF_LOCKSCREEN, enabled).apply()
}

/** 横幅提醒（下载完成 / 更新提醒走 HIGH 渠道）；缺键 = 开。 */
fun notifBanner(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.NOTIF_BANNER, true)

/** 写入横幅提醒（调用方紧接着要同步 [NotificationPrefsRuntime.setBanner]）。 */
fun setNotifBanner(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.NOTIF_BANNER, enabled).apply()
}

/** 上岛；缺键 = 开。 */
fun notifIsland(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.NOTIF_ISLAND, true)

/** 写入上岛（调用方紧接着要同步 [NotificationPrefsRuntime.setIsland]）。 */
fun setNotifIsland(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.NOTIF_ISLAND, enabled).apply()
}

/** 静默；缺键 = 关。 */
fun notifSilent(context: Context): Boolean =
    SettingsKeys.prefs(context).getBoolean(SettingsKeys.NOTIF_SILENT, false)

/** 写入静默（调用方紧接着要同步 [NotificationPrefsRuntime.setSilent]）。 */
fun setNotifSilent(context: Context, enabled: Boolean) {
    SettingsKeys.prefs(context).edit().putBoolean(SettingsKeys.NOTIF_SILENT, enabled).apply()
}

/**
 * 四个通知偏好的**运行时单一真源**（与 [UpdateInstallRuntime] 同一个模式）。
 *
 * 读它的有三处：设置页的四个开关、`:downloader` 的下载通知（经 `DownloaderConfig.notificationPolicy` 注入）、
 * `:app` 的更新 / 事件通知。各自 `remember` 一份的话，在设置里改了，通知那头要等下一次重读才生效 ——
 * 而通知是在后台发的，可能根本没有「下一次」。
 *
 * **不要在组合期直接读盘**（`SharedPreferences` 首次加载会读盘）：设置页 `collectAsState()` 读这里的流。
 */
object NotificationPrefsRuntime {
    private val _lockscreen = MutableStateFlow(true)
    val lockscreen: StateFlow<Boolean> = _lockscreen.asStateFlow()

    private val _banner = MutableStateFlow(true)
    val banner: StateFlow<Boolean> = _banner.asStateFlow()

    private val _island = MutableStateFlow(true)
    val island: StateFlow<Boolean> = _island.asStateFlow()

    private val _silent = MutableStateFlow(false)
    val silent: StateFlow<Boolean> = _silent.asStateFlow()

    fun init(context: Context) {
        _lockscreen.value = notifLockscreen(context)
        _banner.value = notifBanner(context)
        _island.value = notifIsland(context)
        _silent.value = notifSilent(context)
    }

    fun setLockscreen(context: Context, enabled: Boolean) {
        setNotifLockscreen(context, enabled)
        _lockscreen.value = enabled
    }

    fun setBanner(context: Context, enabled: Boolean) {
        setNotifBanner(context, enabled)
        _banner.value = enabled
    }

    fun setIsland(context: Context, enabled: Boolean) {
        setNotifIsland(context, enabled)
        _island.value = enabled
    }

    fun setSilent(context: Context, enabled: Boolean) {
        setNotifSilent(context, enabled)
        _silent.value = enabled
    }

    /** 给 `:downloader` 的快照（每次建通知读一次；没 `init` 过就是默认值，与缺键时一致）。 */
    fun policy(): com.branchbase.downloader.NotificationPolicy =
        com.branchbase.downloader.NotificationPolicy(
            lockscreen = _lockscreen.value,
            banner = _banner.value,
            island = _island.value,
            silent = _silent.value,
        )
}
