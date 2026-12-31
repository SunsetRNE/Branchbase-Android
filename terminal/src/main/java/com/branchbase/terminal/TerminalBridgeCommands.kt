package com.branchbase.terminal

import kotlinx.coroutines.CancellationException

/** 一条响应：退出码 + 正文（成功给标准输出，失败给标准错误）。 */
data class TerminalBridgeReply(val exitCode: Int, val body: String)

/**
 * 本机动作（剪贴板 / 通知 / 前台状态）。
 *
 * 抽成接口只是为了命令层能在 JVM 里单测；实现见 `TerminalBridgeLocal`（要碰 Android 的系统服务）。
 */
interface TerminalBridgeLocalActions {
    /** 应用有没有拿到焦点的界面（读剪贴板与 `open` 需要）。 */
    fun isFocused(): Boolean

    /** 此刻拿到焦点的 Activity（`open` 借它的上下文发起启动）；没有时为 `null`。 */
    fun focusedActivity(): android.app.Activity?

    /** 剪贴板里的文本；`null` = 读不到。 */
    fun clipGet(): String?

    fun clipSet(text: String)

    /** 发一条通知；`false` = 通知权限没给（系统会静默丢掉）。 */
    fun notify(title: String?, text: String): Boolean
}

/**
 * 能力桥的命令层（纯 Kotlin）：认参数、调端口、出文案。
 *
 * - **只读 + 本机动作**：`repo` / `issue` / `pr` 的 list 与 view、`task list`、`clip` 读写、`notify`、`open`；
 *   没有任何一条会改远端数据。
 * - **两种输出**：默认给人看的文本；`--json` 给脚本看 —— 列表是**每行一个对象**（JSON Lines，好用 grep / awk 处理），
 *   单条是一个两格缩进的对象。
 * - **错误**永远是 `{"error":{"code":…,"message":…}}`（走标准错误、退出码非 0），脚本按 `code` 分支。
 * - 命令行的文案**不本地化**：终端里 `LANG` 恒为 `en_US.UTF-8`，而且这些输出主要给脚本与 Agent 消费
 *   （见 `docs/specs/terminal-design.md` §5.8）。
 */
object TerminalBridgeCommands {

    private const val DEFAULT_LIMIT = 30
    private const val MAX_LIMIT = 100
    private const val TEXT_LIMIT = 120
    private val REPO = Regex("([A-Za-z0-9._-]+)/([A-Za-z0-9._-]+)")

    private val USAGE: Map<String, String> = linkedMapOf(
        "repo" to "repo list [--limit N] [--json] | repo view <owner/name> [--json]",
        "issue" to "issue list <owner/name> [--state open|closed|all] [--limit N] [--json] | " +
            "issue view <owner/name> <number> [--json]",
        "pr" to "pr list <owner/name> [--state open|closed|all] [--limit N] [--json] | " +
            "pr view <owner/name> <number> [--json]",
        "task" to "task list [--json]",
        "clip" to "clip get [--json] | clip set <text> [--json]",
        "notify" to "notify [--title T] <text…> [--json]",
        "open" to "open <url> [--json]",
        "bridge" to "bridge help [--json]",
    )

    private val HELP_TEXT: String = """
        Branchbase bridge: the app's own capabilities, driven from the shell.
        Read-only and local actions only; nothing here changes data on the remote.

        usage: <command> [subcommand] [options]

        repo list [--limit N] [--json]
            your repositories (up to 100, in the order the app lists them)
        repo view <owner/name> [--json]
        issue list <owner/name> [--state open|closed|all] [--limit N] [--json]
            default state: open
        issue view <owner/name> <number> [--json]
        pr list <owner/name> [--state open|closed|all] [--limit N] [--json]
            default state: open
        pr view <owner/name> <number> [--json]
        task list [--json]
            task records of the current account
        clip get [--json]
        clip set <text> [--json]
            with no text, reads standard input
        notify [--title T] <text…> [--json]
        open <url> [--json]
            http(s) only; the app must be on screen
        bridge help [--json]
            this text; with --json, the command list as JSON

        output: text by default; --json prints JSON (lists: one object per line; views: one object).
        errors: {"error":{"code":…,"message":…}} on standard error, with exit status
                2 usage · 3 not found · 4 sign-in required · 5 unavailable · 6 bridge · 1 other.
    """.trimIndent()

    /**
     * 跑一条命令。**不会抛异常**（协程取消除外）：所有失败都折成一条错误响应。
     *
     * @param host 壳注入的能力；`null` = 这条命令要的能力没装（回 `BRIDGE_UNAVAILABLE`）。
     */
    suspend fun run(
        command: String,
        args: List<String>,
        host: TerminalBridgeHost?,
        local: TerminalBridgeLocalActions,
    ): TerminalBridgeReply = try {
        dispatch(command, args, host, local)
    } catch (e: TerminalBridgeException) {
        TerminalBridgeReply(e.exitCode, terminalBridgeErrorBody(e.code, e.message ?: e.code))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        TerminalBridgeReply(
            TerminalBridgeExit.FAILED,
            terminalBridgeErrorBody(TerminalBridgeErrorCode.INTERNAL, "internal error: ${e.javaClass.simpleName}"),
        )
    }

    private suspend fun dispatch(
        command: String,
        args: List<String>,
        host: TerminalBridgeHost?,
        local: TerminalBridgeLocalActions,
    ): TerminalBridgeReply {
        // `bridge`（不带参数或带 help）就是帮助：分发器没有参数时发的也是 help
        if (command == "help" || command == "bridge") return help(BridgeArgs.parse(args).json)
        val usage = USAGE[command] ?: throw usageError("unknown command: $command (try: bridge help)", null)
        val parsed = try {
            BridgeArgs.parse(args)
        } catch (e: UsageError) {
            throw usageError(e.reason, usage)
        }
        if (parsed.help) return TerminalBridgeReply(TerminalBridgeExit.OK, "usage: $usage")
        return when (command) {
            "repo" -> repo(parsed, requireHost(host), usage)
            "issue" -> issue(parsed, requireHost(host), usage)
            "pr" -> pull(parsed, requireHost(host), usage)
            "task" -> task(parsed, requireHost(host), usage)
            "clip" -> clip(parsed, local, usage)
            "notify" -> notify(parsed, local, usage)
            else -> open(parsed, requireHost(host), local, usage)
        }
    }

    private fun requireHost(host: TerminalBridgeHost?): TerminalBridgeHost = host ?: throw TerminalBridgeException(
        TerminalBridgeErrorCode.UNAVAILABLE,
        "the app has not installed its bridge capabilities",
        TerminalBridgeExit.BRIDGE,
    )

    private fun help(json: Boolean): TerminalBridgeReply = if (json) {
        TerminalBridgeReply(
            TerminalBridgeExit.OK,
            BridgeJson.pretty(
                mapOf("commands" to USAGE.map { (name, usage) -> mapOf("name" to name, "usage" to usage) }),
            ),
        )
    } else {
        TerminalBridgeReply(TerminalBridgeExit.OK, HELP_TEXT)
    }

    // ───────────────── 命令 ─────────────────

    private suspend fun repo(args: BridgeArgs, host: TerminalBridgeHost, usage: String): TerminalBridgeReply =
        when (args.subcommand(listOf("list", "view"), usage)) {
            "list" -> {
                args.allowOnly("limit", usage = usage)
                args.noMorePositionals(usage)
                val rows = host.repoList(args.limit(usage))
                val nameWidth = rows.maxOfOrNull { it.fullName.length }?.coerceAtMost(48) ?: 0
                listReply(args.json, rows.map(::repoJson), rows.map { repoLine(it, nameWidth) })
            }
            else -> {
                args.allowOnly(usage = usage)
                val (owner, name) = args.repo(usage)
                args.noMorePositionals(usage, expected = 1)
                val detail = host.repoView(owner, name)
                singleReply(args.json, repoDetailJson(detail), repoDetailText(detail))
            }
        }

    private suspend fun issue(args: BridgeArgs, host: TerminalBridgeHost, usage: String): TerminalBridgeReply =
        when (args.subcommand(listOf("list", "view"), usage)) {
            "list" -> {
                args.allowOnly("state", "limit", usage = usage)
                val (owner, name) = args.repo(usage)
                args.noMorePositionals(usage, expected = 1)
                val rows = host.issueList(owner, name, args.state(usage), args.limit(usage))
                val numberWidth = rows.maxOfOrNull { it.number.toString().length } ?: 0
                val authorWidth = rows.maxOfOrNull { it.author.length }?.coerceAtMost(20) ?: 0
                listReply(
                    args.json,
                    rows.map(::issueJson),
                    rows.map { issueLine(it, numberWidth, authorWidth) },
                )
            }
            else -> {
                args.allowOnly(usage = usage)
                val (owner, name) = args.repo(usage)
                val number = args.number(usage)
                args.noMorePositionals(usage, expected = 2)
                val detail = host.issueView(owner, name, number)
                singleReply(args.json, issueDetailJson(detail), issueDetailText(detail))
            }
        }

    private suspend fun pull(args: BridgeArgs, host: TerminalBridgeHost, usage: String): TerminalBridgeReply =
        when (args.subcommand(listOf("list", "view"), usage)) {
            "list" -> {
                args.allowOnly("state", "limit", usage = usage)
                val (owner, name) = args.repo(usage)
                args.noMorePositionals(usage, expected = 1)
                val rows = host.pullList(owner, name, args.state(usage), args.limit(usage))
                val numberWidth = rows.maxOfOrNull { it.number.toString().length } ?: 0
                val authorWidth = rows.maxOfOrNull { it.author.length }?.coerceAtMost(20) ?: 0
                listReply(args.json, rows.map(::pullJson), rows.map { pullLine(it, numberWidth, authorWidth) })
            }
            else -> {
                args.allowOnly(usage = usage)
                val (owner, name) = args.repo(usage)
                val number = args.number(usage)
                args.noMorePositionals(usage, expected = 2)
                val detail = host.pullView(owner, name, number)
                singleReply(args.json, pullDetailJson(detail), pullDetailText(detail))
            }
        }

    private suspend fun task(args: BridgeArgs, host: TerminalBridgeHost, usage: String): TerminalBridgeReply {
        args.subcommand(listOf("list"), usage)
        args.allowOnly(usage = usage)
        args.noMorePositionals(usage)
        val rows = host.taskList()
        val idWidth = rows.maxOfOrNull { it.id.toString().length } ?: 0
        val kindWidth = rows.maxOfOrNull { it.kind.length }?.coerceAtMost(10) ?: 0
        return listReply(args.json, rows.map(::taskJson), rows.map { taskLine(it, idWidth, kindWidth) })
    }

    private fun clip(args: BridgeArgs, local: TerminalBridgeLocalActions, usage: String): TerminalBridgeReply =
        when (args.subcommand(listOf("get", "set"), usage)) {
            "get" -> {
                args.allowOnly(usage = usage)
                args.noMorePositionals(usage)
                if (!local.isFocused()) throw TerminalBridgeException(
                    TerminalBridgeErrorCode.NOT_FOREGROUND,
                    "the app is not on screen: Android only lets a focused app read the clipboard",
                    TerminalBridgeExit.UNAVAILABLE,
                )
                val text = local.clipGet() ?: throw TerminalBridgeException(
                    TerminalBridgeErrorCode.CLIPBOARD_EMPTY,
                    "the clipboard is empty or does not hold text",
                )
                singleReply(args.json, mapOf("text" to text), text)
            }
            else -> {
                args.allowOnly(usage = usage)
                val text = args.rest.firstOrNull() ?: throw usageError("missing <text>", usage)
                args.noMorePositionals(usage, expected = 1)
                local.clipSet(text)
                doneReply(args.json)
            }
        }

    private fun notify(args: BridgeArgs, local: TerminalBridgeLocalActions, usage: String): TerminalBridgeReply {
        args.allowOnly("title", usage = usage)
        val text = args.positionals.joinToString(" ")
        if (text.isBlank()) throw usageError("missing <text>", usage)
        if (!local.notify(args.options["title"], text)) throw TerminalBridgeException(
            TerminalBridgeErrorCode.NOTIFICATION_DENIED,
            "notifications are not allowed for this app (open the terminal once to grant)",
            TerminalBridgeExit.UNAVAILABLE,
        )
        return doneReply(args.json)
    }

    private suspend fun open(
        args: BridgeArgs,
        host: TerminalBridgeHost,
        local: TerminalBridgeLocalActions,
        usage: String,
    ): TerminalBridgeReply {
        args.allowOnly(usage = usage)
        val url = args.positionals.firstOrNull() ?: throw usageError("missing <url>", usage)
        args.noMorePositionals(usage, expected = 1)
        // 要的是「拿到焦点」而不只是「可见」：被别的窗口盖住时（系统弹窗、分屏里没焦点的那半边）启动请求
        // 要么被静默拦下、要么被厂商弹确认框，命令却会以为成功了 —— 不如如实报错。
        if (!local.isFocused()) throw TerminalBridgeException(
            TerminalBridgeErrorCode.NOT_FOREGROUND,
            "the app is not in front: Android blocks apps in the background from opening windows",
            TerminalBridgeExit.UNAVAILABLE,
        )
        host.open(url)
        return doneReply(args.json)
    }

    // ───────────────── 参数 ─────────────────

    private class UsageError(val reason: String) : Exception()

    /**
     * 命令行参数：`--json` / `--help`、带值的长选项（`--state open` 或 `--state=open`）、位置参数。
     *
     * `--` 之后全部按位置参数算（给以 `-` 开头的值用）；单个 `-` 也是位置参数。
     */
    private class BridgeArgs private constructor(
        val json: Boolean,
        val help: Boolean,
        val options: Map<String, String>,
        val positionals: List<String>,
    ) {
        /** 位置参数去掉第一个（子命令）。 */
        val rest: List<String> get() = positionals.drop(1)

        companion object {
            private val VALUE_OPTIONS = setOf("state", "limit", "title")

            fun parse(args: List<String>): BridgeArgs {
                var json = false
                var help = false
                var flagsDone = false
                val options = LinkedHashMap<String, String>()
                val positionals = ArrayList<String>()
                var i = 0
                while (i < args.size) {
                    val arg = args[i]
                    when {
                        flagsDone || arg == "-" || !arg.startsWith("--") -> positionals += arg
                        arg == "--" -> flagsDone = true
                        arg == "--json" -> json = true
                        arg == "--help" -> help = true
                        else -> {
                            val name = arg.removePrefix("--").substringBefore('=')
                            if (name !in VALUE_OPTIONS) throw UsageError("unknown option: $arg")
                            val value = if (arg.contains('=')) {
                                arg.substringAfter('=')
                            } else {
                                i++
                                args.getOrNull(i) ?: throw UsageError("option $arg needs a value")
                            }
                            options[name] = value
                        }
                    }
                    i++
                }
                return BridgeArgs(json, help, options, positionals)
            }
        }

        fun subcommand(allowed: List<String>, usage: String): String {
            val sub = positionals.firstOrNull() ?: throw usageError("missing subcommand", usage)
            if (sub !in allowed) throw usageError("unknown subcommand: $sub", usage)
            return sub
        }

        fun allowOnly(vararg allowed: String, usage: String) {
            val unknown = options.keys.firstOrNull { it !in allowed } ?: return
            throw usageError("unknown option: --$unknown", usage)
        }

        /**
         * 位置参数是否多出来了：[expected] 是这条子命令已经用掉的位置参数个数
         * （`view` 用了 `owner/name` + 编号两个，`list` 用了 `owner/name` 一个，其余为零）。
         */
        fun noMorePositionals(usage: String, expected: Int = 0) {
            val extra = rest.getOrNull(expected) ?: return
            throw usageError("unexpected argument: $extra", usage)
        }

        fun limit(usage: String): Int {
            val raw = options["limit"] ?: return DEFAULT_LIMIT
            return raw.toIntOrNull()?.takeIf { it in 1..MAX_LIMIT }
                ?: throw usageError("--limit must be a number from 1 to $MAX_LIMIT", usage)
        }

        fun state(usage: String): BridgeListState {
            val raw = options["state"] ?: return BridgeListState.OPEN
            return BridgeListState.of(raw) ?: throw usageError("--state must be open, closed or all", usage)
        }

        fun repo(usage: String): Pair<String, String> {
            val raw = rest.firstOrNull() ?: throw usageError("missing <owner/name>", usage)
            val match = REPO.matchEntire(raw)
                ?: throw usageError("invalid repository: $raw (expected owner/name)", usage)
            return match.groupValues[1] to match.groupValues[2]
        }

        fun number(usage: String): Long {
            val raw = rest.getOrNull(1) ?: throw usageError("missing <number>", usage)
            return raw.toLongOrNull()?.takeIf { it > 0 } ?: throw usageError("invalid number: $raw", usage)
        }
    }

    private fun usageError(reason: String, usage: String?): TerminalBridgeException = TerminalBridgeException(
        TerminalBridgeErrorCode.USAGE,
        if (usage == null) reason else "$reason (usage: $usage)",
        TerminalBridgeExit.USAGE,
    )

    // ───────────────── 输出 ─────────────────

    private fun listReply(json: Boolean, rows: List<Map<String, Any?>>, lines: List<String>): TerminalBridgeReply =
        TerminalBridgeReply(
            TerminalBridgeExit.OK,
            if (json) BridgeJson.lines(rows) else lines.joinToString("\n").trimEnd(),
        )

    private fun singleReply(json: Boolean, row: Map<String, Any?>, text: String): TerminalBridgeReply =
        TerminalBridgeReply(TerminalBridgeExit.OK, if (json) BridgeJson.pretty(row) else text)

    /** 做完了、没东西可说的动作（`clip set` / `notify` / `open`）：文本模式不打印，JSON 模式给 `{"ok":true}`。 */
    private fun doneReply(json: Boolean): TerminalBridgeReply =
        TerminalBridgeReply(TerminalBridgeExit.OK, if (json) BridgeJson.encode(mapOf("ok" to true)) else "")

    private fun repoJson(r: BridgeRepo): Map<String, Any?> = mapOf(
        "full_name" to r.fullName,
        "description" to r.description,
        "private" to r.isPrivate,
        "language" to r.language,
        "stargazers_count" to r.stars,
        "forks_count" to r.forks,
    )

    private fun repoDetailJson(d: BridgeRepoDetail): Map<String, Any?> = mapOf(
        "full_name" to d.fullName,
        "description" to d.description,
        "owner" to d.owner,
        "owner_type" to d.ownerType,
        "private" to d.isPrivate,
        "fork" to d.isFork,
        "archived" to d.archived,
        "parent" to d.parent,
        "default_branch" to d.defaultBranch,
        "license" to d.license,
        "stargazers_count" to d.stars,
        "forks_count" to d.forks,
        "watchers_count" to d.watchers,
        "push" to d.canPush,
        "url" to d.url,
    )

    private fun issueJson(i: BridgeIssue): Map<String, Any?> = mapOf(
        "number" to i.number,
        "title" to i.title,
        "state" to i.state,
        "user" to i.author,
        "created_at" to i.createdAt,
        "labels" to i.labels,
    )

    private fun issueDetailJson(d: BridgeIssueDetail): Map<String, Any?> = mapOf(
        "number" to d.number,
        "title" to d.title,
        "state" to d.state,
        "state_reason" to d.stateReason,
        "user" to d.author,
        "created_at" to d.createdAt,
        "labels" to d.labels,
        "assignees" to d.assignees,
        "milestone" to d.milestone,
        "comments" to d.comments,
        "url" to d.url,
        "body" to d.body,
    )

    private fun pullJson(p: BridgePull): Map<String, Any?> = mapOf(
        "number" to p.number,
        "title" to p.title,
        "state" to p.state,
        "user" to p.author,
        "created_at" to p.createdAt,
    )

    private fun pullDetailJson(d: BridgePullDetail): Map<String, Any?> = mapOf(
        "number" to d.number,
        "title" to d.title,
        "state" to d.state,
        "merged" to d.merged,
        "mergeable" to d.mergeable,
        "user" to d.author,
        "created_at" to d.createdAt,
        "base" to d.base,
        "head" to d.head,
        "head_repo" to d.headRepo,
        "url" to d.url,
        "body" to d.body,
    )

    private fun taskJson(t: BridgeTask): Map<String, Any?> = mapOf(
        "id" to t.id,
        "title" to t.title,
        "kind" to t.kind,
        "status" to t.status,
        "created_at" to t.createdAt,
        "updated_at" to t.updatedAt,
        "finished_at" to t.finishedAt,
        "progress" to t.progress,
        "detail" to t.detail,
    )

    private fun repoLine(r: BridgeRepo, nameWidth: Int): String =
        (
            pad(r.fullName, nameWidth) + "  " +
                pad(if (r.isPrivate) "private" else "public", 7) + "  " +
                padStart(r.stars.toString(), 6) + "  " +
                pad(r.language ?: "-", 12) + "  " +
                oneLine(r.description.orEmpty())
            ).trimEnd()

    private fun repoDetailText(d: BridgeRepoDetail): String = buildList {
        add(d.fullName)
        d.description?.takeIf { it.isNotBlank() }?.let { add(oneLine(it, 500)) }
        add("owner: ${d.owner}" + (d.ownerType?.let { " ($it)" } ?: ""))
        add(
            "visibility: " + (if (d.isPrivate) "private" else "public") +
                (if (d.isFork) " (fork of ${d.parent ?: "unknown"})" else "") +
                (if (d.archived) " (archived)" else ""),
        )
        add("default branch: ${d.defaultBranch}")
        add("license: ${d.license ?: "none"}")
        add("stars: ${d.stars}  forks: ${d.forks}  watchers: ${d.watchers}")
        add("push access: ${if (d.canPush) "yes" else "no"}")
        add(d.url)
    }.joinToString("\n")

    private fun issueLine(i: BridgeIssue, numberWidth: Int, authorWidth: Int): String =
        (
            padStart("#${i.number}", numberWidth + 1) + "  " +
                pad(i.state, 6) + "  " +
                pad(i.author, authorWidth) + "  " +
                day(i.createdAt) + "  " +
                oneLine(i.title)
            ).trimEnd()

    private fun issueDetailText(d: BridgeIssueDetail): String = buildList {
        add("#${d.number} ${oneLine(d.title, 500)}")
        add("state: ${d.state}" + (d.stateReason?.let { " ($it)" } ?: ""))
        add("author: ${d.author}")
        add("created: ${d.createdAt}")
        if (d.labels.isNotEmpty()) add("labels: ${d.labels.joinToString(", ")}")
        if (d.assignees.isNotEmpty()) add("assignees: ${d.assignees.joinToString(", ")}")
        d.milestone?.let { add("milestone: $it") }
        add("comments: ${d.comments}")
        add("url: ${d.url}")
        if (d.body.isNotBlank()) {
            add("")
            add(d.body.trimEnd())
        }
    }.joinToString("\n")

    private fun pullLine(p: BridgePull, numberWidth: Int, authorWidth: Int): String =
        (
            padStart("#${p.number}", numberWidth + 1) + "  " +
                pad(p.state, 6) + "  " +
                pad(p.author, authorWidth) + "  " +
                day(p.createdAt) + "  " +
                oneLine(p.title)
            ).trimEnd()

    private fun pullDetailText(d: BridgePullDetail): String = buildList {
        add("#${d.number} ${oneLine(d.title, 500)}")
        add("state: ${d.state}")
        add("merged: ${if (d.merged) "yes" else "no"}")
        add("mergeable: " + when (d.mergeable) {
            true -> "yes"
            false -> "no"
            null -> "unknown"
        })
        add("author: ${d.author}")
        add("created: ${d.createdAt}")
        add("base: ${d.base}")
        add("head: ${d.head}" + (d.headRepo.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""))
        add("url: ${d.url}")
        if (d.body.isNotBlank()) {
            add("")
            add(d.body.trimEnd())
        }
    }.joinToString("\n")

    /**
     * 标题后面不补齐：竖屏终端只有五十来列，补齐会把「原因」那一列挤出屏幕、折成两行（真机截图）。
     */
    private fun taskLine(t: BridgeTask, idWidth: Int, kindWidth: Int): String =
        (
            padStart(t.id.toString(), idWidth) + "  " +
                pad(t.status, 8) + "  " +
                pad(t.kind, kindWidth) + "  " +
                t.title + "  " +
                oneLine(t.detail)
            ).trimEnd()

    private fun pad(value: String, columns: Int): String {
        val gap = columns - width(value)
        return if (gap <= 0) value else value + " ".repeat(gap)
    }

    private fun padStart(value: String, columns: Int): String {
        val gap = columns - width(value)
        return if (gap <= 0) value else " ".repeat(gap) + value
    }

    /** 终端里占的列数：CJK 与全角符号占两列（`String.length` 只数码点，中文标题混排时表格会歪）。 */
    private fun width(text: String): Int = text.sumOf { ch ->
        val code = ch.code
        when {
            code in 0x1100..0x115F || code in 0x2E80..0x303E || code in 0x3041..0x33FF ||
                code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xA000..0xA4CF ||
                code in 0xAC00..0xD7A3 || code in 0xF900..0xFAFF || code in 0xFE30..0xFE4F ||
                code in 0xFF00..0xFF60 || code in 0xFFE0..0xFFE6 -> 2
            else -> 1
        }
    }

    /** 列表里的一格：折成一行，超过 [limit] 列就截断（终端里会折行，表格就散了）。 */
    private fun oneLine(text: String, limit: Int = TEXT_LIMIT): String {
        val flat = text.replace('\n', ' ').replace('\r', ' ').trim()
        if (width(flat) <= limit) return flat
        val out = StringBuilder()
        var used = 0
        for (ch in flat) {
            val w = width(ch.toString())
            if (used + w > limit - 1) break
            out.append(ch)
            used += w
        }
        return "$out…"
    }

    /** ISO-8601 时间戳取日期那一截（`2026-12-30T10:00:00Z` → `2026-12-30`）。 */
    private fun day(iso: String): String = iso.take(10)
}
