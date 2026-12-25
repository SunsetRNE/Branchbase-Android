package com.branchbase.ui.repository

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 本地工作树的**目录读取** —— 本地管理模式里「文件即路径」的检索基准。
 *
 * 单次提交 / 缓存提交以远端为基准（contents API）；本地管理以**工作树**为基准：列表、路径条的
 * 逐级解析、零命中后的创建都以这里读到的为准，所以未提交、未跟踪的文件同样检索得到。
 *
 * 被 git 忽略的条目不出现（见 [LocalIgnore.kt]：各级 `.gitignore`、`.git/info/exclude`、全局忽略
 * 三处都读）：它们 git 不纳管，列出来只会淹没列表，还会让人在被忽略的目录里新建一个永远提交不上去
 * 的文件 —— 路径条对这类全新路径也不给创建入口（[localNewPathIgnored]）。
 * `.git` 与软链接（按文件算，不跟进去）同样不作为目录出现。
 */

/** 读某一层的结果。 */
internal sealed interface LocalTree {
    data class Entries(val items: List<FileTreeItem>) : LocalTree

    /** 本地没有这个仓库的克隆。 */
    data object NoRepo : LocalTree

    /** 工作树里没有这一层（本地副本落后于远端，或停在别的分支）。 */
    data object NoDir : LocalTree
}

/** 本地文件页最多读多大的文件（与远端 contents API 的 1 MB 上限同档，再大就不在手机上整读）。 */
private const val LOCAL_FILE_MAX_BYTES = 2L * 1024 * 1024

/**
 * 读工作树里 [dir] 这一层的条目（已按 [sortFileTree] 排好）。
 *
 * **阻塞 IO**：内部切到 IO 线程。
 */
internal suspend fun localTreeAt(repoDir: String, dir: String): LocalTree = withContext(Dispatchers.IO) {
    val root = File(repoDir)
    if (!File(root, ".git").exists()) return@withContext LocalTree.NoRepo
    val segments = dir.split("/").filter { it.isNotBlank() }
    if (segments.any { it == "." || it == ".." }) return@withContext LocalTree.NoDir
    val clean = segments.joinToString("/")
    val target = if (clean.isEmpty()) root else File(root, clean)
    if (!target.isDirectory) return@withContext LocalTree.NoDir
    val sets = ignoreSets(root, segments)
    val items = target.listFiles().orEmpty().mapNotNull { child ->
        val name = child.name
        if (name == ".git") return@mapNotNull null
        val isDir = child.isDirectory && !isSymlink(child)
        val rel = if (clean.isEmpty()) name else "$clean/$name"
        if (isIgnored(rel, isDir, sets)) return@mapNotNull null
        FileTreeItem(
            name = name,
            type = if (isDir) "dir" else "file",
            size = if (isDir) 0 else child.length(),
            // 文件树右列在本地管理模式下显示它（远端没有提交时间可读时退而求其次）
            lastModifiedMs = child.lastModified(),
        )
    }
    LocalTree.Entries(sortFileTree(items))
}

/** 检索用：读不到（没有仓库 / 没有这一层）一律 `null` —— 解析整条作废，不拿半截结果导航。 */
internal suspend fun localEntriesAt(repoDir: String, dir: String): List<FileTreeItem>? =
    (localTreeAt(repoDir, dir) as? LocalTree.Entries)?.items

/**
 * 全新路径 [path]（尚不存在）是不是落在**被忽略**的范围里：任一段目录、或文件本身命中规则。
 *
 * 被忽略的路径建了也提交不上去（libgit2 暂存时照样跳过），所以本地管理模式下据此**不给创建入口**。
 * 规则只来自**已经存在**的层 —— 不存在的目录里没有 `.gitignore`。
 *
 * **阻塞 IO**：内部切到 IO 线程。
 */
internal suspend fun localNewPathIgnored(repoDir: String, path: String): Boolean = withContext(Dispatchers.IO) {
    val root = File(repoDir)
    if (!File(root, ".git").exists()) return@withContext false
    val segments = path.split("/").filter { it.isNotBlank() }
    if (segments.isEmpty()) return@withContext false
    val existing = mutableListOf<String>()
    for (segment in segments.dropLast(1)) {
        val next = (existing + segment).joinToString("/")
        if (!File(root, next).isDirectory) break
        existing += segment
    }
    // isIgnored 自己会先查祖先目录：任一段目录被忽略，里面的东西一律算忽略
    isIgnored(segments.joinToString("/"), isDir = false, ignoreSets(root, existing))
}

/**
 * 读工作树里 [path] 的文本；不存在、不是普通文件、太大或路径不合法都返回 `null`。
 *
 * **阻塞 IO**：内部切到 IO 线程。
 */
internal suspend fun readLocalFileText(repoDir: String, path: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val file = localFileIn(repoDir, path) ?: return@runCatching null
        if (!file.isFile || file.length() > LOCAL_FILE_MAX_BYTES) null else file.readText()
    }.getOrNull()
}

/**
 * 读工作树里 [path] 的**字节**（versionCode 758：正文按字节读进来再按编码解码）；条件同 [readLocalFileText]。
 *
 * **阻塞 IO**：内部切到 IO 线程。
 */
internal suspend fun readLocalFileBytes(repoDir: String, path: String): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val file = localFileIn(repoDir, path) ?: return@runCatching null
        if (!file.isFile || file.length() > LOCAL_FILE_MAX_BYTES) null else file.readBytes()
    }.getOrNull()
}

/**
 * 仓库内相对路径 → 工作树里的 [File]；路径不合法或会跑出仓库根时返回 `null`。
 *
 * 与 `createLocalEntryIn` 同一条口径：`..` 段、绝对路径、指向仓库外的软链接都不认。
 */
internal fun localFileIn(repoDir: String, path: String): File? {
    val segments = path.split("/")
    if (segments.isEmpty() || segments.any { it.isBlank() || it == "." || it == ".." }) return null
    val root = File(repoDir)
    val file = File(root, segments.joinToString("/"))
    val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return null
    val filePath = runCatching { file.canonicalPath }.getOrNull() ?: return null
    return if (filePath.startsWith(rootPath + File.separator)) file else null
}

/**
 * 忽略规则集，低优先级的在前（后面的命中盖过前面的），与 git 的优先级一致：
 * 全局忽略 → `.git/info/exclude` → 仓库根 `.gitignore` → 逐层子目录的 `.gitignore`（越深越优先）。
 *
 * [segments] 是「规则管到哪一层」：从仓库根到这一层（含）每一层的 `.gitignore` 都参与。
 */
private fun ignoreSets(root: File, segments: List<String>): List<IgnoreRuleSet> {
    val sets = mutableListOf<IgnoreRuleSet>()
    fun add(file: File?, base: String) {
        runCatching { file?.takeIf { it.isFile }?.let(::ignoreRulesOf) }.getOrNull()?.let { rules ->
            sets += IgnoreRuleSet(base, rules)
        }
    }
    add(globalIgnoreFile(root), "")
    add(File(root, ".git/info/exclude"), "")
    var prefix = ""
    for (i in 0..segments.size) {
        add(if (prefix.isEmpty()) File(root, ".gitignore") else File(root, "$prefix/.gitignore"), prefix)
        if (i < segments.size) prefix = if (prefix.isEmpty()) segments[i] else "$prefix/${segments[i]}"
    }
    return sets
}

/**
 * 全局忽略文件：`.git/config` 里 `[core] excludesfile` 指的那个；没配就按 git 的默认位置
 * （`$XDG_CONFIG_HOME/git/ignore`，再没有就 `~/.config/git/ignore`）。文件不存在返回 `null`。
 */
private fun globalIgnoreFile(root: File): File? {
    coreExcludesFile(root)?.let { return it.takeIf(File::isFile) }
    System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let { xdg ->
        return File(xdg, "git/ignore").takeIf(File::isFile)
    }
    val home = System.getenv("HOME")?.takeIf { it.isNotBlank() } ?: return null
    return File(home, ".config/git/ignore").takeIf(File::isFile)
}

/** 读 `.git/config` 的 `[core] excludesfile`（大小写不敏感；`~/` 按 `$HOME` 展开）。读不到返回 `null`。 */
private fun coreExcludesFile(root: File): File? {
    val text = runCatching { File(root, ".git/config").takeIf { it.isFile }?.readText() }.getOrNull() ?: return null
    var inCore = false
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.startsWith("[")) {
            inCore = line.removePrefix("[").substringBefore("]").trim().equals("core", ignoreCase = true)
            continue
        }
        if (!inCore || line.startsWith("#") || line.startsWith(";")) continue
        if (!line.substringBefore("=", "").trim().equals("excludesfile", ignoreCase = true)) continue
        val value = line.substringAfter("=", "").trim().removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: return null
        return if (value.startsWith("~/")) {
            System.getenv("HOME")?.takeIf { it.isNotBlank() }?.let { File(it, value.removePrefix("~/")) }
        } else {
            File(value)
        }
    }
    return null
}

/**
 * 已解析的 `.gitignore`（键 = 文件路径，值 = 「修改时间:长度」与规则）。
 *
 * 目录列表与路径条的逐级解析会反复经过同一批 `.gitignore`；规则里的正则不该每次都重新编译，
 * 每个文件每个版本只解析一次。
 */
private val ignoreRulesCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, List<IgnoreRule>>>()

private fun ignoreRulesOf(file: File): List<IgnoreRule> {
    val stamp = "${file.lastModified()}:${file.length()}"
    ignoreRulesCache[file.path]?.takeIf { it.first == stamp }?.let { return it.second }
    val rules = parseIgnoreRules(file.readText())
    ignoreRulesCache[file.path] = stamp to rules
    return rules
}

/** 软链接（不跟进去：链接指向的目录可能在仓库外，git 也只把它当一个文件条目）。 */
private fun isSymlink(file: File): Boolean = runCatching {
    android.system.Os.lstat(file.absolutePath).st_mode and android.system.OsConstants.S_IFMT ==
        android.system.OsConstants.S_IFLNK
}.getOrDefault(false)
