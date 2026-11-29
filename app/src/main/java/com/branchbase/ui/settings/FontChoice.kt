package com.branchbase.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import com.branchbase.BuildConfig
import com.branchbase.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 正文字体档位（设置 → 语言 → 字体）。
 *
 * ## 为什么是「档位」而不是「导入任意字体」
 *
 * 字体会**同时**作用于 Compose 原生树与正文 WebView（后者要经 `@font-face` 走一遍
 * `shouldInterceptRequest` 才拿到字节）。任意导入意味着：字体文件校验（TTF/OTF/WOFF 容器 +
 * 是否可被 `Typeface` 解析）、损坏文件的回退、图标私用区字体被误选成正文的兜底 —— 这些
 * 都属于「用户装了个坏字体，App 变成方块」的一类事故。第一刀只做**一个打包进 APK 的档位**：
 * 选项有限、字节可信、失败面为零。
 *
 * ## 为什么落盘存 `name`
 *
 * 规范 `settings-design.md` §8.2：枚举落盘用 `name`，**不存 `ordinal`** —— 档位顺序一变就串档。
 * 主题的 `storageKey`（小写短名）是历史约定，不要照抄到这里。
 *
 * ## 为什么默认是系统字体
 *
 * 换字体会改变整屏的阅读观感，属于「用户明确要了才发生」的事 —— 与主题默认「跟随系统」
 * 同一条道理。`SYSTEM` 档同时也是**兜底**：字体资产缺失 / 解析失败时，读取方回落这一档，
 * 而不是把整棵树重建成默认字体再崩一次。
 */
enum class FontChoice(@StringRes val labelRes: Int) {
    /** 系统默认字体（与加字体之前逐像素一致）。 */
    SYSTEM(R.string.font_system),

    /** 霞鹜文楷屏幕阅读版（`assets/fonts/LXGWWenKaiScreen.ttf`，SIL OFL 1.1）。 */
    WENKAI(R.string.font_wenkai),
    ;

    companion object {
        val default: FontChoice = SYSTEM

        /** 容错解析：缺键 / 老值 / 手改的值一律回落默认，绝不抛异常（§8.2）。 */
        fun fromName(raw: String?): FontChoice =
            entries.firstOrNull { it.name == raw?.trim() } ?: default

        /**
         * 构建期默认字体的解析（`-PdefaultFont=system|wenkai` → `BuildConfig.DEFAULT_FONT`）。
         *
         * 与 [fromName] 分开：那边读的是**用户存过的枚举名**（`SYSTEM` / `WENKAI`），
         * 这里读的是**Gradle 参数的短名**（`system` / `wenkai`，全小写）。
         * 混用会让「改构建参数」与「改落盘格式」互相牵连。认不出来一律回落 [SYSTEM]。
         */
        fun fromBuildId(raw: String?): FontChoice = when (raw?.trim()?.lowercase()) {
            "wenkai" -> WENKAI
            else -> SYSTEM
        }
    }
}

/**
 * 本 APK 的**构建期默认字体**（`-PdefaultFont=wenkai` 编出来的验证包就是文楷）。
 *
 * 只决定「用户从没选过」时的初值：设置页一写 `font_choice`，构建默认就再也不影响他。
 */
fun buildDefaultFont(): FontChoice = FontChoice.fromBuildId(BuildConfig.DEFAULT_FONT)

/**
 * 读取**当前生效**的字体档位。
 *
 * 缺键 = 构建期默认（[buildDefaultFont]；普通构建就是系统字体，`-PdefaultFont=wenkai`
 * 的验证包则是文楷）；有键 = 以用户的选择为准，构建参数不再影响。
 */
fun fontChoice(context: Context): FontChoice {
    val raw = SettingsKeys.prefs(context).getString(SettingsKeys.FONT_CHOICE, null)
        ?: return buildDefaultFont()
    return FontChoice.fromName(raw)
}

/** 写入字体档位（调用方紧接着要同步 [FontRuntime]，否则本进程内的界面不会跟着变）。 */
fun setFontChoice(context: Context, choice: FontChoice) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.FONT_CHOICE, choice.name).apply()
}

/**
 * 字体档位的运行时状态。
 *
 * 为什么要有这一层（与 [com.branchbase.ui.theme.ThemeRuntime] 同构）：
 * 开关在设置 → 语言页，而**真正的渲染**在两处 —— `BranchbaseTheme` 的 `Typography`（原生）
 * 与 `ReadmeWebView` 的 `@font-face`（正文）。靠参数往下传的话，中间三层页面都得跟着加参数；
 * 用一个进程内 StateFlow 收口后，根主题与正文页各自订阅即可。
 *
 * `init` 必须在 `setContent` **之前**调用（`MainActivity`）：否则首帧会先按默认字体渲染一遍，
 * 再切到已存档位 —— 一次可见的整屏字体闪变。
 */
object FontRuntime {

    private val _choice = MutableStateFlow(FontChoice.default)
    val choice: StateFlow<FontChoice> = _choice.asStateFlow()

    /** 启动时同步一次持久化档位（由 `MainActivity` 调用）。 */
    fun init(context: Context) {
        _choice.value = fontChoice(context)
    }

    /** 设置页切换：先落盘、再更新状态（顺序反了的话，读回退值会与界面不一致）。 */
    fun set(context: Context, choice: FontChoice) {
        setFontChoice(context, choice)
        _choice.value = choice
    }
}
