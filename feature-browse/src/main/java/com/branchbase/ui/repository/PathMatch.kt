package com.branchbase.ui.repository

// ── 代码页路径条：输入解析与列表匹配（纯函数，便于单测） ──

/**
 * 列表匹配的档位（路径条右端那枚倒金字塔菜单里的三选一）。
 *
 * 三档都按 `/` 分段逐段比；差别只在「一段输入怎么算命中一个条目名」：
 * - [STRICT]：前缀、区分大小写（`ap` 命中 `app`，`pp` 不命中）
 * - [IGNORE_CASE]：仍是前缀，只是不分大小写（`App` 命中 `app`）
 * - [ROUGH]：不必从头打，子串命中即可，且不分大小写（`ai` 命中 `main`）
 */
enum class PathMatchMode {
    STRICT,
    IGNORE_CASE,
    ROUGH,
}

/** 输入文本 → 路径段：首尾与连续的 `/` 都只是分隔符，空段丢掉。 */
fun pathSegments(text: String): List<String> = text.split("/").filter { it.isNotBlank() }

/** 路径的显示文本：仓库根 = `/`（与面包屑时代一致：根只画一个斜杠）。 */
fun pathDisplay(path: String): String = path.takeIf { it.isNotBlank() } ?: "/"

/**
 * 路径输入 → **可创建的全新路径**（仓库内相对路径）；不可创建返回 `null`。
 *
 * 「文件即路径」：整条输入零命中时，它就是待创建的新路径。判据只有一条 ——
 * **末段不以 `/` 结尾**（只打到目录的输入建不出东西：远端建不出空文件夹）。
 * 另外拒掉会跑出仓库根、盖到仓库自己的 `.git`、或写不进文件系统的段
 * （`.` / `..` / `.git` / 含 `\` 或 NUL）。每段顺手去掉首尾空白。
 */
fun newPathOf(text: String): String? {
    if (text.trimEnd().endsWith('/')) return null
    val segments = text.split("/").map { it.trim() }.filter { it.isNotEmpty() }
    if (segments.isEmpty()) return null
    val illegal = segments.any { segment ->
        segment == "." || segment == ".." || segment.equals(".git", ignoreCase = true) ||
            segment.any { it == '\\' || it == '\u0000' }
    }
    return if (illegal) null else segments.joinToString("/")
}

/** 一段输入与一个条目名是否匹配；[segment] 为空 = 不过滤（全部命中）。 */
fun matchName(name: String, segment: String, mode: PathMatchMode): Boolean {
    if (segment.isEmpty()) return true
    return when (mode) {
        PathMatchMode.STRICT -> name.startsWith(segment)
        PathMatchMode.IGNORE_CASE -> name.startsWith(segment, ignoreCase = true)
        PathMatchMode.ROUGH -> name.contains(segment, ignoreCase = true)
    }
}

/**
 * 当前目录里按这一段过滤后的条目。
 *
 * **不排序**：顺序只有 `sortFileTree` 一个真源（解析出来时就已经是 GitHub 顺序），
 * 过滤只做「留下哪些」，不重排。
 */
fun filterBySegment(items: List<FileTreeItem>, segment: String, mode: PathMatchMode): List<FileTreeItem> =
    if (segment.isBlank()) items else items.filter { matchName(it.name, segment, mode) }

/** 逐级下钻的一步（给定某一层的条目与剩下的段，决定接着进还是停）。 */
sealed interface DrillStep {
    /** 这一段唯一命中一个目录：进去，接着解析剩下的段。 */
    data class Into(val name: String, val rest: List<String>) : DrillStep

    /** 停在这一层：拿这一段去过滤这一层的条目（命中多个、或命中的是文件）。 */
    data class Stop(val segment: String) : DrillStep

    /** 这一段在这一层**一个都没命中**：没有任何东西可下钻。 */
    data class None(val segment: String) : DrillStep
}

/**
 * 下钻的一步怎么走（纯函数）：
 * 这一段**唯一**命中一个目录就进去（哪怕它是最后一段 —— 输完整条路径就该停在那个目录里）；
 * 命中多个或命中的是文件，停在这一层用这一段过滤；一个都没命中返回 [DrillStep.None]。
 *
 * 为什么要「唯一」才进：命中多个时进哪一个是猜的，猜错会把用户带进一个他没想去的目录；
 * 停在原地把候选列出来，让他自己点。
 *
 * 为什么「没命中」要单独一档（而不是也当 [DrillStep.Stop]）：调用方要靠它区分
 * 「解析出了目录、只是最后一段没命中」与「第一段就什么都没命中」—— 后者不该把用户导航走。
 */
fun drillStep(entries: List<FileTreeItem>, segments: List<String>, mode: PathMatchMode): DrillStep {
    val head = segments.firstOrNull() ?: return DrillStep.Stop("")
    val hits = entries.filter { matchName(it.name, head, mode) }
    val only = hits.singleOrNull()
    return when {
        only != null && only.type == "dir" -> DrillStep.Into(only.name, segments.drop(1))
        hits.isEmpty() -> DrillStep.None(head)
        else -> DrillStep.Stop(head)
    }
}

/**
 * 一次解析的结论：下钻到哪个目录（相对仓库根），以及停在那一层时用哪一段过滤
 * （`null` = 整条输入都解析成目录了，这一层不过滤）。
 *
 * [nothingMatched] = **第一段在仓库根就一个都没命中**（一格都没走进去）。这一格没有任何目录
 * 是靠输入命中的，调用方据此**不导航**，留在当前目录按这一段过滤 —— 输错一个字不该丢位置。
 *
 * [newPath] = 整条输入**零命中**时对应的全新路径（见 [newPathOf]），由调用方在解析出
 * [DrillStep.None] 时填入：有匹配、或只打到目录时为 `null`（不提供创建入口）。
 */
data class PathMatch(
    val dir: String,
    val segment: String?,
    val nothingMatched: Boolean = false,
    val newPath: String? = null,
)
