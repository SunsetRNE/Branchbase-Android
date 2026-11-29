package com.branchbase.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.composeFamily

/**
 * 语言（设置 → 外观 → 语言）—— 二级单选页，**两组**：界面语言 + 正文字体。
 *
 * ## 界面语言这一组存在的条件
 *
 * 只有 [languagePickerAvailable] 为真时才有这一组：API 33+ 且清单里至少两种语言。
 * 条件不满足时**这一组不出卡片**（不是置灰）—— 规范 §3.2.1 对「仓库凭据」用的是同一条道理：
 * 禁用行必须给「怎么才能开」的出路，而这里的出路是换一台新系统的手机，设置页代办不了。
 *
 * ⚠️ 1.4.x 时代不满足条件时**整页不可达**（设置主页那一行也不出现）。加字体卡之后这条变了：
 * 字体与 LocaleManager 无关，任何系统版本都该能换，所以设置主页的「语言」行**始终出现**，
 * 进来后旧系统只看到字体卡。行名仍是「语言」—— 字体是**文字呈现**的一种，与语言同属
 * 「文本」这个对象，不另开一行去挤主页。
 *
 * ## 选项从哪来
 *
 * 不写死任何语言列表：清单来自 `android:localeConfig`（AGP 按 `values-*` 目录生成，
 * 见 `app/build.gradle.kts`），语言名称来自 `Locale.getDisplayName`。
 * 所以**加一种语言 = 加一个 `values-xx/` 目录**，这一页不用改一行代码。
 *
 * ## 为什么切换不重建 Activity
 *
 * `MainActivity` 声明了 `configChanges="locale|layoutDirection"`，框架把新 Configuration
 * 应用到 Activity 的 Resources，Compose 的 `LocalConfiguration` 跟着更新 ——
 * 整棵树在同一帧里用新语言重组。不会白闪，也不会丢掉导航记忆、各页取数状态、WebView 滚动位置。
 *
 * ## 字体为什么放在这一页
 *
 * 字体决定「字长什么样」，语言决定「写的是哪国字」，两者是同一件事的两个维度：
 * 用户想到「换字体」时，第一条线索就是这里。字体卡是**独立一张卡片**（不是塞进语言单选组）：
 * 语言是系统 API 的映射，字体是应用内资产，混在一组里会让「跟随系统」这一行的语义变模糊。
 * 卡内还有一条预览与来源行，是这张卡的「管理」信息（版本 / 许可 / 上游仓库）。
 */
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入语言设置页", "Compose") }
    val context = LocalContext.current

    // 当前**界面**语言：用来给每种语言算「用你现在看得懂的话怎么说」（见 languageOptionDesc）。
    // 它跟着配置走，所以切换语言后这个值会变，说明文案会跟着换成新语言 —— 这正是想要的。
    val uiLocale = LocalConfiguration.current.locales[0]

    // 清单与当前值只在进入页面时读一次：两者都是系统状态，本页不订阅任何变化源
    val supported = remember { supportedAppLanguages(context) }
    var selected by remember { mutableStateOf(currentAppLanguageTag(context)) }
    // 旧系统 / 单语言构建里这一组整组不出现（字体卡仍然在）
    val languageAvailable = remember(uiLocale) { languagePickerAvailable(context) }

    // 字体档位走运行时状态：切换后整棵树立刻重组（主题里的 Typography 订阅同一个 StateFlow）
    val fontChoice by FontRuntime.choice.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.settings_language), onBack)

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {

            // 语言组不写分组标签：页头是「语言」，组内容就是它的选项（规范 §3.2 禁止分组名与页头重复）。
            // 字体组**有**标签"字体"：页头是对象，组名是维度 —— 与主题页「主题 / 主题模式」同构。
            if (languageAvailable) {
                SettingsSection {
                    ModeOptionRow(
                        label = stringResource(R.string.language_follow_system),
                        // 说明给的是「系统现在是什么语言」这个**增量信息**，不是复述名称
                        desc = stringResource(
                            R.string.language_follow_system_desc,
                            systemLanguage(context).getDisplayName(uiLocale),
                        ),
                        selected = selected == LANGUAGE_FOLLOW_SYSTEM,
                        divider = supported.isNotEmpty(),
                        onClick = {
                            if (setAppLanguage(context, LANGUAGE_FOLLOW_SYSTEM)) {
                                selected = LANGUAGE_FOLLOW_SYSTEM
                            }
                        },
                    )

                    supported.forEachIndexed { index, locale ->
                        val tag = locale.toLanguageTag()
                        ModeOptionRow(
                            // 名称用该语言的**母语自称**（English / 中文）：界面已经是看不懂的语言时，
                            // 用户也得能认出自己那一行
                            label = languageOptionName(locale),
                            // 说明用当前界面语言的**他称**；两者相同时为 null（规范 §6.2 禁止复述名称）
                            desc = languageOptionDesc(locale, uiLocale),
                            selected = selected == tag,
                            divider = index != supported.lastIndex,
                            onClick = { if (setAppLanguage(context, tag)) selected = tag },
                        )
                    }
                }
            }

            // 字体卡：内置字体档位（系统默认 / 霞鹜文楷屏幕阅读版）。
            // 两个选项互斥、点击即生效，不需要「应用」按钮 —— 字体切换是纯渲染层的事。
            SettingsSection(stringResource(R.string.font_section)) {
                FontChoice.entries.forEachIndexed { index, entry ->
                    ModeOptionRow(
                        label = stringResource(entry.labelRes),
                        // 说明给增量信息（版本 / 作用范围 / 体积），不复述档位名（规范 §6.2）
                        desc = when (entry) {
                            FontChoice.SYSTEM -> stringResource(R.string.font_system_desc)
                            FontChoice.WENKAI -> stringResource(R.string.font_wenkai_desc)
                        },
                        selected = fontChoice == entry,
                        divider = index != 0,
                        onClick = { FontRuntime.set(context, entry) },
                    )
                }
                SettingsDivider()
                FontPreviewCard(fontChoice)
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * 字体卡的「管理」部分：预览 + 来源行。
 *
 * 预览**用当前档位的字体渲染**（`composeFamily`；SYSTEM 为 null = 跟随主题的默认家族），
 * 所以点选哪一档，这块立刻变成哪一档的字形 —— 比任何名称描述都直接。
 *
 * 预览句同时含中文与拉丁字母：文楷的 CJK 与西文是两套度量，只放中文看不出
 * 「混排会不会挤」；来源行给出**版本 / 许可 / 上游**，是这张卡「可管理」的证据
 * （用户能据此回上游核对版本，而不是只能相信 App 里的一行字）。
 */
@Composable
private fun FontPreviewCard(choice: FontChoice) {
    val context = LocalContext.current
    val family = choice.composeFamily(context)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.font_preview_caption),
            fontSize = 11.sp,
            color = Primer.TextTertiary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.font_preview_text),
            fontFamily = family,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            color = Primer.TextPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.font_source),
            fontSize = 11.sp,
            color = Primer.TextTertiary,
        )
    }
}
