package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 光标着色的钉子（versionCode 737 起，源码级）。
 *
 * 736 与 737 的包在真机上一点「编辑」就闪退，都是同一类错：`TextView` 的 `setTextCursorDrawable(int)` 与
 * `setTextSelectHandle(int)` 在这台机器上把 int 当**资源 id** 解析（`Context.getDrawable`），
 * 按颜色传进去就是 `Resources$NotFoundException`。int / Drawable 两个重载参数类型一样，编译器分不出来，
 * 只能钉在源码上。
 */
class EditorCursorColorTest {

    private fun cursorBody(): String {
        val file = File("src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        val source = file.readText()
        val body = Regex("""private fun applyCursorColor\(\) \{[\s\S]*?\n    \}""").find(source)?.value
        assertNotNull("BranchbaseEditorView 里应有 applyCursorColor()", body)
        return body!!
    }

    @Test
    fun `光标走 Drawable 重载而不是 int`() {
        val body = cursorBody()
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
    fun `选区手柄不走 int 重载`() {
        assertFalse(
            "setTextSelectHandle(int) 在真机上按资源 id 解析：着色要另走 Drawable 重载，这一批不调它",
            cursorBody().contains("setTextSelectHandle("),
        )
    }
}
