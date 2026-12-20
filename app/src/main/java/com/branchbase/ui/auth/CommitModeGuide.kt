package com.branchbase.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.update.UpdateAnnouncement
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.UpdateSurface
import com.branchbase.core.update.UpdateWorker
import com.branchbase.downloader.NotificationPermission
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.navigation.rememberTopLevelBackAction
import com.branchbase.ui.main.MainScreen
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.settings.SettingsKeys
import com.branchbase.ui.settings.setUpdateFollow
import com.branchbase.ui.settings.setUpdateFollowAsked
import com.branchbase.ui.settings.updateFollowAsked
import com.branchbase.ui.update.AnnouncementBanner
import com.branchbase.ui.update.UpdateGuideScreen
import com.branchbase.ui.update.UpdateHost
import com.branchbase.ui.update.installedBeforeUpdateGuide
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole

/**
 * 登录成功后的三格门（提交模式引导 → 追更引导 → 主界面）。
 *
 * - 提交模式没配置 → 「提交模式」引导屏：点某一档 = 固化到本地配置；跳过 = 不固化（提交时再问）。
 * - 追更还没问过 → 「要不要追更」引导屏：点哪张卡就是哪张（规格 §5.5）；老用户不补问（O1）。
 * - 都过了 → 主界面。
 *
 * 返回键：引导屏与主界面**顶层语义一致**（都是「再按一次退出应用」，见 TopLevelBack.kt）——
 * 会话已经建立，这里再回登录页同样是与登录状态不符的死状态。
 *
 * ## 为什么引导页 → 主界面要走嵌套 [PageSwitcher]，而不是 `if / else`
 *
 * 1. **这是首次访问链路的最后一步，也是唯一没有过渡的一步**：登录流程的每一步
 *    （欢迎 → 介绍 → 填写 → 授权 → 主界面）都有动画，唯独「点确定 → 主界面」是硬切；
 * 2. **返回键**：硬切没有「退场中的旧页」这个概念，而引导页挂着自己的顶层返回处理器。
 *    换成 [PageSwitcher] 后它会自动给退场中的引导页下发 `LocalPageActive = false`，
 *    那 200ms 里引导页的处理器放手，主界面的「再按一次退出」不会被吃掉
 *    （这条机制见 `NAVIGATION-NOTES.md` 规则 1）。
 *
 * 主界面首帧重（首页取数 + 底部导航一起组合），所以 [GateRoute.Main] 标了
 * `heavyFirstFrame`：过渡自动降级为 fade-through，不给方向位移（判据见 [PageLevel.heavyFirstFrame]）。
 *
 * ## 更新提示挂在哪
 *
 * [UpdateHost] 在门的整层（切换器外面）：阻断公告与强制更新在引导期间也出，普通更新弹窗等进了主界面。
 * 公告条放在切换器**之上**占一格，把主界面顶下去 —— 盖在页面顶栏上的话，首页的标题与入口会被挡住。
 */
@Composable
fun LoggedInGate(
    sessionJson: String,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { SettingsKeys.prefs(context) }
    var configured by remember { mutableStateOf(prefs.getString(SettingsKeys.COMMIT_MODE, null) != null) }
    // O1：老用户（装得比追更引导上线早、还没被问过）不补问 —— 记成「已问过」，追更保持默认的关。
    val existingInstall = remember { installedBeforeUpdateGuide(context) }
    var followAsked by remember { mutableStateOf(updateFollowAsked(context) || existingInstall) }
    LaunchedEffect(Unit) {
        if (existingInstall && !updateFollowAsked(context)) setUpdateFollowAsked(context)
    }
    var openedAnnouncement by remember { mutableStateOf<UpdateAnnouncement?>(null) }
    val route = when {
        !configured -> GateRoute.Guide
        !followAsked -> GateRoute.UpdateGuide
        else -> GateRoute.Main
    }
    val surfaces by UpdateRuntime.surfaces.collectAsState()
    val banner = if (route == GateRoute.Main) {
        surfaces.filterIsInstance<UpdateSurface.Announcement>().firstOrNull()
    } else {
        null
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (banner != null) {
                AnnouncementBanner(banner.item, onClick = { openedAnnouncement = banner.item })
            }
            Box(
                Modifier
                    .weight(1f)
                    // 公告条已经垫掉了状态栏那一截，下面不再重复让位。
                    .then(if (banner != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
            ) {
                PageSwitcher(
                    state = route,
                    // 兜底返回不在这里：各格各自最清楚自己要什么（引导页 / 主界面都是「再按一次退出」）
                    onBack = null,
                    modifier = Modifier.fillMaxSize(),
                    label = "logged-in-gate",
                    // 返回缓存：追更引导的上一页是提交模式引导；主界面下面不留（引导页不会再回来）
                    backCache = { if (it == GateRoute.UpdateGuide) listOf(GateRoute.Guide) else emptyList() },
                ) { r ->
                    when (r) {
                        GateRoute.Guide -> {
                            val confirmExit = rememberTopLevelBackAction()
                            PageBackHandler(enabled = true) { confirmExit() }
                            CommitModeGuideScreen(
                                onConfirm = { mode ->
                                    prefs.edit().putString(SettingsKeys.COMMIT_MODE, mode.name).apply()
                                    configured = true
                                },
                                onSkip = { configured = true },
                            )
                        }

                        GateRoute.UpdateGuide -> {
                            val confirmExit = rememberTopLevelBackAction()
                            PageBackHandler(enabled = true) { confirmExit() }
                            // 通知权限只在用户主动表态时申请一次（规格 §5.3）：这里选了「追更」。
                            val notificationPermission = rememberLauncherForActivityResult(
                                ActivityResultContracts.RequestPermission(),
                            ) { }
                            UpdateGuideScreen(
                                onFollow = {
                                    setUpdateFollow(context, true)
                                    setUpdateFollowAsked(context)
                                    followAsked = true
                                    UpdateWorker.schedule(context)
                                    if (NotificationPermission.canRequest(context)) {
                                        runCatching { notificationPermission.launch(NotificationPermission.PERMISSION) }
                                    }
                                },
                                onLater = {
                                    setUpdateFollow(context, false)
                                    setUpdateFollowAsked(context)
                                    followAsked = true
                                },
                            )
                        }

                        GateRoute.Main -> MainScreen(
                            sessionJson = sessionJson,
                            onLogout = onLogout,
                        )
                    }
                }
            }
        }
        UpdateHost(
            mainActive = route == GateRoute.Main,
            openedAnnouncement = openedAnnouncement,
            onCloseAnnouncement = { openedAnnouncement = null },
        )
    }
}

/**
 * 登录成功后的三格内容（提交模式引导 / 追更引导 / 主界面）。
 *
 * 与 `MainRoute` / `LoginState` 同一个写法：**页面身份收敛成一条路由**，
 * 由 [PageSwitcher] 负责渲染与过渡，而不是在 `if` 里换 composable。
 */
private sealed interface GateRoute : PageLevel {
    data object Guide : GateRoute {
        override val depth: Int get() = 0
    }

    data object UpdateGuide : GateRoute {
        override val depth: Int get() = 1
    }

    data object Main : GateRoute {
        override val depth: Int get() = 2

        override val heavyFirstFrame: Boolean get() = true
    }
}

/**
 * 提交模式引导页：居中标题 + 三张入口卡 + 「跳过」。
 *
 * 卡面取自欢迎页的 [LoginEntryCard]（40dp 图标牌 + 名称 + 箭头，整卡可点），
 * **点哪张就用哪档**：原来要先选中、再点「确定」，页面上就多出一个平时灰着、选完才亮的
 * 按钮，而三张卡却长得像入口 —— 现在卡片就是入口，右侧的箭头也说得通了。
 * 拿不准就「跳过」：不固化，提交时再问。
 *
 * 标题区跟着欢迎页走居中。`LineBreak.Heading` 是给窄屏兜底：22sp 的 15 个汉字在 360dp
 * 屏上差 2dp 放不下，普通断行会把「为」字单独甩到第二行，标题断行不许出现孤字。
 */
@Composable
private fun CommitModeGuideScreen(onConfirm: (CommitMode) -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            stringResource(R.string.note_choose_commit_default),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 22.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Primer.TextPrimary,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.note_commit_mode_later),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = Primer.TextTertiary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        // 三档各一张入口卡，与欢迎页的「授权登录 / 密钥登录」同一张卡；牌色见 [guideRole]。
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CommitMode.entries.forEach { m ->
                LoginEntryCard(
                    role = m.guideRole,
                    icon = m.guideIcon,
                    title = stringResource(m.titleRes),
                    subtitle = stringResource(m.descRes),
                    onClick = { onConfirm(m) },
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // 整页的主操作是「点卡片」，所以底部不再放一个抢视线的填充按钮，只留这个出口。
        TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = Primer.TextSecondary),
        ) {
            Text(stringResource(R.string.action_skip), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * 三档的图标牌角色：与「提交模式」页的头部徽标 / 浮层卡同色（单次 = 蓝、缓存 = 紫、本地 = 绿），
 * 所以在引导页选的那一档，进设置后还是同一个颜色。
 */
private val CommitMode.guideRole: TintRole
    get() = when (this) {
        CommitMode.SINGLE_FILE -> TintRole.ACCENT
        CommitMode.MULTI_FILE -> TintRole.DONE
        CommitMode.LOCAL_REPO -> TintRole.SUCCESS
    }

/** 三档的图标：一个文件 / 一份勾选清单（暂存区）/ 终端（本地 git 命令行）。 */
private val CommitMode.guideIcon: ImageVector
    get() = when (this) {
        CommitMode.SINGLE_FILE -> BranchbaseIcons.Filled.Description
        CommitMode.MULTI_FILE -> BranchbaseIcons.Filled.Checklist
        CommitMode.LOCAL_REPO -> BranchbaseIcons.Filled.Terminal
    }
