package com.branchbase.ui.repository

/**
 * git 忽略规则的**子集**匹配 —— 本地工作树的目录列表靠它把构建产物挡在外面。
 *
 * 本地管理模式里「文件即路径」的检索基准是**工作树**，而工作树里堆着 `build/`、`.gradle/`、
 * `node_modules/` 这些 git 不纳管的东西：不挡掉，列表会被淹没，用户还会在被忽略的目录里
 * 「新建」一个永远提交不上去的文件。
 *
 * 三处规则文件（各级 `.gitignore`、`.git/info/exclude`、全局忽略）语法相同，共用这一个解析器；
 * 按 git 的优先级收集与合并在 `LocalTree.kt` 的 `ignoreSets`。
 *
 * 支持的写法（够用即可，不追求与 git 逐位一致）：
 * - `#` 注释、空行；`!` 取消忽略（后面的规则盖过前面的）；
 * - 结尾 `/` 只匹配目录；含 `/`（开头或中间）的模式锚定在规则文件所在目录，
 *   否则匹配任意深度下的文件名；
 * - 通配 `*`（不跨 `/`）、`?`、`**`（跨 `/`）、`[...]` 字符类。
 *
 * 不支持：POSIX 字符类（`[[:alpha:]]`）、大小写不敏感匹配。
 */
internal class IgnoreRule(
    val regex: Regex,
    val negated: Boolean,
    val dirOnly: Boolean,
    val anchored: Boolean,
) {
    /** [sub] 是相对 `.gitignore` 所在目录的路径（不带前导 `/`）。 */
    fun matches(sub: String, isDir: Boolean): Boolean {
        if (dirOnly && !isDir) return false
        return if (anchored) regex.matches(sub) else regex.matches(sub.substringAfterLast('/'))
    }
}

/** 一份 `.gitignore` 及其所在目录（仓库内相对路径，空串 = 仓库根）。 */
internal class IgnoreRuleSet(val base: String, val rules: List<IgnoreRule>)

/** 解析一份 `.gitignore` 的文本。 */
internal fun parseIgnoreRules(text: String): List<IgnoreRule> = text.lineSequence().mapNotNull { raw ->
    var pattern = raw.trimEnd()
    if (pattern.isEmpty() || pattern.startsWith("#")) return@mapNotNull null
    val negated = pattern.startsWith("!")
    if (negated) pattern = pattern.substring(1)
    val dirOnly = pattern.endsWith("/")
    if (dirOnly) pattern = pattern.dropLast(1)
    // `\#` / `\!`：转义的首字符按字面量
    if (pattern.startsWith("\\#") || pattern.startsWith("\\!")) pattern = pattern.substring(1)
    // 含 `/`（开头或中间）= 锚定在 `.gitignore` 所在目录；开头那个 `/` 只是「从这里算起」，不参与匹配。
    // `**/` 开头也按锚定处理：它自己就是「任意深度的前缀」（见 [ignoreRegex]）。
    val anchored = pattern.contains('/')
    if (pattern.startsWith("/")) pattern = pattern.substring(1)
    if (pattern.isEmpty()) return@mapNotNull null
    // 写坏的正则（`[a-`、`[z-a]` 之类）不该让整层目录读不出来：这一条作废，其余照常
    val regex = runCatching { ignoreRegex(pattern) }.getOrNull() ?: return@mapNotNull null
    IgnoreRule(
        regex = regex,
        negated = negated,
        dirOnly = dirOnly,
        anchored = anchored,
    )
}.toList()

/**
 * 仓库内相对路径 [relPath] 是否被这批规则忽略。
 *
 * 两层判定：① 祖先目录被忽略 → 里面的东西一律忽略（git 的规则：`!` 也救不回被排除的目录里的文件）；
 * ② 路径本身按「浅 → 深、文件内从上到下」取**最后一条**命中的规则，`!` 取消忽略。
 */
internal fun isIgnored(relPath: String, isDir: Boolean, sets: List<IgnoreRuleSet>): Boolean {
    if (relPath.isEmpty()) return false
    var slash = relPath.indexOf('/')
    while (slash > 0) {
        if (lastMatchIgnores(relPath.substring(0, slash), isDir = true, sets)) return true
        slash = relPath.indexOf('/', slash + 1)
    }
    return lastMatchIgnores(relPath, isDir, sets)
}

private fun lastMatchIgnores(path: String, isDir: Boolean, sets: List<IgnoreRuleSet>): Boolean {
    var ignored = false
    for (set in sets) {
        val sub = when {
            set.base.isEmpty() -> path
            path.startsWith(set.base + "/") -> path.removePrefix(set.base + "/")
            else -> continue
        }
        for (rule in set.rules) {
            if (rule.matches(sub, isDir)) ignored = !rule.negated
        }
    }
    return ignored
}

/** gitignore 模式 → 整串匹配的正则（`/` 永远只由模式里的 `/` 匹配）。 */
private fun ignoreRegex(pattern: String): Regex {
    val sb = StringBuilder()
    var i = 0
    var lastSlashAt = -1
    while (i < pattern.length) {
        val c = pattern[i]
        when {
            c == '\\' && i + 1 < pattern.length -> {
                sb.append(Regex.escape(pattern[i + 1].toString()))
                i++
            }
            c == '*' && i + 1 < pattern.length && pattern[i + 1] == '*' -> {
                val prevSlash = i > 0 && pattern[i - 1] == '/'
                val nextSlash = i + 2 < pattern.length && pattern[i + 2] == '/'
                when {
                    // `**/…`：任意深度的前缀（含零层）
                    nextSlash && !prevSlash -> {
                        sb.append("(?:.*/)?")
                        i += 2
                    }
                    // `…/**/…`：中间零层或多层目录
                    nextSlash && prevSlash && lastSlashAt >= 0 -> {
                        sb.setLength(lastSlashAt)
                        sb.append("/(?:.*/)?")
                        i += 2
                    }
                    else -> {
                        sb.append(".*")
                        i++
                    }
                }
            }
            c == '*' -> sb.append("[^/]*")
            c == '?' -> sb.append("[^/]")
            c == '[' -> {
                val end = pattern.indexOf(']', i + 1)
                // `[!…]` / `[^…]` 取反；类里的 `\` 与 `[` 先转义 / 去掉，免得拼出非法正则
                val raw = if (end < 0) "" else pattern.substring(i + 1, end)
                val negate = raw.startsWith("!") || raw.startsWith("^")
                val body = raw.removePrefix("!").removePrefix("^").replace("\\", "\\\\").replace("[", "")
                if (body.isEmpty()) {
                    sb.append("\\[")
                    if (end >= 0) i = end
                } else {
                    sb.append('[').append(if (negate) "^" else "").append(body).append(']')
                    i = end
                }
            }
            else -> {
                if (c == '/') lastSlashAt = sb.length
                sb.append(Regex.escape(c.toString()))
            }
        }
        i++
    }
    return Regex(sb.toString())
}
