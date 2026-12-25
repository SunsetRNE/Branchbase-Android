package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.settings.SettingsDivider
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlin.math.roundToInt

/**
 * 编辑器设置页（versionCode 761）：文件页「更多」列表里的入口打开，返回键先关它。
 *
 * 四个分组按清单 §3.7：字体与排版 / 辅助显示 / 工具与手势 / 语法与补全。
 * 「语法文件管理」按 2026-12-24 的裁决只留一个带小锁的占位。
 *
 * 762 起字体大小、行距、显示行号接上，763 起缩进参考线接上，765 起快捷功能栏开关接上；
 * 「语法文件管理」按裁决只留带锁的占位。771 起调试包里多一行「高亮自检」（正式包没有）。
 */
@Composable
internal fun EditorSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val revision = EditorSettingsStore.revision
    val settings = remember(revision) { EditorSettingsStore.load(context) }
    // 只在调试包里有的那一段：点开后整页让给它，返回键回到这一页
    val debugSection = rememberDebugOnlyEditorSection()
    var debugPage by remember { mutableStateOf(false) }
    if (debugSection != null && debugPage) {
        debugSection.Page(onBack = { debugPage = false })
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.editor_settings), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection(stringResource(R.string.editor_settings_group_typography)) {
                    EditorSliderRow(
                        name = stringResource(R.string.editor_settings_font_size),
                        value = settings.fontSize,
                        range = EditorSettings.MIN_FONT_SIZE..EditorSettings.MAX_FONT_SIZE,
                        steps = 13,
                        valueLabel = { "${it.roundToInt()}" },
                        divider = false,
                        onCommit = { v -> EditorSettingsStore.update(context) { it.copy(fontSize = v) } },
                    )
                    EditorSliderRow(
                        name = stringResource(R.string.editor_settings_line_spacing),
                        value = settings.lineSpacing,
                        range = EditorSettings.MIN_LINE_SPACING..EditorSettings.MAX_LINE_SPACING,
                        steps = 9,
                        valueLabel = { "×" + "%.1f".format(it) },
                        onCommit = { v -> EditorSettingsStore.update(context) { it.copy(lineSpacing = v) } },
                    )
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_wrap_words),
                        checked = settings.wrapWholeWords,
                        enabled = false,
                        onChange = {},
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_display)) {
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_line_numbers),
                        checked = settings.showLineNumbers,
                        enabled = true,
                        divider = false,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(showLineNumbers = v) } },
                    )
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_indent_guides),
                        checked = settings.indentGuides,
                        enabled = true,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(indentGuides = v) } },
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_tools)) {
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_symbol_bar),
                        checked = settings.symbolBar,
                        enabled = true,
                        divider = false,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(symbolBar = v) } },
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_syntax)) {
                    EditorLockedRow(
                        name = stringResource(R.string.editor_settings_grammar_files),
                        note = stringResource(R.string.editor_settings_grammar_locked),
                        divider = false,
                        // 2026-12-24 裁决：短期内不允许用户导入自己的语法规则，点了只提示一句
                        onClick = { Toast.makeText(context, R.string.editor_settings_grammar_locked, Toast.LENGTH_SHORT).show() },
                    )
                    debugSection?.Row(onClick = { debugPage = true })
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** 开关行：整行可点；置灰时开关与文字都不可用（看不出能点的行才不会被当成「点了没反应」）。 */
@Composable
private fun EditorSwitchRow(
    name: String,
    checked: Boolean,
    enabled: Boolean,
    divider: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier.clickable { onChange(!checked) } else Modifier)
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, fontSize = 15.sp, color = editorRowColor(enabled), modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = if (enabled) onChange else null,
                enabled = enabled,
                colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500),
            )
        }
    }
}

/**
 * 滑杆行（字体大小、行距）：名称 + 当前值在上，滑杆在下。
 *
 * 拖的时候只改本地的 [dragging]，**松手才落盘** —— 拖一下写十几次 prefs 没必要，
 * 落盘后修订号 +1，文件页那边才重读。
 */
@Composable
private fun EditorSliderRow(
    name: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: (Float) -> String,
    divider: Boolean = true,
    onCommit: (Float) -> Unit,
) {
    var dragging by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Column(Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontSize = 15.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
                Text(valueLabel(dragging), fontSize = 14.sp, color = Primer.TextSecondary)
            }
            Slider(
                value = dragging,
                onValueChange = { dragging = it },
                valueRange = range,
                steps = steps,
                onValueChangeFinished = { onCommit(dragging) },
                colors = SliderDefaults.colors(thumbColor = Primer.Blue500, activeTrackColor = Primer.Blue500),
            )
        }
    }
}

/** 带小锁的占位行（语法文件管理）：短期内不开放，点了只提示一句。 */
@Composable
private fun EditorLockedRow(
    name: String,
    note: String,
    divider: Boolean = true,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BranchbaseIcons.Filled.Lock,
                contentDescription = null,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(name, fontSize = 15.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
            Text(note, fontSize = 13.sp, color = Primer.TextTertiary)
        }
    }
}

/** 置灰的颜色：乘进颜色而不是挂 `Modifier.alpha`（同 `SettingsRow.kt` 的 `DisabledAlpha` 口径）。 */
@Composable
private fun editorRowColor(enabled: Boolean): Color =
    if (enabled) Primer.TextPrimary else Primer.TextPrimary.copy(alpha = 0.5f)
