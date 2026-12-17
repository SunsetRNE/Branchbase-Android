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
import com.branchbase.core.root.RootAccess
import com.branchbase.core.root.TMP_DIR
import com.branchbase.core.root.TmpJunk
import com.branchbase.core.root.parseTmpScan
import com.branchbase.core.root.tmpDeleteCommand
import com.branchbase.core.root.tmpScanCommand
import com.branchbase.downloader.DownloadPaths
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.update.SilentInstallRow
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.launch

/** 「清理 /data/local/tmp」那一行的进行态（反馈贴着操作发生，规范 §6.4）。 */
private enum class CleanState { IDLE, SCANNING, NOTHING, DONE, DENIED }

/** 确认框里最多列出几个文件名（再多就只报总数）。 */
private const val CLEAN_LIST_LIMIT = 8

/**
 * 设备特权（设置 → 设备特权）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 这一页放**授权**：root 与 adb 框架（Shizuku / Stellar）。
 *
 * ## root：三层状态，缺一不可
 *
 * - **总开关**（[RootAccess.enabled]）永远在：代表用户授权 App 整体使用 root，**不代表 root 实际可用**。
 *   没有 root 的设备上，整机只有这一个开关（红线）。
 * - **检测到 root 且总开关打开**，才出现 root 的选项：没授权时先给一条「授权」出路，
 *   以及「清理 /data/local/tmp」（扫描 → 确认框列出 → 删除）。
 * - **实际授权**只在用户点「授权」或操作某个选项时才跑 `su`；进页面与刷新只做被动检测（[RootAccess.refresh]）。
 *
 * ## adb 框架
 *
 * 静默安装那一行与「更新」页是**同一个开关**（[SilentInstallRow]）；自动更新关着时画成禁用行并给去更新页的出路。
 */
@Composable
fun PrivilegeSettingsScreen(
    onBack: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入设备特权页", "Compose") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled by RootAccess.enabled.collectAsState()
    val rootState by RootAccess.state.collectAsState()
    // 被动检测 + 读落盘标记；**不执行 su**（不主动申请）
    LaunchedEffect(Unit) { RootAccess.refresh(context) }

    var clean by remember { mutableStateOf(CleanState.IDLE) }
    var junk by remember { mutableStateOf(emptyList<TmpJunk>()) }
    var confirmClean by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.nav_settings_privilege), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection {
                    SwitchRow(
                        icon = BranchbaseIcons.Filled.Terminal,
                        name = stringResource(R.string.label_root),
                        checked = enabled,
                        // 胶囊报的是**授权状态**，不是开关：开关开着也可能「未检测到 / 未授权」
                        statusChip = {
                            StatusChip(
                                text = stringResource(
                                    when (rootState) {
                                        RootAccess.State.NOT_DETECTED -> R.string.state_root_not_detected
                                        RootAccess.State.DETECTED -> R.string.state_root_not_granted
                                        RootAccess.State.GRANTED -> R.string.state_root_granted
                                    },
                                ),
                                tone = when (rootState) {
                                    RootAccess.State.NOT_DETECTED -> StatusTone.MUTE
                                    RootAccess.State.DETECTED -> StatusTone.WARN
                                    RootAccess.State.GRANTED -> StatusTone.OK
                                },
                            )
                        },
                        onCheckedChange = { RootAccess.setEnabled(context, it) },
                        divider = false,
                    )

                    if (enabled && rootState != RootAccess.State.NOT_DETECTED) {
                        if (rootState == RootAccess.State.DETECTED) {
                            DisabledNavRow(
                                icon = BranchbaseIcons.Filled.Key,
                                name = stringResource(R.string.label_root_grant),
                                reason = stringResource(R.string.note_root_not_granted),
                                fixLabel = stringResource(R.string.action_grant),
                                onFix = { scope.launch { RootAccess.requestGrant(context) } },
                            )
                        }
                        // 危险行（删的是本地文件，规范 §7.1）：点一下只**扫描**，确认框里列出后再删
                        DangerRow(
                            icon = BranchbaseIcons.Filled.Delete,
                            name = stringResource(R.string.action_clean_tmp),
                            hint = when (clean) {
                                CleanState.IDLE -> stringResource(R.string.action_scan)
                                CleanState.SCANNING -> "…"
                                CleanState.NOTHING -> stringResource(R.string.state_tmp_nothing)
                                CleanState.DONE -> stringResource(R.string.state_storage_cleared)
                                CleanState.DENIED -> stringResource(R.string.state_root_not_granted)
                            },
                            onClick = {
                                scope.launch {
                                    clean = CleanState.SCANNING
                                    // 没授权就先申请（用户刚点了这一行，弹框是这次操作的直接结果）
                                    if (rootState != RootAccess.State.GRANTED && !RootAccess.requestGrant(context)) {
                                        clean = CleanState.DENIED
                                        return@launch
                                    }
                                    val result = RootAccess.exec(tmpScanCommand())
                                    if (!result.ok) {
                                        // 多半是授权被吊销：回到「未授权」，让「授权」那一行出现
                                        RootAccess.markRevoked(context)
                                        clean = CleanState.DENIED
                                        return@launch
                                    }
                                    junk = parseTmpScan(result.output)
                                    if (junk.isEmpty()) clean = CleanState.NOTHING else confirmClean = true
                                }
                            },
                        )
                    }
                }

                SettingsSection(stringResource(R.string.label_adb_framework)) {
                    SilentInstallRow(onOpenUpdate = onOpenUpdate, divider = false)
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // 二次确认（§7.2 / §7.3）：标题 = 动词 + 对象名；正文写清会发生什么 / 影响范围 / 能否撤销，并把要删的文件列出来
    if (confirmClean) {
        val names = junk.take(CLEAN_LIST_LIMIT).joinToString("\n") { it.path.removePrefix("$TMP_DIR/") }
        val listed = if (junk.size > CLEAN_LIST_LIMIT) "$names\n…" else names
        AlertDialog(
            onDismissRequest = { confirmClean = false; clean = CleanState.IDLE },
            title = {
                Text(
                    stringResource(R.string.confirm_clean_tmp_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.confirm_clean_tmp_body,
                        junk.size,
                        DownloadPaths.formatBytes(junk.sumOf { it.bytes }),
                    ) + "\n\n" + listed,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClean = false
                    scope.launch {
                        // 只删扫描列出来的那一批（不重新 find）
                        val result = RootAccess.exec(tmpDeleteCommand(junk.map { it.path }))
                        if (result.ok) {
                            clean = CleanState.DONE
                        } else {
                            RootAccess.markRevoked(context)
                            clean = CleanState.DENIED
                        }
                    }
                }) { Text(stringResource(R.string.action_clean), color = Primer.DangerText) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClean = false; clean = CleanState.IDLE }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
