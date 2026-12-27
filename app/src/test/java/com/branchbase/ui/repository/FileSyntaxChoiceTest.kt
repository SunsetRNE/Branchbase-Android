package com.branchbase.ui.repository

import com.branchbase.editor.EditorLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「语法选择」三种选法的纯函数钉子（versionCode 783）。
 *
 * 选法只对当前文件生效：自动跟设置页的勾选走、指定的语种以它为准、纯文本不高亮。
 */
class FileSyntaxChoiceTest {

    @Test
    fun `自动按设置页选出来的语种`() {
        assertEquals(EditorLanguage.KOTLIN, SyntaxChoice.Auto.resolve(EditorLanguage.KOTLIN))
        assertNull("认不出后缀或这个语种关着时自动就是不高亮", SyntaxChoice.Auto.resolve(null))
    }

    @Test
    fun `纯文本不高亮`() {
        assertNull(SyntaxChoice.Plain.resolve(EditorLanguage.KOTLIN))
    }

    @Test
    fun `指定的语种以它为准`() {
        assertEquals(
            "指定了 Rust 就按 Rust，哪怕自动会选 Kotlin",
            EditorLanguage.RUST,
            SyntaxChoice.Language(EditorLanguage.RUST).resolve(EditorLanguage.KOTLIN),
        )
        assertEquals(
            "指定了语种就不管自动认不出来",
            EditorLanguage.RUST,
            SyntaxChoice.Language(EditorLanguage.RUST).resolve(null),
        )
    }
}
