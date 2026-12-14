package com.branchbase.translate.onnx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 模型方向判定的钉子（573）。
 *
 * 目标语言**精确匹配**：模型只会输出 `zh-CN`，选「繁体中文（`zh-TW`）」时端侧不许接 —— 此前按前缀匹配，
 * `zh-TW` 命中 `en → zh-CN`，把英文翻成简体给用户。
 */
class ModelDirectionTest {

    @Test
    fun `中英两向照常命中`() {
        assertEquals(ModelDirection.EN_ZH, ModelDirection.of("en", "zh-CN"))
        assertEquals(ModelDirection.ZH_EN, ModelDirection.of("zh-CN", "en"))
    }

    @Test
    fun `语言码不分大小写`() {
        assertEquals(ModelDirection.EN_ZH, ModelDirection.of("EN", "zh-cn"))
        assertEquals(ModelDirection.ZH_EN, ModelDirection.of("ZH-cn", "EN"))
    }

    @Test
    fun `源语言按前缀匹配`() {
        // 源是哪种中文都算中文（模型吃繁体也吃简体）；源是哪种英语都算英语
        assertEquals(ModelDirection.ZH_EN, ModelDirection.of("zh", "en"))
        assertEquals(ModelDirection.ZH_EN, ModelDirection.of("zh-TW", "en"))
        assertEquals(ModelDirection.ZH_EN, ModelDirection.of("zh-Hans", "en"))
        assertEquals(ModelDirection.EN_ZH, ModelDirection.of("en-US", "zh-CN"))
    }

    @Test
    fun `目标是繁体中文不走端侧`() {
        assertNull(ModelDirection.of("en", "zh-TW"))
        assertNull(ModelDirection.of("en", "zh-Hant"))
        assertNull(ModelDirection.of("en", "zh-Hans"))
        assertNull(ModelDirection.of("en", "zh"))
    }

    @Test
    fun `其余目标语言不走端侧`() {
        for (to in listOf("ja", "ko", "fr", "es", "id", "ru", "ar")) {
            assertNull("en → $to", ModelDirection.of("en", to))
            assertNull("zh-CN → $to", ModelDirection.of("zh-CN", to))
        }
    }

    @Test
    fun `方向反了不命中`() {
        assertNull(ModelDirection.of("en", "en"))
        assertNull(ModelDirection.of("ja", "zh-CN"))
    }
}
