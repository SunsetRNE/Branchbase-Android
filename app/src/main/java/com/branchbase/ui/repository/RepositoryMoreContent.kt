package com.branchbase.ui.repository

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.icons.CustomIcons

/**
 * 仓库页「更多」页：拉取请求 / PR 行为流程 / 提交 / 分支同步 / 设置 五个去处。
 *
 * 这几项原先住在底栏 ⋮ 手柄弹出的面板里（`MoreBubble.kt`），手柄变成第五个 Tab 之后搬进这一页。
 * 行的配色沿用面板（PR 紫 / 提交 蓝 / 分支同步 绿 / 设置 中性），容器换成与概览页入口行同一张卡面。
 *
 * 分支同步是**动作**不是页面（它盖成全屏页 `RepoRoute.BranchSync`），也只有它按写权限门控：
 * `canPush = false`（别人的仓库）时不显示，而不是点进去再失败。
 *
 * 「PR 行为流程」（695）与「设置」（695 起）也都是全屏页：设置原先先打开一张两行的二级入口列表
 * （仓库设置 / 开 PR 一条龙），那一层已经砍掉 —— 设置直接进仓库设置页，PR 行为流程提上来单独成行。
 */
@Composable
fun RepositoryMoreContent(
    canPush: Boolean,
    onOpenPage: (RepoPage) -> Unit,
    onOpenBranchSync: () -> Unit,
    onOpenPrFlow: () -> Unit,
    onOpenSettings: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            MoreEntryRow(
                label = stringResource(RepoPage.PullRequests.labelRes),
                icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                role = TintRole.DONE,
                onClick = { onOpenPage(RepoPage.PullRequests) },
            )
        }
        item {
            MoreEntryRow(
                label = stringResource(R.string.nav_pr_flow),
                icon = CustomIcons.PrFlow,
                // 与「拉取请求」同色：这一行说的也是 PR，只是从「看 PR」换成「走一遍 PR 的流程」
                role = TintRole.DONE,
                onClick = onOpenPrFlow,
            )
        }
        item {
            MoreEntryRow(
                label = stringResource(RepoPage.Commits.labelRes),
                icon = BranchbaseIcons.Filled.History,
                role = TintRole.ACCENT,
                onClick = { onOpenPage(RepoPage.Commits) },
            )
        }
        if (canPush) {
            item {
                MoreEntryRow(
                    // 键名里的 bubble 是历史遗留（它原先在气泡面板里），文案本身在 10 份语言里都有译文
                    label = stringResource(R.string.bubble_branch_sync),
                    icon = BranchbaseIcons.Filled.Sync,
                    role = TintRole.SUCCESS,
                    onClick = onOpenBranchSync,
                )
            }
        }
        item {
            MoreEntryRow(
                label = stringResource(RepoPage.Settings.labelRes),
                icon = BranchbaseIcons.Filled.Settings,
                role = TintRole.NEUTRAL,
                onClick = onOpenSettings,
            )
        }
    }
}

/** 一行去处：整行可点，行尾一枚箭头说明「进去」。版式与概览页的文件列表入口行一致。 */
@Composable
private fun MoreEntryRow(
    label: String,
    icon: ImageVector,
    role: TintRole,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon, role)
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}
