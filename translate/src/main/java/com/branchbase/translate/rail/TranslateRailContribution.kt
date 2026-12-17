package com.branchbase.translate.rail

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.translate.TranslateConfig
import com.branchbase.translate.TranslateLang
import com.branchbase.translate.TranslatePageCommands
import com.branchbase.translate.TranslatePageSnapshot
import com.branchbase.translate.TranslateSettings
import com.branchbase.uikit.CardSegments
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.rail.RailAction
import com.branchbase.uikit.rail.RailBadge
import com.branchbase.uikit.rail.RailComponent
import com.branchbase.uikit.rail.RailContribution
import com.branchbase.uikit.rail.RailFixedItem
import com.branchbase.uikit.rail.RailSheetScope
import com.branchbase.uikit.rail.RailSubPage

/**
 * 翻译宿主在当前页的声明；`null` = 这个宿主此刻不在场（没绑正文页 / 页面不活跃）。
 *
 * 宿主侧（`:app` 根层）把这一份交给容器；容器按 `contributions` 的顺序画固定件与组件，
 * 并在 `pageToken` 变化时整体收起。
 *
 * @param pageKey 页面身份（[PAGE_README] / [PAGE_ISSUE] / …；`null` = 未知页面）。
 * @param pageBound 有没有正文页绑着（离开正文页即 false）。
 * @param pageActive 当前页是否活跃（保活 Tab 下 `bind` / `unbind` 不随可见性变，必须单独跟踪）。
 * @param snapshot 页面推上来的状态快照（**不可信输入**已由壳解析过）。
 * @param serviceLabel 翻译服务的显示名（壳侧算好传进来 —— 地址行的文案在 `:app` 的 res 里）。
 * @param onCommand 原生 → 页面的一条命令（`window.__bbIT.command`）。
 */
@Composable
fun TranslateRailContribution(
    pageKey: String?,
    pageBound: Boolean,
    pageActive: Boolean,
    snapshot: TranslatePageSnapshot,
    serviceLabel: String,
    onCommand: (command: String, arg: String) -> Unit,
): RailContribution? {
    // 存在条件（484 §6）：只看「当前页是宿主页」—— 绑着且活跃。
    // **不再要求 `snapshot.on`**：本页翻译关掉时宿主照旧在场，条目置灰 + 给原因，
    // 而不是整块消失（用户裁决第 5 条：关掉功能 → 置灰，不是消失）。
    if (!pageBound || !pageActive) return null

    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    // 关掉本页翻译的提示在**组合期**取好：回调里不是 @Composable 上下文，不能在那里解析文案。
    val offNote = strings.text(TranslateRailText.NOTE_PAGE_TRANSLATION_OFF)
    // 置灰原因（组件与动作共用）：本页翻译没开。
    val translationOffNote = strings.text(TranslateRailText.NOTE_TRANSLATION_OFF)
    // 「重试」不可用的两种原因：关着 → 翻译没开；开着但没有失败 → 没有可重试的。
    val retryReason = if (snapshot.on) {
        strings.text(TranslateRailText.NOTE_RETRY_NOT_NEEDED)
    } else {
        translationOffNote
    }

    return RailContribution(
        hostId = TRANSLATE_HOST_ID,
        // 页面身份变了就整体收起（§4.13）；未知页面给一个稳定 token。
        pageToken = pageKey ?: "unknown",
        fixed = listOf(
            RailFixedItem.Switch(
                id = FIXED_TRANSLATE_THIS_PAGE,
                icon = BranchbaseIcons.Filled.Language,
                label = strings.text(TranslateRailText.LABEL_TRANSLATE_THIS_PAGE),
                checked = snapshot.on,
                tone = TintRole.ACCENT,
                onCheckedChange = { next ->
                    if (next) {
                        // 宿主在场后这一支是真的入口：关着时把本页翻译重新拉起来。
                        onCommand(TranslatePageCommands.ON, "")
                    } else {
                        onCommand(TranslatePageCommands.OFF, "")
                        // 关掉之后条目只是置灰、宿主仍在场：提示这次关掉只管这一次（重开页面会恢复）。
                        // 666 起提示只留这一句 —— 真机反馈原来那句带指路的长文案不适合短提示。
                        Toast.makeText(context, offNote, Toast.LENGTH_LONG).show()
                    }
                },
            ),
        ),
        components = translateRailComponentIds(pageKey, snapshot).map { id ->
            translateRailComponent(
                id = id,
                strings = strings,
                snapshot = snapshot,
                serviceLabel = serviceLabel,
                onCommand = onCommand,
            ).copy(
                // 本页翻译关着 → 组件照样声明，置灰给原因（484 §6）。
                available = snapshot.on,
                unavailableNote = translationOffNote,
            )
        },
        actions = listOf(
            RailAction(
                id = ACTION_RETRY,
                icon = BranchbaseIcons.Filled.Refresh,
                label = strings.text(TranslateRailText.ACTION_RETRY),
                tone = TintRole.DANGER,
                // 恒声明 + 固定槽位：关着 / 没失败都留着这一格，置灰给原因，
                // 不重播错峰、不重排其它图标（§4.3 / 484 §6）。
                present = true,
                pinned = true,
                enabled = snapshot.on && snapshot.blocked,
                unavailableReason = retryReason,
                onClick = { onCommand(TranslatePageCommands.RETRY, "") },
            ),
            RailAction(
                id = ACTION_CLEAR,
                // 「清空 / 橡皮」语义图标（第二轮裁决第 9 条：垃圾桶容易读成删除）。
                icon = BranchbaseIcons.Filled.Clear,
                label = strings.text(TranslateRailText.ACTION_CLEAR_PAGE),
                tone = TintRole.NEUTRAL,
                // 低频：与另一个宿主共存、槽位不够时先进「更多」。
                overflow = true,
                enabled = snapshot.on,
                unavailableReason = translationOffNote,
                onClick = { onCommand(TranslatePageCommands.CLEAR, "") },
            ),
        ),
        more = emptyList(),
        badges = if (snapshot.blocked) {
            listOf(
                RailBadge(
                    id = BADGE_FAILED,
                    tone = TintRole.DANGER,
                    description = strings.text(TranslateRailText.BADGE_TRANSLATION_FAILED),
                ),
            )
        } else {
            emptyList()
        },
    )
}

/** 一枚组件的声明（图标 / 读屏名 / 功能色 / 组件页内容）。 */
@Composable
private fun translateRailComponent(
    id: String,
    strings: TranslateRailStrings,
    snapshot: TranslatePageSnapshot,
    serviceLabel: String,
    onCommand: (command: String, arg: String) -> Unit,
): RailComponent = when (id) {
    COMPONENT_DATA -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.DataObject,
        label = strings.text(TranslateRailText.COMPONENT_DATA),
        tone = TintRole.ACCENT,
        subs = emptyList(),
        content = { TranslateDataSheet(snapshot, serviceLabel) },
    )

    COMPONENT_SETTINGS -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Tune,
        label = strings.text(TranslateRailText.COMPONENT_SETTINGS),
        tone = TintRole.NEUTRAL,
        // 目标语言十档：组件页里放不下分段控件，也不再弹独立窗口（563），改成组件页的子页
        subs = listOf(
            RailSubPage(
                id = SUB_TARGET_LANGUAGE,
                title = strings.text(TranslateRailText.LABEL_TARGET_LANGUAGE),
                content = { TranslateTargetLanguageSub(onCommand) },
            ),
        ),
        content = { TranslateSettingsSheet(this, onCommand) },
    )

    COMPONENT_ACTIONS -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Checklist,
        label = strings.text(TranslateRailText.COMPONENT_ACTIONS),
        tone = TintRole.DONE,
        subs = emptyList(),
        content = {
            RailCard {
                RailNavRow(
                    // 584：不再与「看图」组件同用 Visibility（全轨图标唯一，§5.4）
                    icon = BranchbaseIcons.Filled.Dashboard,
                    name = strings.text(TranslateRailText.ACTION_TRANSLATE_VIEWPORT),
                    onClick = { onCommand(TranslatePageCommands.SCAN_VISIBLE, "") },
                    tone = TintRole.ACCENT,
                    chevron = false,
                    divider = false,
                )
                RailNavRow(
                    icon = BranchbaseIcons.Filled.SelectAll,
                    name = strings.text(TranslateRailText.ACTION_TRANSLATE_ALL),
                    onClick = { onCommand(TranslatePageCommands.SCAN_ALL, "") },
                    tone = TintRole.ACCENT,
                    chevron = false,
                )
            }
        },
    )

    COMPONENT_IMAGES -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Visibility,
        label = strings.text(TranslateRailText.COMPONENT_IMAGES),
        tone = TintRole.DONE,
        subs = emptyList(),
        content = {
            RailCard {
                RailRow(
                    icon = BranchbaseIcons.Filled.Visibility,
                    name = strings.text(TranslateRailText.LABEL_IMAGES_COUNT, snapshot.images),
                    tone = TintRole.DONE,
                    divider = false,
                )
            }
        },
    )

    COMPONENT_CODE_GUARD -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Code,
        label = strings.text(TranslateRailText.COMPONENT_CODE_GUARD),
        tone = TintRole.SUCCESS,
        subs = emptyList(),
        // 「保护代码与链接」开关的快捷入口（§3.3）；开关行只有标签 + 开关（§4.12）。
        content = { TranslateGuardSwitch() },
    )

    COMPONENT_SHARDS -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Timeline,
        label = strings.text(TranslateRailText.COMPONENT_SHARDS),
        tone = TintRole.ACCENT,
        subs = emptyList(),
        content = {
            RailCard {
                TranslateProgressBar(snapshot)
                RailRow(
                    icon = BranchbaseIcons.Filled.Timeline,
                    name = strings.text(
                        TranslateRailText.LABEL_TRANSLATED_OF_TOTAL,
                        snapshot.translated,
                        maxOf(snapshot.candidates, snapshot.translated),
                    ),
                    value = strings.text(TranslateRailText.LABEL_SHARDS_PENDING, snapshot.pending),
                    tone = TintRole.ACCENT,
                    divider = false,
                )
            }
        },
    )

    else -> error("未声明的翻译组件 id：$id（translateRailComponentIds 与这里必须一一对应）")
}

// ───────────────────────── 组件页内容 ─────────────────────────

/** 「数据」组件页：状态 + 进度 + 服务 + 目标语言与样式（不画分组小标题，§4.12）。 */
@Composable
private fun TranslateDataSheet(snapshot: TranslatePageSnapshot, serviceLabel: String) {
    val strings = LocalTranslateRailStrings.current
    // 设置在这里**读时取**：设置页改了值回到正文页，组件页打开时读到的就是新的
    // （`TranslateSettings` 有进程内缓存、写时失效；旧的「bind 一次性镜像」会把旧值一直留着）。
    val config = TranslateSettings.read(LocalContext.current)
    val total = maxOf(snapshot.candidates, snapshot.translated)
    val fraction = if (total > 0) snapshot.translated.toFloat() / total else 0f

    RailCard {
        RailStatusItem(statusText(strings, snapshot.status), snapshot.status)
        TranslateProgressBar(snapshot)
        RailRow(
            icon = BranchbaseIcons.Filled.DataObject,
            name = strings.text(TranslateRailText.LABEL_TRANSLATED_OF_TOTAL, snapshot.translated, total),
            value = strings.text(TranslateRailText.LABEL_SHARDS_PENDING, snapshot.pending),
            tone = TintRole.ACCENT,
        )
        RailRow(
            icon = BranchbaseIcons.Filled.Article,
            name = strings.text(
                TranslateRailText.LABEL_CHARS_PERCENT,
                snapshot.chars,
                (fraction.coerceIn(0f, 1f) * 100).toInt(),
            ),
        )
        RailRow(
            icon = BranchbaseIcons.Filled.Public,
            name = strings.text(TranslateRailText.LABEL_SERVICE, serviceLabel),
        )
        RailRow(
            icon = BranchbaseIcons.Filled.Language,
            name = strings.text(
                TranslateRailText.LABEL_TARGET_LANGUAGE_STYLE,
                strings.languageLabel(config.target),
                styleLabel(strings, config.style),
            ),
        )
    }
}

/** 「设置」组件页：显示方式 / 译文样式 / 目标语言 + 三枚开关（只留标签 + 开关，§4.12）。 */
@Composable
private fun TranslateSettingsSheet(
    scope: RailSheetScope,
    onCommand: (command: String, arg: String) -> Unit,
) {
    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    // 组件页自己的 tick：写完设置后重读一次（写盘本身不会触发重组）。
    var tick by remember { mutableIntStateOf(0) }
    val config = remember(tick) { TranslateSettings.read(context) }
    // 关掉总开关的提示：总开关落盘、重开也不会恢复，所以只说「已关闭」——
    // 「仅本次有效」只对 ① 段的本页开关成立（667）。
    val masterOffNote = strings.text(TranslateRailText.NOTE_TRANSLATION_MASTER_OFF)

    Column(verticalArrangement = Arrangement.spacedBy(RailCardGap)) {
        RailSegmentRow(
            label = strings.text(TranslateRailText.LABEL_DISPLAY_MODE),
            labels = listOf(
                strings.text(TranslateRailText.LABEL_ORIGINAL_PLUS_TRANSLATION),
                strings.text(TranslateRailText.LABEL_TRANSLATION_ONLY),
            ),
            selectedIndex = if (config.dual) 0 else 1,
        ) { index ->
            val value = if (index == 0) "1" else "0"
            TranslateSettings.setDual(context, value == "1")
            tick++
            onCommand(TranslatePageCommands.DUAL, value)
        }
        RailSegmentRow(
            label = strings.text(TranslateRailText.LABEL_STYLE_SECTION),
            labels = listOf(
                strings.text(TranslateRailText.LABEL_STYLE_CARD),
                strings.text(TranslateRailText.LABEL_STYLE_UNDERLINE),
                strings.text(TranslateRailText.LABEL_STYLE_PLAIN),
            ),
            selectedIndex = TranslateConfig.STYLES.indexOf(config.style).coerceAtLeast(0),
        ) { index ->
            val value = TranslateConfig.STYLES[index]
            TranslateSettings.setStyle(context, value)
            tick++
            onCommand(TranslatePageCommands.STYLE, value)
        }
        RailCard {
            RailNavRow(
                icon = BranchbaseIcons.Filled.Language,
                name = strings.text(TranslateRailText.LABEL_TARGET_LANGUAGE),
                value = strings.languageLabel(config.target),
                onClick = { scope.openSub(SUB_TARGET_LANGUAGE) },
                divider = false,
            )
        }
        RailCard {
            RailSwitchRow(
                label = strings.text(TranslateRailText.LABEL_AUTO_TOGGLE),
                checked = config.enabled,
                divider = false,
            ) { next ->
                TranslateSettings.setEnabled(context, next)
                tick++
                // 总开关要**立刻**作用到当前页：只落盘不通知页面的话，会出现「开关显示已关、
                // 页面还在翻、侧栏还在」—— 那正是用户报过的「不受控制」。
                onCommand(if (next) TranslatePageCommands.ON else TranslatePageCommands.OFF, "")
                if (!next) Toast.makeText(context, masterOffNote, Toast.LENGTH_LONG).show()
            }
            RailSwitchRow(
                label = strings.text(TranslateRailText.LABEL_CACHE_DISK_TOGGLE),
                checked = config.persist,
            ) { next ->
                TranslateSettings.setPersist(context, next)
                tick++
            }
            RailSwitchRow(
                label = strings.text(TranslateRailText.LABEL_GUARD_TOGGLE),
                checked = config.protect,
            ) { next ->
                TranslateSettings.setProtect(context, next)
                tick++
            }
        }
    }
}

/**
 * 「设置」组件页的子页：目标语言十档单选（563）。
 *
 * 此前是 `AlertDialog`（独立窗口，盖住侧轨与组件页）；现在开在组件页里，有自己的返回层级
 * （返回键 / 握柄 / 点一项即回设置页）。十档在矮屏上放不下时在子页里滚。
 */
@Composable
private fun RailSheetScope.TranslateTargetLanguageSub(onCommand: (command: String, arg: String) -> Unit) {
    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val target = remember(tick) { TranslateSettings.read(context).target }
    // 十档在矮屏上放不下时在子页里滚；卡片与设置页同一套。
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(RailCardGap),
    ) {
        RailCard {
            TranslateLang.entries.forEachIndexed { index, lang ->
                RailChoiceRow(
                    name = strings.languageLabel(lang.code),
                    selected = target == lang.code,
                    // 点一项即生效并回设置页（与分段控件「点一下就换」同一条手感）
                    onClick = {
                        TranslateSettings.setTarget(context, lang.code)
                        tick++
                        onCommand(TranslatePageCommands.TARGET, lang.code)
                        closeSub()
                    },
                    divider = index != 0,
                )
            }
        }
    }
}

/** 「代码保护」条件件的组件页：只有那一枚开关（快捷入口）。 */
@Composable
private fun TranslateGuardSwitch() {
    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val protect = remember(tick) { TranslateSettings.read(context).protect }
    RailCard {
        RailSwitchRow(
            label = strings.text(TranslateRailText.LABEL_GUARD_TOGGLE),
            checked = protect,
            divider = false,
        ) { next ->
            TranslateSettings.setProtect(context, next)
            tick++
        }
    }
}

@Composable
private fun statusText(strings: TranslateRailStrings, status: String): String = when (status) {
    TranslatePageSnapshot.STATUS_TRANSLATING -> strings.text(TranslateRailText.STATE_TRANSLATING)
    TranslatePageSnapshot.STATUS_DONE -> strings.text(TranslateRailText.STATE_COMPLETED)
    TranslatePageSnapshot.STATUS_AUTH -> strings.text(TranslateRailText.STATE_KEY_INVALID)
    TranslatePageSnapshot.STATUS_MODEL -> strings.text(TranslateRailText.STATE_MODEL_MISSING)
    TranslatePageSnapshot.STATUS_QUOTA -> strings.text(TranslateRailText.STATE_QUOTA_EXHAUSTED)
    TranslatePageSnapshot.STATUS_PAUSED -> strings.text(TranslateRailText.STATE_PAUSED)
    TranslatePageSnapshot.STATUS_FAILED -> strings.text(TranslateRailText.STATE_TRANSLATION_FAILED)
    else -> strings.text(TranslateRailText.STATE_IDLE)
}

@Composable
private fun styleLabel(strings: TranslateRailStrings, style: String): String = when (style) {
    TranslateConfig.STYLE_UNDERLINE -> strings.text(TranslateRailText.LABEL_STYLE_UNDERLINE)
    TranslateConfig.STYLE_PLAIN -> strings.text(TranslateRailText.LABEL_STYLE_PLAIN)
    else -> strings.text(TranslateRailText.LABEL_STYLE_CARD)
}

// ───────────────────────── 组件页里的小件（设置页的硬参数；颜色只走 Primer 角色） ─────────────────────────
//
// 564：组件页里的行从 M3 `ListItem` / `SegmentedButton` 换成与设置页同一套硬参数：
// 48dp 最小高、16dp 左右内边距、`TintChip` 图标牌 + 12dp 间距、名称 14sp、值 12sp 右对齐、
// 行顶 1dp `Primer.Border` 分隔线；卡片面走 `cardSurface()`，分段控件走 `:ui-kit` 的 `CardSegments`。
// 行高只定**下限**（`defaultMinSize`）—— 字体放大时行跟着长，不会切字（`LargeTextLayoutTest` 登记）。
// 组件页内容宽只有 244dp：带值的行只放短值，名称与值各占一个权重盒（值负责省略，不许值去挤名称）。

private val RailRowMinHeight = 48.dp
private val RailRowPadH = 16.dp
private val RailRowIconGap = 12.dp
private val RailRowValueGap = 10.dp
private val RailRowChevronGap = 6.dp
private val RailRowChevronSize = 20.dp
private val RailRowNameSize = 14.sp
private val RailRowValueSize = 12.sp
private val RailRowDividerHeight = 1.dp
private val RailCardGap = 12.dp
private val RailSegmentLabelGap = 4.dp
private val RailProgressPadH = 16.dp
private val RailProgressPadV = 12.dp

/** 组件页里的一张卡（与设置页的分组卡同一套 `cardSurface()`）。 */
@Composable
private fun RailCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().cardSurface(), content = content)
}

/** 组内分隔线（画在行的**顶部**；每组第一行传 `divider = false`）。 */
@Composable
private fun RailDivider() {
    Box(Modifier.fillMaxWidth().height(RailRowDividerHeight).background(Primer.Border))
}

/** 进度条：M3 `LinearProgressIndicator`，填充 `Blue500`、轨道 `Gray150`。 */
@Composable
private fun TranslateProgressBar(snapshot: TranslatePageSnapshot) {
    val total = maxOf(snapshot.candidates, snapshot.translated)
    val fraction = if (total > 0) (snapshot.translated.toFloat() / total).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().padding(horizontal = RailProgressPadH, vertical = RailProgressPadV),
        color = Primer.Blue500,
        trackColor = Primer.Gray150,
        // 轨道末端的「终点」圆点会读成一枚刻度（这一条没有目标值），去掉。
        drawStopIndicator = {},
    )
}

/** 一行只读信息：图标牌 + 名称 +（可选）值。 */
@Composable
private fun RailRow(
    icon: ImageVector,
    name: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    tone: TintRole = TintRole.NEUTRAL,
    container: Color = Color.Transparent,
    divider: Boolean = true,
) {
    Column(modifier.fillMaxWidth().background(container)) {
        if (divider) RailDivider()
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = RailRowMinHeight).padding(horizontal = RailRowPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(icon, tone, contentDescription = null)
            Spacer(Modifier.width(RailRowIconGap))
            Text(
                name,
                fontSize = RailRowNameSize,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Spacer(Modifier.width(RailRowValueGap))
                Text(
                    value,
                    fontSize = RailRowValueSize,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 一行可点的入口：图标牌 + 名称 +（可选）值 +（可选）`›`。
 *
 * `chevron = false` = 一次性命令（操作页那两枚）；`chevron = true` = 进子页（目标语言）。
 */
@Composable
private fun RailNavRow(
    icon: ImageVector,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    tone: TintRole = TintRole.NEUTRAL,
    chevron: Boolean = true,
    divider: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        if (divider) RailDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .defaultMinSize(minHeight = RailRowMinHeight)
                .padding(horizontal = RailRowPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(icon, tone, contentDescription = null)
            Spacer(Modifier.width(RailRowIconGap))
            Text(
                name,
                fontSize = RailRowNameSize,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Spacer(Modifier.width(RailRowValueGap))
                Text(
                    value,
                    fontSize = RailRowValueSize,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            if (chevron) {
                Spacer(Modifier.width(RailRowChevronGap))
                Icon(
                    BranchbaseIcons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = Primer.TextTertiary,
                    modifier = Modifier.size(RailRowChevronSize),
                )
            }
        }
    }
}

/** 单选行（目标语言子页）：名称 + 选中时的一枚对勾；读屏读成单选按钮。 */
@Composable
private fun RailChoiceRow(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        if (divider) RailDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .defaultMinSize(minHeight = RailRowMinHeight)
                .padding(horizontal = RailRowPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                name,
                fontSize = RailRowNameSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    BranchbaseIcons.Filled.Check,
                    contentDescription = null,
                    tint = Primer.AccentText,
                    modifier = Modifier.size(RailRowChevronSize),
                )
            }
        }
    }
}

/** 一行状态的语义：图标 / 图标牌角色 / 行底 / 文字色。 */
private data class RailStatusLook(
    val icon: ImageVector,
    val role: TintRole,
    val container: Color,
    val content: Color,
)

/**
 * 状态行：失败 / Key 无效 / 额度用尽三档进**错误态**（语义浅底 + 文字角色），其余是中性底。
 *
 * 这一行是**只读**的（不是 chip、不是按钮）：没有水波纹、不可点。
 */
@Composable
private fun RailStatusItem(text: String, status: String) {
    val look = when (status) {
        TranslatePageSnapshot.STATUS_AUTH -> RailStatusLook(
            BranchbaseIcons.Filled.Key,
            TintRole.DANGER,
            Primer.DangerSurface,
            Primer.DangerText,
        )
        TranslatePageSnapshot.STATUS_QUOTA -> RailStatusLook(
            BranchbaseIcons.Filled.Warning,
            TintRole.WARNING,
            Primer.WarningSurface,
            Primer.WarningTextStrong,
        )
        TranslatePageSnapshot.STATUS_FAILED -> RailStatusLook(
            BranchbaseIcons.Filled.ErrorOutline,
            TintRole.DANGER,
            Primer.DangerSurface,
            Primer.DangerText,
        )
        TranslatePageSnapshot.STATUS_MODEL -> RailStatusLook(
            // 585：补上「模型未就绪」分支（此前落到 else，显示成空闲态的图标）
            BranchbaseIcons.Filled.Memory,
            TintRole.WARNING,
            Primer.WarningSurface,
            Primer.WarningTextStrong,
        )
        TranslatePageSnapshot.STATUS_TRANSLATING -> RailStatusLook(
            // 584：不再与 Git 的「刷新」动作同用 Sync（全轨图标唯一，§5.4）
            BranchbaseIcons.Filled.AutoAwesome,
            TintRole.ACCENT,
            Primer.Gray100,
            Primer.TextPrimary,
        )
        TranslatePageSnapshot.STATUS_DONE -> RailStatusLook(
            BranchbaseIcons.Filled.CheckCircle,
            TintRole.SUCCESS,
            Primer.Gray100,
            Primer.TextPrimary,
        )
        else -> RailStatusLook(
            BranchbaseIcons.Filled.Schedule,
            TintRole.NEUTRAL_SUBTLE,
            Primer.Gray100,
            Primer.TextSecondary,
        )
    }
    RailRow(
        icon = look.icon,
        name = text,
        tone = look.role,
        container = look.container,
        divider = false,
    )
}

/** 开关行：只有标签 + 开关（§4.12）；轨道色与设置页同一份（`SwitchDefaults.colors`）。 */
@Composable
private fun RailSwitchRow(
    label: String,
    checked: Boolean,
    divider: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) RailDivider()
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = RailRowMinHeight).padding(horizontal = RailRowPadH),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                fontSize = RailRowNameSize,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500),
            )
        }
    }
}

/** 分段行：标签 + `CardSegments`（`:ui-kit` 已有的浮层卡分段控件，命中区 48dp）。 */
@Composable
private fun RailSegmentRow(
    label: String,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RailSegmentLabelGap)) {
        Text(label, fontSize = 13.sp, color = Primer.TextSecondary)
        CardSegments(labels = labels, selectedIndex = selectedIndex, onSelect = onSelect)
    }
}
