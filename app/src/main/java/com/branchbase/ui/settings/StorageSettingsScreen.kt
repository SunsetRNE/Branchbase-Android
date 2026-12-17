package com.branchbase.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.downloader.DownloadPaths
import com.branchbase.downloader.DownloaderRuntime
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.translate.TranslateRuntime
import com.branchbase.translate.TranslateSettings
import com.branchbase.translate.TranslateStats
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 存储页里会被清掉的东西（确认框与「已清除」反馈按它分）。 */
private enum class ClearTarget { TRANSLATE, CACHE, LOGS, DOWNLOADS }

/** 字节数的显示：第一次量完之前是省略号（占位，不是「0 B」—— 那会让人以为真的没有占用）。 */
private fun sizeText(bytes: Long, loading: Boolean): String =
    if (loading) "…" else DownloadPaths.formatBytes(bytes)

/**
 * 存储（设置 → 存储）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 一页回答「App 占了这台机器多少、都是谁占的、哪些能清」：
 * - 占用：顶部「已用空间」是 App 的全部私有占用；下面每一行带自己那一类的字节数；
 * - 可重建的（译文缓存、临时缓存）：点一下立即清，不问；
 * - 破坏性的（日志、下载包）：`DangerRow` → 二次确认（规范 §7.2 / §7.3）；
 * - 本地仓库与字体只显示占用，删除仍在各自页内（那里有更完整的确认与上下文）。
 *
 * 清理完成的反馈**贴着操作**（§6.4）：那一行右端的动词变成「已清除」，字节数随后刷新。
 */
@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    onOpenLocalRepo: () -> Unit,
    onOpenLanguage: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入存储设置页", "Compose") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val usage by StorageUsage.state.collectAsState()
    // 译文缓存两行从翻译页搬来：设置树里只有这一处（翻译侧栏另有一枚快捷开关，读写同一份 `persist`）
    val translator = remember { TranslateRuntime.translator }
    var config by remember { mutableStateOf(TranslateSettings.read(context)) }
    var stats by remember { mutableStateOf(TranslateStats(0, 0, false, false, false)) }
    // 有下载在跑时不画「下载包」那一行：删掉 `.part` 等于白下（判定式出现，不是置灰）
    val downloads by DownloaderRuntime.tasks.collectAsState()
    val downloadsBusy = downloads.any { it.isActive }

    var cleared by remember { mutableStateOf(emptySet<ClearTarget>()) }
    var confirm by remember { mutableStateOf<ClearTarget?>(null) }

    LaunchedEffect(Unit) {
        stats = translator.stats()
        StorageUsage.refresh(context)
    }

    // 「已清除」只在清理完成后的这一程里显示；字节数随后由 StorageUsage 刷新
    val clearedText = stringResource(R.string.state_storage_cleared)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.label_storage), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                // ── 占用 ──
                SettingsSection {
                    InfoRow(
                        icon = BranchbaseIcons.Filled.DataObject,
                        name = stringResource(R.string.label_storage_used),
                        value = sizeText(usage.totalBytes, usage.loading),
                        divider = false,
                    )
                }

                // ── 数据：只显示占用，删除在各自页内 ──
                SettingsSection {
                    // 有本地仓库才渲染（判定式出现，2026-11-27 决策三）：没有仓库时这一行带不出任何东西
                    if (usage.repoCount > 0) {
                        NavRow(
                            icon = BranchbaseIcons.Filled.Folder,
                            tint = TintRole.DONE,
                            name = stringResource(R.string.nav_local_repo),
                            value = stringResource(
                                R.string.value_count_size,
                                stringResource(R.string.label_repo_count, usage.repoCount.toString()),
                                sizeText(usage.reposBytes, usage.loading),
                            ),
                            onClick = onOpenLocalRepo,
                            divider = false,
                        )
                    }
                    NavRow(
                        icon = BranchbaseIcons.Filled.Book,
                        name = stringResource(R.string.font_section),
                        value = sizeText(usage.fontsBytes, usage.loading),
                        onClick = onOpenLanguage,
                        divider = usage.repoCount > 0,
                    )
                }

                // ── 缓存：可重建，立即清 ──
                SettingsSection {
                    SwitchRow(
                        icon = BranchbaseIcons.Filled.Archive,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.translate_cache_disk_toggle),
                        // 关闭的副作用（不读盘、但也不清已存内容）是必须留在表面的那半句（§6.2）
                        sub = stringResource(R.string.translate_cache_disk_toggle_desc),
                        checked = config.persist,
                        onCheckedChange = {
                            config = config.copy(persist = it)
                            TranslateSettings.setPersist(context, it)
                        },
                        divider = false,
                    )
                    ActionRow(
                        icon = BranchbaseIcons.Filled.Delete,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.translate_cache_clear),
                        sub = stringResource(R.string.translate_cache_stats, stats.memoryCount, stats.diskCount),
                        hint = if (ClearTarget.TRANSLATE in cleared) {
                            stringResource(R.string.translate_cache_cleared)
                        } else {
                            stringResource(R.string.action_clear)
                        },
                        onClick = {
                            scope.launch {
                                translator.clearCache()
                                stats = translator.stats()
                                cleared = cleared + ClearTarget.TRANSLATE
                                StorageUsage.refresh(context)
                            }
                        },
                    )
                    ActionRow(
                        icon = BranchbaseIcons.Filled.Clear,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.label_storage_cache),
                        sub = sizeText(usage.cacheBytes, usage.loading),
                        hint = if (ClearTarget.CACHE in cleared) clearedText else stringResource(R.string.action_clear),
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { StorageCleaner.clearTempCache(context) }
                                cleared = cleared + ClearTarget.CACHE
                                StorageUsage.refresh(context)
                            }
                        },
                    )
                }

                // ── 破坏性：过二次确认（§7.2 / §7.3）──
                SettingsSection(stringResource(R.string.label_danger_zone)) {
                    DangerRow(
                        icon = BranchbaseIcons.Filled.Delete,
                        name = stringResource(R.string.nav_logs),
                        sub = sizeText(usage.logsBytes, usage.loading),
                        hint = if (ClearTarget.LOGS in cleared) clearedText else stringResource(R.string.action_clear),
                        onClick = { confirm = ClearTarget.LOGS },
                        divider = false,
                    )
                    if (!downloadsBusy) {
                        DangerRow(
                            icon = BranchbaseIcons.Filled.Download,
                            name = stringResource(R.string.label_storage_downloads),
                            sub = sizeText(usage.downloadsBytes, usage.loading),
                            hint = if (ClearTarget.DOWNLOADS in cleared) clearedText else stringResource(R.string.action_delete),
                            onClick = { confirm = ClearTarget.DOWNLOADS },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // 二次确认：标题 = 动词 + 对象名（§4.6）；正文三条 = 会发生什么 / 影响范围 / 能否撤销（§7.3）；
    // 确认按钮写动词（§7.2）。危险行只打开这个框，不直接执行。
    confirm?.let { target ->
        val logs = target == ClearTarget.LOGS
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(
                    stringResource(if (logs) R.string.confirm_clear_logs_title else R.string.confirm_clear_downloads_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(if (logs) R.string.confirm_clear_logs_body else R.string.confirm_clear_downloads_body),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (logs) StorageCleaner.clearLogs() else StorageCleaner.clearDownloads(context)
                        }
                        cleared = cleared + target
                        StorageUsage.refresh(context)
                    }
                }) {
                    Text(
                        stringResource(if (logs) R.string.action_clear else R.string.action_delete),
                        color = Primer.DangerText,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
