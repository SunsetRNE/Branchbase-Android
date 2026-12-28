package com.branchbase.editor

import java.io.File
import java.util.regex.Pattern
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * frontmatter 的钉子（versionCode 822）。
 *
 * 语法文件里 `applyEndPatternLast` 写的是数字 1，按 `optBoolean` 读会退回 false ——
 * 那条规则变成「结束规则先试」，文档第一行的 `---` 被结束规则吃掉，整块 frontmatter 认不出来。
 * 这里用仓库里的真语法分词，按字面量钉住每一行的作用域。
 *
 * JVM 上用 `UNICODE_CASE` 模拟 ICU 的大小写折叠（与正则层的测试同一口径）。
 */
class EditorFrontmatterTest {

    private val syntax = EditorSyntaxRegistry.fromSources(
        readSyntaxSources(EditorLanguage.MARKDOWN) { File("src/main/assets/${it.assetPath}").readText() },
        JavaUtilRegexEngine(Pattern.UNICODE_CASE),
    ).get(EditorLanguage.MARKDOWN.scopeName)!!

    /** 顺序分词几行（行与行之间的状态接着传）。 */
    private fun tokenize(vararg lines: String): List<List<EditorToken>> {
        val tokenizer = EditorTokenizer(syntax)
        var state: EditorStateStack? = null
        return lines.map { line ->
            val result = tokenizer.tokenize(line, state)
            state = result.state
            result.tokens
        }
    }

    /** 一行里所有 token 的完整作用域（从外到里），去重。 */
    private fun scopes(tokens: List<EditorToken>): List<String> = tokens.flatMap { it.scopes.toList() }.distinct()

    @Test
    fun `文档开头的 frontmatter 整块认出来`() {
        val lines = tokenize("---", "title: Foo", "tags: [a, b]", "---", "", "# Heading")
        assertTrue("第一行是开始的界标", "punctuation.definition.begin.frontmatter" in scopes(lines[0]))
        for (index in 1..2) {
            assertTrue("界标之间的正文挂在 frontmatter 块里", lines[index].all { "meta.embedded.block.frontmatter" in it.scopes.toList() })
        }
        assertTrue("正文按 YAML 分词：键", "entity.name.tag.yaml" in scopes(lines[1]))
        assertTrue("正文按 YAML 分词：值", "string.unquoted.plain.out.yaml" in scopes(lines[1]))
        assertTrue("收尾的界标", "punctuation.definition.end.frontmatter" in scopes(lines[3]))
        assertFalse("收尾的界标不在 frontmatter 块里", "meta.embedded.block.frontmatter" in scopes(lines[3]))
        assertFalse("收尾的界标不是标题的下划线", scopes(lines[3]).any { it.startsWith("markup.heading") })
        assertTrue("frontmatter 之后照常", "heading.1.markdown" in scopes(lines[5]))
    }

    @Test
    fun `三个点的界标也能收尾`() {
        val lines = tokenize("---", "title: x", "...")
        assertTrue("punctuation.definition.end.frontmatter" in scopes(lines[2]))
    }

    @Test
    fun `没有收尾的界标时整篇都算 frontmatter`() {
        // 语法本身如此（TextMate 的 begin-while）：没有结束界标就一直开着
        val lines = tokenize("---", "title: x", "# Heading")
        assertTrue(lines[2].all { "meta.embedded.block.frontmatter" in it.scopes.toList() })
        assertFalse("heading.1.markdown" in scopes(lines[2]))
    }

    @Test
    fun `不在文档开头的横线不是 frontmatter`() {
        val lines = tokenize("text", "", "---")
        assertFalse(scopes(lines[2]).any { it.contains("frontmatter") })
        assertTrue("meta.separator.markdown" in scopes(lines[2]))
    }
}
