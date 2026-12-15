package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 语法高亮主题的钉子（versionCode 603）：五种令牌色原样进主题源，注释是斜体。
 *
 * 主题是运行时拼出来的 JSON —— 拼坏了不会编译失败，只会「高亮没颜色」或「颜色串了」，
 * 所以按字面量钉住。
 */
class EditorThemeTest {

    private val colors = EditorHighlightColors(
        keyword = 0xFFCF222E.toInt(),
        string = 0xFF0A3069.toInt(),
        comment = 0xFF6A737D.toInt(),
        function = 0xFF8250DF.toInt(),
        number = 0xFF0550AE.toInt(),
    )

    @Test
    fun `五种令牌色与前景原样写进主题`() {
        val json = EditorTheme.json(colors, foreground = 0xFF000000.toInt(), dark = false)
        listOf("#CF222E", "#0A3069", "#6A737D", "#8250DF", "#0550AE", "#000000").forEach {
            assertTrue("主题里缺 $it：$json", json.contains(it))
        }
        assertTrue("浅色主题的 type 应是 light", json.contains("\"type\":\"light\""))
    }

    @Test
    fun `注释是斜体`() {
        val json = EditorTheme.json(colors, foreground = 0xFFFFFFFF.toInt(), dark = true)
        val comment = json.substringAfter("\"scope\":[\"comment\"").substringBefore("}")
        assertTrue("注释那条规则应带 italic：$comment", comment.contains("\"fontStyle\":\"italic\""))
        assertTrue("深色主题的 type 应是 dark", json.contains("\"type\":\"dark\""))
    }

    @Test
    fun `Markdown 的标记各有颜色`() {
        val json = EditorTheme.json(colors, foreground = 0xFF000000.toInt(), dark = false)
        fun ruleOf(scope: String): String = json.substringAfter("\"scope\":[\"$scope\"").substringBefore("}")
        assertTrue("标题用蓝色并加粗", ruleOf("markup.heading").contains("#0550AE") && ruleOf("markup.heading").contains("bold"))
        assertTrue("列表符号用关键字色", ruleOf("markup.list").contains("#CF222E"))
        assertTrue("引用用注释色", ruleOf("markup.quote").contains("#6A737D"))
        assertTrue("行内代码用字符串色", ruleOf("markup.inline.raw").contains("#0A3069"))
        assertTrue("链接用蓝色", ruleOf("markup.underline.link").contains("#0550AE"))
        assertTrue("加粗只换字形", ruleOf("markup.bold").contains("#000000") && ruleOf("markup.bold").contains("bold"))
        assertTrue("斜体只换字形", ruleOf("markup.italic").contains("#000000") && ruleOf("markup.italic").contains("italic"))
    }

    @Test
    fun `主题源是结构完整的 JSON`() {
        val json = EditorTheme.json(colors, foreground = 0xFF000000.toInt(), dark = false)
        assertEquals("花括号要成对", json.count { it == '{' }, json.count { it == '}' })
        assertEquals("方括号要成对", json.count { it == '[' }, json.count { it == ']' })
        assertEquals("引号要成对", json.count { it == '"' } % 2, 0)
        assertTrue("以对象开头、以对象结尾", json.startsWith("{") && json.endsWith("}"))
    }
}
