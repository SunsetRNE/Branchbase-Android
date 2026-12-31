package com.branchbase.terminal

import java.io.File

/**
 * 能力桥的客户端：写进会话 `$HOME` 的分发器脚本 + 一组 mksh 自动装载函数。
 *
 * ## 为什么是「函数 + `sh`」而不是 PATH 里的可执行脚本
 *
 * 数据目录对应用自己**不可执行**（targetSdk ≥ 29 的 W^X：真机 `bridge help` 报 `Permission denied`、退出码 126；
 * `run-as` 在特权域里跑是放行的，真会话里才看得到）。所以命令不能靠 shebang 直接执行，只能经 `sh <脚本>` 读着跑。
 * mksh 的 `FPATH` 自动装载正好补上这一截：命令名在 `PATH` 里找不到时，mksh 到 `FPATH` 找同名文件，
 * 文件里是一条完整的函数定义（`repo() { … }`），装载后执行 —— 交互式会话、`sh -c`、会话里跑的脚本都能用，
 * 因为 `FPATH` 是环境变量，子 shell 继承得到。
 *
 * ## 布局
 *
 * - `$HOME/.branchbase/bridge`：分发器（永远经 `sh` 执行）。把「命令名 + 参数」发给应用，再把响应分到标准输出 / 标准错误；
 * - `$HOME/.branchbase/bin/<名字>`：`FPATH` 里的函数定义，每个都是 `sh "$HOME/.branchbase/bridge" <名字> "$@"`；
 * - socket 路径来自环境变量 `BRANCHBASE_BRIDGE`（会话环境里由应用给出），没有时退到 `$HOME/../bridge.sock`。
 *
 * 传输用系统自带的 `nc -U`（toybox，真机验过能连文件系统 socket），协议见 [TerminalBridgeProtocol] ——
 * 不往包里塞第二个可执行文件，发布链路不动。
 *
 * 脚本由应用在每条会话启动前重写一遍（内容没变就不动），**用户改了下次会被覆盖** —— 要改就复制一份到别处。
 */
object TerminalBridgeScripts {

    /** 相对 `$HOME` 的目录：`FPATH` 指它。 */
    const val BIN_DIR = ".branchbase/bin"

    /** 相对 `$HOME` 的分发器。 */
    const val DISPATCHER_PATH = ".branchbase/bridge"

    /** `FPATH` 里的全部名字（分发器自己 + 七条命令）。 */
    val COMMANDS = listOf("bridge", "repo", "issue", "pr", "task", "clip", "notify", "open")

    private val USAGE = mapOf(
        "bridge" to "bridge help [--json]",
        "repo" to "repo list [--limit N] [--json] | repo view <owner/name> [--json]",
        "issue" to "issue list <owner/name> [--state open|closed|all] [--limit N] [--json] | " +
            "issue view <owner/name> <number> [--json]",
        "pr" to "pr list <owner/name> [--state open|closed|all] [--limit N] [--json] | " +
            "pr view <owner/name> <number> [--json]",
        "task" to "task list [--json]",
        "clip" to "clip get [--json] | clip set <text> [--json]   (clip set with no text reads standard input)",
        "notify" to "notify [--title T] <text…> [--json]",
        "open" to "open <url> [--json]",
    )

    private const val NOTE = "# Written by the app; edits are overwritten when the next session starts.\n"

    /**
     * 分发器：把「命令名 + 参数」发给应用，再把响应分到标准输出 / 标准错误。
     *
     * 脚本里的 `$变量` 在 Kotlin 原始字符串里都要写成 `${'$'}变量`（否则会被当成模板）。
     */
    val DISPATCHER: String = "#!/system/bin/sh\n" +
        "# Branchbase bridge dispatcher (always run through `sh`: the app data directory is no-exec).\n" +
        NOTE +
        """
        # usage: bridge <command> [subcommand] [options]      try: bridge help
        # -W 60: the app process can be frozen by the system while it is in the background (see terminal-design.md §7);
        # nobody answers then, so give up after a minute instead of hanging on a frozen app.
        sock=${'$'}{BRANCHBASE_BRIDGE:-${'$'}HOME/../bridge.sock}
        if [ $# -eq 0 ]; then
          set -- help
        fi
        cmd=${'$'}1
        shift
        if [ $# -gt 0 ]; then
          response=$(
            {
              printf 'BB1 %s %d\n' "${'$'}cmd" "$#"
              printf '%s\0' "${'$'}@"
            } | nc -w 5 -W 60 -U "${'$'}sock"
          )
        else
          response=$(printf 'BB1 %s 0\n' "${'$'}cmd" | nc -w 5 -W 60 -U "${'$'}sock")
        fi
        if [ -z "${'$'}response" ]; then
          printf '{"error":{"code":"BRIDGE_UNAVAILABLE","message":"cannot reach the app bridge"}}\n' >&2
          exit 6
        fi
        nl='
        '
        case ${'$'}response in
          *"${'$'}nl"*) status=${'$'}{response%%"${'$'}nl"*}; body=${'$'}{response#*"${'$'}nl"} ;;
          *) status=${'$'}response; body= ;;
        esac
        case ${'$'}status in
          0|1|2|3|4|5|6) ;;
          *) printf '{"error":{"code":"BRIDGE_UNAVAILABLE","message":"malformed response from the app bridge"}}\n' >&2; exit 6 ;;
        esac
        if [ "${'$'}status" -eq 0 ]; then
          [ -n "${'$'}body" ] && printf '%s\n' "${'$'}body"
          exit 0
        fi
        [ -n "${'$'}body" ] && printf '%s\n' "${'$'}body" >&2
        exit "${'$'}status"
        """.trimIndent() + "\n"

    /**
     * 某个名字的 `FPATH` 函数定义（[COMMANDS] 里的一条）。
     *
     * 必须是**完整的函数定义**（`名字() { … }`）：mksh 装载时执行整个文件，文件里没定义出这个函数就报
     * `function not defined by …`（真机验过，函数体风格的写法不行）。
     */
    fun shim(name: String): String {
        val usage = USAGE[name] ?: error("unknown bridge command: $name")
        val stdin = if (name == "clip") {
            "  if [ \"\${1:-}\" = set ] && [ $# -eq 1 ]; then\n" +
                "    set -- set \"\$(cat)\"\n" +
                "  fi\n"
        } else {
            ""
        }
        val argument = if (name == "bridge") "" else "$name "
        return "# Branchbase bridge command (mksh FPATH autoload function).\n" +
            NOTE +
            "# usage: $usage\n" +
            "$name() {\n" +
            stdin +
            "  sh \"\$HOME/$DISPATCHER_PATH\" $argument\"\$@\"\n" +
            "}\n"
    }

    /**
     * 把分发器与函数定义装进 [home]（目录一并建好），返回 `FPATH` 该指的那个目录。
     *
     * 内容没变的文件不重写（不碰 mtime）。
     */
    fun install(home: File): File {
        val dir = File(home, BIN_DIR)
        dir.mkdirs()
        writeIfChanged(File(home, DISPATCHER_PATH), DISPATCHER)
        COMMANDS.forEach { writeIfChanged(File(dir, it), shim(it)) }
        return dir
    }

    private fun writeIfChanged(file: File, content: String) {
        val existing = runCatching { file.readText() }.getOrNull()
        if (existing == content) return
        file.writeText(content)
    }
}
