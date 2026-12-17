package com.branchbase.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.profile.commitMode
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 存储（设置 → 存储）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 「本地仓库」入口从设置主页搬到这里：仓库是磁盘上最大的东西，删除本地副本已经在本地仓库页里。
 * 判定式出现的口径**这一轮不动**（仍是「本地仓库」模式才渲染，2026-11-27 决策三）——
 * 占用统计与清理动作在下一单落地。
 */
@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    onOpenLocalRepo: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入存储设置页", "Compose") }
    val context = LocalContext.current
    // 提交模式读 prefs，进 remember（与设置主页同一条规则）
    val mode = remember { commitMode(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.label_storage), onBack)

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            // 非本地管理模式整行不渲染（不是置灰）；关掉本地管理、但仓库仍留在盘上的情况，
            // 出口在「Git 行为管理」页第三档右侧的「本地仓库」按钮。
            if (mode == CommitMode.LOCAL_REPO) {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Folder,
                        tint = TintRole.DONE,
                        name = stringResource(R.string.nav_local_repo),
                        onClick = onOpenLocalRepo,
                        divider = false,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
