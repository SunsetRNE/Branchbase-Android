package com.branchbase.ui.settings

import android.content.Context
import com.branchbase.BuildConfig
import com.branchbase.core.fonts.UserFonts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 正文字体档位（设置 → 语言 → 字体）。
 *
 * 三档：系统默认 / 内置霞鹜文楷屏幕阅读版 / **用户导入**（按内容哈希 id 引用）。
 *
 * ## 为什么是 sealed 而不是继续用枚举
 *
 * 内置只有两档，枚举够用；导入项是「数量不定、每项带 id」的集合，塞进枚举就变成
 * `IMPORTED_0` / `IMPORTED_1` 这种顺序耦合的东西（顺序一变就串档，正是规范 §8.2 禁止的）。
 * sealed 让「系统 / 内置 / 导入」三态在类型上互斥，调用方 `when` 必须写全。
 *
 * ## 落盘格式（`font_choice`，向后兼容旧值）
 *
 * | 值 | 含义 |
 * |---|---|
 * | `SYSTEM` | 系统默认 |
 * | `WENKAI` | 内置霞鹜文楷 |
 * | `IMPORTED:<id>` | 导入字体，`id` 是 sha256 前 12 位 |
 *
 * 旧版本只写过前两个值，原样可解析；构建期默认（`-PdefaultFont=wenkai`）也走同一个解析口，
 * 只是短名不同（`system` / `wenkai`，见 [fromBuildId]）。
 */
sealed interface FontPick {

    data object System : FontPick

    data object Wenkai : FontPick

    data class Imported(val id: String) : FontPick

    /** 落盘/日志用的稳定串（也是正文 WebView 重载指纹的一部分）。 */
    fun storeName(): String = when (this) {
        System -> "SYSTEM"
        Wenkai -> "WENKAI"
        is Imported -> "$IMPORTED_PREFIX$id"
    }

    companion object {
        const val IMPORTED_PREFIX: String = "IMPORTED:"

        /** 导入项 id 的形状：只认小写十六进制 12 位（与 `UserFonts` 的哈希规则一致）。 */
        private val ID_PATTERN = Regex("^[a-f0-9]{12}$")

        /**
         * 容错解析：缺键 / 脏值 / id 形状不对一律回落 [fallback]（调用方给构建期默认），
         * 绝不抛异常（设置规范 §8.2）。
         */
        fun parse(raw: String?, fallback: FontPick): FontPick {
            val value = raw?.trim().orEmpty()
            return when {
                value == "WENKAI" -> Wenkai
                value == "SYSTEM" -> System
                value.startsWith(IMPORTED_PREFIX) -> {
                    val id = value.removePrefix(IMPORTED_PREFIX).trim()
                    if (ID_PATTERN.matches(id)) Imported(id) else fallback
                }
                else -> fallback
            }
        }

        /** 构建期默认（Gradle 短名 `system` / `wenkai`）；认不出来回落系统字体。 */
        fun fromBuildId(raw: String?): FontPick = when (raw?.trim()?.lowercase()) {
            "wenkai" -> Wenkai
            else -> System
        }
    }
}

/** 本 APK 的构建期默认字体（`-PdefaultFont=wenkai` 的验证包默认就是文楷）。 */
fun buildDefaultFont(): FontPick = FontPick.fromBuildId(BuildConfig.DEFAULT_FONT)

/**
 * 读取**当前生效**的字体档位。
 *
 * - 缺键 = 构建期默认；
 * - 存了导入项但文件没了（清数据 / 手动删过）= 回落默认（见 [FontRuntime.init] 会顺手清掉死引用）。
 */
fun fontPick(context: Context): FontPick {
    val stored = SettingsKeys.prefs(context).getString(SettingsKeys.FONT_CHOICE, null)
    return resolveFontPick(context, FontPick.parse(stored, buildDefaultFont()))
}

private fun resolveFontPick(context: Context, pick: FontPick): FontPick =
    if (pick is FontPick.Imported && UserFonts.file(context, pick.id) == null) buildDefaultFont() else pick

/** 写入字体档位（调用方紧接着要同步 [FontRuntime]）。 */
fun setFontPick(context: Context, pick: FontPick) {
    SettingsKeys.prefs(context).edit().putString(SettingsKeys.FONT_CHOICE, pick.storeName()).apply()
}

/**
 * 字体档位的运行时状态（与 `ThemeRuntime` 同构）。
 *
 * 渲染在两处订阅它：`BranchbaseTheme` 的 `Typography`（原生）与 `ReadmeWebView` 的
 * `@font-face`（正文）。`init` 必须在 `setContent` **之前**调用，否则首帧会先按默认字体
 * 画一遍再切过去 —— 一次可见的整屏字体闪变。
 */
object FontRuntime {

    private val _pick = MutableStateFlow<FontPick>(FontPick.System)
    val pick: StateFlow<FontPick> = _pick.asStateFlow()

    /** 启动时同步一次；若存的是已被删除的导入项，顺手清掉死引用。 */
    fun init(context: Context) {
        val stored = SettingsKeys.prefs(context).getString(SettingsKeys.FONT_CHOICE, null)
        val parsed = FontPick.parse(stored, buildDefaultFont())
        val resolved = resolveFontPick(context, parsed)
        if (stored != null && parsed != resolved) setFontPick(context, resolved)
        _pick.value = resolved
    }

    fun set(context: Context, pick: FontPick) {
        setFontPick(context, pick)
        _pick.value = pick
    }
}
