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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.update.SilentInstallRow

/**
 * 设备特权（设置 → 设备特权）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 这一页放**授权**：adb 框架（Shizuku / Stellar）与 root。root 那一组在下一单落地；
 * 这一单先把「静默安装」搬过来 —— 它在「更新」页也有一份，两处画的是同一个开关
 * （[SilentInstallRow]，落盘键只有 `update_silent_install` 一个）。
 *
 * 自动更新关着时静默安装不生效：这里画成禁用行并给一条去更新页的出路，而不是假装开关还在。
 */
@Composable
fun PrivilegeSettingsScreen(
    onBack: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入设备特权页", "Compose") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.nav_settings_privilege), onBack)

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            SettingsSection {
                SilentInstallRow(onOpenUpdate = onOpenUpdate, divider = false)
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
