package com.branchbase.ui.auth

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.CardShape
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.loading.WaitingGlyph
import com.branchbase.ui.navigation.PageMotion
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.theme.color
import com.branchbase.uikit.theme.rememberPressFeedback
import com.branchbase.uikit.theme.revealEnter
import com.branchbase.uikit.theme.revealExit
import com.branchbase.uikit.theme.selectionColor
import kotlinx.coroutines.delay

/**
 * 登录流程 Compose 界面（两个介绍页 / 设备码等待 / 换取令牌 / 密钥填写 / 校验覆盖层 / 失败页 / 文档弹层）。
 *
 * 设计语言与原型 `design/login-onboarding/design-demos/branchbase-login-onboarding.html` 一一对应：
 * 顶栏（[LoginScaffold]）+ 可滚动内容区 + 底部动作条（两按钮等宽并排，次按钮描边在左、主按钮填充在右）；
 * 内容装在浮层卡里，左侧 3dp 语义色细条负责「一眼分类」，一屏彩色 ≤ 3 种；
 * 等待态统一用 [WaitingGlyph]（分支字形 + 沿路径走的光点），不再用 Material 转圈。
 *
 * 共享零件（按钮 / 卡片 / 清单 / 设备码格 / 等待字形）都在 `LoginComponents.kt`；
 * 欢迎页与主题开关在 `WelcomeScreen.kt`；品牌时刻在 `BrandMoment.kt`。
 *
 * 设计基准：360dp × 792dp；内容区左右内边距 16dp。
 */

private val ScreenPadding = 16.dp

// ───────────────────────── 两种模式的「流程要点」介绍页 ─────────────────────────

/**
 * 介绍页里的一步。
 *
 * @param highlight 该步是不是这套流程的**关键差异点**（带「要点」标签）
 */
private data class AuthFlowStep(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val tint: TintRole,
    val highlight: Boolean = false,
)

/** 授权登录（OAuth）流程要点：蓝（网页端）/ 橙（要输入设备码）/ 蓝 / 绿（完成）。 */
private val oauthFlowSteps = listOf(
    AuthFlowStep(
        R.string.login_step_oauth_open_title,
        R.string.login_step_oauth_open_desc,
        TintRole.ACCENT,
    ),
    AuthFlowStep(
        R.string.login_step_oauth_device_title,
        R.string.login_step_oauth_device_desc,
        TintRole.WARNING,
        highlight = true,
    ),
    AuthFlowStep(
        R.string.login_step_oauth_authorize_title,
        R.string.login_step_oauth_authorize_desc,
        TintRole.ACCENT,
    ),
    AuthFlowStep(
        R.string.login_step_oauth_done_title,
        R.string.login_step_oauth_done_desc,
        TintRole.SUCCESS,
    ),
)

/** 密钥登录（PAT）流程要点：蓝（网页端）/ 紫（要勾权限）/ 蓝 / 绿（无需口令）。 */
private val keyFlowSteps = listOf(
    AuthFlowStep(
        R.string.login_step_key_create_title,
        R.string.login_step_key_create_desc,
        TintRole.ACCENT,
    ),
    AuthFlowStep(
        R.string.login_step_key_scopes_title,
        R.string.login_step_key_scopes_desc,
        TintRole.DONE,
        highlight = true,
    ),
    AuthFlowStep(
        R.string.login_step_key_paste_title,
        R.string.login_step_key_paste_desc,
        TintRole.ACCENT,
    ),
    AuthFlowStep(
        R.string.login_step_key_no_otp_title,
        R.string.login_step_key_no_otp_desc,
        TintRole.SUCCESS,
        highlight = true,
    ),
)

/**
 * 授权登录介绍页（流程要点 + 渲染动画）。
 *
 * 动画不是装饰，而是用来**指明每一步在手机上长什么样**：
 * 步骤逐张错峰入场；「口令验证」这一步（第 2 张卡）配一排会依次点亮的数字格，
 * 让用户提前知道会被要求输入 6 位数字，而不是到那一步才懵。
 */
@Composable
fun OAuthIntroScreen(
    onBack: () -> Unit,
    onStart: () -> Unit,
    onSwitchToKey: () -> Unit,
    /**
     * 「发起授权」本身也是**异步动作**：申请设备码要过一次引擎，
     * 拉浏览器之前还有一次跨进程跳转。此前这一步没有任何挂起态 —— 连点两下会
     * 申请两个设备码、开两个浏览器标签页，而轮询只有后一组是活的。
     */
    busy: Boolean = false,
) {
    AuthIntroScaffold(
        title = stringResource(R.string.login_oauth),
        steps = oauthFlowSteps,
        primaryText = stringResource(R.string.action_start_oauth),
        busy = busy,
        busyText = stringResource(R.string.state_starting_authorization),
        onBack = onBack,
        onStart = onStart,
        secondaryText = stringResource(R.string.action_switch_to_key),
        onSecondary = onSwitchToKey,
        extraStep = 1,
        extra = { CodeCellsRow(TintRole.WARNING) },
    )
}

/**
 * 密钥登录介绍页（流程要点 + 渲染动画）。
 *
 * 「勾选权限」这一步（第 2 张卡）渲染成会依次打勾的权限清单，并高亮「无需数字口令验证」这一条卖点。
 */
@Composable
fun KeyIntroScreen(onBack: () -> Unit, onStart: () -> Unit, onSwitchToOAuth: () -> Unit) {
    AuthIntroScaffold(
        title = stringResource(R.string.login_access_key),
        steps = keyFlowSteps,
        primaryText = stringResource(R.string.action_enter_key),
        onBack = onBack,
        onStart = onStart,
        secondaryText = stringResource(R.string.action_switch_to_oauth),
        onSecondary = onSwitchToOAuth,
        extraStep = 1,
        extra = { ScopeChecklist() },
    )
}

/**
 * 介绍页外壳：顶部栏 + 步骤卡（可滚动）+ 底部动作条。
 *
 * 入场：步骤卡**逐张错峰**（每张 +90ms）从下方升起 —— 逐张出现会让用户按顺序读完，
 * 而不是一眼扫过（介绍页最怕没人看）。文字不做淡入，淡入的只有阴影层（见 [StepRise]）。
 *
 * @param extraStep 示意图放进第几张卡（0 起）；该模式的示意图讲的就是那一步
 */
@Composable
private fun AuthIntroScaffold(
    title: String,
    steps: List<AuthFlowStep>,
    primaryText: String,
    onBack: () -> Unit,
    onStart: () -> Unit,
    secondaryText: String,
    onSecondary: () -> Unit,
    extraStep: Int,
    extra: @Composable () -> Unit,
    busy: Boolean = false,
    busyText: String? = null,
) {
    // 首帧先以「未入场」组合，下一帧再翻成 true —— 直接写 true 的话首帧就已经是终态，
    // 动画不会播（这是入场动画最常见的空转写法）。
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LoginScaffold(title, onBack) { pv ->
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(pv)
                        .padding(horizontal = ScreenPadding),
                ) {
                    Spacer(Modifier.height(6.dp))
                    // 2026-11-24 清爽化：副标题与脚注（「适合：…」）不再渲染 ——
                    // 页面标题 + 四条要点已经说清「是什么、怎么走」，小字只是在重复。
                    // 资源保留（文案是否删除等逐条评估结论）。
                    steps.forEachIndexed { index, step ->
                        StepRise(index, entered) {
                            FlowStepRow(step, if (index == extraStep) extra else null)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // 底部两个动作**各占一半、平齐**（2026-11-24 决策一）：
                // 左边是「换一种登录方式」，右边才是主操作。原先主按钮整宽、切换入口是一条
                // 整宽文字按钮，视线会先落在「换一个」上；现在主操作在右、切换在左，且尺寸对等。
                // 标签因此必须够短：`action_switch_to_*` 已从「改用密钥登录（免口令）」收敛成「改用密钥」。
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlineButton(
                        text = secondaryText,
                        onClick = onSecondary,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    )
                    PrimaryButton(
                        text = primaryText,
                        onClick = onStart,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        busy = busy,
                        // 挂起态文案：授权登录说「正在打开授权页」，其余走通用短名
                        busyText = busyText ?: stringResource(R.string.state_checking),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * 一步：左侧 3dp 语义色细条的浮层卡（标题 / 说明 / 可选「要点」标签 / 可选示意图）。
 *
 * 函数名沿用旧称 `FlowStepRow`：`LoginIntroLayoutTest` 拿它当介绍页外壳的结束标记。
 */
@Composable
private fun FlowStepRow(step: AuthFlowStep, extra: (@Composable () -> Unit)? = null) {
    SemanticCard(
        role = step.tint,
        modifier = Modifier.fillMaxWidth(),
        // 阴影由外层 [StepRise] 单独画（只有它淡入），这里只要卡面
        level = CardShadowLevel.Flat,
        contentPadding = PaddingValues(start = 15.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(step.titleRes),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,
                color = Primer.TextPrimary,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (step.highlight) {
                Spacer(Modifier.width(8.dp))
                KeyPointTag(step.tint)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            stringResource(step.descRes),
            fontSize = 12.5.sp,
            lineHeight = 17.5.sp,
            color = Primer.TextSecondary,
        )
        if (extra != null) {
            Spacer(Modifier.height(12.dp))
            extra()
        }
    }
}

/**
 * 步骤卡的入场：整张卡从下方升起，**只有阴影层淡入**。
 *
 * 卡面与文字始终 100% 不透明 —— 淡入的是下面那层阴影，所以入场期间字不发虚，
 * 也不会被对比度检查采成「半透明的字」。
 * 动效档位：关闭档当帧到位；减弱档位移减半、时长 ×0.6。
 */
@Composable
private fun StepRise(index: Int, entered: Boolean, content: @Composable () -> Unit) {
    val level = MotionRuntime.effective
    val rise = with(LocalDensity.current) { (if (level == MotionLevel.REDUCED) 12 else 24).dp.toPx() }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(
            durationMillis = when (level) {
                MotionLevel.OFF -> 0
                MotionLevel.REDUCED -> (ElementMotion.REVEAL_MS * 0.6f).toInt()
                MotionLevel.STANDARD -> ElementMotion.REVEAL_MS
            },
            delayMillis = if (level == MotionLevel.OFF) 0 else index * 90,
            easing = PageMotion.EnterEasing,
        ),
        label = "step-rise",
    )
    Box(Modifier.graphicsLayer { translationY = (1f - progress) * rise }) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = progress }
                .cardShadow(CardShadowLevel.Card, CardShape),
        )
        content()
    }
}

/** 数字格的个数（口令是 6 位）。 */
private const val CODE_CELLS = 6

/** 数字格依次点亮的间隔。 */
private const val CODE_STEP_MS = 260L

/** 全亮后停多久再从头开始。 */
private const val CODE_HOLD_MS = 1200L

/** 授权登录第 2 步的示意图：一排数字口令格按顺序点亮（说明「会要求输入 6 位数字」）。 */
@Composable
private fun CodeCellsRow(tint: TintRole) {
    var filled by remember { mutableIntStateOf(0) }
    // 文档入口从「一行文字链接」换成 GitHub 图标按钮：更短、更像一个入口，
    // 点下去是**就地弹出的整理版文档**（不再直接把人甩进浏览器）。
    var showDoc by remember { mutableStateOf(false) }
    // 依次点亮 1→6，停一下再从头开始：把「要输 6 位口令」这件事演出来
    LaunchedEffect(Unit) {
        while (true) {
            delay(if (filled >= CODE_CELLS) CODE_HOLD_MS else CODE_STEP_MS)
            filled = if (filled >= CODE_CELLS) 0 else filled + 1
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.label_code_prompt_example),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp,
                color = Primer.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            GithubDocEntry(onClick = { showDoc = true })
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = RoundedCornerShape(8.dp)
            repeat(CODE_CELLS) { i ->
                val on = i < filled
                Box(
                    Modifier
                        .size(width = 34.dp, height = 40.dp)
                        .clip(shape)
                        .background(selectionColor(on, on = tint.color().copy(alpha = 0.12f), off = Primer.Gray100))
                        .border(1.5.dp, selectionColor(on, on = tint.color(), off = Primer.Border), shape),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // 两种情况互斥，且都只影响「首次新设备登录」——这是最容易误解的一步，写清楚
        BulletLines(
            text = stringResource(R.string.login_twofactor_bullets),
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            color = Primer.TextTertiary,
            gap = 6.dp,
        )
    }

    if (showDoc) {
        GithubDocSheet(onDismiss = { showDoc = false })
    }
}

/**
 * 把资源里以 `\n` 分隔、每行以项目符号开头的一段说明拆成几行（悬挂缩进：折行后与正文左对齐）。
 *
 * 资源本身已经带项目符号（中文 `• `、英文 `• `），这里只把它挪到左侧固定宽度的列里。
 */
@Composable
private fun BulletLines(text: String, fontSize: TextUnit, lineHeight: TextUnit, color: Color, gap: Dp) {
    val lines = remember(text) { text.split('\n').map { it.trim() }.filter { it.isNotEmpty() } }
    val indent = with(LocalDensity.current) { fontSize.toDp() } * 1.28f
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        lines.forEach { line ->
            Row {
                Text("\u2022", fontSize = fontSize, lineHeight = lineHeight, color = color, modifier = Modifier.width(indent))
                Text(
                    line.removePrefix("\u2022").trimStart(),
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    color = color,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * GitHub 文档入口：**经典 GitHub 标记**的圆形图标按钮（2026-11-24 决策三）。
 *
 * 触感动画取元素级规格：[rememberPressFeedback] 的 120ms 按压缩放 + 圆形水波纹
 * （`clickable(interactionSource = …, indication = LocalIndication.current)` 且 clip 在前，
 * 与 `Motion.kt` 里那条用法一致）。整块 30dp 是点击区，图标 18dp。
 */
@Composable
private fun GithubDocEntry(onClick: () -> Unit) {
    val press = rememberPressFeedback()
    Box(
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            }
            .clip(CircleShape)
            .background(Primer.BackgroundPrimary)
            .border(1.dp, Primer.Border, CircleShape)
            .clickable(
                interactionSource = press.interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_github_mark),
            contentDescription = stringResource(R.string.github_doc_entry),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * GitHub 官方文档的**就地整理版**（中/英各一套资源，跟随界面语言）。
 *
 * 为什么不再直接跳浏览器：设备验证是首次登录最容易懵的一步，原文跳出去就回不来
 * （授权流程还在等深链回调）。这里把「什么时候出现 / 怎么通过 / 收不到怎么办 /
 * 能不能跳过 / 安全提醒」压成五段，读得完再决定；想看原文仍留了一个入口。
 *
 * 动效：M3 `ModalBottomSheet` 自带滑入 + 拖拽关闭；正文整块 `verticalScroll`，
 * 「打开原文」按钮钉在底部，长文在弹层里自己滚，不牵动页面。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GithubDocSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.ic_github_mark),
                    contentDescription = null,
                    tint = Primer.IconPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.github_doc_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp,
                        color = Primer.TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.github_doc_source),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = Primer.TextTertiary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                DocSection(R.string.github_doc_when_title, R.string.github_doc_when_body)
                DocSection(R.string.github_doc_how_title, R.string.github_doc_how_body)
                DocSection(R.string.github_doc_missing_title, R.string.github_doc_missing_body)
                DocSection(R.string.github_doc_skip_title, R.string.github_doc_skip_body)
                DocSection(R.string.github_doc_security_title, R.string.github_doc_security_body, danger = true)
            }
            Spacer(Modifier.height(4.dp))

            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_DEVICE_VERIFY_DOC)),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, Primer.AccentText),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Primer.AccentText),
            ) {
                Text(stringResource(R.string.github_doc_open), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 弹层里的一小节：标题 + 正文；安全提醒的标题用危险**文字色**，避免和「操作说明」混成一片。 */
@Composable
private fun DocSection(@StringRes title: Int, @StringRes body: Int, danger: Boolean = false) {
    Text(
        stringResource(title),
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 19.sp,
        color = if (danger) Primer.DangerText else Primer.TextPrimary,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        stringResource(body),
        fontSize = 12.sp,
        color = Primer.TextTertiary,
        lineHeight = 19.sp,
    )
    Spacer(Modifier.height(14.dp))
}

/** GitHub 官方文档：登录时验证新设备（设备验证 / 口令）。 */
private const val GITHUB_DEVICE_VERIFY_DOC =
    "https://docs.github.com/zh/authentication/keeping-your-account-and-data-secure/verifying-new-devices-when-signing-in"

/** 权限清单逐个打勾的间隔。 */
private const val SCOPE_STEP_MS = 620L

/** 全勾后停多久再从头开始。 */
private const val SCOPE_HOLD_MS = 1200L

/**
 * 密钥登录第 2 步的示意图：权限清单逐个打勾（经典 PAT 需要勾的八项）。
 *
 * 清单本身是 [ScopeList]（与权限页的真实结果共用同一套行）；这里只负责「按动画逐个打勾」，
 * 权限是**契约**（顺序与 `KEY_LOGIN_SCOPES` 同源），说明文案走资源（跟语言走）。
 */
@Composable
private fun ScopeChecklist() {
    var ticked by remember { mutableIntStateOf(0) }
    val total = LOGIN_SCOPE_ITEMS.size
    LaunchedEffect(Unit) {
        while (true) {
            delay(if (ticked >= total) SCOPE_HOLD_MS else SCOPE_STEP_MS)
            ticked = if (ticked >= total) 0 else ticked + 1
        }
    }
    Text(
        stringResource(R.string.label_tick_scopes),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 16.sp,
        color = Primer.TextSecondary,
    )
    Spacer(Modifier.height(4.dp))
    ScopeList(stateOf = { i -> if (i < ticked) ScopeRowState.GRANTED else ScopeRowState.PENDING })
}

/**
 * 密钥填写页。
 *
 * 密钥默认遮蔽（可点「显示」核对粘贴内容）；失败原因**留在本页**，
 * 不整屏跳到错误页 —— 否则用户得重新进入、重新粘贴。
 */
@Composable
fun KeyInputScreen(
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var token by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 失败原因**过渡出现**而不是当帧插入一段字：插入会让下面的说明整体下移，
    // 读起来像「页面跳了一下」。退场动画期间 `error` 已经被清空，所以要记住最后一句
    // （否则退场那 120ms 会先变空白、再收起来）。
    var lastError by remember { mutableStateOf("") }
    // 在组合内就地记住（带判重，写入一次即稳定）：换成 `LaunchedEffect` 会晚一帧，
    // 而晚的那一帧正好是「展开动画已经开始、里面还没有字」—— 会看到一段空盒子先撑开。
    if (error != null && error != lastError) lastError = error
    val isError = error != null

    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            LoginScaffold(stringResource(R.string.login_access_key), onBack) { pv ->
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(pv)
                            .padding(horizontal = ScreenPadding),
                    ) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.note_paste_key),
                            fontSize = 12.5.sp,
                            color = Primer.TextTertiary,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(18.dp))

                        // 输入卡：标签 + 显示/隐藏 + 输入区。出错时整张卡换危险描边与左侧细条 ——
                        // 只靠下方一行小字，用户很容易把这次失败读成「没反应」。
                        Box(Modifier.fillMaxWidth()) {
                            SemanticCard(
                                role = if (isError) TintRole.DANGER else null,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 26.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        stringResource(R.string.label_access_key),
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = Primer.TextTertiary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        if (visible) stringResource(R.string.action_hide) else stringResource(R.string.action_show),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 18.sp,
                                        color = Primer.AccentText,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { visible = !visible }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    Modifier.fillMaxWidth().heightIn(min = 28.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    BasicTextField(
                                        value = token,
                                        onValueChange = { token = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !busy,
                                        singleLine = true,
                                        textStyle = themedTextStyle(fontSize = 13.5.sp, color = Primer.TextPrimary),
                                        cursorBrush = SolidColor(Primer.Blue500),
                                        visualTransformation = if (visible) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        decorationBox = { inner ->
                                            if (token.isEmpty()) {
                                                Text(
                                                    stringResource(R.string.hint_key_placeholder),
                                                    fontSize = 13.5.sp,
                                                    color = Primer.TextTertiary,
                                                )
                                            }
                                            inner()
                                        },
                                    )
                                }
                            }
                            if (isError) {
                                Box(Modifier.matchParentSize().border(1.5.dp, Primer.Red500, CardShape))
                            }
                        }

                        AnimatedVisibility(
                            visible = isError,
                            enter = revealEnter(),
                            exit = revealExit(),
                        ) {
                            Text(
                                lastError,
                                fontSize = 12.sp,
                                color = Primer.DangerText,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                        Spacer(Modifier.height(18.dp))

                        // 直接跳到「新建经典密钥」页并预填权限，省得用户自己找、自己勾
                        val linkPress = rememberPressFeedback(pressedScale = 0.98f)
                        SemanticCard(
                            role = TintRole.ACCENT,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = linkPress.scale.value
                                    scaleY = linkPress.scale.value
                                }
                                .clickable(
                                    interactionSource = linkPress.interaction,
                                    indication = LocalIndication.current,
                                ) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(keyTokenCreateUrl())),
                                        )
                                    }
                                },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.action_generate_key_web),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 18.sp,
                                    color = Primer.AccentText,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    BranchbaseIcons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = Primer.TextTertiary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))

                        // 两种密钥各自要勾什么：中性细条（它不是某一步，是说明）
                        SemanticCard(
                            role = TintRole.NEUTRAL_SUBTLE,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(start = 17.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        ) {
                            BulletLines(
                                text = stringResource(R.string.login_key_scopes_bullets),
                                fontSize = 11.5.sp,
                                lineHeight = 19.sp,
                                color = Primer.TextTertiary,
                                gap = 8.dp,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    Column(Modifier.padding(horizontal = ScreenPadding)) {
                        PrimaryButton(
                            text = stringResource(R.string.action_sign_in),
                            onClick = { onSubmit(token) },
                            enabled = token.isNotBlank(),
                            busy = busy,
                            busyText = stringResource(R.string.state_checking),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }

        // 2026-11-24 决策二：密钥校验统一成**整屏覆盖**的加载态（与授权进度页同一观感），
        // 不再只有按钮里那一下转圈 —— 校验是一次网络往返，令牌短则一两百毫秒，
        // 长的会被读成「点完没反应」。覆盖层同时吃掉点击，避免校验中误触下面的链接。
        if (busy) {
            LoginBusyOverlay(
                title = stringResource(R.string.state_verifying_key),
                note = stringResource(R.string.note_verifying_key),
            )
        }
    }
}


// ───────────────────── 等待结果 / 失败：异步链的另外两端 ─────────────────────

/**
 * Device Flow 等待页：把 8 位设备码摆到用户眼前，并拉起 GitHub 的设备授权页。
 *
 * ## 为什么这一屏必须有出口
 *
 * 登录链路里唯一一处**用户会被晾着**的地方：浏览器里的那一步什么时候完成，App 不知道。
 * 此前只有一行「正在打开」+ 静止图标，用户在浏览器里点了取消再切回来，没有任何可点的东西。
 * 现在：
 *
 * - 进屏自动把设备码写进剪贴板并打开浏览器（`?user_code=` 让 GitHub 页面尽量预填）；
 * - 设备码卡片可点：复制一次，`已复制` 就地反馈；
 * - 底部「返回上一页」（放弃本轮，停轮询、清设备码）与「重新打开授权页」各占一半。
 *
 * 不要把 `expiresAtMs` 做成秒级倒计时：它只影响一句说明，每秒重组整屏不值得。
 */
@Composable
fun DeviceAuthorizingScreen(
    userCode: String,
    verificationUri: String,
    expiresAtMs: Long,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val authUrl = remember(verificationUri, userCode) { deviceAuthUrl(verificationUri, userCode) }
    var copied by remember(userCode) { mutableStateOf(false) }
    // 写剪贴板失败（系统拒绝 / 剪贴板服务异常）时不能报「已复制」：793 起按结果给状态，失败有单独的提示
    var copyFailed by remember(userCode) { mutableStateOf(false) }
    val minutes = remember(expiresAtMs) {
        ((expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceIn(1L, 15L)
    }

    // 进这一屏就复制设备码并拉起浏览器；userCode 变了（重新发起）会再来一次
    LaunchedEffect(userCode) {
        val ok = runCatching { clipboard.setText(AnnotatedString(userCode)) }.isSuccess
        copied = ok
        copyFailed = !ok
        openAuthPage(context, authUrl)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ThemeModeSwitch(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))

        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WaitingGlyph()
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.state_device_code_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 24.sp,
                color = Primer.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(24.dp))

            // 设备码卡：整卡可点 = 再复制一次；已复制时字符格描边转主色
            val press = rememberPressFeedback(pressedScale = 0.98f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenPadding)
                    .heightIn(min = 76.dp)
                    .graphicsLayer {
                        scaleX = press.scale.value
                        scaleY = press.scale.value
                    }
                    .cardSurface(RoundedCornerShape(16.dp), CardShadowLevel.Float)
                    .clickable(
                        interactionSource = press.interaction,
                        indication = LocalIndication.current,
                    ) {
                        val ok = runCatching { clipboard.setText(AnnotatedString(userCode)) }.isSuccess
                        copied = ok
                        copyFailed = !ok
                    }
                    // 横向收到 16dp：8 个 30dp 的字符格 + 间隔 + 短横在 296dp 内放得下（18dp 会挤掉 1–2dp）
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                DeviceCodeCells(userCode, copied)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                when {
                    copyFailed -> stringResource(R.string.note_device_code_copy_failed)
                    copied -> stringResource(R.string.note_device_code_copied)
                    else -> stringResource(R.string.note_device_code_tap_to_copy)
                },
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.note_device_code_expiry, minutes),
                fontSize = 12.5.sp,
                color = Primer.TextTertiary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = ScreenPadding)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlineButton(
                text = stringResource(R.string.action_back_previous),
                onClick = onBack,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp),
            )
            PrimaryButton(
                text = stringResource(R.string.action_reopen_auth_page),
                onClick = { openAuthPage(context, authUrl) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp),
            )
        }
    }
}

/**
 * 设备授权页地址（带 `user_code` 预填）。
 *
 * GitHub 在未登录时会 302 到 `/login?return_to=...`，`user_code` 会保留在 `return_to` 里，
 * 登录后仍能预填 —— 所以这里直接带上；失败也只是少一次手输，不影响流程。
 */
private fun deviceAuthUrl(verificationUri: String, userCode: String): String {
    if (verificationUri.contains("user_code=")) return verificationUri
    val sep = if (verificationUri.contains("?")) "&" else "?"
    val encoded = java.net.URLEncoder.encode(userCode, "UTF-8")
    return "$verificationUri${sep}user_code=$encoded"
}

/** 换取 token 中：没有任何可点的东西（自动完成），只需要把「在等」这件事说出来。 */
@Composable
fun ExchangingTokenScreen() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ThemeModeSwitch(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WaitingGlyph()
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.state_verifying_auth),
                fontSize = 12.5.sp,
                color = Primer.TextTertiary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
        }
    }
}

/**
 * 整屏覆盖的加载态（密钥校验等**留在原页**的异步动作）。
 *
 * 与整页等待（[ExchangingTokenScreen] / [DeviceAuthorizingScreen]）的区别：那一屏是「页面身份换了」，
 * 这里是「同一个页面、正在等结果」—— 所以不能换页（换了会丢掉已输入的内容），
 * 用一层不透明覆盖 + 点击拦截达到同样的「整屏在忙」观感。
 */
@Composable
private fun LoginBusyOverlay(title: String, note: String? = null) {
    val swallow = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary.copy(alpha = 0.97f))
            // 吃掉点击：覆盖层下面的链接（去网页端生成密钥）不该在「正在校验」时被误触
            .clickable(interactionSource = swallow, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WaitingGlyph()
            Spacer(Modifier.height(20.dp))
            Text(
                title,
                fontSize = 12.5.sp,
                color = Primer.TextTertiary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
            if (note != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    note,
                    fontSize = 11.5.sp,
                    color = Primer.TextTertiary,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp,
                    modifier = Modifier.widthIn(max = 312.dp),
                )
            }
        }
    }
}

/**
 * 登录失败页（异步链的**失败端**）。
 *
 * ## 为什么它取代了原来那一行红字
 *
 * 原实现是 `Box { Text(message, color = Red500) }`：没有标题、没有出口、也没有说明 ——
 * 用户看到的是一屏「ERROR: ...」的原始报文，而唯一的出路是看不见的系统返回键。
 * 这一步最常出现在「授权完成、但换取令牌失败」之后，恰恰是用户最可能想**再来一次**的时刻。
 *
 * 三个要素缺一不可：
 * 1. **是什么**：标题 + 原始失败原因（原样保留，便于对日志）；
 * 2. **怎么办**：`重试`（重跑失败的那一步，而不是一律回欢迎页）+ `返回`（换一种登录方式）；
 * 3. **怎么来的**：一句提示说明「重试 = 从这一步重新走、不会重复授权」。
 */
@Composable
fun LoginErrorScreen(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            ThemeModeSwitch(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ScreenPadding)
                    .cardSurface(RoundedCornerShape(16.dp), CardShadowLevel.Float)
                    .padding(20.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Primer.Red500.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        BranchbaseIcons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = Primer.Red500,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.login_error_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 24.sp,
                    color = Primer.TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    fontSize = 12.5.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Gray200))
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.login_error_hint),
                    fontSize = 11.5.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 17.sp,
                )
            }
        }

        // 两个出口等宽并排：返回在左、重试在右（与介绍页 / 设备码页同一套底部动作条）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlineButton(
                text = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp),
            )
            PrimaryButton(
                text = retryLabel,
                onClick = onRetry,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 用系统浏览器打开授权页（失败不抛：没有浏览器时用户还有「取消」这条出口）。 */
private fun openAuthPage(context: android.content.Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
