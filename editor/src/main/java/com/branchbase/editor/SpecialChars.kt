package com.branchbase.editor

/**
 * 空白符可视化 · 缩写标记（versionCode 833）的纯逻辑：哪些字符要标、标成什么缩写。
 *
 * 两类互不相干：[ascii] 管 ASCII 控制字符（C0 与 DEL），[unicode] 管零宽、不换行空格、方向控制符等特殊字符。
 *
 * 制表符与换行符**不算** ASCII 控制字符：它们有排版意义 —— 制表符由 832 画成横线，换行符就是换行。
 *
 * 码点一律写成 `Char(0xXXXX)`：这些字符本身看不见，写成字面量的话源码里也看不见。
 */
internal object SpecialChars {

    /** ASCII 控制字符的缩写（0x00..0x1F）；制表符（0x09）与换行符（0x0A）的位置是 null。 */
    private val ASCII = arrayOf(
        "NUL", "SOH", "STX", "ETX", "EOT", "ENQ", "ACK", "BEL", "BS", null, null,
        "VT", "FF", "CR", "SO", "SI", "DLE", "DC1", "DC2", "DC3", "DC4", "NAK", "SYN", "ETB", "CAN", "EM", "SUB",
        "ESC", "FS", "GS", "RS", "US",
    )

    /** Unicode 特殊字符的缩写：零宽、不换行空格、方向控制符、行 / 段分隔符、BOM。 */
    private val UNICODE: Map<Char, String> = mapOf(
        Char(0x00A0) to "NBSP",
        Char(0x061C) to "ALM",
        Char(0x200B) to "ZWSP",
        Char(0x200C) to "ZWNJ",
        Char(0x200D) to "ZWJ",
        Char(0x200E) to "LRM",
        Char(0x200F) to "RLM",
        Char(0x2028) to "LS",
        Char(0x2029) to "PS",
        Char(0x202A) to "LRE",
        Char(0x202B) to "RLE",
        Char(0x202C) to "PDF",
        Char(0x202D) to "LRO",
        Char(0x202E) to "RLO",
        Char(0x202F) to "NNBSP",
        Char(0x205F) to "MMSP",
        Char(0x2060) to "WJ",
        Char(0x2066) to "LRI",
        Char(0x2067) to "RLI",
        Char(0x2068) to "FSI",
        Char(0x2069) to "PDI",
        Char(0xFEFF) to "BOM",
    )

    /** [c] 要标的缩写；不认得的字符（或那一类关着）返回 null。 */
    fun label(c: Char, ascii: Boolean, unicode: Boolean): String? {
        if (ascii) {
            if (c == Char(0x007F)) return "DEL"
            if (c < Char(0x0020)) return ASCII[c.code]
        }
        if (unicode) return UNICODE[c]
        return null
    }
}
