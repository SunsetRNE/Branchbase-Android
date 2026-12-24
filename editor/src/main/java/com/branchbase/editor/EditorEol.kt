package com.branchbase.editor

/**
 * 换行符的三种（清单 §3.1 #6）—— **纯函数**，不碰 Android 运行时。
 *
 * 编辑器里的正文**只认 `\n`**：读进来先统一（[normalize]），保存时再按所选的这一种写回（[apply]）。
 * 不统一的话，`\r\n` 里的 `\r` 会被算进列数，单独的 `\r`（旧版 Mac）在编辑器里根本不换行。
 *
 * 代价是混用的换行符在保存时被统一成所选的那一种 —— 界面上有说明。
 */
enum class EditorEol(val sequence: String) {
    LF("\n"),
    CRLF("\r\n"),
    CR("\r");

    companion object {

        /**
         * 整篇里出现次数最多的是哪一种；平手取 LF（`\r\n` 与 `\r` 各占一半时取 CRLF）。
         * 一个换行符都没有时是 LF。
         */
        fun detect(text: CharSequence): EditorEol {
            var lf = 0
            var crlf = 0
            var cr = 0
            var i = 0
            while (i < text.length) {
                when (text[i]) {
                    '\r' -> if (i + 1 < text.length && text[i + 1] == '\n') {
                        crlf++
                        i++ // `\r\n` 算一个
                    } else {
                        cr++
                    }
                    '\n' -> lf++
                }
                i++
            }
            return when {
                crlf > lf && crlf >= cr -> CRLF
                cr > lf && cr > crlf -> CR
                else -> LF
            }
        }

        /** 整篇统一成 `\n`。 */
        fun normalize(text: CharSequence): String = apply(text, LF)

        /** 整篇的换行符（`\r\n`、单独的 `\r`、单独的 `\n`）统一成 [eol]。 */
        fun apply(text: CharSequence, eol: EditorEol): String {
            // 常见情形：本来就是 LF、也没有 `\r` —— 原样返回
            if (eol == LF && text.indexOf('\r') < 0) return text.toString()
            val out = StringBuilder(text.length + 16)
            var i = 0
            while (i < text.length) {
                when (val c = text[i]) {
                    '\r' -> {
                        out.append(eol.sequence)
                        if (i + 1 < text.length && text[i + 1] == '\n') i++ // `\r\n` 算一个
                    }
                    '\n' -> out.append(eol.sequence)
                    else -> out.append(c)
                }
                i++
            }
            return out.toString()
        }

        /** 名字（`LF` / `CRLF` / `CR`）→ 枚举；认不出来返回 null（旁挂文件里的写法不对时用）。 */
        fun ofName(name: String?): EditorEol? = EditorEol.entries.firstOrNull { it.name == name }
    }
}
