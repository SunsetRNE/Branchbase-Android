package com.branchbase.ui.log

/**
 * 日志脱敏（纯函数，JVM 可测）。
 *
 * ## 为什么在**写日志时**就脱敏，而不是只在导出时
 *
 * 导出的包是主要泄露面（用户会把它发给别人），但内存缓冲、日志页、复制到剪贴板、
 * 以及内部日志文件都是同一批数据。只在导出时清洗，等于把原文留在其它四个出口上。
 * 因此 [LogManager.log] 在入队前调用 [redactMessage] —— 内存 / 文件 / 导出 / 复制
 * 天然都是脱敏后的副本；导出时再跑一次 [redact] 作为旧版本残留与防御性兜底。
 *
 * ## 规则（顺序有意义）
 *
 * 1. `/user` 响应体、OAuth 刷新失败响应体：**整段 JSON 替换**（里面可能有 login/email/
 *    token；保留状态码与错误码，这些才是排障需要的）；
 * 2. GitHub token（`ghp_` / `gho_` / `ghu_` / `ghs_` / `ghr_` / `github_pat_`）；
 * 3. `Authorization:` / `Bearer` / `token <x>`；
 * 4. JSON 里的凭据字段（access_token / refresh_token / client_secret / password /
 *    token / authorization / cookie / api_key / email）；
 * 5. query / form 里的凭据字段与 `user_session` / `_gh_sess`；
 * 6. `Cookie` / `Set-Cookie` 整行；
 * 7. 本机绝对路径（`/data/…`、`/storage/…`）—— 私有仓库的本地路径就藏在里面；
 * 8. 标了「私有」的行里的 `owner/repo` 片段；
 * 9. 搜索词（`?q=`、`"query":`、`搜索「…」`）。
 *
 * **不脱敏**正常日志：错误码、状态码、tag、页面名、条数、耗时都保留 —— 脱敏不能把
 * 排障信息一起洗掉。所有替换都写成 `<REDACTED:…>` 形式，便于一眼看出「这里本来有值」。
 */
internal object LogRedactor {

    /** 快速判据：命中不了这些词的行原样返回（避免每条 UI 日志都跑十几条正则）。 */
    private val MARKERS = listOf(
        "token", "cookie", "authorization", "ghp_", "gho_", "ghu_", "ghs_", "ghr_",
        "github_pat_", "password", "secret", "api_key", "apikey", "user_session",
        "_gh_sess", "/user", "私有", "private", "q=", "\"query\"", "/data/", "/storage/",
    )

    /** 单条日志的入口：没有可疑词就原样返回，避免在所有日志路径上付正则成本。 */
    fun redactMessage(message: String): String {
        if (message.isEmpty()) return message
        val lower = message.lowercase()
        if (MARKERS.none { lower.contains(it) }) return message
        return redact(message)
    }

    /** 整段文本（文件 / 导出）逐行脱敏，保证行数与换行结构不变。 */
    fun redact(text: String): String {
        if (text.isEmpty()) return text
        return text.split('\n').joinToString("\n") { redactLine(it) }
    }

    // ── 规则 ──
    // 说明：全部用 `Regex.replace`，替换值里不含 `$`，不会被当成反向引用。

    private val REFRESH_BODY = Regex(
        """(?i)(/login/oauth/access_token[^\n]*?失败[^{]*)(\{.*\})\s*$""",
    )
    private val USER_BODY = Regex(
        """(?i)(\bGET\s+/user\b[^{\n]*)(\{.*\})\s*$""",
    )
    private val GITHUB_TOKEN = Regex(
        """\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b""",
    )
    private val AUTH_HEADER = Regex(
        """(?i)\b(authorization\s*:\s*(?:bearer|token|basic)\s+)[^\s,;]+""",
    )
    private val BEARER = Regex("""(?i)\b(bearer)\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val TOKEN_WORD = Regex("""(?i)\b(token)\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val JSON_SECRET = Regex(
        """(?i)"(access_token|refresh_token|client_secret|password|token|authorization|cookie|api[_-]?key|email)"\s*:\s*"[^"]*"""",
    )
    private val QUERY_SECRET = Regex(
        """(?i)([?&](?:access_token|refresh_token|client_secret|code_verifier|api[_-]?key|password|user_session|_gh_sess|token)=)[^&\s"'#]+""",
    )
    private val COOKIE_HEADER = Regex("""(?i)\b(cookie|set-cookie)\s*:\s*[^\n]+""")
    private val ABS_PATH = Regex("""(?<![\w.])/(?:data|storage)/[^\s"',;)\]}]+""")
    private val REPO_SLUG = Regex("""(?<![\w/.-])([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)(?![\w/.-])""")
    private val SEARCH_Q = Regex("""(?i)([?&]q=)[^&\s]+""")
    private val SEARCH_JSON = Regex("""(?i)("query"\s*:\s*)"[^"]*"""")
    private val SEARCH_CN = Regex("""(搜索[「"])([^」"]+)([」"])""")

    private fun redactLine(line: String): String {
        var out = line

        // ① 整段响应体：先换掉，避免里面的字段规则逐条匹配
        out = REFRESH_BODY.replace(out) { m -> m.groupValues[1] + "<REDACTED:BODY>" }
        out = USER_BODY.replace(out) { m -> m.groupValues[1] + "<REDACTED:USER>" }

        // ② token 的几种常见写法
        out = GITHUB_TOKEN.replace(out, "<REDACTED:TOKEN>")
        out = AUTH_HEADER.replace(out) { m -> m.groupValues[1] + "<REDACTED:TOKEN>" }
        out = BEARER.replace(out) { m -> m.groupValues[1] + " <REDACTED:TOKEN>" }
        out = TOKEN_WORD.replace(out) { m -> m.groupValues[1] + " <REDACTED:TOKEN>" }

        // ③ JSON / query / cookie 里的凭据字段
        out = JSON_SECRET.replace(out) { m -> "\"${m.groupValues[1]}\":\"<REDACTED>\"" }
        out = QUERY_SECRET.replace(out) { m -> m.groupValues[1] + "<REDACTED>" }
        out = COOKIE_HEADER.replace(out) { m -> m.groupValues[1] + ": <REDACTED>" }

        // ④ 本机绝对路径（私有仓库的本地路径）
        out = ABS_PATH.replace(out, "<REDACTED:PATH>")

        // ⑤ 标了「私有」的行里的 owner/repo
        if (out.contains("私有", ignoreCase = true) || out.contains("private", ignoreCase = true)) {
            out = REPO_SLUG.replace(out, "<REDACTED:REPO>")
        }

        // ⑥ 搜索词
        out = SEARCH_Q.replace(out) { m -> m.groupValues[1] + "<REDACTED:SEARCH>" }
        out = SEARCH_JSON.replace(out) { m -> m.groupValues[1] + "\"<REDACTED:SEARCH>\"" }
        out = SEARCH_CN.replace(out) { m -> m.groupValues[1] + "<REDACTED:SEARCH>" + m.groupValues[3] }

        return out
    }
}
