package com.branchbase.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.theme.Primer

/**
 * Git 代理（设置 → 网络 → Git 代理）—— 二级输入页。
 *
 * ## 为什么从主页搬过来（`docs/specs/settings-design.md` §5.5 / §6.4）
 *
 * 改前：代理是设置主页上的一行，点开弹 `AlertDialog` 收 URL；而写入结果
 * （`proxyFeedback`）渲染在**主页最底部**。对话框一关，用户看到的是页尾一行小字 ——
 * 既没和刚才的操作建立联系，也可能被滚出视野。这是规范里点名的反面教材。
 *
 * 改后：输入框进二级页，校验结果**紧贴输入框下方**；失败时给的不只是「失败」，
 * 而是「哪里不对」（缺协议头 / 缺端口）。
 *
 * 落盘：`RustBridge.setGitProxy` 立即生效，值走 `CredentialVault`（可能含代理密码），
 * 没有新增键、没有新增接口。
 */
@Composable
fun GitProxyScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入 Git 代理设置页", "Compose") }
    val context = LocalContext.current

    var draft by remember { mutableStateOf(gitProxy(context)) }
    var saved by remember { mutableStateOf(gitProxy(context)) }

    // 校验只在「用户动过输入框」后才显示错因 —— 刚进页面就报红是噪音
    val validation = validateGitProxy(draft)
    val showError = !validation.ok

    /** 落盘：Rust 侧生效 + 密文库（值可能含 `user:pass@`）。 */
    fun persist(value: String): Boolean {
        val v = value.trim()
        val ok = RustBridge.setGitProxy(context.cacheDir.absolutePath, v)
        if (ok) {
            setGitProxy(context, v)
            saved = v
            draft = v
        }
        return ok
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.nav_git_proxy), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {

                SettingsSection(stringResource(R.string.label_proxy_address)) {
                    SettingsField(
                        label = stringResource(R.string.label_git_proxy_sub),
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = stringResource(R.string.hint_proxy_example),
                        isError = showError,
                        feedback = {
                            // 反馈紧贴输入框：这是本页存在的全部理由。
                            // 文案按结论码取资源 —— 校验本身是纯函数，不认识界面语言。
                            SettingsFieldFeedback(proxyMessage(validation.check), validation.ok)
                        },
                        actions = {
                            TextButton(
                                onClick = { persist(draft) },
                                enabled = validation.ok && draft.trim() != saved,
                            ) { Text(stringResource(R.string.action_save), color = if (validation.ok) Primer.AccentText else Primer.TextTertiary) }
                            Spacer(Modifier.width(4.dp))
                            TextButton(
                                onClick = {
                                    draft = ""
                                    persist("")
                                },
                                enabled = saved.isNotEmpty(),
                            ) { Text(stringResource(R.string.action_clear_selection), color = Primer.TextTertiary) }
                        },
                    )
                }

                // 当前生效值：脱敏显示（规范 §6.5）—— 完整地址（可能含账号密码）不出现在列表里
                if (saved.isNotEmpty()) {
                    SettingsSection(stringResource(R.string.state_currently_active)) {
                        InfoRow(
                            icon = BranchbaseIcons.Filled.Check,
                            name = stringResource(R.string.label_proxy_address),
                            value = displayGitProxy(saved),
                            divider = false,
                        )
                    }
                }

                SettingsSection(stringResource(R.string.translate_notes_section)) {
                    SettingsProse(
                        stringResource(R.string.note_proxy_scope_detail),
                        divider = false,
                    )
                }
            }
        }
    }
}

/** [ProxyCheck] → 界面语言文案。与 [validateGitProxy] 的结论码一一对应（新增码必须同时加文案）。 */
@Composable
private fun proxyMessage(check: ProxyCheck): String = when (check) {
    ProxyCheck.EMPTY -> stringResource(R.string.git_proxy_hint_empty)
    ProxyCheck.BAD_SCHEME -> stringResource(R.string.git_proxy_hint_bad_scheme)
    ProxyCheck.MISSING_PORT -> stringResource(R.string.git_proxy_hint_missing_port)
    ProxyCheck.OK -> stringResource(R.string.git_proxy_hint_ok)
}
