package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.editor.SymbolBarLayout
import com.branchbase.editor.SymbolBarTab
import com.branchbase.editor.SymbolKey
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold

/** 正在改的键位：当前标签页里的摊平下标（新建时等于键数）。 */
private data class EditingKey(val index: Int)

/**
 * 「编辑快捷功能栏」页（versionCode 837；清单 §7.5）。
 *
 * 上半：标签页横排 —— 点选、重命名、删除、新建（换序是二期）。
 * 下半：当前页的 3 × 7 网格 —— 点一个键位改显示文本 / 插入内容 / 成对开关 / 删除；空位是「+」，点了新建。
 * 底部：「恢复默认」（二次确认）。
 *
 * 上限：标签页 1–6 个（最后一个不许删）、名字不超过 4 个字、每页不超过 21 个键。
 * 每次改动都整份落盘（[EditorSymbolBarStore]），文件页按修订号重读。
 */
@Composable
internal fun EditorSymbolBarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val revision = EditorSymbolBarStore.revision
    val layout = remember(revision) { EditorSymbolBarStore.load(context) }
    var active by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<EditingKey?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val activeIndex = active.coerceIn(0, layout.tabs.lastIndex)
    val tab = layout.tabs[activeIndex]

    fun saveTabs(tabs: List<SymbolBarTab>) = EditorSymbolBarStore.save(context, SymbolBarLayout(tabs))
    fun saveTab(index: Int, value: SymbolBarTab) = saveTabs(layout.tabs.toMutableList().apply { this[index] = value })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.editor_settings_symbol_bar_edit), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                // 上半：标签页横排 —— 点选；页数没到上限时末尾有「+」新建
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    layout.tabs.forEachIndexed { index, item ->
                        TabChip(item.name, selected = index == activeIndex) { active = index }
                    }
                    if (layout.tabs.size < SymbolBarLayout.MAX_TABS) {
                        TabChip("+", selected = false) {
                            active = layout.tabs.size
                            saveTabs(layout.tabs + SymbolBarTab(context.getString(R.string.editor_symbol_bar_new_tab), emptyList()))
                            renaming = true
                        }
                    }
                }
                // 当前页：名字 + 重命名 + 删除（最后一个页不许删）
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tab.name, fontSize = 15.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.editor_symbol_bar_rename)) }
                    TextButton(
                        onClick = {
                            saveTabs(layout.tabs.filterIndexed { index, _ -> index != activeIndex })
                            active = (activeIndex - 1).coerceAtLeast(0)
                        },
                        enabled = layout.tabs.size > 1,
                    ) { Text(stringResource(R.string.action_delete)) }
                }
                Spacer(Modifier.height(4.dp))
                // 下半：当前页的 3 × 7 网格 —— 键位点开改，空位（紧接在最后一个键后面）是「+」
                Text(
                    stringResource(R.string.editor_symbol_bar_keys),
                    fontSize = 13.sp,
                    color = Primer.TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    for (row in 0 until SymbolBarLayout.ROWS) {
                        Row(Modifier.fillMaxWidth()) {
                            for (column in 0 until SymbolBarLayout.COLUMNS) {
                                val index = row * SymbolBarLayout.COLUMNS + column
                                val key = tab.keys.getOrNull(index)
                                SymbolCell(
                                    label = key?.label ?: if (index == tab.keys.size) "+" else "",
                                    filled = key != null,
                                    onClick = { editing = EditingKey(index) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { confirmReset = true }) { Text(stringResource(R.string.editor_tool_menu_reset)) }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    editing?.let { target ->
        val existing = tab.keys.getOrNull(target.index)
        KeyEditDialog(
            initial = existing,
            onSave = { key ->
                val keys = if (target.index < tab.keys.size) {
                    tab.keys.toMutableList().apply { this[target.index] = key }
                } else {
                    tab.keys + key
                }
                saveTab(activeIndex, tab.copy(keys = keys))
                editing = null
            },
            onDelete = existing?.let {
                {
                    saveTab(activeIndex, tab.copy(keys = tab.keys.filterIndexed { index, _ -> index != target.index }))
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }
    if (renaming) {
        RenameTabDialog(
            initial = tab.name,
            onSave = { name ->
                saveTab(activeIndex, tab.copy(name = name))
                renaming = false
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text(stringResource(R.string.editor_symbol_bar_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        EditorSymbolBarStore.reset(context)
                        active = 0
                        confirmReset = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** 标签页横排里的一枚：当前页用强调色并带浅底。 */
@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 14.sp,
        color = if (selected) Primer.Blue500 else Primer.TextSecondary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Primer.Blue500.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** 网格里的一格：有键的画键面；空位是「+」；其余的不画也不可点。 */
@Composable
private fun SymbolCell(label: String, filled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .padding(2.dp)
            .height(48.dp)
            .clip(shape)
            .background(if (filled) Primer.BackgroundPrimary else Color.Transparent)
            .border(1.dp, Primer.IconSecondary.copy(alpha = if (filled) 0.4f else 0.25f), shape)
            .clickable(enabled = label.isNotEmpty(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 16.sp,
            color = if (filled) Primer.TextPrimary else Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** 改一个键位（或新建）：显示文本 + 插入内容 + 成对开关；已有的键位多一个删除。 */
@Composable
private fun KeyEditDialog(
    initial: SymbolKey?,
    onSave: (SymbolKey) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var insert by remember { mutableStateOf(initial?.insert ?: "") }
    var paired by remember { mutableStateOf(initial?.paired ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.editor_symbol_bar_key_new else R.string.editor_symbol_bar_key_edit)) },
        text = {
            Column {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.editor_symbol_bar_key_label)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = insert,
                    onValueChange = { insert = it },
                    label = { Text(stringResource(R.string.editor_symbol_bar_key_insert)) },
                    maxLines = 3,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.editor_symbol_bar_key_paired),
                        fontSize = 15.sp,
                        color = Primer.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = paired,
                        onCheckedChange = { paired = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500),
                    )
                }
                Text(stringResource(R.string.editor_symbol_bar_key_paired_hint), fontSize = 12.sp, color = Primer.TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(SymbolKey(label, insert, paired)) }, enabled = label.isNotEmpty() && insert.isNotEmpty()) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/** 给当前标签页改名：不超过 4 个字、不许空白。 */
@Composable
private fun RenameTabDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_symbol_bar_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(SymbolBarLayout.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.editor_symbol_bar_tab_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
