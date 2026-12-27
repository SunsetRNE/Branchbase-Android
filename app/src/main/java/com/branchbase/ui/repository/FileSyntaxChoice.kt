package com.branchbase.ui.repository

import com.branchbase.editor.EditorLanguage

/**
 * 「语法选择」的三种选法（versionCode 783）：自动 / 指定一个语种 / 纯文本。
 *
 * 只对当前文件生效：选择放在文件页里（按路径记住），不进设置、不落盘；换文件回到自动。
 */
sealed interface SyntaxChoice {

    /** 自动：跟设置页的勾选走（[resolve] 的 [auto]）。 */
    data object Auto : SyntaxChoice

    /** 纯文本：这一页不高亮。 */
    data object Plain : SyntaxChoice

    /** 指定一个语种：不管设置页勾没勾，这一页就按它高亮。 */
    data class Language(val language: EditorLanguage) : SyntaxChoice

    /** 这一页实际要高亮的语种；null = 不高亮。[auto] 是「自动」那一档会选出来的语种。 */
    fun resolve(auto: EditorLanguage?): EditorLanguage? = when (this) {
        Auto -> auto
        Plain -> null
        is Language -> language
    }
}
