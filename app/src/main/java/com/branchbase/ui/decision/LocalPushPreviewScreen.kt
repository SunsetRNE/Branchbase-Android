package com.branchbase.ui.decision

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.ui.theme.Primer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 推送预览页（2026-11-28 本地仓库改版）。
 *
 * 以前点「推送」直接发请求：用户看不到要推什么、和远端差多少、工作区还有哪些改动没提交。
 * 这一页只读事实（`gitStatus`），把「推哪些提交、推到哪、会不会被拒」摊开，再由用户按推送。
 *
 * 三种不可推的状态各有出口：
 * - 没有上游 → 「设置上游」（推之前必须知道往哪推）；
 * - 远端领先 → 「先更新」（非快进推送必然被拒）；
 * - 没有待推送提交 → 推送按钮禁用。
 */
@Composable
fun LocalPushPreviewScreen(
    repoName: String,
    repoDir: String,
    onBack: () -> Unit,
    onPush: () -> Unit,
    onUpdate: () -> Unit,
    onUpstream: () -> Unit,
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<GitStatus?>(null) }
    LaunchedEffect(repoDir) {
        status = withContext(Dispatchers.IO) {
            RustBridge.gitStatus(repoDir)?.let { parseGitStatus(it) }
        }
    }

    val branch = status?.branch?.takeIf { it.isNotBlank() } ?: "—"
    val ahead = status?.ahead ?: 0
    val behind = status?.behind ?: 0
    val hasUpstream = status?.hasUpstream == true
    val unpushed = status?.unpushed.orEmpty()
    val dirty = status?.dirty?.size ?: 0

    DecisionScreenShell(
        title = stringResource(R.string.label_push_preview_title, ahead),
        subtitle = "$repoName · $branch",
        onBack = onBack,
        content = {
            FactCard(stringResource(R.string.label_push_target)) {
                FactRow(stringResource(R.string.label_branch), branch, mono = true)
                FactRow(
                    stringResource(R.string.nav_upstream),
                    if (hasUpstream) "origin/$branch" else stringResource(R.string.state_not_set),
                    mono = hasUpstream,
                )
                FactRow(
                    stringResource(R.string.label_ahead_of_remote),
                    ahead.toString(),
                    rightColor = if (ahead > 0) Primer.Green500 else Primer.TextTertiary,
                )
                FactRow(
                    stringResource(R.string.label_behind_remote),
                    behind.toString(),
                    rightColor = if (behind > 0) Primer.Red500 else Primer.TextTertiary,
                )
            }

            FactCard(stringResource(R.string.label_commits_to_push) + "  " + ahead) {
                Column {
                    if (unpushed.isEmpty()) {
                        DecisionNote(stringResource(R.string.state_no_commits_to_push))
                    } else {
                        val shown = unpushed.take(6)
                        shown.forEach { c ->
                            FactRow("${c.sha.take(7)}  ${c.message}", mono = true)
                        }
                        val rest = ahead - shown.size
                        if (rest > 0) {
                            FactRow(stringResource(R.string.label_more_files, rest))
                        }
                    }
                }
            }

            FactCard(stringResource(R.string.label_worktree_changes) + "  " + dirty) {
                Column {
                    FactRow(
                        stringResource(R.string.label_worktree_changes),
                        dirty.toString(),
                        rightColor = if (dirty > 0) Primer.Orange500 else Primer.TextTertiary,
                    )
                    DecisionNote(stringResource(R.string.note_push_only_commits))
                }
            }

            if (!hasUpstream) DecisionNote(stringResource(R.string.note_push_no_upstream))
            if (behind > 0) DecisionNote(stringResource(R.string.note_push_behind))
        },
        bottom = {
            TextButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_cancel))
            }
            when {
                !hasUpstream -> Button(
                    onClick = onUpstream,
                    colors = ButtonDefaults.buttonColors(containerColor = Primer.Green500),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.nav_upstream), color = Color.White) }

                behind > 0 -> Button(
                    onClick = onUpdate,
                    colors = ButtonDefaults.buttonColors(containerColor = Primer.Blue500),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.action_update_first), color = Color.White) }

                else -> Button(
                    onClick = onPush,
                    enabled = ahead > 0 && status != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Primer.Green500),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.action_push), color = Color.White) }
            }
        },
    )
}
