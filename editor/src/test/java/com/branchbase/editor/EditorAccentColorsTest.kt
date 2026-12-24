package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 光标与选区手柄着色的钉子（versionCode 737，源码级）。
 *
 * 736 的包在真机上一点「编辑」就闪退：`TextView.setTextCursorDrawable(int)` 的 int 是**资源 id**、不是颜色，
 * 按颜色传进去就是 `Resources$NotFoundException`。两个重载参数类型一样（int / Drawable 对 int / int），
 * 编译器分不出来，只能钉在源码上。
 */
class EditorAccentColorsTest {

    private fun accentBody(): String {
        val file = File("src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        val source = file.readText()
        val body = Regex("""private fun applyAccentColors\(\) \{[\s\S]*?\n    \}""").find(source)?.value
        assertNotNull("BranchbaseEditorView 里应有 applyAccentColors()", body)
        return body!!
    }

    @Test
    fun `光标走 Drawable 重载而不是 int`() {
        val body = accentBody()
        assertTrue(
            "光标必须用 GradientDrawable 那个重载（setTextCursorDrawable(int) 的 int 是资源 id）",
            Regex("""setTextCursorDrawable\(\s*GradientDrawable\(\)""").containsMatchIn(body),
        )
        assertFalse(
            "不能把颜色直接传给 setTextCursorDrawable(int)",
            Regex("""setTextCursorDrawable\(\s*palette""").containsMatchIn(body),
        )
    }

    @Test
    fun `选区手柄传的是颜色`() {
        assertTrue(
            "setTextSelectHandle(int) 的 int 是颜色",
            accentBody().contains("editText.setTextSelectHandle(palette.handle)"),
        )
    }
}
