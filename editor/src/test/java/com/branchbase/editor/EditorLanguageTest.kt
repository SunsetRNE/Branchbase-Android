package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val SCOPE_NAME = Regex("\"scopeName\"\\s*:\\s*\"([^\"]+)\"")

/**
 * 语种表与语法资产的钉子（versionCode 603；799 按 2026-12-28 的裁决重写匹配与开关两组）。
 *
 * 三件事写错了编译都不报、只有真机上才露出来：
 * 1. [EditorLanguage.forPath] 认错后缀（`.h` 落到 C++、目录名里的点当成后缀、`Dockerfile.dev` 当成 Dockerfile）；
 * 2. 语法文件没随包（`assets/textmate/grammars/`），或文件里的 `scopeName` 与表里声明的不一致
 *    （解析引擎按 scopeName 找语法，对不上就加载不了）；
 * 3. 被 `include` 的语法漏带 —— 加载 HTML 前没先放 CSS / JS，`<style>` / `<script>` 里就没有高亮。
 */
class EditorLanguageTest {

    @Test
    fun `24 个语种`() {
        assertEquals(
            listOf(
                "Kotlin", "Java", "Rust", "C", "C++", "Python", "JavaScript", "TypeScript", "Go", "Shell",
                "JSON", "YAML", "TOML", "HTML", "CSS", "XML", "SQL", "Dockerfile", "Ruby", "PHP",
                "Swift", "C#", "Lua", "Markdown",
            ),
            EditorLanguage.entries.map { it.label },
        )
    }

    // ───────────────── 匹配：只按后缀（799） ─────────────────

    @Test
    fun `按后缀查表`() {
        assertEquals(EditorLanguage.KOTLIN, EditorLanguage.forPath("app/src/main.kt"))
        assertEquals(EditorLanguage.KOTLIN, EditorLanguage.forPath("build.gradle.kts"))
        assertEquals(EditorLanguage.RUST, EditorLanguage.forPath("core/src/lib.rs"))
        assertEquals(EditorLanguage.JAVA, EditorLanguage.forPath("Main.java"))
        assertEquals(EditorLanguage.C, EditorLanguage.forPath("a.h"))
        assertEquals(EditorLanguage.CPP, EditorLanguage.forPath("a.hpp"))
        assertEquals(EditorLanguage.CSHARP, EditorLanguage.forPath("Program.CS"))
        assertEquals(EditorLanguage.YAML, EditorLanguage.forPath("docker-compose.yml"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("README.zh.md"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("docs/guide.markdown"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("NOTES.MD"))
    }

    @Test
    fun `没有后缀的文件只认整名`() {
        assertEquals(EditorLanguage.DOCKERFILE, EditorLanguage.forPath("docker/Dockerfile"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorLanguage.forPath("Containerfile"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorLanguage.forPath("DOCKERFILE"))
        // 带后缀的按后缀算：`.dev` / `.txt` 不是 Dockerfile 的后缀
        assertNull(EditorLanguage.forPath("Dockerfile.dev"))
        assertNull(EditorLanguage.forPath("Dockerfile.txt"))
        assertNull(EditorLanguage.forPath("Dockerfile."))
    }

    @Test
    fun `认不出来的路径不高亮`() {
        listOf("LICENSE", "Makefile", "docs/v1.2/README", "notes", ".gitignore").forEach {
            assertNull("$it 不该被认成任何语种", EditorLanguage.forPath(it))
        }
    }

    @Test
    fun `每个语种都有自己的后缀或整名能认出来`() {
        EditorLanguage.entries.forEach { language ->
            assertEquals(language.name, language, EditorLanguage.forPath(samplePath(language)))
        }
    }

    @Test
    fun `表里每个后缀与整名只归一个语种`() {
        val byExtension = mutableMapOf<String, MutableList<EditorLanguage>>()
        val byFileName = mutableMapOf<String, MutableList<EditorLanguage>>()
        EditorLanguage.entries.forEach { language ->
            language.extensions.forEach { byExtension.getOrPut(it) { mutableListOf() } += language }
            language.fileNames.forEach { byFileName.getOrPut(it) { mutableListOf() } += language }
        }
        val extensionConflicts = byExtension.filterValues { it.size > 1 }
        val fileNameConflicts = byFileName.filterValues { it.size > 1 }
        assertTrue("后缀只能归一个语种，冲突：$extensionConflicts", extensionConflicts.isEmpty())
        assertTrue("整名只能归一个语种，冲突：$fileNameConflicts", fileNameConflicts.isEmpty())
        // 头文件归 C：C++ 不再认 `.h`（要按 C++ 高亮某个 `.h`，在文件页的「语法选择」里给这一个文件另选）
        assertTrue(EditorLanguage.C.extensions.contains("h"))
        assertFalse(EditorLanguage.CPP.extensions.contains("h"))
        assertEquals(EditorLanguage.C, EditorLanguage.forPath("include/FOO.H"))
    }

    // ───────────────── 开关：只决定匹配到的文件高不高亮（799） ─────────────────

    @Test
    fun `开关只决定匹配到的文件高不高亮`() {
        val all = EditorLanguage.entries.toSet()
        // 关掉谁只是谁不高亮，别的语种照常
        assertNull("C 关着：`.h` 不高亮", EditorLanguage.resolve("a.h", all - EditorLanguage.C))
        assertEquals("C++ 关着不影响 C 的 `.h`", EditorLanguage.C, EditorLanguage.resolve("a.h", all - EditorLanguage.CPP))
        assertNull("CSS 关着：`.css` 不高亮", EditorLanguage.resolve("a.css", all - EditorLanguage.CSS))
        assertEquals(
            "CSS 关着不影响 HTML（`<style>` 跟着 HTML 走）",
            EditorLanguage.HTML,
            EditorLanguage.resolve("a.html", all - EditorLanguage.CSS),
        )
        assertEquals(
            "JS 关着不影响 Markdown 的围栏块",
            EditorLanguage.MARKDOWN,
            EditorLanguage.resolve("README.md", all - EditorLanguage.JAVASCRIPT),
        )
        assertNull("Rust 关着：`.rs` 不高亮", EditorLanguage.resolve("lib.rs", all - EditorLanguage.RUST))
        assertNull("认不出来：开没开都不高亮", EditorLanguage.resolve("LICENSE", all))
        // 全开：每个语种都认得自己的文件；全关：什么都不高亮
        EditorLanguage.entries.forEach { language ->
            val path = samplePath(language)
            assertEquals(language.name, language, EditorLanguage.resolve(path, all))
            assertNull(language.name, EditorLanguage.resolve(path, emptySet()))
        }
    }

    // ───────────────── 语法资产 ─────────────────

    @Test
    fun `语法文件都在 assets 里且 scopeName 与表一致`() {
        EditorLanguage.entries.forEach { language ->
            val file = File("src/main/assets/${language.assetPath}")
            assertTrue("缺语法文件：${file.path}", file.isFile)
            val scope = SCOPE_NAME.find(file.readText())?.groupValues?.get(1)
            assertEquals("${language.name} 表里的 scopeName 与语法文件不符（解析引擎按 scopeName 找不到）", language.scopeName, scope)
        }
    }

    @Test
    fun `被 include 的语法先于本语法加载`() {
        // 以语法文件为准：加载器读到的部分引用的、清单里也带了的语种，一个不漏、一个不多（依赖的依赖由加载器递归带上）
        EditorLanguage.entries.forEach { language ->
            val referenced = referencedScopes(language)
            assertEquals(
                "${language.name}：清单里带了的、又被它的语法引用到的",
                EditorLanguage.entries.filter { it != language && it.scopeName in referenced }.toSet(),
                language.includes.toSet(),
            )
            language.includes.forEach { dep ->
                assertTrue("${language.name} 引用了清单外的 ${dep.name}", dep in EditorLanguage.entries)
            }
        }
        // C++ 的语法不引用 C（与早先按文本搜出来的印象不同，以语法文件为准）
        assertTrue(EditorLanguage.CPP.includes.isEmpty())
        assertTrue(
            "围栏代码块常用的几种要带上",
            EditorLanguage.MARKDOWN.includes.containsAll(
                listOf(EditorLanguage.JAVASCRIPT, EditorLanguage.PYTHON, EditorLanguage.SHELL, EditorLanguage.HTML, EditorLanguage.XML),
            ),
        )
    }

    /**
     * 这个语种的语法文件里、加载器会读到的部分引用的 scope（`#仓库项` / `$self` / `$base` 不算）。
     *
     * 走加载器解析出来的规则树，与生产读到的是同一份：顶层 `patterns` 与顶层 `repository`，往下到子规则与捕获；
     * 套在仓库项里的那层 `repository` 与 `injections` 加载器不读，不算。
     */
    private fun referencedScopes(language: EditorLanguage): Set<String> {
        val grammar = EditorGrammarLoader.parse(File("src/main/assets/${language.assetPath}").readText())
        val out = LinkedHashSet<String>()
        fun walk(rules: List<EditorRule>) {
            for (rule in rules) when (rule) {
                is EditorRule.Include -> out += rule.reference
                is EditorRule.Group -> walk(rule.patterns)
                is EditorRule.Match -> rule.captures.forEach { walk(it.patterns) }
                is EditorRule.BeginEnd -> {
                    walk(rule.patterns)
                    rule.beginCaptures.forEach { walk(it.patterns) }
                    rule.endCaptures.forEach { walk(it.patterns) }
                }
                is EditorRule.BeginWhile -> {
                    walk(rule.patterns)
                    rule.beginCaptures.forEach { walk(it.patterns) }
                    rule.whileCaptures.forEach { walk(it.patterns) }
                }
            }
        }
        walk(grammar.patterns)
        grammar.repository.values.forEach { walk(listOf(it)) }
        return out
    }

    /** 这个语种能被认出来的最短路径：有后缀的取第一个后缀，没有的用整名。 */
    private fun samplePath(language: EditorLanguage): String =
        language.extensions.firstOrNull()?.let { "a.$it" } ?: "Dockerfile"
}
