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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.R
import com.branchbase.messages.model.NotifLayout
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.NotifLayoutRuntime
import com.branchbase.ui.notification.res
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.profile.commitMode
import com.branchbase.ui.theme.labelRes
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.ThemeRuntime

/**
 * 通用（设置 → 通用）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * 这一页只放**入口**：原先在设置主页上的默认行为、主题、语言、沉浸式翻译、Git 行为管理五行搬到这里，
 * 外加「通知显示模式」（原「通知」子页里的四档单选；系统通知权限那一行去了「设备与权限」）。
 * 每行仍是「点进去改」，不在这里就地展开 —— 通用是索引，不是设置项容器。
 *
 * 组合期读盘一律进 `remember`（与设置主页同一条规则，`SettingsSpecTest` 钉着）。
 */
@Composable
fun GeneralSettingsScreen(
    onBack: () -> Unit,
    onOpenDefaultBehavior: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenCommitMode: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入通用设置页", "Compose") }
    val context = LocalContext.current

    // 提交模式决定「Git 行为管理」那一行的值；进 remember：裸调会在每次重组都读一遍 prefs
    val mode = remember { commitMode(context) }
    val themeMode by ThemeRuntime.mode.collectAsState()

    // 语言行的取值。两条都是系统状态（LocaleConfig / LocaleManager），同上进 remember。
    // ⚠️ 取键必须是 uiLocale：语言切换后值列要跟着变，用无参 remember 会停在切换前的语言上。
    val uiLocale = LocalConfiguration.current.locales[0]
    val languageTag = remember(uiLocale) { currentAppLanguageTag(context) }
    val languageSupported = remember(uiLocale) { supportedAppLanguages(context) }

    // 显示模式读**单一真源**（`NotifLayoutRuntime`），不是本地 `remember { readNotifLayout() }`：
    // 消息页右下角的抽屉也写这一份，两处各持一份就会「设置不生效」。
    val layout by NotifLayoutRuntime.layout.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.label_general), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.History,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.settings_default_behavior),
                        onClick = onOpenDefaultBehavior,
                        divider = false,
                    )
                    // 主题与悬浮玻璃导航栏都是「外观」，收在主题页里（规范 §十七）：这里只留入口 + 当前值
                    NavRow(
                        icon = BranchbaseIcons.Filled.Palette,
                        tint = TintRole.DONE,
                        name = stringResource(R.string.label_theme),
                        // 值列与主题页的单选同源（`ThemeMode.labelRes`），切完语言这里跟着变
                        value = stringResource(themeMode.labelRes),
                        onClick = onOpenTheme,
                    )
                    NavRow(
                        icon = BranchbaseIcons.Filled.Language,
                        tint = TintRole.DONE,
                        name = stringResource(R.string.settings_language),
                        // 值列与语言页里的名称同源（都是母语自称），别一处写 English、一处写「英语」
                        value = languageRowValue(
                            languageTag,
                            languageSupported,
                            stringResource(R.string.language_follow_system),
                        ),
                        onClick = onOpenLanguage,
                    )
                    NavRow(
                        icon = BranchbaseIcons.Filled.AutoAwesome,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.translate_title),
                        onClick = onOpenTranslate,
                    )
                    NavRow(
                        icon = BranchbaseIcons.Filled.Commit,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.nav_commit_mode),
                        value = mode?.let { stringResource(it.labelRes) } ?: stringResource(R.string.state_not_set),
                        onClick = onOpenCommitMode,
                    )
                }

                // 通知显示模式：四档枚举，2–3 档才就地分段（规范 §5.2），四档走单选列表
                SettingsSection(stringResource(R.string.label_notification_display_mode)) {
                    NotifLayout.entries.forEachIndexed { i, l ->
                        ModeOptionRow(
                            label = stringResource(l.labelKey.res()),
                            desc = stringResource(l.descKey.res()),
                            selected = layout == l,
                            divider = i != 0,
                        ) {
                            NotifLayoutRuntime.set(context, l)
                        }
                    }
                }

                SettingsSection(stringResource(R.string.translate_notes_section)) {
                    SettingsProse(
                        stringResource(R.string.note_notification_settings_desc),
                        divider = false,
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
