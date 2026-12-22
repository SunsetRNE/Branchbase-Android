package com.branchbase.ui.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.uikit.CardShape
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.theme.AsyncActionLabel
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.theme.color
import com.branchbase.uikit.theme.rememberPressFeedback
import com.branchbase.uikit.theme.selectionColor
import com.branchbase.theme.textColor

/**
 * 登录引导流程的**共享组件**（三个方向定稿后的完整版）。
 *
 * 设计语言（原型：`design/login-onboarding/design-demos/branchbase-login-onboarding.html`）：
 * 浮层卡承载内容、左侧 3dp 语义色细条负责「一眼分类」、一屏彩色 ≤ 3 种；
 * 等待态统一成「分支字形 + 沿路径走的光点」，不再用 Material 转圈 —— 字形与等待态本身在
 * `:ui-kit` 的 `loading/BranchGlyph.kt`（全 App 通用件，登录引导只是其中一个调用方）。
 *
 * 这里只放**没有业务状态**的零件；各屏的状态与流程在 `LoginScreens.kt` / `ScopeScreens.kt`，
 * 品牌时刻在 `BrandMoment.kt`。
 */

// ───────────────────────── 卡片 ─────────────────────────

/**
 * 带左侧 3dp 语义色细条的浮层卡（步骤卡 / 摘要卡 / 说明卡共用）。
 *
 * 细条取自搜索列表「3dp 极细横条 + 语义色」的做法；`role = null` = 中性细条。
 * 卡面走全 App 唯一的 [cardSurface]（白面 / `#161B22` + 四参数阴影）。
 */
@Composable
fun SemanticCard(
    role: TintRole?,
    modifier: Modifier = Modifier,
    level: CardShadowLevel = CardShadowLevel.Card,
    shape: Shape = CardShape,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    // height(IntrinsicSize.Min)：先按内容算出这一行的高度，细条的 fillMaxHeight 才有界可填
    // （外层在可滚动容器里时 maxHeight 是无限大，直接 fillMaxHeight 会崩）。
    Row(modifier.cardSurface(shape, level).height(IntrinsicSize.Min)) {
        if (role != null) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(role.color()))
        }
        Column(Modifier.weight(1f).padding(contentPadding), content = content)
    }
}

/** 「要点」标签：语义色 12% 底 + 语义文字色（文字色 ≠ 填充色，见 ui-design §2）。 */
@Composable
fun KeyPointTag(role: TintRole, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(role.color().copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            stringResource(R.string.label_key_points),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = role.textColor(),
        )
    }
}

/**
 * 入口卡：语义牌 + 名称 + 箭头（整卡可点）。
 *
 * 欢迎页用它放「授权登录 / 密钥登录」；登录成功后的「提交模式」引导页（`CommitModeGuide.kt`）
 * 用同一张卡放三档 —— 同一个视觉问题只有这一种写法，调用处只挑语义、不定参数。
 *
 * @param shadowAlpha 阴影层的不透明度。品牌时刻里只有这一层淡入，卡面与内容恒为不透明
 *   （文字不发虚，也不会被对比度体检采到半透明的字）。
 * @param subtitle 名称下的一行短说明（12sp）。40dp 的牌 + 两行字正好装进 64dp 的卡高，
 *   所以它不撑高卡片；不用就传 `null`（欢迎页的入口名已经说清是什么）。
 */
@Composable
fun LoginEntryCard(
    role: TintRole,
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shadowAlpha: Float = 1f,
    subtitle: String? = null,
) {
    val press = rememberPressFeedback()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            },
    ) {
        // 阴影单独一层（matchParentSize 不参与定尺寸）：只给它加 alpha，卡面与内容不受影响。
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = shadowAlpha }
                .cardShadow(CardShadowLevel.Float, shape),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(shape)
                .background(Primer.BackgroundSecondary)
                .clickable(
                    interactionSource = press.interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(role.color().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = role.color(), modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = Primer.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                BranchbaseIcons.Filled.ChevronRight,
                contentDescription = null,
                tint = Primer.TextTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 登录引导页的壳：统一顶栏（返回小卡 + 标题小卡 + 主题开关）浮在内容之上，内容拿顶栏让出的顶部留白。 */
@Composable
fun LoginScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    PageHeaderScaffold(
        title = title,
        onBack = onBack,
        backLabel = stringResource(R.string.action_back),
        actions = { ThemeModeSwitch() },
        content = content,
    )
}

// ───────────────────────── 权限清单 ─────────────────────────

/** 清单里一行的状态（介绍页的示意动画与权限页的真实结果共用）。 */
enum class ScopeRowState {
    /** 还没勾（介绍页的示意动画从头开始时）。 */
    PENDING,

    /** 已授予。 */
    GRANTED,

    /** 缺失，且是必需项。 */
    MISSING_REQUIRED,

    /** 缺失，但只是可选项。 */
    MISSING_OPTIONAL,

    /** 无法核对（细粒度密钥不报告权限范围 / 探测失败）。 */
    UNKNOWN,
}

/** 一项权限：scope 代码 + 一句话说明（说明走资源，跟语言走）。 */
data class ScopeItem(val scope: String, @StringRes val descRes: Int)

/**
 * 八项权限的展示清单（顺序与 [KEY_LOGIN_SCOPES] 一致，说明文案与介绍页同源）。
 *
 * 必需 / 可选的划分不在这里 —— 那是判定逻辑，住在 `ScopeCheck.kt`。
 */
internal val LOGIN_SCOPE_ITEMS: List<ScopeItem> = listOf(
    ScopeItem("repo", R.string.login_scope_repo),
    ScopeItem("read:user", R.string.login_scope_read_user),
    ScopeItem("read:org", R.string.login_scope_read_org),
    ScopeItem("notifications", R.string.login_scope_notifications),
    ScopeItem("user", R.string.login_scope_user),
    ScopeItem("read:project", R.string.login_scope_read_project),
    ScopeItem("delete_repo", R.string.login_scope_delete_repo),
    ScopeItem("workflow", R.string.login_scope_workflow),
)

/** 16dp 状态标：勾 / 叉 / 问号 / 空框。 */
@Composable
private fun ScopeMark(state: ScopeRowState) {
    val role = when (state) {
        ScopeRowState.GRANTED -> TintRole.SUCCESS
        ScopeRowState.MISSING_REQUIRED -> TintRole.DANGER
        ScopeRowState.MISSING_OPTIONAL -> TintRole.WARNING
        ScopeRowState.PENDING, ScopeRowState.UNKNOWN -> null
    }
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(16.dp)
            .clip(shape)
            .then(
                if (role != null) Modifier.background(role.color().copy(alpha = if (state == ScopeRowState.GRANTED) 1f else 0.12f))
                else Modifier.border(1.dp, Primer.Border, shape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            ScopeRowState.GRANTED -> Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
            ScopeRowState.MISSING_REQUIRED, ScopeRowState.MISSING_OPTIONAL -> Icon(
                BranchbaseIcons.Filled.Close,
                contentDescription = null,
                tint = role!!.color(),
                modifier = Modifier.size(12.dp),
            )
            ScopeRowState.UNKNOWN -> Text("?", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primer.TextTertiary)
            ScopeRowState.PENDING -> Unit
        }
    }
}

/** 权限清单的一行：状态标 + 等宽 scope + 说明。缺必需项的那一行整行垫 12% 危险底。 */
@Composable
fun ScopeRow(item: ScopeItem, state: ScopeRowState, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 30.dp)
            .then(
                if (state == ScopeRowState.MISSING_REQUIRED) {
                    Modifier.background(Primer.Red500.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScopeMark(state)
        Spacer(Modifier.width(8.dp))
        Text(item.scope, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Primer.TextPrimary)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(item.descRes),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 八项权限清单（状态由调用方给：介绍页按动画进度、权限页按真实结果）。 */
@Composable
fun ScopeList(
    modifier: Modifier = Modifier,
    items: List<ScopeItem> = LOGIN_SCOPE_ITEMS,
    stateOf: (Int) -> ScopeRowState,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, item -> ScopeRow(item, stateOf(i)) }
    }
}

// ───────────────────────── 设备码 ─────────────────────────

/**
 * 设备码字符格：8 位码排成 `WDJB — MJHT`（与介绍页的 6 个数字格同一套格子语言）。
 *
 * @param copied 已复制时描边转成主色（180ms，与元素级选中态同一条规格）。
 */
@Composable
fun DeviceCodeCells(code: String, copied: Boolean, modifier: Modifier = Modifier) {
    val chars = code.filter { it != '-' && !it.isWhitespace() }.toList()
    val border = selectionColor(copied, on = Primer.Blue500, off = Primer.Border)
    val shape = RoundedCornerShape(8.dp)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        chars.forEachIndexed { i, c ->
            if (i > 0) {
                if (i == chars.size / 2) {
                    Text("–", fontSize = 16.sp, color = Primer.TextTertiary)
                    Spacer(Modifier.width(6.dp))
                } else {
                    Spacer(Modifier.width(5.dp))
                }
            }
            Box(
                Modifier.size(width = 30.dp, height = 40.dp).clip(shape).border(1.dp, border, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    c.toString(),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Primer.TextPrimary,
                )
            }
        }
    }
}

// ───────────────────────── 按钮 ─────────────────────────

private val BtnShape = RoundedCornerShape(12.dp)

/**
 * 主按钮（填充、主蓝）。按下反馈 120ms 缩到 0.94；挂起态走 [AsyncActionLabel]。
 *
 * 高度只定下限（46dp）：大字体下 15sp 的中文标签仍放得下，不会被定高裁掉。
 */
@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyText: String = stringResource(R.string.state_checking),
    /** 半宽按钮要收窄横向内边距，否则中文标签在 320dp 屏上会换行。 */
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp),
) {
    val press = rememberPressFeedback()
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            },
        shape = BtnShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Primer.Blue500,
            contentColor = Color.White,
            // 不可点时不要掉成灰色：那会被读成「坏了」。保留主色、压低不透明度。
            disabledContainerColor = Primer.Blue500.copy(alpha = 0.38f),
            disabledContentColor = Color.White,
        ),
        interactionSource = press.interaction,
        contentPadding = contentPadding,
    ) {
        AsyncActionLabel(
            busy = busy,
            idle = { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White) },
            busyContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(busyText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            },
        )
    }
}

/** 次按钮（描边）。按下反馈 / 挂起态与 [PrimaryButton] 同一套规格。 */
@Composable
internal fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyText: String = stringResource(R.string.state_checking),
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp),
) {
    val press = rememberPressFeedback()
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .graphicsLayer {
                scaleX = press.scale.value
                scaleY = press.scale.value
            }
            .border(1.dp, Primer.Border, BtnShape),
        shape = BtnShape,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = Primer.TextSecondary,
            disabledContentColor = Primer.TextTertiary,
        ),
        interactionSource = press.interaction,
        contentPadding = contentPadding,
    ) {
        AsyncActionLabel(
            busy = busy,
            idle = { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            busyContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Primer.TextSecondary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(busyText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}
