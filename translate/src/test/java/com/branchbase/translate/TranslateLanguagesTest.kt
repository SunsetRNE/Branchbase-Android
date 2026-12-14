package com.branchbase.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语言模型单测（2026-12：目标语言从两档变十档）。
 *
 * 钉住三件事：清单本身（与界面语料一致）、中英两向仍取反、其余八档按段落文字构成判源语言。
 */
class TranslateLanguagesTest {

    @Test
    fun `目标语言共十档_与界面语料一致`() {
        assertEquals(
            listOf("zh-CN", "en", "zh-TW", "ja", "ko", "fr", "es", "id", "ru", "ar"),
            TranslateLang.entries.map { it.code },
        )
    }

    @Test
    fun `中英两向取反_其余八档按段落判源语言`() {
        assertFalse(TranslateLang.ZH.detectsSource)
        assertFalse(TranslateLang.EN.detectsSource)
        // 中英两向：调用方给什么就用什么（一直是「取反」的结果）
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_ZH, "这是一段中文。", LANG_EN))
        assertEquals(LANG_ZH, TranslateLang.sourceOf(LANG_EN, "Hello world", LANG_ZH))
        // 其余八档：看段落
        assertTrue(TranslateLang.JA.detectsSource)
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_JA, "This is an English paragraph.", LANG_JA))
        assertEquals(LANG_ZH, TranslateLang.sourceOf(LANG_JA, "这是一段中文说明。", LANG_JA))
        // 不看段落时给英文占位（页面注入的 from / 桥里那一层的默认值）
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_JA))
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_AR))
    }

    @Test
    fun `源语言判成本身就是目标语言时退回占位`() {
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_JA, "これは日本語の文章です。", LANG_EN))
        assertEquals(LANG_EN, TranslateLang.sourceOf(LANG_RU, "Это предложение на русском языке.", LANG_EN))
    }

    @Test
    fun `按文字构成判段落语言`() {
        assertEquals(LANG_EN, TranslateLang.detectSource("This is an English paragraph."))
        assertEquals(LANG_ZH, TranslateLang.detectSource("这是一段中文说明。"))
        assertEquals(LANG_JA, TranslateLang.detectSource("これは日本語の文章です。"))
        assertEquals(LANG_KO, TranslateLang.detectSource("이것은 한국어 문장입니다."))
        assertEquals(LANG_RU, TranslateLang.detectSource("Это предложение на русском языке."))
        assertEquals(LANG_AR, TranslateLang.detectSource("هذه جملة باللغة العربية."))
        // 中文段落里夹片假名间隔号「・」不算日文
        assertEquals(LANG_ZH, TranslateLang.detectSource("卡尔・马克思与弗里德里希・恩格斯"))
        // 没有字母：落英文（这种段落本来就会被跳过规则挡掉）
        assertEquals(LANG_EN, TranslateLang.detectSource("1,234.56"))
    }

    @Test
    fun `未知语言码仍回落到默认`() {
        assertEquals(TranslateLang.ZH, TranslateLang.byCode("xx-YY"))
        assertEquals(TranslateLang.JA, TranslateLang.byCode("JA"))
    }
}
