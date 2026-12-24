package com.branchbase.editor

import java.nio.charset.Charset

/**
 * 文本统计（清单 §3.1 #7）—— **纯函数**，不碰 Android 运行时。
 *
 * 五个数，口径见清单 §3.8：
 *
 * - **字节数**：按 [charset] 编码后的长度。读入写回现在都是 UTF-8；758 起按文件实际的编码算。
 * - **字符数**：按 Unicode 码点算 —— 一个表情算一个字符，不按 UTF-16 的两个单元算。
 * - **单词数**：`\b[A-Za-z0-9]+\b` 的命中数。清单里 478 字节的样例只有这条规则对得上 48
 *   （`\w+` 是 49，纯字母数字串是 50）。代价是下划线连写的标识符整段不计：
 *   `created_at` 一个都不算，因为 `_` 也是「词字符」，整串里没有词边界。
 * - **中文数**：汉字 —— CJK 统一表意文字（基本区、扩展 A、扩展 B 及以后、兼容区）与「〇」；
 *   中文标点、全角字母数字、假名都不算。日文里的汉字与中文共用同一批码位，会一起算进去。
 * - **总行数**：换行符个数 + 1，末尾的空行也算一行（空文本是 1 行）。
 */
data class EditorStats(
    val bytes: Int,
    val characters: Int,
    val words: Int,
    val chinese: Int,
    val lines: Int,
) {
    companion object {

        private val WORD = Regex("\\b[A-Za-z0-9]+\\b")

        /**
         * 算一份统计。
         *
         * 整篇要扫两遍（数词一遍正则、按码点一遍），外加按编码复制一份字节 —— 大文件别在主线程上调。
         */
        fun of(text: CharSequence, charset: Charset = Charsets.UTF_8): EditorStats {
            val source = text.toString()
            var characters = 0
            var chinese = 0
            var i = 0
            while (i < source.length) {
                val codePoint = source.codePointAt(i)
                i += Character.charCount(codePoint)
                characters++
                if (isChineseCharacter(codePoint)) chinese++
            }
            return EditorStats(
                bytes = source.toByteArray(charset).size,
                characters = characters,
                words = WORD.findAll(source).count(),
                chinese = chinese,
                lines = EditorLines.lineCount(source),
            )
        }

        /** 这个码点是不是汉字（范围见类注释）。 */
        private fun isChineseCharacter(codePoint: Int): Boolean = when (codePoint) {
            0x3007 -> true // 〇
            in 0x3400..0x4DBF -> true // 扩展 A
            in 0x4E00..0x9FFF -> true // 基本区
            in 0xF900..0xFAFF -> true // 兼容表意文字
            in 0x20000..0x323AF -> true // 扩展 B 及以后（中间未分配的码位不会出现在正文里）
            else -> false
        }
    }
}
