package com.branchbase.ui.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.UpdateSurface
import com.branchbase.core.update.changelogSection
import com.branchbase.core.update.feedText
import com.branchbase.core.update.formatPublishedAt
import com.branchbase.theme.Primer
import com.branchbase.ui.repository.MarkdownBody
import java.time.ZoneId

/**
 * 更新提示宿主（规格 `docs/specs/update-feed-design.md` §5.1）。
 *
 * 挂在**已进入的主界面**里（`LoggedInGate` 的 `GateRoute.Main`）—— 不打断登录与引导。
 * 进主界面时按间隔节流拉一次清单；有更新就弹。
 */
@Composable
fun UpdateHost() {
    val context = LocalContext.current
    val prompt by UpdateRuntime.dialog.collectAsState()
    LaunchedEffect(Unit) { UpdateRuntime.refreshIfDue(context) }
    val current = prompt ?: return
    UpdatePromptDialog(current)
}

@Composable
private fun UpdatePromptDialog(prompt: UpdateSurface.UpdatePrompt) {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val notes = prompt.release?.let { feedText(it.notesZh, it.notesEn, language) }.orEmpty()
    // 批次 4 起「立即更新」改为应用内下载 + 校验 + 安装（规格 §6）；在那之前先交给发布页。
    // 清单里没带这一场的发布页（`releases` 缺项）时退到安装包地址：按钮不能点了没反应。
    val target = prompt.release?.url ?: prompt.track.url
    val openPage = {
        openExternal(context, target)
        UpdateRuntime.closeDialog()
    }
    AlertDialog(
        // 强制更新没有「稍后」：点外面不关闭。
        onDismissRequest = { if (!prompt.forced) UpdateRuntime.dismiss(context, prompt.track.versionCode) },
        title = {
            Column {
                Text(
                    if (prompt.forced) {
                        stringResource(R.string.title_force_update)
                    } else {
                        stringResource(R.string.title_update_available, prompt.track.versionName)
                    },
                )
                Spacer(Modifier.height(6.dp))
                BuildMeta(prompt)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                MarkdownBody(source = changelogSection(notes), onLinkClick = { openExternal(context, it) })
            }
        },
        confirmButton = {
            TextButton(onClick = openPage) {
                Text(
                    stringResource(
                        if (prompt.forced) R.string.action_open_download_page else R.string.action_update_now,
                    ),
                )
            }
        },
        dismissButton = {
            if (!prompt.forced) {
                TextButton(onClick = { UpdateRuntime.dismiss(context, prompt.track.versionCode) }) {
                    Text(stringResource(R.string.action_update_later))
                }
            }
        },
    )
}

/**
 * 标题下面的小字：工程码「当前 → 新」与新版本的发布时间。
 *
 * 同一个版本号底下有好几个构建（每个提交一个工程码），只写版本号分不清新旧。
 */
@Composable
private fun BuildMeta(prompt: UpdateSurface.UpdatePrompt) {
    val publishedAt = prompt.release?.publishedAt
        ?.let { formatPublishedAt(it, ZoneId.systemDefault()) }
    MetaRow(
        label = stringResource(R.string.label_update_version_code),
        value = "${BuildConfig.VERSION_CODE} → ${prompt.track.versionCode}",
    )
    if (publishedAt != null) {
        MetaRow(label = stringResource(R.string.label_update_published_at), value = publishedAt)
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    val secondary = Primer.TextSecondary
    val primary = Primer.TextPrimary
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = secondary)) { append(label) }
            append("  ")
            withStyle(SpanStyle(color = primary)) { append(value) }
        },
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    )
}

/** 交给系统浏览器打开（清单里的外链不在应用内打开，规格 §3.4）。 */
internal fun openExternal(context: Context, url: String?) {
    if (url.isNullOrBlank() || !url.startsWith("https://")) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
