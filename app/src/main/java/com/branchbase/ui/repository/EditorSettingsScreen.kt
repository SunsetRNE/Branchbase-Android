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
import androidx.compose.runtime.LaunchedEffect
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
import com.branchbase.editor.EditorLanguage
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.settings.HighlightCrashKind
import com.branchbase.ui.settings.HighlightCrashWatch
import com.branchbase.ui.settings.HighlightNotice
import com.branchbase.ui.settings.HighlightNoticeDialog
import com.branchbase.ui.settings.HighlightPrefs
import com.branchbase.ui.settings.SettingsDivider
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 编辑器设置页（versionCode 761）：文件页「更多」列表里的入口打开，返回键先关它。
 *
 * 四个分组按清单 §3.7：字体与排版 / 辅助显示 / 工具与手势 / 语法与补全。
 * 「语法文件管理」按 2026-12-24 的裁决只留一个带小锁的占位。
 *
 * 762 起字体大小、行距、显示行号接上，763 起缩进参考线接上，765 起快捷功能栏开关接上；
 * 「语法文件管理」按裁决只留带锁的占位。771 起调试包里多一行「高亮自检」（正式包没有）。
 * 782 起「语法与补全」里接回语法高亮的三枚开关与 24 语种勾选（[EditorHighlightSettingsRows]）。
 */
@Composable
internal fun EditorSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val revision = EditorSettingsStore.revision
    val settings = remember(revision) { EditorSettingsStore.load(context) }
    // 只在调试包里有的那一段：点开后整页让给它，返回键回到这一页
    val debugSection = rememberDebugOnlyEditorSection()
    var debugPage by remember { mutableStateOf(false) }
    // 「编辑工具菜单」页（836）：设置页里的入口进来，返回键先回这一页
    var toolMenuPage by remember { mutableStateOf(false) }
    if (toolMenuPage) {
        EditorToolMenuScreen(onBack = { toolMenuPage = false })
        return
    }
    // 「编辑快捷功能栏」页（837）：同上
    var symbolBarPage by remember { mutableStateOf(false) }
    if (symbolBarPage) {
        EditorSymbolBarScreen(onBack = { symbolBarPage = false })
        return
    }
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
                    // 空白符可视化（832）：「隐藏单个空格」依赖上一项，上一项关着时置灰
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_show_whitespace),
                        checked = settings.showWhitespace,
                        enabled = true,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(showWhitespace = v) } },
                    )
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_hide_single_spaces),
                        checked = settings.hideSingleSpaces,
                        enabled = settings.showWhitespace,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(hideSingleSpaces = v) } },
                    )
                    // 缩写标记（833）：ASCII 控制字符默认关，Unicode 特殊字符默认开；两项互不相干
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_show_ascii_controls),
                        checked = settings.showAsciiControls,
                        enabled = true,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(showAsciiControls = v) } },
                    )
                    EditorSwitchRow(
                        name = stringResource(R.string.editor_settings_show_unicode_specials),
                        checked = settings.showUnicodeSpecials,
                        enabled = true,
                        onChange = { v -> EditorSettingsStore.update(context) { it.copy(showUnicodeSpecials = v) } },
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
                    EditorLinkRow(
                        name = stringResource(R.string.editor_settings_symbol_bar_edit),
                        enabled = settings.symbolBar,
                        onClick = { symbolBarPage = true },
                    )
                    EditorLinkRow(
                        name = stringResource(R.string.editor_settings_tool_menu),
                        onClick = { toolMenuPage = true },
                    )
                }

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.editor_settings_group_syntax)) {
                    EditorHighlightSettingsRows()
                    EditorLockedRow(
                        name = stringResource(R.string.editor_settings_grammar_files),
                        note = stringResource(R.string.editor_settings_grammar_locked),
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

/**
 * 语法高亮的三枚开关 + 24 语种勾选（versionCode 782；603 时在「Git 行为管理」页，728 换内核时删掉）。
 *
 * 三枚开关默认全开；24 个语种默认全勾。每个语种的开关只管自己这门（799）：关掉 CSS 只是 `.css` 不高亮，
 * 不牵连 HTML / PHP / Ruby / Markdown。后台静默出错的提示在**进入本页时**弹（应用闪退的提示在开屏）。
 */
@Composable
private fun EditorHighlightSettingsRows() {
    val context = LocalContext.current
    val revision = HighlightPrefs.revision
    val enabled = remember(revision) { HighlightPrefs.enabledLanguages(context) }
    EditorSwitchRow(
        name = stringResource(R.string.highlight_pre_cache),
        checked = HighlightPrefs.preCache(context),
        enabled = true,
        divider = false,
        onChange = { on ->
            HighlightPrefs.setPreCache(context, on)
            // 刚打开就预热一次（否则要等下次启动才生效）
            if (on) HighlightCrashWatch.warmAsync(context)
        },
    )
    EditorSwitchRow(
        name = stringResource(R.string.highlight_auto_close),
        checked = HighlightPrefs.autoCloseOnCrash(context),
        enabled = true,
        onChange = { on -> HighlightPrefs.setAutoCloseOnCrash(context, on) },
    )
    EditorSwitchRow(
        name = stringResource(R.string.highlight_crash_dialog),
        checked = HighlightPrefs.crashDialog(context),
        enabled = true,
        onChange = { on -> HighlightPrefs.setCrashDialog(context, on) },
    )
    EditorLanguage.entries.forEach { language ->
        EditorSwitchRow(
            name = language.label,
            checked = language in enabled,
            enabled = true,
            onChange = { on -> HighlightPrefs.setLanguageEnabled(context, language, on) },
        )
    }
    var notice by remember { mutableStateOf<HighlightNotice?>(null) }
    LaunchedEffect(Unit) {
        notice = withContext(Dispatchers.IO) { HighlightPrefs.takeNotice(context, HighlightCrashKind.SILENT) }
    }
    HighlightNoticeDialog(notice) { notice = null }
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

/** 入口行（836）：名称 + 右箭头，点进去是子页；置灰时不可点。 */
@Composable
private fun EditorLinkRow(name: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SettingsDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, fontSize = 15.sp, color = editorRowColor(enabled), modifier = Modifier.weight(1f))
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Primer.IconSecondary,
                modifier = Modifier.size(20.dp),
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
