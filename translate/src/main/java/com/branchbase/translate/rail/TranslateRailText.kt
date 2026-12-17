package com.branchbase.translate.rail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 侧栏段内容用到的**文案键**：只描述「哪一句话」，不带资源 ID（481）。
 *
 * ## 为什么模块不建 res
 *
 * 翻译族的字符串早就在 `:app` 的 `res` 里（设置页与侧栏读的是**同一份配置、同一句话**），
 * 模块再建一份 `res` 就会出现「同一句话两个资源」—— 改一边忘一边，英文界面立刻不一致。
 * 所以模块只出 key，壳侧一张**穷尽 `when`** 的映射表把它接到自己的 `R.string`
 * （漏一个 key 编译不过；与 `:feature-browse` 的 `BrowseTextKey` / `BrowseStrings` 同一模式）。
 *
 * ## 命名口径
 *
 * 枚举名 = 资源键去掉前缀后的**大写下划线**形态（`label_translate_this_page` →
 * [LABEL_TRANSLATE_THIS_PAGE]）；新增 key 时两边一起加，壳的映射表由穷尽 `when` 兜底。
 */
enum class TranslateRailText {
    // ── ① 握柄段的固定件 ──
    LABEL_TRANSLATE_THIS_PAGE,

    // ── ② 组件段（label 兼作组件页 paneTitle）──
    COMPONENT_DATA,
    COMPONENT_SETTINGS,
    COMPONENT_ACTIONS,
    COMPONENT_IMAGES,
    COMPONENT_CODE_GUARD,
    COMPONENT_SHARDS,

    // ── ③ 动作段 ──
    ACTION_RETRY,
    ACTION_CLEAR_PAGE,

    // ── 「操作」组件页 ──
    ACTION_TRANSLATE_VIEWPORT,
    ACTION_TRANSLATE_ALL,
    /** 目标语言弹窗的「取消」。 */
    ACTION_CANCEL,

    // ── 「设置」组件页 ──
    LABEL_DISPLAY_MODE,
    LABEL_ORIGINAL_PLUS_TRANSLATION,
    LABEL_TRANSLATION_ONLY,
    LABEL_STYLE_SECTION,
    LABEL_STYLE_CARD,
    LABEL_STYLE_UNDERLINE,
    LABEL_STYLE_PLAIN,
    LABEL_TARGET_LANGUAGE,
    LABEL_AUTO_TOGGLE,
    LABEL_CACHE_DISK_TOGGLE,
    LABEL_GUARD_TOGGLE,

    // ── 「数据」组件页（带参数）──
    LABEL_TRANSLATED_OF_TOTAL,
    LABEL_CHARS_PERCENT,
    LABEL_SERVICE,
    LABEL_TARGET_LANGUAGE_STYLE,
    STATE_IDLE,
    STATE_TRANSLATING,
    STATE_COMPLETED,
    STATE_KEY_INVALID,
    /** 端侧模型未就绪（B2；本地后端专属）。 */
    STATE_MODEL_MISSING,
    STATE_QUOTA_EXHAUSTED,
    STATE_PAUSED,
    STATE_TRANSLATION_FAILED,

    // ── 条件件组件页 ──
    LABEL_IMAGES_COUNT,
    LABEL_SHARDS_PENDING,

    // ── 收起态徽标 / 关掉翻译的提示 ──
    BADGE_TRANSLATION_FAILED,
    /** 关掉 ① 段的「本页翻译」：页内开关不落盘，只管这一次（663 / 666）。 */
    NOTE_PAGE_TRANSLATION_OFF,
    /** 关掉组件页的「沉浸式翻译总开关」：落盘，重开也不会恢复（667）。 */
    NOTE_TRANSLATION_MASTER_OFF,

    // ── 484：条目置灰的原因（宿主在场但功能不可用）──
    /** 本页翻译没开（组件与动作置灰时给的原因）。 */
    NOTE_TRANSLATION_OFF,
    /** 翻译开着但当前没有失败需要重试。 */
    NOTE_RETRY_NOT_NEEDED,
}

/**
 * 文案解析器：key → 壳自己的资源（壳必须在根组合里 provide [LocalTranslateRailStrings]）。
 *
 * 带参数的文案参数顺序与壳资源里的 `%1$s` / `%2$s` 对应 —— 语序由资源决定，模块不能自己拼
 * （英文语序会错）。
 */
interface TranslateRailStrings {

    @Composable
    fun text(key: TranslateRailText, vararg args: Any): String

    /**
     * 目标语言的显示名（与设置页的目标语言行同一份资源，按当前界面语言给名称）。
     *
     * 2026-12 起目标语言从两档变十档，侧栏不再写死「中文 / English」两枚分段，
     * 改由壳按语言码给名称（`translate_lang_*_label`）。
     */
    @Composable
    fun languageLabel(code: String): String
}

/**
 * 共享键的解析入口；壳必须在根组合里 provide。
 *
 * 默认值是 `error(...)` 而不是「返回 key 名」：漏 provide 时宁可当场崩，也不要静默显示成
 * `LABEL_TRANSLATE_THIS_PAGE` 这种英文 key —— 后者只在真机上肉眼能发现。
 */
val LocalTranslateRailStrings = staticCompositionLocalOf<TranslateRailStrings> {
    error("LocalTranslateRailStrings 没有被 provide：壳必须在根组合里提供 key → 自己 R.string 的映射")
}
