package com.branchbase.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageScaffold

/**
 * 应用帧率（设置 → 通用 → 应用帧率）—— 二级页，2026-12-19 用户裁决（规范 §二十九）。
 *
 * 四档单选：跟随系统 / 120 / 90 / 60。读写走单一真源 [AppFrameRateRuntime]，
 * 选完立刻落到窗口上（`MainActivity` 收着同一份状态）。
 *
 * 不写分组标签，也不给每一档写说明：档位名本身已经说清了（规范 §3.2 / §6.2）；
 * 只有屏幕不支持的那几档带一句原因，那一行点了不生效。
 */
@Composable
fun AppFrameRateScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入应用帧率设置页", "Compose") }
    val context = LocalContext.current
    val choice by AppFrameRateRuntime.choice.collectAsState()
    val supported = remember { supportedRefreshRates(context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.label_app_frame_rate), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection {
                    AppFrameRate.entries.forEachIndexed { i, option ->
                        val available = supportsRate(supported, option.hz)
                        ModeOptionRow(
                            label = stringResource(option.labelRes),
                            desc = if (available) null else stringResource(R.string.frame_rate_unsupported),
                            selected = choice == option,
                            // 分隔线画在**行的顶部**：首行不画（那是卡片上沿），其余行各画一条在自己头顶
                            divider = i != 0,
                        ) {
                            if (available) AppFrameRateRuntime.set(context, option)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
