package com.branchbase.editor

import java.io.FileNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读语法来源的钉子（versionCode 800）：主语种读不到算加载失败，依赖读不到只跳过。
 *
 * 以前两边一个口径：读主语种和它的依赖时任何一个读不到，整个语种都记成不可用。
 * 缺一个被引用的语法只是那一段不高亮（注册表对解析不了的依赖也是跳过的），不该让整个语种不高亮。
 */
class EditorSyntaxCacheTest {

    private val contents = EditorLanguage.entries.associateWith { "<${it.name}>" }

    @Test
    fun `主语种与依赖的依赖都读进来`() {
        val read = mutableListOf<EditorLanguage>()
        val sources = readSyntaxSources(EditorLanguage.MARKDOWN) { language ->
            read += language
            contents.getValue(language)
        }
        // Markdown 直接带 21 个，Ruby / PHP / HTML / XML / Lua 再带上它们自己的（Java 经 XML 带进来）；Kotlin 与 TOML 不在引用里
        val expected = EditorLanguage.entries.toSet() - setOf(EditorLanguage.KOTLIN, EditorLanguage.TOML)
        assertEquals(expected, read.toSet())
        assertEquals("每个语种只读一次", expected.size, read.size)
        assertEquals(expected.mapTo(HashSet()) { contents.getValue(it) }, sources.toSet())
    }

    @Test
    fun `依赖读不到只跳过它和它的依赖`() {
        val read = mutableListOf<EditorLanguage>()
        val sources = readSyntaxSources(EditorLanguage.HTML) { language ->
            read += language
            if (language == EditorLanguage.CSS) throw FileNotFoundException("textmate/grammars/css.tmLanguage.json")
            contents.getValue(language)
        }
        assertEquals(listOf(EditorLanguage.HTML, EditorLanguage.CSS, EditorLanguage.JAVASCRIPT), read)
        assertEquals(listOf("<HTML>", "<JAVASCRIPT>"), sources)

        // Ruby 带 XML、XML 带 Java：XML 读不到，Java 不读；HTML 这一支照常
        val readRuby = mutableListOf<EditorLanguage>()
        val rubySources = readSyntaxSources(EditorLanguage.RUBY) { language ->
            readRuby += language
            if (language == EditorLanguage.XML) throw FileNotFoundException("textmate/grammars/xml.tmLanguage.json")
            contents.getValue(language)
        }
        assertFalse("XML 的依赖不读", EditorLanguage.JAVA in readRuby)
        assertTrue("别的依赖照读", EditorLanguage.HTML in readRuby && EditorLanguage.CSS in readRuby)
        assertEquals("Ruby 自己 + 10 个依赖，读不到的那个不算", 10, rubySources.size)
        assertFalse(rubySources.contains("<XML>"))
    }

    @Test
    fun `主语种读不到原样抛出去`() {
        val error = assertThrows(FileNotFoundException::class.java) {
            readSyntaxSources(EditorLanguage.RUST) { throw FileNotFoundException("textmate/grammars/rust.tmLanguage.json") }
        }
        assertEquals("textmate/grammars/rust.tmLanguage.json", error.message)
    }

    @Test
    fun `同一个语种只读一次`() {
        val read = mutableListOf<EditorLanguage>()
        readSyntaxSources(EditorLanguage.RUBY) { language ->
            read += language
            ""
        }
        assertEquals(read.size, read.toSet().size)
        assertEquals(
            setOf(
                EditorLanguage.RUBY, EditorLanguage.C, EditorLanguage.CPP, EditorLanguage.CSS, EditorLanguage.JAVASCRIPT,
                EditorLanguage.LUA, EditorLanguage.SHELL, EditorLanguage.SQL, EditorLanguage.YAML, EditorLanguage.HTML,
                EditorLanguage.XML, EditorLanguage.JAVA,
            ),
            read.toSet(),
        )
    }
}
