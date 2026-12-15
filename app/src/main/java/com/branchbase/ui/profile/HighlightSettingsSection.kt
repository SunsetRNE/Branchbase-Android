package com.branchbase.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.editor.EditorLanguage
import com.branchbase.ui.settings.HighlightCrashKind
import com.branchbase.ui.settings.HighlightCrashWatch
import com.branchbase.ui.settings.HighlightNotice
import com.branchbase.ui.settings.HighlightNoticeDialog
import com.branchbase.ui.settings.HighlightPrefs
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.ui.settings.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「Git 行为管理」页里的语法高亮一组：三枚开关 + 语种勾选列表（versionCode 603）。
 *
 * 三枚开关默认全开；23 个语种默认全勾。行型走设置树既有的 [SwitchRow] / [SettingsSection]。
 * 后台静默崩溃的提示在**进入本页时**弹（应用闪退的提示在开屏）。
 */
@Composable
fun HighlightSettingsSection() {
    val context = LocalContext.current
    HighlightPrefs.revision
    val enabled = remember(HighlightPrefs.revision) { HighlightPrefs.enabledLanguages(context) }

    SettingsSection(stringResource(R.string.settings_syntax_highlight)) {
        SwitchRow(
            name = stringResource(R.string.highlight_pre_cache),
            checked = HighlightPrefs.preCache(context),
            onCheckedChange = {
                HighlightPrefs.setPreCache(context, it)
                // 刚打开就预热一次（否则要等下次启动才生效）
                if (it) HighlightCrashWatch.warmAsync(context)
            },
            divider = false,
        )
        SwitchRow(
            name = stringResource(R.string.highlight_auto_close),
            checked = HighlightPrefs.autoCloseOnCrash(context),
            onCheckedChange = { HighlightPrefs.setAutoCloseOnCrash(context, it) },
        )
        SwitchRow(
            name = stringResource(R.string.highlight_crash_dialog),
            checked = HighlightPrefs.crashDialog(context),
            onCheckedChange = { HighlightPrefs.setCrashDialog(context, it) },
        )
        EditorLanguage.entries.forEach { language ->
            SwitchRow(
                name = language.label,
                checked = language in enabled,
                onCheckedChange = { HighlightPrefs.setLanguageEnabled(context, language, it) },
            )
        }
    }

    var notice by remember { mutableStateOf<HighlightNotice?>(null) }
    LaunchedEffect(Unit) {
        notice = withContext(Dispatchers.IO) { HighlightPrefs.takeNotice(context, HighlightCrashKind.SILENT) }
    }
    HighlightNoticeDialog(notice) { notice = null }
}
