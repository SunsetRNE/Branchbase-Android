package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.settings.SettingsDivider
import com.branchbase.ui.settings.SettingsSection

/**
 * 「编辑工具菜单」页（versionCode 836；清单 §7.4）。
 *
 * 功能列表，每行：左图标 + 名称 + 右开关（开 = 出现在工具弹窗上）。条件项常驻显示（不随当前语法消失），
 * 名称后带「?」，点开是一句说明。底部「恢复默认」。拖拽排序是二期，这一页没有手柄。
 */
@Composable
internal fun EditorToolMenuScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val revision = EditorToolMenuStore.revision
    val onMenu = remember(revision) { EditorToolMenuStore.load(context) }
    var showHint by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.editor_settings_tool_menu), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection(stringResource(R.string.editor_settings_group_tools)) {
                    ToolMenuFunction.entries.forEachIndexed { index, function ->
                        ToolMenuRow(
                            function = function,
                            checked = onMenu[function] == true,
                            divider = index > 0,
                            onChange = { on -> EditorToolMenuStore.update(context) { it + (function to on) } },
                            onHint = { showHint = true },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { EditorToolMenuStore.reset(context) }) {
                        Text(stringResource(R.string.editor_tool_menu_reset))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (showHint) {
        AlertDialog(
            onDismissRequest = { showHint = false },
            text = { Text(stringResource(R.string.editor_tool_menu_condition_hint)) },
            confirmButton = {
                TextButton(onClick = { showHint = false }) { Text(stringResource(R.string.action_got_it)) }
            },
        )
    }
}

/** 一行功能：左图标 + 名称（条件项后面带「?」）+ 右开关；整行可点。 */
@Composable
private fun ToolMenuRow(
    function: ToolMenuFunction,
    checked: Boolean,
    divider: Boolean,
    onChange: (Boolean) -> Unit,
    onHint: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (divider) SettingsDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onChange(!checked) }
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(function.icon, contentDescription = null, tint = Primer.IconSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(function.labelRes), fontSize = 15.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
            if (function.conditional) {
                Text(
                    "?",
                    fontSize = 15.sp,
                    color = Primer.TextSecondary,
                    modifier = Modifier.clickable { onHint() }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500))
        }
    }
}
