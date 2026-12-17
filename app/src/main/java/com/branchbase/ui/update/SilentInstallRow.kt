package com.branchbase.ui.update

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.core.update.ShizukuInstaller
import com.branchbase.core.update.UpdateAuto
import com.branchbase.ui.settings.DisabledNavRow
import com.branchbase.ui.settings.SwitchRow
import com.branchbase.ui.settings.UpdateInstallRuntime
import com.branchbase.uikit.icons.BranchbaseIcons

/**
 * 静默安装一行（规格 `docs/specs/update-feed-design.md` §5.4 / §6.1）——「更新」与「设备特权」两页共用。
 *
 * 两页画的是**同一个开关**：读写都走 [UpdateInstallRuntime]，落盘键只有 `update_silent_install` 一个。
 * 可用才是开关；没运行 / 没授权时给一条「去处理」的禁用行。状态跟着 Shizuku / Stellar 的 Binder
 * 生死与授权结果自己刷新，用户从管理器回来不用重进页面。
 *
 * 自动更新关着时这一行不生效（规格 §5.4：静默安装只挂在自动更新下面）：
 * - 「更新」页传 [onOpenUpdate] = null → 整行不出现（调用方本来就在 `auto != OFF` 的分支里）；
 * - 「设备特权」页传一个去更新页的回调 → 画成禁用行，原因写清楚、出路给「去设置」。
 */
@Composable
fun SilentInstallRow(
    onOpenUpdate: (() -> Unit)? = null,
    divider: Boolean = false,
) {
    val context = LocalContext.current
    val shizuku by ShizukuInstaller.state.collectAsState()
    val auto by UpdateInstallRuntime.auto.collectAsState()
    val silent by UpdateInstallRuntime.silent.collectAsState()
    val name = stringResource(R.string.label_update_silent_install)
    when {
        auto == UpdateAuto.OFF -> {
            if (onOpenUpdate != null) {
                DisabledNavRow(
                    icon = BranchbaseIcons.Filled.Terminal,
                    name = name,
                    reason = stringResource(R.string.note_silent_install_auto_off),
                    onFix = onOpenUpdate,
                    divider = divider,
                )
            }
        }

        shizuku == ShizukuInstaller.State.READY -> SwitchRow(
            icon = BranchbaseIcons.Filled.Terminal,
            name = name,
            sub = stringResource(R.string.note_update_silent_install),
            checked = silent,
            onCheckedChange = { UpdateInstallRuntime.setSilent(context, it) },
            divider = divider,
        )

        shizuku == ShizukuInstaller.State.NOT_GRANTED -> DisabledNavRow(
            icon = BranchbaseIcons.Filled.Terminal,
            name = name,
            reason = stringResource(R.string.note_silent_install_not_granted),
            onFix = { ShizukuInstaller.requestPermission() },
            fixLabel = stringResource(R.string.action_grant),
            divider = divider,
        )

        else -> DisabledNavRow(
            icon = BranchbaseIcons.Filled.Terminal,
            name = name,
            reason = stringResource(R.string.note_silent_install_not_running),
            onFix = { openShizukuManager(context) },
            fixLabel = stringResource(R.string.action_open_manager),
            divider = divider,
        )
    }
}

/** Shizuku / Stellar 管理器的包名（用户装的可能是其中任意一个）。 */
private val MANAGER_PACKAGES = listOf("roro.stellar.manager", "moe.shizuku.privileged.api")

/** 打开管理器；两个都装了就把选择交给系统（不替用户猜他在用哪一个）。 */
private fun openShizukuManager(context: Context) {
    val intents = MANAGER_PACKAGES.mapNotNull { context.packageManager.getLaunchIntentForPackage(it) }
    val intent = when {
        intents.isEmpty() -> {
            Toast.makeText(context, R.string.toast_manager_not_installed, Toast.LENGTH_SHORT).show()
            return
        }

        intents.size == 1 -> intents[0]

        else -> Intent.createChooser(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), null)
            .putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.toTypedArray())
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
