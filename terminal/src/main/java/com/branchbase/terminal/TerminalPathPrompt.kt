package com.branchbase.terminal

import java.io.File

/**
 * 路径提示符的 Kotlin 侧：与 shell 侧（`terminal/src/main/assets/terminal_mkshrc`）是同一套规则。
 *
 * ## 为什么有两处实现
 *
 * 终端里的提示符只能由 shell 自己算 —— mksh 要用它算光标位置，敲字时的每次重画都离不开；
 * 而会话浮窗、通知里的路径由 App 算。两边按同一份用例 `app/src/test/resources/prompt-cases.json` 对齐
 * （Kotlin 这边由 `TerminalPathPromptTest` 跑，shell 那边的对照实验在工作区的 `mksh-lab.py`）。
 *
 * ## 规则（与 rc 文件头部注释一致）
 *
 * - 段：退出码（仅失败时）→ 路径 → 分支（仅仓库里）→ `$`
 * - 预算：终端里是「列数 − [RESERVED_INPUT_COLUMNS]」，最少 [MIN_BUDGET]；浮窗 / 通知由调用方给
 * - 让路顺序：路径中间段缩首字符 → 仓库根之前换 `...` → 去分支 → 只留末段 → 去退出码 → 末段截断。末段永远保留
 * - 宽度：非 ASCII 字符按 2 列算（中文正好 2 列；带重音的字母、省略号实际 1 列，按 2 算只是让提示符短一点）
 * - 颜色只表意：[Role.EXIT_CODE] 与失败时的 [Role.PROMPT] 是出错、成功时的 [Role.PROMPT] 是正常、
 *   [Role.BRANCH] 是分支、[Role.REPO_ROOT] 是仓库根、[Role.ELISION] 是被省掉的前缀
 *
 * ## 已知边界
 *
 * - 4 字节字符（emoji）：mksh R59 按字节算宽度、终端按 2 列画，两边对不上，shell 侧不做处理；
 *   这边按 2 列算，所以浮窗 / 通知里的 emoji 路径可能比预算宽一点。
 * - mksh 不在 UTF 模式时（`asciiOnly = true`）路径里的非 ASCII 字符按段换成 `?`，与 shell 侧一致。
 */
object TerminalPathPrompt {

    /** 终端提示符给输入留的列数。 */
    const val RESERVED_INPUT_COLUMNS = 20

    /** 预算下限：再窄的终端也至少给提示符这么多列。 */
    const val MIN_BUDGET = 14

    /** 终端提示符的宽度预算（列）。 */
    fun terminalBudget(columns: Int): Int = maxOf(columns - RESERVED_INPUT_COLUMNS, MIN_BUDGET)

    /** 一段提示符里各个部分的角色（界面按语义上色用）。 */
    enum class Role { EXIT_CODE, PATH, ELISION, REPO_ROOT, BRANCH, PROMPT }

    /** 提示符里的一小段：文字 + 角色。 */
    data class Span(val text: String, val role: Role)

    /** 算好的一段提示符。 */
    data class Prompt(
        val spans: List<Span>,
        /** 纯文本（不含颜色），例如 `130 .../java $ `。 */
        val text: String,
        /** 路径段（不含分支与提示符字符），例如 `.../java`。 */
        val path: String,
        /** 退出码段；没有（成功或被让掉）为 `null`。 */
        val exitCode: String?,
        /** 分支段；不在仓库里或被让掉为 `null`。 */
        val branch: String?,
        /** 路径压缩到第几级：0 完整，1 中间段缩首字符，2 仓库根之前换 `...`，3 只留末段，4 末段截断。 */
        val level: Int,
    )

    /** 终端提示符（与 shell 侧逐字一致）。[columns] 是终端列数。 */
    fun prompt(
        cwd: String,
        home: String,
        repoRoot: String?,
        branch: String?,
        exitCode: Int,
        columns: Int,
        asciiOnly: Boolean = false,
    ): Prompt = build(
        cwd = cwd,
        home = home,
        repoRoot = repoRoot,
        branch = branch,
        code = exitCode.takeIf { it != 0 }?.toString(),
        budget = terminalBudget(columns),
        asciiOnly = asciiOnly,
        withChar = true,
    )

    /**
     * 给会话浮窗 / 通知用：只有路径与分支（没有退出码与 `$`），[budget] 是这两段的总列数上限。
     */
    fun label(
        cwd: String,
        home: String,
        repoRoot: String?,
        branch: String?,
        budget: Int,
        asciiOnly: Boolean = false,
    ): Prompt = build(
        cwd = cwd,
        home = home,
        repoRoot = repoRoot,
        branch = branch,
        code = null,
        budget = maxOf(budget, MIN_BUDGET),
        asciiOnly = asciiOnly,
        withChar = false,
    )

    /**
     * 给会话浮窗 / 通知用：自己从文件系统里找出仓库根与分支，按 [budget] 算出「路径 + 分支」的标签。
     */
    fun location(cwd: String, home: String, budget: Int): Prompt {
        val root = repoRoot(cwd)
        return label(cwd, home, root, root?.let { branch(it) }, budget)
    }

    /**
     * 把 [cwd] 换成以 [home] 为前缀的写法：内核在 `/proc/<pid>/cwd` 里报告的路径可能走的是另一个挂载点，
     * 与 [home] 是同一个目录的另一种写法（安卓上 `/data/user/0/<包>` 与 `/data/data/<包>` 就是这样），
     * 直接比字符串认不出家目录、`~` 替换不了。
     *
     * 做法：从 [cwd] 最长的前缀起，逐级问 [isSameDirectory]「这一段是不是就是 [home]」，是就把它换成 [home]。
     * [cwd] 本来就在 [home] 下面时原样返回；找不到时也原样返回。
     */
    fun underHome(cwd: String, home: String, isSameDirectory: (String, String) -> Boolean): String {
        if (home.isEmpty() || home == "/") return cwd
        if (cwd == home || cwd.startsWith("$home/")) return cwd
        if (isSameDirectory(cwd, home)) return home
        var prefix = cwd
        while (prefix.isNotEmpty() && prefix != "/") {
            val cut = prefix.lastIndexOf('/')
            if (cut <= 0) break
            prefix = prefix.substring(0, cut)
            if (isSameDirectory(prefix, home)) return if (prefix.length == cwd.length) home else home + cwd.substring(prefix.length)
        }
        return cwd
    }

    /** 从 [cwd] 往上找 `.git`（目录或文件）；没有就是 `null`。根目录 `/` 自己不看。 */
    fun repoRoot(cwd: String): String? {
        var dir = cwd
        while (dir.isNotEmpty() && dir != "/") {
            if (File(dir, ".git").exists()) return dir
            dir = dir.substringBeforeLast('/', "")
        }
        return null
    }

    /**
     * 仓库当前的分支名：读 `.git/HEAD`；游离 HEAD 给哈希的前 8 位。
     *
     * 工作树与子模块的 `.git` 是文件，里面一行 `gitdir: <路径>`（相对路径按仓库根算），先跟着它走。
     */
    fun branch(repoRoot: String): String? {
        var gitDir = File(repoRoot, ".git")
        if (gitDir.isFile) {
            val line = readFirstLine(gitDir) ?: return null
            if (line.startsWith("gitdir:")) {
                val target = line.removePrefix("gitdir:").removePrefix(" ")
                gitDir = if (target.startsWith("/")) File(target) else File(repoRoot, target)
            }
        }
        val head = readFirstLine(File(gitDir, "HEAD")) ?: return null
        return when {
            head.startsWith("ref: refs/heads/") -> head.removePrefix("ref: refs/heads/")
            head.startsWith("ref: ") -> head.removePrefix("ref: ")
            head.isNotEmpty() -> head.take(8)
            else -> null
        }
    }

    /** 显示宽度：非 ASCII 字符按 2 列算。 */
    fun displayWidth(text: String): Int {
        var width = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            width += if (codePoint > 0x7e) 2 else 1
            index += Character.charCount(codePoint)
        }
        return width
    }

    private fun build(
        cwd: String,
        home: String,
        repoRoot: String?,
        branch: String?,
        code: String?,
        budget: Int,
        asciiOnly: Boolean,
        withChar: Boolean,
    ): Prompt {
        val segments = prepare(cwd, home, asciiOnly).split('/')
        val last = segments.size - 1
        // 仓库根是第几个段：它的 `~` 形式里有几个斜杠就是第几段（家目录之外的第一段是空的根）。
        val repoIndex = repoRoot?.let { prepare(it, home, asciiOnly).count { ch -> ch == '/' } } ?: -1

        // [boldRepo]：这一级里还留着仓库根那一段（0–2 级留着，3 级只剩末段）
        fun partsOf(segments: List<String>, abbreviated: Boolean, keepFrom: Int, boldRepo: Boolean): List<Pair<String, Role>> {
            val parts = mutableListOf<Pair<String, Role>>()
            if (keepFrom > 0) parts += ELISION to Role.ELISION
            segments.forEachIndexed { index, segment ->
                if (index < keepFrom) return@forEachIndexed
                val text = if (abbreviated && index != 0 && index != last && index != repoIndex) segment.take(1) else segment
                val role = if (boldRepo && index == repoIndex) Role.REPO_ROOT else Role.PATH
                parts += text to role
            }
            return parts
        }

        // 0–2 级按顺序试；每一级都带着仓库根（没有仓库时第 2 级就是「只留末段」）
        val head = mutableListOf(0 to partsOf(segments, abbreviated = false, keepFrom = 0, boldRepo = true))
        val abbreviated = partsOf(segments, abbreviated = true, keepFrom = 0, boldRepo = true)
        if (abbreviated != head[0].second) head += 1 to abbreviated
        if (repoIndex > 0) head += 2 to partsOf(segments, abbreviated = false, keepFrom = repoIndex, boldRepo = true)
        else if (repoIndex < 0) head += 2 to partsOf(segments, abbreviated = false, keepFrom = last, boldRepo = false)
        val onlyLast = partsOf(segments, abbreviated = false, keepFrom = last, boldRepo = false)

        val tail = if (withChar) 3 else 0

        fun width(parts: List<Pair<String, Role>>, code: String?, branch: String?): Int {
            var total = displayWidth(parts.joinToString("/") { it.first }) + tail
            if (!code.isNullOrEmpty()) total += displayWidth(code) + 1
            if (!branch.isNullOrEmpty()) total += displayWidth(branch) + 3
            return total
        }

        fun render(parts: List<Pair<String, Role>>, code: String?, branch: String?, level: Int): Prompt {
            val spans = mutableListOf<Span>()
            if (!code.isNullOrEmpty()) {
                spans += Span(code, Role.EXIT_CODE)
                spans += Span(" ", Role.PATH)
            }
            parts.forEachIndexed { index, (text, role) ->
                if (index > 0) spans += Span("/", Role.PATH)
                spans += Span(text, role)
            }
            if (!branch.isNullOrEmpty()) {
                spans += Span(" (", Role.PATH)
                spans += Span(branch, Role.BRANCH)
                spans += Span(")", Role.PATH)
            }
            if (withChar) spans += Span(" $ ", Role.PROMPT)
            return Prompt(
                spans = spans,
                text = spans.joinToString("") { it.text },
                path = parts.joinToString("/") { it.first },
                exitCode = code?.takeIf { it.isNotEmpty() },
                branch = branch?.takeIf { it.isNotEmpty() },
                level = level,
            )
        }

        head.forEach { (level, parts) ->
            if (width(parts, code, branch) <= budget) return render(parts, code, branch, level)
        }
        head.forEach { (level, parts) ->
            if (width(parts, code, null) <= budget) return render(parts, code, null, level)
        }
        if (width(onlyLast, code, null) <= budget) return render(onlyLast, code, null, 3)
        if (width(onlyLast, null, null) <= budget) return render(onlyLast, null, null, 3)
        // 末段截断：「...」加斜杠占 4 列，剩下的给末段的尾巴
        val keep = maxOf(budget - tail - 4, 1)
        var tailText = segments[last]
        while (tailText.isNotEmpty() && displayWidth(tailText) > keep) tailText = tailText.drop(1)
        return render(listOf(ELISION to Role.ELISION, tailText to Role.PATH), null, null, 4)
    }

    /** `$HOME` 换成 `~`；[asciiOnly] 时每一段连续的非 ASCII 字符换成一个 `?`。 */
    private fun prepare(path: String, home: String, asciiOnly: Boolean): String {
        val tilde = when {
            path == home -> "~"
            path.startsWith("$home/") -> "~" + path.removePrefix(home)
            else -> path
        }
        return if (asciiOnly) NON_ASCII.replace(tilde, "?") else tilde
    }

    private fun readFirstLine(file: File): String? = runCatching { file.useLines { it.firstOrNull() } }.getOrNull()

    private const val ELISION = "..."
    private val NON_ASCII = Regex("[^\\x20-\\x7e]+")
}
