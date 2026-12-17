package com.branchbase.ui.translate

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.translate.TranslateLang
import com.branchbase.translate.rail.TranslateRailStrings
import com.branchbase.translate.rail.TranslateRailText

/**
 * `:translate` 侧栏文案 → `:app` 自己的资源（**穷尽 `when`**，漏一个 key 编译不过）。
 *
 * 翻译族的字符串只有这一份（在 `:app` 的 `res` 里）：设置页与侧栏读的是同一份配置、同一句话，
 * 模块再建一份 `res` 就会出现「同一句话两个资源」。所以模块只出 key（[TranslateRailText]），
 * 这里映射成 `R.string`（与 `:feature-browse` 的 `BrowseTextShell` 同一模式）。
 */
internal object AppTranslateRailStrings : TranslateRailStrings {

    @Composable
    override fun text(key: TranslateRailText, vararg args: Any): String = when (key) {
        TranslateRailText.LABEL_TRANSLATE_THIS_PAGE ->
            stringResource(R.string.label_translate_this_page)

        TranslateRailText.COMPONENT_DATA -> stringResource(R.string.rail_component_data)
        TranslateRailText.COMPONENT_SETTINGS -> stringResource(R.string.nav_settings)
        TranslateRailText.COMPONENT_ACTIONS -> stringResource(R.string.rail_component_actions)
        TranslateRailText.COMPONENT_IMAGES -> stringResource(R.string.rail_component_images)
        TranslateRailText.COMPONENT_CODE_GUARD -> stringResource(R.string.rail_component_code_guard)
        TranslateRailText.COMPONENT_SHARDS -> stringResource(R.string.rail_component_shards)

        TranslateRailText.ACTION_RETRY -> stringResource(R.string.action_retry)
        TranslateRailText.ACTION_CLEAR_PAGE -> stringResource(R.string.action_clear_page_translations)

        TranslateRailText.ACTION_TRANSLATE_VIEWPORT -> stringResource(R.string.action_translate_viewport)
        TranslateRailText.ACTION_TRANSLATE_ALL -> stringResource(R.string.action_translate_all)
        TranslateRailText.ACTION_CANCEL -> stringResource(R.string.action_cancel)

        TranslateRailText.LABEL_DISPLAY_MODE -> stringResource(R.string.translate_display_mode)
        TranslateRailText.LABEL_ORIGINAL_PLUS_TRANSLATION ->
            stringResource(R.string.label_original_plus_translation)
        TranslateRailText.LABEL_TRANSLATION_ONLY -> stringResource(R.string.label_translation_only)
        TranslateRailText.LABEL_STYLE_SECTION -> stringResource(R.string.translate_style_section)
        TranslateRailText.LABEL_STYLE_CARD -> stringResource(R.string.translate_style_card)
        TranslateRailText.LABEL_STYLE_UNDERLINE -> stringResource(R.string.translate_style_underline)
        TranslateRailText.LABEL_STYLE_PLAIN -> stringResource(R.string.translate_style_plain)
        TranslateRailText.LABEL_TARGET_LANGUAGE -> stringResource(R.string.translate_target_language)
        TranslateRailText.LABEL_AUTO_TOGGLE -> stringResource(R.string.translate_auto_toggle)
        TranslateRailText.LABEL_CACHE_DISK_TOGGLE -> stringResource(R.string.translate_cache_disk_toggle)
        TranslateRailText.LABEL_GUARD_TOGGLE -> stringResource(R.string.translate_guard_toggle)

        TranslateRailText.LABEL_TRANSLATED_OF_TOTAL ->
            stringResource(R.string.label_translated_of_total, *args)
        TranslateRailText.LABEL_CHARS_PERCENT ->
            stringResource(R.string.label_chars_percent, *args)
        TranslateRailText.LABEL_SERVICE -> stringResource(R.string.label_service, *args)
        TranslateRailText.LABEL_TARGET_LANGUAGE_STYLE ->
            stringResource(R.string.label_target_language_style, *args)
        TranslateRailText.STATE_IDLE -> stringResource(R.string.state_idle)
        TranslateRailText.STATE_TRANSLATING -> stringResource(R.string.state_translating)
        TranslateRailText.STATE_COMPLETED -> stringResource(R.string.state_completed)
        TranslateRailText.STATE_KEY_INVALID -> stringResource(R.string.state_key_invalid)
        TranslateRailText.STATE_MODEL_MISSING -> stringResource(R.string.state_model_missing)
        TranslateRailText.STATE_QUOTA_EXHAUSTED -> stringResource(R.string.state_quota_exhausted)
        TranslateRailText.STATE_PAUSED -> stringResource(R.string.state_paused)
        TranslateRailText.STATE_TRANSLATION_FAILED -> stringResource(R.string.state_translation_failed)

        TranslateRailText.LABEL_IMAGES_COUNT -> stringResource(R.string.rail_images_count, *args)
        TranslateRailText.LABEL_SHARDS_PENDING -> stringResource(R.string.rail_shards_pending, *args)

        TranslateRailText.BADGE_TRANSLATION_FAILED ->
            stringResource(R.string.rail_a11y_translation_failed)
        TranslateRailText.NOTE_PAGE_TRANSLATION_OFF ->
            stringResource(R.string.note_page_translation_off)
        TranslateRailText.NOTE_TRANSLATION_MASTER_OFF ->
            stringResource(R.string.note_immersive_translation_off)

        // 484：条目置灰的原因（翻译关着 / 没有可重试的失败）。
        TranslateRailText.NOTE_TRANSLATION_OFF ->
            stringResource(R.string.rail_note_translation_off)
        TranslateRailText.NOTE_RETRY_NOT_NEEDED ->
            stringResource(R.string.rail_note_retry_not_needed)
    }

    /** 目标语言的显示名（与设置页的目标语言行同一份资源）。 */
    @Composable
    override fun languageLabel(code: String): String = when (TranslateLang.byCode(code)) {
        TranslateLang.ZH -> stringResource(R.string.translate_lang_zh_label)
        TranslateLang.EN -> stringResource(R.string.translate_lang_en_label)
        TranslateLang.ZH_HANT -> stringResource(R.string.translate_lang_zh_hant_label)
        TranslateLang.JA -> stringResource(R.string.translate_lang_ja_label)
        TranslateLang.KO -> stringResource(R.string.translate_lang_ko_label)
        TranslateLang.FR -> stringResource(R.string.translate_lang_fr_label)
        TranslateLang.ES -> stringResource(R.string.translate_lang_es_label)
        TranslateLang.ID -> stringResource(R.string.translate_lang_id_label)
        TranslateLang.RU -> stringResource(R.string.translate_lang_ru_label)
        TranslateLang.AR -> stringResource(R.string.translate_lang_ar_label)
    }
}
