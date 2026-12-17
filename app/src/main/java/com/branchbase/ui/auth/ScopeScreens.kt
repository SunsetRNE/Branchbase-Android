package com.branchbase.ui.auth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.ui.navigation.PageMotion
import com.branchbase.ui.repository.sessionInfo
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionLevel
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole

/**
 * 权限核对的两屏：**登录流程里的拦截页**与**账号页的「已授予的权限」子页**。
 *
 * 两屏共用同一张八项清单（[ScopeList]，与介绍页第 2 步的示意动画是同一个组件），
 * 区别只在状态来源：介绍页按动画进度打勾，这里按 [ScopeCheck] 的真实结果画三态。
 *
 * ## 判定不在这里做
 *
 * 「缺必需项才拦」由调用方决定（`ScopeCheck.needsGate` → `LoginState.ScopeGate`）；
 * 这两屏只负责把已经判好的结果画出来 —— 屏幕自己不再读 `granted` 原文、也不重算缺失项。
 *
 * ## 拿不到 ≠ 没权限
 *
 * 细粒度密钥不报 `x-oauth-scopes` 头、探测失败、响应里没有 `scope` —— 这三种都落到
 * [ScopeRowState.UNKNOWN]，摘要用「无法核对」，**不显示成未授予**（见 `ScopeCheck.kt` 的规则 2）。
 *
 * 像素级参照：`design/login-onboarding/design-demos/branchbase-login-onboarding.html`
 * 的 `scope-gate` / `scope-account` / `scope-account-ok` / `scope-account-unknown` 四个状态。
 */

/** 内容区与底部动作条的水平内边距（原型 `.sc-body` / `.actions` 的 left/right 16dp）。 */
private val ScopeHorizontalPadding = 16.dp

/** 摘要卡、清单卡、分隔线之间的竖向间距（原型 `.sc-body` 的 gap 16dp）。 */
private val ScopeBlockGap = 16.dp

/** 块级进场的错峰间隔（原型 `--stagger: 90ms`，与介绍页逐条入场同一节奏）。 */
private const val SCOPE_STAGGER_MS = 90

/**
 * 权限拦截页：登录成功但**缺必需项**时出现，停在进主界面之前。
 *
 * 两个出口都是一等公民：「继续使用」照常进应用（只是相关功能不可用），
 * 主按钮去补权限 —— 授权登录是「重新授权」，密钥登录是「更换密钥」。
 * 有人就是不想给 `delete_repo` / `workflow`，不能因为缺可选权限把人挡在门外。
 *
 * @param check 已经判好的核对结果（调用方保证 `needsGate` 为真；屏幕自己不再判定）。
 * @param viaKey 这次登录走的是密钥（主按钮文案换成「更换密钥」）。
 */
@Composable
fun ScopeGateScreen(
    check: ScopeCheck,
    viaKey: Boolean,
    onContinue: () -> Unit,
    onReauthorize: () -> Unit,
    onBack: () -> Unit,
) {
    val missing = check.missingRequired.size
    val primary = stringResource(if (viaKey) R.string.action_replace_key else R.string.action_reauthorize)
    var entered by remember { mutableStateOf(!MotionRuntime.animates) }
    LaunchedEffect(Unit) { entered = true }

    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LoginScaffold(stringResource(R.string.login_scope_gate_title), onBack) { pv ->
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(pv)
                        .padding(horizontal = ScopeHorizontalPadding),
                ) {
                    SemanticCard(
                        role = TintRole.DANGER,
                        modifier = Modifier.scopeBlockEnter(0, entered),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text(
                            pluralStringResource(R.plurals.login_scope_missing_required, missing, missing),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                        )
                    }
                    Spacer(Modifier.height(ScopeBlockGap))
                    SemanticCard(
                        role = null,
                        modifier = Modifier.scopeBlockEnter(1, entered),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        ScopeList { check.states[it] }
                    }
                    Spacer(Modifier.height(ScopeBlockGap))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Primer.Gray200)
                            .scopeBlockEnter(2, entered),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.login_scope_continue_note),
                        fontSize = 11.5.sp,
                        color = Primer.TextTertiary,
                        lineHeight = 17.sp,
                        modifier = Modifier.scopeBlockEnter(3, entered),
                    )
                    Spacer(Modifier.height(16.dp))
                }

                // 两个出口各占一半、平齐（与介绍页 / 设备码页同一套底部动作条）：主操作在右。
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScopeHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlineButton(
                        text = stringResource(R.string.action_continue_anyway),
                        onClick = onContinue,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    )
                    PrimaryButton(
                        text = primary,
                        onClick = onReauthorize,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * 账号页的「已授予的权限」子页：随时可查、可去补权限。
 *
 * 进页时用 [RustBridge.oauthScopes] 现查一次（`x-oauth-scopes` 头），所以看到的是**此刻**
 * 的授予情况，而不是登录那一刻的快照。查回来之前先按「无法核对」画（[checkLoginScopes]`(null)`），
 * 页面不会先空白一下；细粒度密钥拿不到这个头，就一直停在「无法核对」，不会显示成未授予。
 *
 * @param sessionJson 该账号的会话 JSON（host / token 从这里取，做法同仓库失败卡的 `probeScopes`）。
 * @param viaKey 这枚账号是密钥登录（按钮文案换成「更换密钥」）。
 */
@Composable
fun AccountScopesScreen(
    sessionJson: String,
    onBack: () -> Unit,
    onReauthorize: () -> Unit,
    viaKey: Boolean = false,
) {
    val (host, token, _) = sessionInfo(sessionJson)
    var check by remember(sessionJson) { mutableStateOf(checkLoginScopes(null)) }
    LaunchedEffect(sessionJson) {
        check = checkLoginScopes(RustBridge.oauthScopes(host, token))
    }

    // 摘要卡的细条：缺必需 = 危险、只缺可选 = 警告、全齐 = 成功、拿不到 = 中性（没有结论就不染色）。
    val role: TintRole? = when {
        check.unknown -> null
        check.missingRequired.isNotEmpty() -> TintRole.DANGER
        check.missingOptional.isNotEmpty() -> TintRole.WARNING
        else -> TintRole.SUCCESS
    }
    val title = if (check.unknown) {
        stringResource(R.string.login_scopes_unknown)
    } else {
        stringResource(R.string.login_scopes_granted_count, check.grantedCount, check.states.size)
    }
    val status = when {
        check.unknown -> stringResource(R.string.login_scopes_unknown_note)
        check.missingRequired.isNotEmpty() -> {
            val n = check.missingRequired.size
            pluralStringResource(R.plurals.login_scope_missing_required, n, n)
        }
        check.missingOptional.isNotEmpty() -> {
            val n = check.missingOptional.size
            pluralStringResource(R.plurals.login_scope_missing_optional, n, n)
        }
        else -> stringResource(R.string.login_scopes_all_granted)
    }
    val action = stringResource(if (viaKey) R.string.action_replace_key else R.string.action_reauthorize)

    var entered by remember { mutableStateOf(!MotionRuntime.animates) }
    LaunchedEffect(Unit) { entered = true }

    Box(
        Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LoginScaffold(stringResource(R.string.login_scopes_title), onBack) { pv ->
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(pv)
                        .padding(horizontal = ScopeHorizontalPadding),
                ) {
                    SemanticCard(
                        role = role,
                        modifier = Modifier.scopeBlockEnter(0, entered),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        Text(
                            title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(status, fontSize = 11.5.sp, color = Primer.TextTertiary, lineHeight = 17.sp)
                    }
                    Spacer(Modifier.height(ScopeBlockGap))
                    SemanticCard(
                        role = null,
                        modifier = Modifier.scopeBlockEnter(1, entered),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        ScopeList { check.states[it] }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Column(Modifier.padding(horizontal = ScopeHorizontalPadding)) {
                    OutlineButton(text = action, onClick = onReauthorize)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/**
 * 块级进场：只做淡入 + 上浮，**不改变占位**（走 `graphicsLayer`，不参与布局）。
 *
 * 原型里 `.sc-body > *` 就是这么做的：先占位、再显现 —— 用 `AnimatedVisibility` 的话
 * 清单卡出现的那一帧会把下面的分隔线与说明整段顶下去，读起来像页面跳了一下。
 * 动效关闭档当帧到位；减弱档位移减半。
 */
@Composable
private fun Modifier.scopeBlockEnter(index: Int, entered: Boolean): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (MotionRuntime.animates) {
            tween(
                durationMillis = MotionRuntime.duration(ElementMotion.REVEAL_MS),
                delayMillis = index * SCOPE_STAGGER_MS,
                easing = PageMotion.EnterEasing,
            )
        } else {
            snap()
        },
        label = "scope-block-enter",
    )
    val rise = if (MotionRuntime.effective == MotionLevel.REDUCED) 12.dp else 24.dp
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * rise.toPx()
    }
}
