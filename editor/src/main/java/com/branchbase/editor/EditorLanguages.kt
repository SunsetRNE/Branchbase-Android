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
 * ## 匹配与开关（2026-12-28 用户裁决，取代 629 的冲突校验与 630 的前置语种）
 *
 * - 语种**只按文件后缀认**：最后一个点之后的那一段（小写），一个后缀只归一个语种。
 * - 没有后缀的文件只认整名（`Dockerfile` / `Containerfile`）；`Dockerfile.dev` 这类带后缀的不算。
 * - 设置页的开关**只决定**匹配到的文件要不要高亮：关掉 CSS 只是 `.css` 不高亮，不牵连 HTML / PHP / Ruby / Markdown。
 *   语法里嵌的其它语种（HTML 的 `<style>` / `<script>`、Markdown 的围栏块）跟着主语种走 —— [includes] 只决定加载时带上谁。
 *
 * @param scopeName 语法文件里声明的 `scopeName` —— 解析引擎按它找语法，与文件不符就加载不了。
 * @param extensions 小写后缀（不带点）。一个后缀只归一个语种。
 * @param fileNames 没有后缀、只认整名的（`Dockerfile`）。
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
    // 头文件归 C（799 起一个后缀只归一个语种；C++ 的头文件用 `.hpp` / `.hh` / `.hxx` / `.h++`）。
    // 要按 C++ 高亮某个 `.h`，在文件页「更多 → 语法选择」里给这一个文件另选 C++。
    C("C", "source.c", setOf("c", "h")),
    CPP("C++", "source.cpp", setOf("cpp", "cc", "cxx", "hpp", "hh", "hxx", "c++", "h++", "ipp", "inl")),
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
     * 加载这个语种时要一起读进同一个注册表的其它语种。
     *
     * 语法注册表**不会**自己去文件里找被引用的语法：加载 [HTML] 之前不先把 [CSS] 与
     * [JAVASCRIPT] 放进同一个注册表，`<style>` / `<script>` 里的内容就没有高亮（其余照常）。
     * 清单里没带的引用（汇编、GraphQL、jQuery、Haml、Slim……）缺失时只是那一段不高亮。
     *
     * 只管加载，不管开关（799）：这些语种在设置页关不关，都不影响 HTML 文件按 HTML 高亮。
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
         * 路径 → 语种。**只按后缀认**（最后一个点之后的那一段，小写）；没有后缀的文件只认整名。
         * 认不出来返回 null —— 不高亮，仍是灰底等宽的代码视图。
         *
         * 不猜内容，不看目录名里的点（`docs/v1.2/README` 的「后缀」不是 `2/README`），
         * 也不认「点之前那一段是文件名」（`Dockerfile.dev` 的后缀是 `dev`，不是 Dockerfile）。
         */
        fun forPath(path: String): EditorLanguage? {
            val fileName = path.substringAfterLast('/').lowercase()
            val suffix = fileName.substringAfterLast('.', "")
            if (suffix.isEmpty()) return entries.firstOrNull { fileName in it.fileNames }
            return entries.firstOrNull { suffix in it.extensions }
        }

        /**
         * 路径 → 实际要高亮的语种：语种由后缀定死（[forPath]），[enabled] 只决定开不开。
         * 认不出来或这个语种关着返回 null。
         */
        fun resolve(path: String, enabled: Set<EditorLanguage>): EditorLanguage? =
            forPath(path)?.takeIf { it in enabled }
    }
}
