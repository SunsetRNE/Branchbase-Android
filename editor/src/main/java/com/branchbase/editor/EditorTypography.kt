package com.branchbase.editor

/**
 * 字体大小 / 行距 / 行号的换算（versionCode 762）—— 纯函数，单测能钉。
 *
 * 设置页里的「字体大小」说的是**代码排版**的字号（sp）；纯文本排版按它自带的比例跟着变（14 : 12），
 * 这样用户没动过设置时，两种排版都还是原来的样子。
 * 「自定义行距」是**倍数**：1 = 排版自带的行距（代码 1.15、纯文本 1.35）。
 * 「显示行号」只对代码排版生效 —— 纯文本排版本来就没有行号。
 */
internal object EditorTypography {

    /**
     * 正文字号（sp）与行距倍数。
     *
     * 代码（12 / 16）：编辑态与只读预览用同一个字号与行高。纯文本（14 / 22）：与文件页纯文本只读正文同一套。
     * 行距用倍数：等宽字体 12sp 的上下行高约 14sp，×1.15 ≈ 16sp；比例字体 14sp ≈ 16.4sp，×1.35 ≈ 22sp。
     */
    const val CODE_TEXT_SIZE_SP = 12f
    const val CODE_LINE_SPACING_MULTIPLIER = 1.15f
    const val PLAIN_TEXT_SIZE_SP = 14f
    const val PLAIN_LINE_SPACING_MULTIPLIER = 1.35f

    /** [fontSize] 为 null = 排版自带的字号；否则代码排版用它，纯文本按 14 : 12 换算。 */
    fun textSizeSp(appearance: EditorAppearance, fontSize: Float?): Float {
        val code = appearance == EditorAppearance.CODE
        if (fontSize == null) return if (code) CODE_TEXT_SIZE_SP else PLAIN_TEXT_SIZE_SP
        return if (code) fontSize else fontSize * PLAIN_TEXT_SIZE_SP / CODE_TEXT_SIZE_SP
    }

    /** [factor] 为 null = 排版自带的行距；否则乘上它。 */
    fun lineSpacingMultiplier(appearance: EditorAppearance, factor: Float?): Float {
        val base = if (appearance == EditorAppearance.CODE) CODE_LINE_SPACING_MULTIPLIER else PLAIN_LINE_SPACING_MULTIPLIER
        return base * (factor ?: 1f)
    }

    /** [enabled] 为 null = 跟着排版走（代码有行号、纯文本没有）；否则只在代码排版上按它开关。 */
    fun showLineNumbers(appearance: EditorAppearance, enabled: Boolean?): Boolean =
        appearance == EditorAppearance.CODE && (enabled ?: true)
}
