package com.branchbase.translate.rail

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.translate.TranslateConfig
import com.branchbase.translate.TranslateLang
import com.branchbase.translate.TranslatePageCommands
import com.branchbase.translate.TranslatePageSnapshot
import com.branchbase.translate.TranslateSettings
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.rail.RailAction
import com.branchbase.uikit.rail.RailBadge
import com.branchbase.uikit.rail.RailComponent
import com.branchbase.uikit.rail.RailContribution
import com.branchbase.uikit.rail.RailFixedItem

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
                        // 关掉之后条目只是置灰、宿主仍在场：告诉用户「怎么再开回来」
                        // （设置里只有一个入口，侧栏里这枚开关是第二个）。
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
        subs = emptyList(),
        content = { TranslateSettingsSheet(onCommand) },
    )

    COMPONENT_ACTIONS -> RailComponent(
        id = id,
        icon = BranchbaseIcons.Filled.Checklist,
        label = strings.text(TranslateRailText.COMPONENT_ACTIONS),
        tone = TintRole.DONE,
        subs = emptyList(),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RailTapRow(
                    BranchbaseIcons.Filled.Visibility,
                    strings.text(TranslateRailText.ACTION_TRANSLATE_VIEWPORT),
                ) {
                    onCommand(TranslatePageCommands.SCAN_VISIBLE, "")
                }
                RailTapRow(
                    BranchbaseIcons.Filled.SelectAll,
                    strings.text(TranslateRailText.ACTION_TRANSLATE_ALL),
                ) {
                    onCommand(TranslatePageCommands.SCAN_ALL, "")
                }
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
            RailKeyValue(
                strings.text(TranslateRailText.LABEL_IMAGES_COUNT, snapshot.images),
                "",
            )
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TranslateProgressBar(snapshot)
                RailKeyValue(
                    strings.text(
                        TranslateRailText.LABEL_TRANSLATED_OF_TOTAL,
                        snapshot.translated,
                        maxOf(snapshot.candidates, snapshot.translated),
                    ),
                    strings.text(TranslateRailText.LABEL_SHARDS_PENDING, snapshot.pending),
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RailStatusItem(statusText(strings, snapshot.status), snapshot.status)
        TranslateProgressBar(snapshot)
        RailKeyValue(
            strings.text(TranslateRailText.LABEL_TRANSLATED_OF_TOTAL, snapshot.translated, total),
            strings.text(
                TranslateRailText.LABEL_CHARS_PERCENT,
                snapshot.chars,
                (fraction.coerceIn(0f, 1f) * 100).toInt(),
            ),
        )
        RailKeyValue(
            strings.text(TranslateRailText.LABEL_SERVICE, serviceLabel),
            strings.text(
                TranslateRailText.LABEL_TARGET_LANGUAGE_STYLE,
                strings.languageLabel(config.target),
                styleLabel(strings, config.style),
            ),
        )
    }
}

/** 「设置」组件页：显示方式 / 译文样式 / 目标语言 + 三枚开关（只留标签 + 开关，§4.12）。 */
@Composable
private fun TranslateSettingsSheet(onCommand: (command: String, arg: String) -> Unit) {
    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    // 组件页自己的 tick：写完设置后重读一次（写盘本身不会触发重组）。
    var tick by remember { mutableIntStateOf(0) }
    val config = remember(tick) { TranslateSettings.read(context) }
    // 目标语言从两档变十档（2026-12）：分段控件放不下，改成「当前值 + 弹窗」
    var targetPickerOpen by remember { mutableStateOf(false) }
    // 与 ① 段开关同一条提示：关掉之后翻译那部分整体消失，要告诉用户怎么再开回来。
    val offNote = strings.text(TranslateRailText.NOTE_PAGE_TRANSLATION_OFF)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        RailPickerRow(
            label = strings.text(TranslateRailText.LABEL_TARGET_LANGUAGE),
            value = strings.languageLabel(config.target),
        ) { targetPickerOpen = true }
        if (targetPickerOpen) {
            AlertDialog(
                onDismissRequest = { targetPickerOpen = false },
                title = { Text(strings.text(TranslateRailText.LABEL_TARGET_LANGUAGE)) },
                text = {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        TranslateLang.entries.forEach { lang ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        strings.languageLabel(lang.code),
                                        fontSize = 14.sp,
                                        color = Primer.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingContent = {
                                    RadioButton(selected = config.target == lang.code, onClick = null)
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable {
                                    TranslateSettings.setTarget(context, lang.code)
                                    tick++
                                    onCommand(TranslatePageCommands.TARGET, lang.code)
                                    targetPickerOpen = false
                                },
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { targetPickerOpen = false }) {
                        Text(strings.text(TranslateRailText.ACTION_CANCEL), color = Primer.TextSecondary)
                    }
                },
            )
        }
        RailSwitchRow(
            label = strings.text(TranslateRailText.LABEL_AUTO_TOGGLE),
            checked = config.enabled,
        ) { next ->
            TranslateSettings.setEnabled(context, next)
            tick++
            // 总开关要**立刻**作用到当前页：只落盘不通知页面的话，会出现「开关显示已关、
            // 页面还在翻、侧栏还在」—— 那正是用户报过的「不受控制」。
            onCommand(if (next) TranslatePageCommands.ON else TranslatePageCommands.OFF, "")
            if (!next) Toast.makeText(context, offNote, Toast.LENGTH_LONG).show()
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

/** 「代码保护」条件件的组件页：只有那一枚开关（快捷入口）。 */
@Composable
private fun TranslateGuardSwitch() {
    val strings = LocalTranslateRailStrings.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val protect = remember(tick) { TranslateSettings.read(context).protect }
    RailSwitchRow(strings.text(TranslateRailText.LABEL_GUARD_TOGGLE), protect) { next ->
        TranslateSettings.setProtect(context, next)
        tick++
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

// ───────────────────────── 组件页里的小件（M3 控件；颜色只走 Primer 角色） ─────────────────────────
//
// 486：组件页里的控件换成 M3 原生件 —— `ListItem`（状态 / 开关 / 操作三类行）/ `SegmentedButton`（分段）/
// `LinearProgressIndicator`（进度）/ `Switch`（开关，轨道色与设置页同一份）。
// 行高下限由 M3 自己守：`ListItem` 单行 56dp、`SegmentedButton` 40dp + 最小交互尺寸 48dp，
// 都是下限 —— 字体放大时一起长，不会切字（`LargeTextLayoutTest` 登记）。
// 487：键值行退回紧凑 `Row`（`ListItem` 的内边距把「名称 + 值」两段挤到省略，见 [RailKeyValue]）。

/** 进度条：M3 `LinearProgressIndicator`，填充 `Blue500`、轨道 `Gray150`。 */
@Composable
private fun TranslateProgressBar(snapshot: TranslatePageSnapshot) {
    val total = maxOf(snapshot.candidates, snapshot.translated)
    val fraction = if (total > 0) (snapshot.translated.toFloat() / total).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth(),
        color = Primer.Blue500,
        trackColor = Primer.Gray150,
        // 轨道末端的「终点」圆点会读成一枚刻度（这一条没有目标值），去掉。
        drawStopIndicator = {},
    )
}

/**
 * 键值行：紧凑 `Row`，**不是** `ListItem`（487 真机走查后改回）。
 *
 * 为什么这一行不能用 `ListItem`：它自带 16 dp 左右内边距 + trailing 前 16 dp 间距，而组件页内容宽只有 244 dp ——
 * 名称实测只剩约 102 dp，「服务：MyMemory（免费）」被挤成「服务：MyM…」（486 真机走查发现）。
 * 紧凑 `Row` 不吃这 32 dp：值先量、名称拿剩下的（`weight(1f)`），两者都放得下。
 * 状态 / 开关 / 操作三类行仍是 `ListItem`（它们只有一个 headline，没有「名称 + 值」两段要挤）。
 */
@Composable
private fun RailKeyValue(left: String, right: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(left, fontSize = 13.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
        if (right.isNotEmpty()) {
            Text(right, fontSize = 13.sp, color = Primer.TextSecondary, maxLines = 1)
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
 * 状态行（`ListItem` + `TintChip`）：失败 / Key 无效 / 额度用尽三档进**错误态**
 * （语义浅底 + 文字角色），其余是中性底。
 *
 * 为什么不用 `AssistChip` / `FilterChip` 画状态：M3 的 chip 全部带 `onClick`
 * （读屏会读成「按钮」），而这一行是**只读**的 —— 用 `ListItem` 才读得成「一行文字」。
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
        TranslatePageSnapshot.STATUS_TRANSLATING -> RailStatusLook(
            BranchbaseIcons.Filled.Sync,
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
    ListItem(
        leadingContent = { TintChip(look.icon, look.role) },
        headlineContent = {
            Text(
                text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = look.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = ListItemDefaults.colors(containerColor = look.container),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)),
    )
}

/** 开关行：只有标签 + 开关（§4.12）；轨道色与设置页同一份（`SwitchDefaults.colors`）。 */
@Composable
private fun RailSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = {
            Text(
                label,
                fontSize = 14.sp,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 分段行：标签 + M3 单选 `SegmentedButton`（选中态由主题映射的 `secondaryContainer` 承担）。 */
@Composable
private fun RailSegmentRow(
    label: String,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 13.sp, color = Primer.TextSecondary)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, text ->
                SegmentedButton(
                    selected = i == selectedIndex,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = labels.size),
                    // 描边是**可交互控件**的边界：走 `BorderControl`（过 WCAG 1.4.11 的 3:1），
                    // 不用装饰性的 `Border`。
                    colors = SegmentedButtonDefaults.colors(
                        activeBorderColor = Primer.Blue500,
                        inactiveBorderColor = Primer.BorderControl,
                    ),
                    label = {
                        Text(
                            text,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 选择行：标签 + 当前值 + 下拉箭头，整行可点（点开是单选弹窗）。
 *
 * 目标语言十档在 244dp 的组件页里放不进分段控件（每段只剩 24dp），所以用这一行。
 */
@Composable
private fun RailPickerRow(label: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(
                label,
                fontSize = 14.sp,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    value,
                    fontSize = 13.sp,
                    color = Primer.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    BranchbaseIcons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Primer.TextTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    )
}

/** 一枚可点的整行（组件页里的操作）：命中区整行。 */
@Composable
private fun RailTapRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = { TintChip(icon, TintRole.ACCENT) },
        headlineContent = {
            Text(
                label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Primer.Gray100),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
    )
}
