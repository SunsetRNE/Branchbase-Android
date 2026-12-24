package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val SCOPE_NAME = Regex("\"scopeName\"\\s*:\\s*\"([^\"]+)\"")

/**
 * 语种表与语法资产的钉子（versionCode 603）。
 *
 * 三件事写错了编译都不报、只有真机上才露出来：
 * 1. [EditorLanguage.forPath] 认错扩展名（`.h` 落到 C++、目录名里的点当成扩展名）；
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

    @Test
    fun `按扩展名与文件名查表`() {
        assertEquals(EditorLanguage.KOTLIN, EditorLanguage.forPath("app/src/main.kt"))
        assertEquals(EditorLanguage.KOTLIN, EditorLanguage.forPath("build.gradle.kts"))
        assertEquals(EditorLanguage.RUST, EditorLanguage.forPath("core/src/lib.rs"))
        assertEquals(EditorLanguage.JAVA, EditorLanguage.forPath("Main.java"))
        assertEquals(EditorLanguage.C, EditorLanguage.forPath("a.h"))
        assertEquals(EditorLanguage.CPP, EditorLanguage.forPath("a.hpp"))
        assertEquals(EditorLanguage.CSHARP, EditorLanguage.forPath("Program.CS"))
        assertEquals(EditorLanguage.YAML, EditorLanguage.forPath("docker-compose.yml"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorLanguage.forPath("docker/Dockerfile"))
        assertEquals(EditorLanguage.DOCKERFILE, EditorLanguage.forPath("Dockerfile.dev"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("README.zh.md"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("docs/guide.markdown"))
        assertEquals(EditorLanguage.MARKDOWN, EditorLanguage.forPath("NOTES.MD"))
    }

    @Test
    fun `认不出来的路径不高亮`() {
        listOf("LICENSE", "Makefile", "docs/v1.2/README", "notes", ".gitignore").forEach {
            assertNull("$it 不该被认成任何语种", EditorLanguage.forPath(it))
        }
        assertTrue(EditorLanguage.candidatesFor("LICENSE").isEmpty())
    }

    // ───────────────── 冲突校验（629） ─────────────────

    @Test
    fun `冲突的扩展名按表里的顺序列出全部候选`() {
        assertEquals(listOf(EditorLanguage.C, EditorLanguage.CPP), EditorLanguage.candidatesFor("a.h"))
        assertEquals(listOf(EditorLanguage.C, EditorLanguage.CPP), EditorLanguage.candidatesFor("include/FOO.H"))
        assertEquals(listOf(EditorLanguage.CPP), EditorLanguage.candidatesFor("a.hpp"))
        assertEquals(listOf(EditorLanguage.JAVA), EditorLanguage.candidatesFor("Main.java"))
        assertEquals(listOf(EditorLanguage.DOCKERFILE), EditorLanguage.candidatesFor("Dockerfile.dev"))
        // forPath 不看勾选：冲突时永远是表里靠前的那个
        assertEquals(EditorLanguage.C, EditorLanguage.forPath("a.h"))
    }

    @Test
    fun `冲突时取第一个勾着的候选`() {
        val all = EditorLanguage.entries.toSet()
        assertEquals("两个都勾：还是 C（与 629 之前一致）", EditorLanguage.C, EditorLanguage.resolve("a.h", all))
        assertEquals("只勾 C++：C++", EditorLanguage.CPP, EditorLanguage.resolve("a.h", all - EditorLanguage.C))
        assertEquals("只勾 C：C", EditorLanguage.C, EditorLanguage.resolve("a.h", all - EditorLanguage.CPP))
        assertNull("两个都没勾：不高亮", EditorLanguage.resolve("a.h", all - EditorLanguage.C - EditorLanguage.CPP))
        assertNull("认不出来：不高亮", EditorLanguage.resolve("LICENSE", all))
        // 没有冲突的扩展名不受勾选集合里的其它语种影响
        assertEquals(EditorLanguage.RUST, EditorLanguage.resolve("lib.rs", all - EditorLanguage.C))
        assertNull("没勾 Rust 就不高亮", EditorLanguage.resolve("lib.rs", all - EditorLanguage.RUST))
    }

    @Test
    fun `表里只允许 C 与 C++ 争头文件这一处冲突`() {
        val byExtension = mutableMapOf<String, MutableList<EditorLanguage>>()
        val byFileName = mutableMapOf<String, MutableList<EditorLanguage>>()
        EditorLanguage.entries.forEach { language ->
            language.extensions.forEach { byExtension.getOrPut(it) { mutableListOf() } += language }
            language.fileNames.forEach { byFileName.getOrPut(it) { mutableListOf() } += language }
        }
        val extensionConflicts = byExtension.filterValues { it.size > 1 }
        val fileNameConflicts = byFileName.filterValues { it.size > 1 }
        assertEquals(
            "扩展名冲突只允许 `.h`（C / C++）；新增冲突前先决定顺序并改这条钉子",
            mapOf("h" to listOf(EditorLanguage.C, EditorLanguage.CPP)),
            extensionConflicts,
        )
        assertTrue("文件名不该有冲突：$fileNameConflicts", fileNameConflicts.isEmpty())
        // 冲突要真在表里：两边都声明了 `.h`（漏写一边的话上面那条会先红）
        assertTrue(EditorLanguage.C.extensions.contains("h") && EditorLanguage.CPP.extensions.contains("h"))
    }

    // ───────────────── 必然校验：前置语种（630） ─────────────────

    @Test
    fun `前置语种是被 include 的语种递归到底`() {
        assertEquals(
            setOf(EditorLanguage.CSS, EditorLanguage.JAVASCRIPT),
            EditorLanguage.prerequisitesOf(EditorLanguage.HTML),
        )
        assertEquals(setOf(EditorLanguage.C), EditorLanguage.prerequisitesOf(EditorLanguage.LUA))
        assertEquals(emptySet<EditorLanguage>(), EditorLanguage.prerequisitesOf(EditorLanguage.C))
        assertEquals(
            // 直接引用的 6 个 + HTML 的 2 个 + XML 的 1 个
            setOf(
                EditorLanguage.CSS, EditorLanguage.JAVASCRIPT, EditorLanguage.JSON, EditorLanguage.SQL,
                EditorLanguage.HTML, EditorLanguage.XML, EditorLanguage.JAVA,
            ),
            EditorLanguage.prerequisitesOf(EditorLanguage.PHP),
        )
        assertEquals(
            // 直接引用的 10 个 + 经 XML 带上的 Java（HTML 的两个已经在里面）
            setOf(
                EditorLanguage.C, EditorLanguage.CPP, EditorLanguage.CSS, EditorLanguage.JAVASCRIPT, EditorLanguage.LUA,
                EditorLanguage.SHELL, EditorLanguage.SQL, EditorLanguage.YAML, EditorLanguage.HTML, EditorLanguage.XML,
                EditorLanguage.JAVA,
            ),
            EditorLanguage.prerequisitesOf(EditorLanguage.RUBY),
        )
        assertEquals(
            "Markdown：除自己、Kotlin、TOML 外的 21 个",
            EditorLanguage.entries.toSet() - setOf(EditorLanguage.MARKDOWN, EditorLanguage.KOTLIN, EditorLanguage.TOML),
            EditorLanguage.prerequisitesOf(EditorLanguage.MARKDOWN),
        )
        // Swift 自己没有前置（它的语法不引用清单里的其它语种）；它是 Markdown 的前置
        assertTrue(EditorLanguage.prerequisitesOf(EditorLanguage.SWIFT).isEmpty())
        assertTrue(EditorLanguage.SWIFT in EditorLanguage.prerequisitesOf(EditorLanguage.MARKDOWN))
    }

    @Test
    fun `靠它的语种是前置关系的反向`() {
        assertEquals(
            setOf(EditorLanguage.HTML, EditorLanguage.PHP, EditorLanguage.RUBY, EditorLanguage.MARKDOWN),
            EditorLanguage.dependentsOf(EditorLanguage.CSS),
        )
        assertEquals(
            setOf(EditorLanguage.PHP, EditorLanguage.RUBY, EditorLanguage.MARKDOWN),
            EditorLanguage.dependentsOf(EditorLanguage.HTML),
        )
        assertEquals(
            setOf(EditorLanguage.LUA, EditorLanguage.RUBY, EditorLanguage.MARKDOWN),
            EditorLanguage.dependentsOf(EditorLanguage.C),
        )
        assertEquals(setOf(EditorLanguage.RUBY, EditorLanguage.MARKDOWN), EditorLanguage.dependentsOf(EditorLanguage.CPP))
        assertEquals(setOf(EditorLanguage.MARKDOWN), EditorLanguage.dependentsOf(EditorLanguage.SWIFT))
        assertTrue(EditorLanguage.dependentsOf(EditorLanguage.MARKDOWN).isEmpty())
        // 对称：a 是 b 的前置 ⇔ b 是 a 的依赖
        EditorLanguage.entries.forEach { a ->
            EditorLanguage.entries.forEach { b ->
                assertEquals(
                    "${a.name} / ${b.name}",
                    a in EditorLanguage.prerequisitesOf(b),
                    b in EditorLanguage.dependentsOf(a),
                )
            }
        }
    }

    @Test
    fun `前置没勾齐的语种不能高亮`() {
        val all = EditorLanguage.entries.toSet()
        assertTrue(EditorLanguage.isUsable(EditorLanguage.HTML, all))
        assertTrue(EditorLanguage.isUsable(EditorLanguage.CSS, all - EditorLanguage.HTML))
        assertFalse("HTML 勾着但 CSS 没勾", EditorLanguage.isUsable(EditorLanguage.HTML, all - EditorLanguage.CSS))
        assertFalse("HTML 勾着但 JS 没勾", EditorLanguage.isUsable(EditorLanguage.HTML, all - EditorLanguage.JAVASCRIPT))
        assertFalse("自己没勾", EditorLanguage.isUsable(EditorLanguage.HTML, all - EditorLanguage.HTML))
        assertFalse(
            "PHP 勾着但隔了一层的 CSS 没勾",
            EditorLanguage.isUsable(EditorLanguage.PHP, all - EditorLanguage.CSS),
        )
        // resolve 用的是同一个判据
        assertNull(EditorLanguage.resolve("a.html", all - EditorLanguage.CSS))
        assertEquals(
            "无关的语种没勾不影响",
            EditorLanguage.HTML,
            EditorLanguage.resolve("a.html", all - EditorLanguage.PHP),
        )
        assertEquals("冲突的候选也按这个判据挑", EditorLanguage.CPP, EditorLanguage.resolve("a.h", all - EditorLanguage.C))
    }

    @Test
    fun `勾一个语种连带勾上它的前置`() {
        val none = emptySet<EditorLanguage>()
        assertEquals(
            setOf(EditorLanguage.HTML, EditorLanguage.CSS, EditorLanguage.JAVASCRIPT),
            EditorLanguage.withPrerequisites(none, EditorLanguage.HTML),
        )
        assertEquals(
            setOf(
                EditorLanguage.PHP, EditorLanguage.CSS, EditorLanguage.JAVASCRIPT, EditorLanguage.JSON,
                EditorLanguage.SQL, EditorLanguage.HTML, EditorLanguage.XML, EditorLanguage.JAVA,
            ),
            EditorLanguage.withPrerequisites(none, EditorLanguage.PHP),
        )
        assertEquals(setOf(EditorLanguage.SWIFT), EditorLanguage.withPrerequisites(none, EditorLanguage.SWIFT))
        val all = EditorLanguage.entries.toSet()
        assertEquals("已经自洽的集合不变", all, EditorLanguage.withPrerequisites(all, EditorLanguage.HTML))
    }

    @Test
    fun `取消一个语种连带取消靠它的`() {
        val all = EditorLanguage.entries.toSet()
        assertEquals(
            all - setOf(
                EditorLanguage.CSS, EditorLanguage.HTML, EditorLanguage.PHP, EditorLanguage.RUBY, EditorLanguage.MARKDOWN,
            ),
            EditorLanguage.withoutDependents(all, EditorLanguage.CSS),
        )
        assertEquals(all - EditorLanguage.MARKDOWN, EditorLanguage.withoutDependents(all, EditorLanguage.MARKDOWN))
        assertEquals(
            all - setOf(EditorLanguage.C, EditorLanguage.LUA, EditorLanguage.RUBY, EditorLanguage.MARKDOWN),
            EditorLanguage.withoutDependents(all, EditorLanguage.C),
        )
        // 没勾的语种取消掉：集合不变
        assertEquals(
            all - setOf(EditorLanguage.MARKDOWN, EditorLanguage.SWIFT),
            EditorLanguage.withoutDependents(all - EditorLanguage.MARKDOWN - EditorLanguage.SWIFT, EditorLanguage.SWIFT),
        )
    }

    @Test
    fun `收拾旧勾选：关掉前置没勾齐的语种，不替用户勾回前置`() {
        val all = EditorLanguage.entries.toSet()
        assertEquals(all, EditorLanguage.settle(all))
        assertEquals(emptySet<EditorLanguage>(), EditorLanguage.settle(emptySet()))
        // 用户以前关了 CSS：HTML / PHP / Ruby / Markdown 跟着关，CSS 保持关
        assertEquals(
            all - setOf(
                EditorLanguage.CSS, EditorLanguage.HTML, EditorLanguage.PHP, EditorLanguage.RUBY, EditorLanguage.MARKDOWN,
            ),
            EditorLanguage.settle(all - EditorLanguage.CSS),
        )
        // 互不为前置的几个：原样
        val islands = setOf(EditorLanguage.KOTLIN, EditorLanguage.TOML, EditorLanguage.C, EditorLanguage.CPP)
        assertEquals(islands, EditorLanguage.settle(islands))
        // 幂等
        assertEquals(EditorLanguage.settle(all - EditorLanguage.CSS), EditorLanguage.settle(EditorLanguage.settle(all - EditorLanguage.CSS)))
        // 收拾完：每个勾着的语种都真的能高亮
        listOf(all, all - EditorLanguage.CSS, islands, emptySet()).forEach { set ->
            EditorLanguage.settle(set).forEach { assertTrue(it.name, EditorLanguage.isUsable(it, EditorLanguage.settle(set))) }
        }
    }

    @Test
    fun `联动之后集合总是自洽的`() {
        val all = EditorLanguage.entries.toSet()
        var enabled = emptySet<EditorLanguage>()
        // 从零开始乱勾：每一步之后，勾着的语种的前置都勾着
        listOf(
            EditorLanguage.MARKDOWN, EditorLanguage.CSS, EditorLanguage.RUBY, EditorLanguage.CPP,
            EditorLanguage.HTML, EditorLanguage.SWIFT, EditorLanguage.C,
        ).forEach { language ->
            enabled = EditorLanguage.withPrerequisites(enabled, language)
            enabled.forEach { assertTrue("${language.name} 之后 ${it.name}", EditorLanguage.isUsable(it, enabled)) }
        }
        assertEquals("只有 Markdown 没带的 Kotlin 与 TOML 没勾", all - setOf(EditorLanguage.KOTLIN, EditorLanguage.TOML), enabled)
        // 再逐个取消：同样自洽
        listOf(EditorLanguage.JAVASCRIPT, EditorLanguage.CSS, EditorLanguage.C).forEach { language ->
            enabled = EditorLanguage.withoutDependents(enabled, language)
            enabled.forEach { assertTrue("${language.name} 之后 ${it.name}", EditorLanguage.isUsable(it, enabled)) }
        }
        assertEquals(
            setOf(
                EditorLanguage.JAVA, EditorLanguage.RUST, EditorLanguage.CPP, EditorLanguage.PYTHON,
                EditorLanguage.TYPESCRIPT, EditorLanguage.GO, EditorLanguage.SHELL, EditorLanguage.JSON,
                EditorLanguage.YAML, EditorLanguage.XML, EditorLanguage.SQL, EditorLanguage.DOCKERFILE,
                EditorLanguage.SWIFT, EditorLanguage.CSHARP,
            ),
            enabled,
        )
    }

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
        // 只列真正被引用、且清单里也带了的；依赖的依赖由加载器递归带上
        assertEquals(listOf(EditorLanguage.CSS, EditorLanguage.JAVASCRIPT), EditorLanguage.HTML.includes)
        assertEquals(listOf(EditorLanguage.JAVA), EditorLanguage.XML.includes)
        assertEquals(listOf(EditorLanguage.C), EditorLanguage.LUA.includes)
        assertTrue(EditorLanguage.PHP.includes.contains(EditorLanguage.HTML))
        assertTrue(EditorLanguage.RUBY.includes.contains(EditorLanguage.CPP))
        // C++ 的语法不引用 C（与早先按文本搜出来的印象不同，以语法文件为准）
        assertTrue(EditorLanguage.CPP.includes.isEmpty())
        // Markdown：清单里带了的、又被它的语法引用到的，一个不漏、一个不多（以语法文件为准）
        val referenced = Regex(""""include"\s*:\s*"([^"]+)"""").findAll(
            File("src/main/assets/${EditorLanguage.MARKDOWN.assetPath}").readText(),
        ).map { it.groupValues[1] }.filterNot { it.startsWith("#") || it.startsWith("$") }.toSet()
        assertEquals(
            EditorLanguage.entries.filter { it != EditorLanguage.MARKDOWN && it.scopeName in referenced },
            EditorLanguage.MARKDOWN.includes,
        )
        assertTrue(
            "围栏代码块常用的几种要带上",
            EditorLanguage.MARKDOWN.includes.containsAll(
                listOf(EditorLanguage.JAVASCRIPT, EditorLanguage.PYTHON, EditorLanguage.SHELL, EditorLanguage.HTML, EditorLanguage.XML),
            ),
        )
        EditorLanguage.entries.forEach { language ->
            language.includes.forEach { dep ->
                assertTrue("${language.name} 引用了清单外的 ${dep.name}", dep in EditorLanguage.entries)
            }
        }
    }
}
