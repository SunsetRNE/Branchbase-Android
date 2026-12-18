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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.messages.model.NotifLayout
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.NotifLayoutRuntime
import com.branchbase.ui.notification.res
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageScaffold

/**
 * 应用内消息流（设置 → 通用 → 应用内消息流）—— 二级页，2026-12-18 用户裁决（规范 §二十八）。
 *
 * 全称「应用内消息流列表管理与默认控制」；界面上用简称。
 *
 * ## 这一页管什么
 *
 * 四档单选决定消息列表怎么摆：平铺 / 按仓库分组 / 按主题合并 / 两级折叠。
 * 原先这四档就地在通用页上展开（当时叫「通知显示模式」），下面还挂着一段「说明」；
 * 现在抽成入口行 + 独立页，说明砍掉 —— 页头已经说清这一页管什么，每一档自己带着一句说明。
 *
 * 不写分组标签：页头是「应用内消息流」，组内容就是它的选项（规范 §3.2 禁止分组名与页头重复）。
 *
 * ## 读写走同一个真源
 *
 * [NotifLayoutRuntime] 是单一真源：消息页右下角的抽屉也写这一份，两处各持一份就会「设置不生效」。
 * 落盘键 `notif_layout`，未设置时默认平铺。
 */
@Composable
fun MessageStreamScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入应用内消息流设置页", "Compose") }
    val context = LocalContext.current
    val layout by NotifLayoutRuntime.layout.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.label_in_app_message_stream), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection {
                    NotifLayout.entries.forEachIndexed { i, l ->
                        ModeOptionRow(
                            label = stringResource(l.labelKey.res()),
                            desc = stringResource(l.descKey.res()),
                            selected = layout == l,
                            // 分隔线画在**行的顶部**：首行不画（那是卡片上沿），其余行各画一条在自己头顶
                            divider = i != 0,
                        ) {
                            NotifLayoutRuntime.set(context, l)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
