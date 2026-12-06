package com.branchbase.ui.auth

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.settings.brandMomentPlayed
import com.branchbase.uikit.theme.AnimatedStateIcon
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.ThemeMode
import com.branchbase.uikit.theme.ThemeRuntime
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.iconTap
import com.branchbase.ui.theme.labelRes
import com.branchbase.uikit.theme.rememberPressFeedback

/**
 * 欢迎页与主题开关。
 *
 * 这一版（登录引导重构）的欢迎页由 [BrandLaunch] 驱动入场：图标从系统启动画面连续变形到
 * 品牌位、分支线被一道光点亮、再由暗到亮 —— 首次启动的完整品牌时刻在 `BrandMoment.kt`。
 * 这里只放「欢迎页长什么样」与「主题开关」两件事。
 *
 * 版式（原型 `design/login-onboarding/design-demos/branchbase-login-onboarding.html` 的 welcome）：
 * 字形居中在上（由 [BrandLaunch] 画）、名称与标语居中、下面两张入口卡；主题开关在右上角。
 * 位置全部相对状态栏下沿算（见 [brandBlockTop]），系统栏内边距由这里消费。
 */

/** 入口卡左右边距（原型 360 宽下卡宽 328）。 */
private val WelcomePadding = 16.dp

/** 名称上沿相对字形上沿的偏移（原型 362 − 162）。 */
private val NameOffset = 200.dp

/** 入口卡 1 / 2 上沿相对字形上沿的偏移（原型 496 / 570 − 162）。 */
private val Card0Offset = 334.dp
private val Card1Offset = 408.dp

/** 「密钥库不可用」提示上沿相对字形上沿的偏移（原型 648 − 162）。 */
private val KeystoreNoteOffset = 486.dp

/**
 * 01 · 欢迎页：两种登录模式各一个入口。
 *
 * 两种模式的差别（是否要数字口令）对用户是**决定性**的，所以入口处各带一句定位说明，
 * 点进去还有各自的流程要点介绍页（`OAuthIntroScreen` / `KeyIntroScreen`）。
 *
 * @param brandMoment 是否从启动交接帧起播品牌时刻。`LoginFlow` 按状态传：
 *   未登录的欢迎页传 `true`（首启完整播、之后冷启动只播两张卡的错峰），
 *   「新增账号」的欢迎页传 `false`（直接终态）。
 */
@Composable
fun WelcomeScreen(
    onOAuthLogin: () -> Unit,
    onKeyLogin: () -> Unit,
    /** 本机 Keystore 不可用：凭据只能留在内存，冷启需要重新登录（见 `CredentialVault`）。 */
    vaultUnavailable: Boolean = false,
    brandMoment: Boolean = true,
    /** 是否本进程的第一次组合（由 `LoginFlow` 统一认领，见 `BrandSession`）。 */
    coldStart: Boolean = true,
) {
    val context = LocalContext.current
    val reveal = LocalLoginThemeReveal.current
    // 首选项在 `MainActivity` 启动时已经加载过，这里的 getBoolean 只读内存。
    val firstLaunch = remember(brandMoment) { brandMoment && !brandMomentPlayed(context) }
    // 冷启动判定已由 `LoginFlow` 认领并传入（`BrandSession` 进程内只认第一次）：
    // 从子页返回、主题切换时重新组合都不该再播交接帧。

    // 主题切换的圆形揭示只在欢迎页做（别的页有副作用，不能组合两份）—— 认领它。
    DisposableEffect(reveal) {
        reveal?.claim()
        onDispose { reveal?.release() }
    }

    BrandLaunch(
        handoffDark = isSystemInDarkTheme(),
        iconAppears = Build.VERSION.SDK_INT < Build.VERSION_CODES.S,
        firstLaunch = firstLaunch,
        handoff = brandMoment && coldStart,
    ) { progress ->
        WelcomeContent(progress, onOAuthLogin, onKeyLogin, vaultUnavailable, reveal)
    }
}

/**
 * 欢迎页的内容（画在 [BrandLaunch] 的亮场层 / 暗场层里）。
 *
 * 文字与卡片内容**恒为 100% 不透明**：淡入的是同色遮罩（[RevealCover]），字不发虚；
 * 卡片阴影单独一层淡入（`LoginEntryCard` 的 `shadowAlpha`），卡片整体从下方升起。
 */
@Composable
private fun WelcomeContent(
    progress: BrandProgress,
    onOAuthLogin: () -> Unit,
    onKeyLogin: () -> Unit,
    vaultUnavailable: Boolean,
    reveal: LoginThemeRevealState?,
) {
    val density = LocalDensity.current
    val rise = if (MotionRuntime.effective == MotionLevel.REDUCED) 12.dp else 24.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val statusBar = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val navBar = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val top = statusBar + brandBlockTop(maxHeight - statusBar - navBar)

        // 主题切换揭示的圆心 = 主题开关中心（38dp 圆：右 12、上 8）。
        SideEffect {
            reveal?.origin = DpOffset(maxWidth - 12.dp - 19.dp, statusBar + 8.dp + 19.dp)
        }

        // 主题开关放在**登录首页**：有些用户受不了整屏白色（也有人在强光下看不了深色），
        // 必须在进 App 之前就能改，而不是登录后再去设置里翻
        if (progress.toggle > 0f) {
            ThemeModeSwitch(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .graphicsLayer { alpha = progress.toggle },
            )
        }

        // 品牌名 + 标语：**交接帧阶段不组合**。
        // 它下面那枚 `RevealCover` 是 58dp 高的整块同色矩形（32 + 6 + 20），位置正好压在
        // 160dp 交接图标的中段 —— 停在交接帧时会把字形啃成一张「脸」（2026-12-05 录屏
        // 193–227 帧，`.local-plan/coldstart-20261205-2107/REPORT.md` B）。
        // name 进度 > 0 才组合；此时遮罩 alpha ≈ 1，文字仍被完全盖住，淡入行为不变。
        if (progress.name > 0f) {
            Box(Modifier.offset(y = top + NameOffset).fillMaxWidth().padding(horizontal = WelcomePadding)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.app_name),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextPrimary,
                        lineHeight = 32.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.app_tagline),
                        fontSize = 14.sp,
                        color = Primer.TextTertiary,
                        lineHeight = 20.sp,
                    )
                }
                RevealCover(1f - progress.name)
            }
        }

        // ① 授权登录（OAuth）② 密钥登录（PAT）
        // 按钮下方原有两句定位说明（`login_oauth_hint` / `login_key_hint`）不渲染：
        // 入口的名字已经说清是什么，细节在点进去的「流程要点介绍」页里。
        EntrySlot(
            top = top + Card0Offset,
            progress = progress.card0,
            rise = rise,
            role = TintRole.ACCENT,
            icon = BranchbaseIcons.Filled.VerifiedUser,
            title = stringResource(R.string.login_oauth),
            onClick = onOAuthLogin,
        )
        EntrySlot(
            top = top + Card1Offset,
            progress = progress.card1,
            rise = rise,
            role = TintRole.DONE,
            icon = BranchbaseIcons.Filled.Key,
            title = stringResource(R.string.login_access_key),
            onClick = onKeyLogin,
        )

        if (vaultUnavailable) {
            Text(
                stringResource(R.string.note_vault_unavailable),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = top + KeystoreNoteOffset)
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .padding(horizontal = WelcomePadding),
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = Primer.TextTertiary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 一张入口卡的槽位：整卡从下方 [rise] 升起（弹簧），阴影淡入，卡面被同色遮罩揭开。
 *
 * `progress <= 0` 时既不组合也不可点 —— 品牌时刻里它还没出现，不该被读屏念出来、也不该能被点。
 */
@Composable
private fun BoxScope.EntrySlot(
    top: Dp,
    progress: Float,
    rise: Dp,
    role: TintRole,
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    if (progress <= 0f) return
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .offset(y = top)
            // widthIn 必须在 fillMaxWidth 之前：fillMaxWidth 会先把 min = max 钉成父宽，
            // 写在它后面的上限会被 `constrainWidth` 夹回父宽（宽屏上卡片就铺满整屏了）。
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .graphicsLayer { translationY = rise.toPx() * cardRiseRemaining(progress) },
    ) {
        // 内层 Box 的边界就是卡的边界（边距在它外面），遮罩只盖卡面、不盖阴影。
        Box(Modifier.padding(horizontal = WelcomePadding)) {
            LoginEntryCard(role, icon, title, onClick, shadowAlpha = progress)
            RevealCover(1f - progress)
        }
    }
}

/**
 * 同色遮罩：盖住内容、随进度淡出（视觉上等同内容淡入，但内容本身始终不透明）。
 *
 * ⚠️ `graphicsLayer` 必须写在 `background` **之前**：修饰符链里靠前的先画、靠后的包住它，
 * 写在 `background` 之后的话 alpha 只作用在遮罩自己的（空）内容上，底色永远不透明 ——
 * 真机上就是这么把名称、标语和入口卡的内容全盖没了。
 */
@Composable
private fun BoxScope.RevealCover(coverAlpha: Float) {
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { alpha = coverAlpha }
            .background(Primer.BackgroundPrimary),
    )
}

/**
 * 主题开关（太阳 / 月亮 / 自动）。
 *
 * 三态循环而不是二元开关：**跟随系统**是大多数人的默认期望，而显式锁定浅色/深色
 * 是给「系统设置与个人偏好不一致」的用户（户外看不清深色、或受不了白底刺激）。
 * 图标随档位交叉淡入（[AnimatedStateIcon]），点击反馈裁成圆形（[iconTap]）。
 */
@Composable
fun ThemeModeSwitch(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mode by ThemeRuntime.mode.collectAsState()
    val press = rememberPressFeedback()
    val icon = when (mode) {
        ThemeMode.SYSTEM -> BranchbaseIcons.Filled.BrightnessAuto
        ThemeMode.LIGHT -> BranchbaseIcons.Filled.LightMode
        ThemeMode.DARK -> BranchbaseIcons.Filled.DarkMode
    }
    Box(
        modifier = modifier
            .size(38.dp)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            }
            .clip(CircleShape)
            .background(Primer.BackgroundSecondary)
            .border(1.dp, Primer.Border.copy(alpha = 0.6f), CircleShape)
            .iconTap { ThemeRuntime.cycle(context) },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedStateIcon(
            icon = icon,
            // 读屏文案里的档位名同样要跟语言走：`mode.label` 曾是写死的中文，
            // 界面切英文后读屏仍念「跟随系统 / 浅色 / 深色」（`ThemeMode.labelRes` 是资源）
            contentDescription = stringResource(R.string.login_theme_switch, stringResource(mode.labelRes)),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}
