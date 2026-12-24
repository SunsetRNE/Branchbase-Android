package com.branchbase.editor

/**
 * 代码高亮支持的语种（versionCode 603）。
 *
 * 语法文件随模块打包在 `assets/textmate/grammars/<名>.tmLanguage.json`（TextMate 语法，
 * 来源与许可见 `THIRD-PARTY-NOTICES.md`）。**加语种 = 加一个语法文件 + 这里加一行。**
 *
 * versionCode 728 换内核后高亮暂时下线：本表与语法文件原样留着，等下一单接回解析引擎。
 *
 * 语种名（[label]）是专有名词，不进翻译流程。
 *
 * @param scopeName 语法文件里声明的 `scopeName` —— 解析引擎按它找语法，与文件不符就加载不了。
 * @param extensions 小写扩展名（不带点）。
 * @param fileNames 没有扩展名、只认文件名的（`Dockerfile`）。
 */
enum class EditorLanguage(
    val label: String,
    val scopeName: String,
    val extensions: Set<String>,
    val fileNames: Set<String> = emptySet(),
) {
    KOTLIN("Kotlin", "source.kotlin", setOf("kt", "kts")),
    JAVA("Java", "source.java", setOf("java")),
    RUST("Rust", "source.rust", setOf("rs")),
    C("C", "source.c", setOf("c", "h")),
    // `.h` 与 C 冲突（629）：两个语法都认头文件，见 [candidatesFor]。
    CPP("C++", "source.cpp", setOf("cpp", "cc", "cxx", "hpp", "hh", "hxx", "c++", "h++", "ipp", "inl", "h")),
    PYTHON("Python", "source.python", setOf("py", "pyw", "pyi")),
    JAVASCRIPT("JavaScript", "source.js", setOf("js", "mjs", "cjs", "jsx")),
    TYPESCRIPT("TypeScript", "source.ts", setOf("ts", "tsx", "mts", "cts")),
    GO("Go", "source.go", setOf("go")),
    SHELL("Shell", "source.shell", setOf("sh", "bash", "zsh", "ksh")),
    JSON("JSON", "source.json", setOf("json", "jsonc")),
    YAML("YAML", "source.yaml", setOf("yaml", "yml")),
    TOML("TOML", "source.toml", setOf("toml")),
    HTML("HTML", "text.html.basic", setOf("html", "htm")),
    CSS("CSS", "source.css", setOf("css")),
    XML("XML", "text.xml", setOf("xml", "xsl", "xsd", "svg")),
    SQL("SQL", "source.sql", setOf("sql")),
    DOCKERFILE("Dockerfile", "source.dockerfile", emptySet(), setOf("dockerfile", "containerfile")),
    RUBY("Ruby", "source.ruby", setOf("rb", "gemspec")),
    PHP("PHP", "source.php", setOf("php", "php3", "php4", "php5", "phtml")),
    SWIFT("Swift", "source.swift", setOf("swift")),
    CSHARP("C#", "source.cs", setOf("cs", "csx")),
    LUA("Lua", "source.lua", setOf("lua")),
    MARKDOWN("Markdown", "text.html.markdown", setOf("md", "markdown"));

    /** 语法资产路径（模块 assets 下）。 */
    val assetPath: String get() = "textmate/grammars/${name.lowercase()}.tmLanguage.json"

    /**
     * 这个语法 `include` 的、清单里也带了的其它语法。
     *
     * 语法注册表**不会**自己去文件里找被引用的语法：加载 [HTML] 之前不先把 [CSS] 与
     * [JAVASCRIPT] 放进同一个注册表，`<style>` / `<script>` 里的内容就没有高亮（其余照常）。
     * 清单里没带的引用（汇编、GraphQL、jQuery、Haml、Slim……）缺失时只是那一段不高亮。
     */
    val includes: List<EditorLanguage>
        get() = when (this) {
            HTML -> listOf(CSS, JAVASCRIPT)
            XML -> listOf(JAVA)
            LUA -> listOf(C)
            PHP -> listOf(CSS, JAVASCRIPT, JSON, SQL, HTML, XML)
            RUBY -> listOf(C, CPP, CSS, JAVASCRIPT, LUA, SHELL, SQL, YAML, HTML, XML)
            // Markdown 按围栏块的语言标签引用了这些语法（` ```js ` → `source.js`）：带标签的围栏块因此有高亮。
            // 没标签的围栏块没有高亮 —— VS Code 那里靠 `text.html.derivative` 猜语言，这版没带。
            // Kotlin 与 TOML 不在 Markdown 语法的引用里。
            MARKDOWN -> listOf(
                JAVA, RUST, C, CPP, PYTHON, JAVASCRIPT, TYPESCRIPT, GO, SHELL, JSON, YAML,
                HTML, CSS, XML, SQL, DOCKERFILE, RUBY, PHP, SWIFT, CSHARP, LUA,
            )
            else -> emptyList()
        }

    companion object {

        /**
         * 路径 → 语种（按扩展名 / 文件名查表）。认不出来返回 null —— 不高亮，仍是灰底等宽的代码视图。
         *
         * 只看最后一个点之后的那一段（`docs/v1.2/README` 的「扩展名」不是 `2/README`）；
         * 不猜内容。
         *
         * 多个语种认同一个扩展名时（`.h` 同时属于 C 与 C++）取表里靠前的那个；要按「用户勾了哪些」
         * 来定，用 [resolve]。
         */
        fun forPath(path: String): EditorLanguage? = candidatesFor(path).firstOrNull()

        /**
         * 路径 → 所有认它的语种，按表里的顺序（冲突校验，629）。
         *
         * 目前只有一处冲突：`.h` 既属于 C 也属于 C++（头文件两边都认，谁也不比谁更对）。
         * 表里再出现第二处冲突，`EditorLanguageTest` 会红 —— 先决定顺序再放行。
         */
        fun candidatesFor(path: String): List<EditorLanguage> {
            val fileName = path.substringAfterLast('/').lowercase()
            val ext = fileName.substringAfterLast('.', "")
            return entries.filter { language ->
                fileName in language.fileNames ||
                    // `Dockerfile.dev` 这类：点之前的那一段就是文件名
                    fileName.substringBefore('.') in language.fileNames ||
                    (ext.isNotEmpty() && ext in language.extensions)
            }
        }

        /**
         * 路径 → 实际要高亮的语种：冲突时取第一个**能高亮的**候选（`.h`：两个都能高亮还是 C，只有 C++
         * 能高亮就是 C++）；认不出来或一个都不能高亮返回 null。
         *
         * 「能高亮」= [isUsable]：自己勾着，且前置语种全都勾着（630）。
         */
        fun resolve(path: String, enabled: Set<EditorLanguage>): EditorLanguage? =
            candidatesFor(path).firstOrNull { isUsable(it, enabled) }

        // ───────────── 必然校验：前置语种（630） ─────────────

        /**
         * [language] 的前置语种：它的语法 `include` 的、清单里也带了的语种，递归到底。
         *
         * 缺了前置语种，语法里引用它的那些段落就没有高亮（见 [includes]）：HTML 的 `<style>` / `<script>`、
         * Markdown 的围栏代码块、PHP / Ruby 里嵌的那几种。
         */
        fun prerequisitesOf(language: EditorLanguage): Set<EditorLanguage> {
            val result = LinkedHashSet<EditorLanguage>()
            val queue = ArrayDeque<EditorLanguage>()
            queue.addAll(language.includes)
            while (queue.isNotEmpty()) {
                val next = queue.removeFirst()
                if (result.add(next)) queue.addAll(next.includes)
            }
            return result
        }

        /** 以 [language] 为前置的语种（[prerequisitesOf] 的反向，递归到底）。 */
        fun dependentsOf(language: EditorLanguage): Set<EditorLanguage> {
            val result = LinkedHashSet<EditorLanguage>()
            val queue = ArrayDeque<EditorLanguage>()
            queue.addAll(entries.filter { language in it.includes })
            while (queue.isNotEmpty()) {
                val next = queue.removeFirst()
                if (result.add(next)) queue.addAll(entries.filter { next in it.includes })
            }
            return result
        }

        /** [language] 在 [enabled] 里能不能真的高亮：它自己勾着，**且**它的前置语种全都勾着。 */
        fun isUsable(language: EditorLanguage, enabled: Set<EditorLanguage>): Boolean =
            language in enabled && prerequisitesOf(language).all { it in enabled }

        /**
         * 勾选联动：勾上 [language] = 连它前置的语种一起勾上
         * （用户裁决「开启相应的语言等于开启相应的语言前置高亮」）。
         */
        fun withPrerequisites(enabled: Set<EditorLanguage>, language: EditorLanguage): Set<EditorLanguage> =
            enabled + language + prerequisitesOf(language)

        /** 取消联动：取消 [language] = 连靠它的语种一起取消（它们没了前置就高亮不了）。 */
        fun withoutDependents(enabled: Set<EditorLanguage>, language: EditorLanguage): Set<EditorLanguage> =
            enabled - language - dependentsOf(language)

        /**
         * 把旧的勾选集合收拾成自洽的：关掉「自己勾着、但前置没勾」的语种。
         *
         * 不替用户把前置勾上 —— 用户明确关掉的东西不替他打开。幂等：自洽的集合原样返回。
         */
        fun settle(enabled: Set<EditorLanguage>): Set<EditorLanguage> =
            enabled.filterTo(LinkedHashSet()) { language -> prerequisitesOf(language).all { it in enabled } }
    }
}
