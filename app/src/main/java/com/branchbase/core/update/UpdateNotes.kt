package com.branchbase.core.update

import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 发布说明的取法（规格 `docs/specs/update-feed-design.md` §5.1）。
 *
 * 清单里的 `notes` 是发布页正文的一整区：开头的说明、渠道表、变更引用、提交列表、贡献者。
 * 更新弹窗只需要其中「提交列表」那一节 —— 其余是网页上的导航信息，放进对话框只会把
 * 真正想看的内容挤到下面。这里按发布页生成器（`tools/build/release-notes.sh`）的小标题认节；
 * 找不到就整段原样返回，绝不因为格式变了而显示空白。
 */
private val CHANGELOG_HEADINGS = setOf("### 代码提交描述引用", "### Commit description references")
private val CHANGELOG_TAIL_HEADINGS = setOf("### 贡献者", "### Contributors")

/** 只留发布说明里的提交列表（标题之后、贡献者之前的列表项）。 */
fun changelogSection(notes: String): String {
    val lines = notes.lines()
    fun firstFrom(from: Int, match: (String) -> Boolean): Int =
        (from until lines.size).firstOrNull { match(lines[it]) } ?: -1

    val heading = firstFrom(0) { it.trim() in CHANGELOG_HEADINGS }
    if (heading < 0) return plainLinkLabels(notes.trim())
    // 标题下面还有一句「每条都链接到完整提交正文」的引言，从第一条列表项开始取。
    val from = firstFrom(heading + 1) { it.trimStart().startsWith("- ") || it.trimStart().startsWith("* ") }
    if (from < 0) return plainLinkLabels(notes.trim())
    val tail = firstFrom(from + 1) { it.trim() in CHANGELOG_TAIL_HEADINGS }
    val to = if (tail < 0) lines.size else tail
    return plainLinkLabels(lines.subList(from, to).joinToString("\n").trim())
}

private val LINK_WITH_CODE_LABEL = Regex("\\[((?:[^]\\n]|`[^`\\n]*`)*)]\\(([^)\\s]+)\\)")

/**
 * 链接文字里的行内代码去掉反引号。
 *
 * 渲染器（`MarkdownBody`）把反引号之间的内容一律当代码、整段不再解析，于是 `` [`hash`](url) ``
 * 会漏成「[hash](url)」的原文。提交列表每一条都是这个形状（发布页生成器给哈希加了反引号）。
 */
fun plainLinkLabels(markdown: String): String = LINK_WITH_CODE_LABEL.replace(markdown) { m ->
    val label = m.groupValues[1]
    if ('`' !in label) m.value else "[${label.replace("`", "")}](${m.groupValues[2]})"
}

private val PUBLISHED_AT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * 清单里的发布时间（ISO-8601，带时区）→ 给定时区下的 `yyyy-MM-dd HH:mm`。
 *
 * 解析不了返回 null：界面那一行不显示，不拿一个错的时刻糊弄。
 */
fun formatPublishedAt(raw: String, zone: ZoneId): String? =
    runCatching { OffsetDateTime.parse(raw).atZoneSameInstant(zone).format(PUBLISHED_AT) }.getOrNull()
