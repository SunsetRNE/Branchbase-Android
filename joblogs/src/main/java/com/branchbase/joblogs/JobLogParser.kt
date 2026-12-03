package com.branchbase.joblogs

/** GitHub 日志行首的 ISO 时间戳（`2026-09-07T13:42:35.1234567Z `）。 */
private val LOG_TIMESTAMP = Regex("^\\d{4}-\\d{2}-\\d{2}T[0-9:.]+Z ?")

/**
 * ANSI 转义序列：CSI（颜色 / 光标 / 擦除）、OSC（超链接 / 标题）与单字符 ESC。
 *
 * GitHub 的彩色日志把终端的颜色码原样塞进每行（如 `\u001B[32m✓\u001B[0m`）。
 * 不清掉的话：行里混着不可见的 `\u001B[32m`，搜索 / 「仅看错误」都匹配不到用户看到的文字；
 * 真机上还可能出现方块。只去**控制序列**，正文一律不动。
 */
private val ANSI_ESCAPE = Regex(
    "\u001B\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)" + // OSC：ESC ] … BEL / ESC 反斜线
        "|\u001B\\[[0-9;?]*[ -/]*[@-~]" + // CSI：ESC [ 参数 终止符
        "|\u001B[@-Z\\\\^_]", // 单字符 ESC 序列
)

/** 去掉 ANSI 控制序列（纯函数，有单测；正文原样保留）。 */
fun stripAnsi(line: String): String = ANSI_ESCAPE.replace(line, "")

/** 去掉 GitHub 日志行首的 ISO 时间戳（保留正文，便于阅读）。 */
fun stripLogTimestamp(line: String): String = LOG_TIMESTAMP.replaceFirst(line, "")

/**
 * 把 job 日志按 `##[group]…##[endgroup]` 切成段。
 *
 * GitHub 的日志里每个 step 通常对应一个 group（`run:` 步骤的 group 名是步骤名或命令行，
 * `uses:` 步骤是 `Run owner/repo@ref`），因此可以据此把日志归到具体步骤下。
 * 没有 group 标记时返回单段「全部日志」，绝不丢内容。
 *
 * 只收日志原文：**不**接收步骤列表。以前那个 `steps` 形参在函数体里从头到尾没被读过
 * （分组纯粹由 `##[group]` 标记决定），而「段落标题 ↔ 步骤名」的匹配需要步骤模型，
 * 那属于 :app 的渲染关切，留在 :app 侧做（见 `WorkflowModels.logSegmentForStep`）。
 */
fun splitJobLogBySteps(log: String): List<LogSegment> {
    if (log.isBlank()) return emptyList()
    val segments = mutableListOf<LogSegment>()
    var currentTitle: String? = null
    var current = mutableListOf<String>()

    fun flush() {
        // 只有空行的段落没有信息量（`##[endgroup]` 之后常跟一个空行，
        // 以前会多出一段「全部日志」+ 一行空串），丢掉；
        // 「绝不丢内容」约束的是正文，不是填充空行。
        if (current.any { it.isNotBlank() }) {
            segments += LogSegment(currentTitle ?: LogSegment.UNGROUPED_TITLE, current.toList())
        }
        current = mutableListOf()
    }

    log.split('\n').forEach { raw ->
        // 先剥 ANSI 再剥时间戳：有些行的时间戳前还挂着颜色码。
        // 另外 GitHub 的日志文件以 **UTF-8 BOM** 开头（`\uFEFF`），它挂在第一行的
        // 时间戳之前；不剥掉的话 `^` 锚点对不上，第一行会原样带着时间戳上屏。
        val line = stripLogTimestamp(stripAnsi(raw.trimEnd('\r').removePrefix("\uFEFF")))
        val groupAt = line.indexOf("##[group]")
        when {
            groupAt >= 0 -> {
                flush()
                currentTitle = stripAnsi(line.substring(groupAt + "##[group]".length)).trim()
            }

            line.contains("##[endgroup]") -> {
                flush()
                currentTitle = null
            }

            else -> current += line
        }
    }
    flush()

    // 完全没有 group：内容整体落在「全部日志」一段里，直接返回
    if (segments.size == 1 && segments[0].title == LogSegment.UNGROUPED_TITLE) return segments
    return segments
}
