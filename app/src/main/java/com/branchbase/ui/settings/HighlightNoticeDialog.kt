package com.branchbase.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 语法高亮的崩溃提示弹窗（versionCode 603；782 按新内核接回）。
 *
 * 两种提示走同一个弹窗：[HighlightCrashKind.CRASH] 由 [HighlightCrashNoticeHost] 在开屏时弹；
 * [HighlightCrashKind.SILENT] 由编辑器设置页在进入时弹。同一类崩溃只弹一次。
 *
 * 弹窗只告知，不替用户改开关。
 */
@Composable
internal fun HighlightNoticeDialog(notice: HighlightNotice?, onDismiss: () -> Unit) {
    if (notice == null) return
    val autoClosed = HighlightPrefs.autoCloseOnCrash(LocalContext.current)
    val language = notice.language?.label
    val message = when {
        language == null && autoClosed -> stringResource(R.string.highlight_notice_precache_closed)
        language == null -> stringResource(R.string.highlight_notice_precache_kept)
        notice.kind == HighlightCrashKind.CRASH && autoClosed ->
            stringResource(R.string.highlight_notice_crash_closed, language)
        notice.kind == HighlightCrashKind.CRASH ->
            stringResource(R.string.highlight_notice_crash_kept, language)
        autoClosed -> stringResource(R.string.highlight_notice_silent_closed, language)
        else -> stringResource(R.string.highlight_notice_silent_kept, language)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.highlight_crash_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_got_it)) }
        },
    )
}

/** 开屏提示：上一程闪退归因到语法高亮时，下次启动首帧之后弹一次。 */
@Composable
internal fun HighlightCrashNoticeHost() {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<HighlightNotice?>(null) }
    LaunchedEffect(Unit) {
        notice = withContext(Dispatchers.IO) { HighlightPrefs.takeNotice(context, HighlightCrashKind.CRASH) }
    }
    HighlightNoticeDialog(notice) { notice = null }
}
