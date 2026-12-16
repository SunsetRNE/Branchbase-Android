package com.branchbase.ui.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.core.update.UpdateAnnouncement
import com.branchbase.core.update.UpdateEvent
import com.branchbase.core.update.UpdateInstall
import com.branchbase.core.update.UpdateRuntime
import com.branchbase.core.update.UpdateSurface
import com.branchbase.core.update.changelogSection
import com.branchbase.core.update.feedText
import com.branchbase.core.update.formatPublishedAt
import com.branchbase.core.update.plainLinkLabels
import com.branchbase.core.update.visibleSurfaces
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.ui.repository.MarkdownBody
import com.branchbase.uikit.icons.BranchbaseIcons
import java.time.ZoneId

/**
 * 更新提示宿主（规格 `docs/specs/update-feed-design.md` §5.1 / §5.2）。
 *
 * 挂在 `LoggedInGate` 整层：阻断公告与强制更新在登录后的引导期间也出，普通更新弹窗要等进了主界面。
 * 公告条不在这里画 —— 它要把主界面顶下去，由门把它放在主界面之上（[AnnouncementBanner]）。
 */
@Composable
fun UpdateHost(
    mainActive: Boolean,
    openedAnnouncement: UpdateAnnouncement?,
    onCloseAnnouncement: () -> Unit,
) {
    val context = LocalContext.current
    val surfaces by UpdateRuntime.surfaces.collectAsState()
    val openedEvents by UpdateRuntime.openedEvents.collectAsState()
    LaunchedEffect(Unit) { UpdateRuntime.refreshIfDue(context) }
    LaunchedEffect(Unit) {
        UpdateInstall.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    // 同屏只出一个对话框：取顺序里的第一个。
    val dialog = visibleSurfaces(surfaces, mainActive)
        .firstOrNull { it is UpdateSurface.BlockingAnnouncement || it is UpdateSurface.UpdatePrompt }
    when (dialog) {
        is UpdateSurface.BlockingAnnouncement -> AnnouncementDialog(
            item = dialog.item,
            blocking = true,
            onHide = null,
            onClose = { UpdateRuntime.dismiss(dialog) },
        )

        is UpdateSurface.UpdatePrompt -> UpdatePromptDialog(dialog)

        else -> Unit
    }
    // 公告条上点开的那一条：详情里可以「不再显示」。
    if (openedAnnouncement != null && dialog == null) {
        AnnouncementDialog(
            item = openedAnnouncement,
            blocking = false,
            onHide = {
                UpdateRuntime.hideAnnouncement(context, openedAnnouncement.id)
                onCloseAnnouncement()
            },
            onClose = onCloseAnnouncement,
        )
    }
    // 重大事件详情（规格 §5.3）：前台检查到的直接弹，从通知点进来的也走这一条；一次弹队头一条。
    openedEvents.firstOrNull()?.let { event ->
        if (dialog == null && openedAnnouncement == null) {
            // 真的画出来了才记「已推过」：没画出来（进程被杀）的事件下次拉取还会再出。
            LaunchedEffect(event.id) { UpdateRuntime.markEventShown(context, event.id) }
            FeedTextDialog(
                title = feedText(event.titleZh, event.titleEn, currentLanguage()),
                body = feedText(event.bodyZh, event.bodyEn, currentLanguage()),
                blocking = false,
                onHide = null,
                onClose = { UpdateRuntime.closeEvent() },
                url = event.url,
                learnMoreInBody = false,
            )
        }
    }
}

/**
 * 非阻断公告的细条（规格 §5.2）：主界面顶部一行，点开看全文。
 *
 * 放在主界面**之上**（占位，把下面的内容顶下去），不盖住页面自己的顶栏。
 */
@Composable
fun AnnouncementBanner(
    item: UpdateAnnouncement,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(Primer.BackgroundSecondary)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                item.levelIcon,
                contentDescription = null,
                tint = item.levelRole.color(),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = feedText(item.titleZh, item.titleEn, currentLanguage()),
                modifier = Modifier.weight(1f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                BranchbaseIcons.Filled.ChevronRight,
                contentDescription = null,
                tint = Primer.TextTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        HorizontalDivider(color = Primer.Border, thickness = 1.dp)
    }
}

@Composable
private fun AnnouncementDialog(
    item: UpdateAnnouncement,
    blocking: Boolean,
    onHide: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val language = currentLanguage()
    FeedTextDialog(
        title = feedText(item.titleZh, item.titleEn, language),
        body = feedText(item.bodyZh, item.bodyEn, language),
        blocking = blocking,
        onHide = onHide,
        onClose = onClose,
        url = item.url,
        // 按钮位只放得下两个：非阻断公告的「了解更多」放进正文末尾。
        learnMoreInBody = !blocking,
    )
}

/** 公告与事件详情共用的对话框：标题 + Markdown 正文 + 「知道了」（规格 §5.2 / §5.3）。 */
@Composable
private fun FeedTextDialog(
    title: String,
    body: String,
    blocking: Boolean,
    onHide: (() -> Unit)?,
    onClose: () -> Unit,
    url: String?,
    learnMoreInBody: Boolean,
) {
    val context = LocalContext.current
    AlertDialog(
        // 阻断公告点外面不关闭。
        onDismissRequest = { if (!blocking) onClose() },
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                MarkdownBody(
                    source = plainLinkLabels(body),
                    onLinkClick = { openExternal(context, it) },
                )
                if (learnMoreInBody && url != null) {
                    TextButton(onClick = { openExternal(context, url) }) {
                        Text(stringResource(R.string.action_learn_more))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_got_it)) }
        },
        dismissButton = {
            when {
                onHide != null -> TextButton(onClick = onHide) {
                    Text(stringResource(R.string.action_hide_announcement))
                }

                url != null -> TextButton(onClick = { openExternal(context, url) }) {
                    Text(stringResource(R.string.action_learn_more))
                }
            }
        },
    )
}

@Composable
private fun UpdatePromptDialog(prompt: UpdateSurface.UpdatePrompt) {
    val context = LocalContext.current
    val language = currentLanguage()
    val notes = prompt.release?.let { feedText(it.notesZh, it.notesEn, language) }.orEmpty()
    val releasePage = prompt.release?.url
    // 强制更新必须留「去下载页」—— 验签不过或装不上的用户不能被卡死（规格 §5.1）。
    // 清单里没带这一场的发布页（`releases` 缺项）时退到安装包地址：按钮不能点了没反应。
    val downloadPage = releasePage ?: prompt.track.url
    val downloadTitle = stringResource(
        R.string.update_download_title,
        prompt.track.versionName,
        prompt.track.versionCode,
    )
    val startDownload = {
        // 应用内下载 + 校验 + 拉起系统安装器（规格 §6）。
        UpdateInstall.download(context, prompt.build.applicationId, prompt.track, downloadTitle)
        UpdateRuntime.dismiss(prompt)
    }
    AlertDialog(
        // 强制更新没有「稍后」：点外面不关闭。
        onDismissRequest = { if (!prompt.forced) UpdateRuntime.dismissVersion(context, prompt.track.versionCode) },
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
                // 按钮位只放得下两个：第三个动作放进正文末尾。
                if (releasePage != null) {
                    TextButton(onClick = { openExternal(context, releasePage) }) {
                        Text(stringResource(R.string.action_view_release_notes))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = startDownload) { Text(stringResource(R.string.action_update_now)) }
        },
        dismissButton = {
            if (prompt.forced) {
                TextButton(onClick = { openExternal(context, downloadPage) }) {
                    Text(stringResource(R.string.action_open_download_page))
                }
            } else {
                TextButton(onClick = { UpdateRuntime.dismissVersion(context, prompt.track.versionCode) }) {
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

/** 公告的语气（规格 §3.2：`level` 只影响语气）：`critical` 红、`maintenance` 橙、其余蓝。 */
private val UpdateAnnouncement.levelRole: TintRole
    get() = when (level) {
        "critical" -> TintRole.DANGER
        "maintenance" -> TintRole.WARNING
        else -> TintRole.ACCENT
    }

private val UpdateAnnouncement.levelIcon: ImageVector
    get() = when (level) {
        "critical", "maintenance" -> BranchbaseIcons.Filled.Warning
        else -> BranchbaseIcons.Filled.Info
    }

@Composable
private fun currentLanguage(): String = LocalConfiguration.current.locales[0].language

/** 交给系统浏览器打开（清单里的外链不在应用内打开，规格 §3.4）。 */
internal fun openExternal(context: Context, url: String?) {
    if (url.isNullOrBlank() || !url.startsWith("https://")) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
