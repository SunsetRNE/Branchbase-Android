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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.settings.SettingsDivider
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 编辑器设置页（versionCode 761）：文件页「更多」列表里的入口打开，返回键先关它。
 *
 * 四个分组按清单 §3.7：字体与排版 / 辅助显示 / 工具与手势 / 语法与补全。
 * 「语法文件管理」按 2026-12-24 的裁决只留一个带小锁的占位。
 *
 * 这一单只搭骨架：各行的控件都在、但都置灰（`enabled = false`），762–765 逐项接上。
 */
@Composable
internal fun EditorSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val revision = EditorSettingsStore.revision
    val settings = remember(revision) { EditorSettingsStore.load(context) }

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
                    EditorValueRow(
                        name = stringResource(R.string.editor_settings_font_size),
                        value = "${settings.fontSize.toInt()}",
                        enabled = false,
                        divider = false,
                    )
                    EditorValueRow(
                        name = stringResource(R.string.editor_settings_line_spacing),
                        value = "×" + "%.1f".format(settings.lineSpacing),
                        enabled = false,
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
                        enabled = false,
                        divider = false,
                        onChange = {},
                    )
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_indent_guides),
                        checked = settings.indentGuides,
                        enabled = false,
                        onChange = {},
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_tools)) {
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_symbol_bar),
                        checked = settings.symbolBar,
                        enabled = false,
                        divider = false,
                        onChange = {},
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_syntax)) {
                    EditorLockedRow(
                        name = stringResource(R.string.editor_settings_grammar_files),
                        note = stringResource(R.string.editor_settings_grammar_locked),
                        divider = false,
                    )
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

/** 数值行（字体大小、行距）：名称 + 当前值；接上滑杆之前先这样摆着。 */
@Composable
private fun EditorValueRow(
    name: String,
    value: String,
    enabled: Boolean,
    divider: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, fontSize = 15.sp, color = editorRowColor(enabled), modifier = Modifier.weight(1f))
            Text(value, fontSize = 14.sp, color = if (enabled) Primer.TextSecondary else editorRowColor(false))
        }
    }
}

/** 带小锁的占位行（语法文件管理）：短期内不开放。 */
@Composable
private fun EditorLockedRow(
    name: String,
    note: String,
    divider: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp),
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
