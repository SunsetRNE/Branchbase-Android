package com.branchbase.core

import android.content.Context
import java.io.File

/**
 * 本地仓库目录布局（按账号隔离，按 `owner/repo` 分目录）。
 *
 * - v1（旧）：`repos/{仓库名}` 平铺
 * - v2：`repos/{login}/{仓库名}` —— 每个账号只能看到自己的目录
 * - v3：根目录从**外部存储**换到**内部存储**（见 [base] 的说明）
 * - v4（现）：`repos/{login}/{owner}/{仓库名}` —— 带上 owner 维度（见 [migrateOwnerLayout]）
 *
 * 删除账号只删账号记录，目录**保留**：重新添加同 login 的账号后自动重新可见，
 * 其他账号始终看不到（目录名就是隔离键，与账号 id 无关）。
 *
 * 未登录时归入 `_guest`，登录后可继续使用。
 *
 * ## 为什么必须有 owner 这一层（v4）
 *
 * 上游与自己的 fork **同名**。平铺在 `{login}/` 下时两者只能存在一个：先拉的会挡住后拉的
 * （引擎的 clone 预检拒非空目录 —— 不丢数据，但用户被挡在外面）；更糟的是「已在本地」的判定
 * 只有仓库名，fork 会被误标成「上游已拉过」（issue #2 P0-3 的「目录缺 owner」）。
 *
 * 本对象只认**键**（[key] 拼出来的 `owner/repo`，或迁移没搬走的旧键 `repo`）：
 * 键就是相对账号根的路径，所以 `File(root, key)` 在两种布局下都指对目录。
 */
object LocalRepos {

    private const val BASE = "repos"
    private const val GUEST = "_guest"

    /** 平铺 → `{login}/` 的迁移标记（v2，位于仓库根）。 */
    private const val LAYOUT_MARK = ".layout-v2"

    /** 外部存储 → 内部存储的迁移标记（v3，位于仓库根）。 */
    private const val INTERNAL_MARK = ".layout-v3"

    /** `{login}/{repo}` → `{login}/{owner}/{repo}` 的迁移标记（v4，位于**账号目录**里）。 */
    private const val OWNER_MARK = ".layout-owner"

    /**
     * 仓库根目录：**内部存储**（`noBackupFilesDir`）。刻意不是 `getExternalFilesDir`。
     *
     * ## 为什么从外部存储搬走（1.0.91 的兼容处理）
     *
     * 1.0.89 / 1.0.90 的真机日志（OnePlus PJD110 / Android 16）里，clone 稳定失败在：
     *
     * ```
     * failed to lock file '…/Android/data/com.branchbase/files/repos/<login>/<repo>/.git/HEAD.lock' for writing
     * ```
     *
     * 一次 clone 会把 `HEAD` 写**两次** —— `git_repository_init` 建仓库时写一次（unborn HEAD），
     * 收尾 `git_repository_set_head` 再写一次 —— 第二次撞上了第一次留下的 `HEAD.lock`。
     * 同一台机器上，ext4（内部存储）与 `/sdcard/Download`（**同一个 FUSE、另一棵策略子树**）
     * 用同一份 libgit2 代码都能克隆成功，只有「App 私有的外部存储目录」这棵子树必现失败：
     * 也就是说，**问题在这个 FUSE 子树对 git 锁文件语义的兼容性**，不在 libgit2 的用法。
     *
     * 而 git 的每一次写都是「建 `<path>.lock` → 写完 rename」：这条路不兼容，
     * 坏掉的就不只是 clone —— commit / pull / push 迟早会坏在 `.git/index.lock`、`.git/refs/…lock` 上。
     * 所以把仓库整体换到**内部存储（/data 分区，ext4）**，让锁语义回到正常文件系统上。
     *
     * ## 代价（写在这里，免得以后被当成 bug）
     *
     * 仓库不再落在用户能用文件管理器翻到的目录里。但在 Android 11+ 上 `Android/data/`
     * 本来就不对文件管理器与 MTP 开放，这条「路径可被桌面端访问」的承诺在真机上早就是空的；
     * App 自己的文件页仍然是看仓库内容的入口。
     *
     * ## 为什么是 `noBackupFilesDir` 而不是 `filesDir`
     *
     * 仓库可能有几百 MB，而 `filesDir` 会进云备份 / 设备迁移（见 `res/xml/backup_rules.xml`）。
     * 外部存储时代它不参与备份，换过来不该顺手把这条语义改掉。
     */
    fun base(context: Context): File = File(context.noBackupFilesDir, BASE)

    /** 某账号的仓库根目录（顺带完成一次性布局迁移）。 */
    fun rootFor(context: Context, login: String): File {
        val base = base(context)
        val dir = File(base, login.ifBlank { GUEST })
        migrateFlatLayout(base, dir)
        // 顺序不能反：owner 迁移只认 `{login}/{repo}` 这一层，而平铺迁移才是把它凑出来的那一步
        migrateOwnerLayout(dir)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * 仓库键：`owner/repo`（同时就是相对账号根的路径）。
     *
     * 两段都 `trim`：owner / repo 来自 API 与用户输入，带空白时目录名会以空格结尾 ——
     * 在 ext4 上合法，在备份 / 分享 / 迁移里就是另一回事了。
     */
    fun key(owner: String, repo: String): String = "${owner.trim()}/${repo.trim()}"

    /** 该账号是否已有本地仓库（用于设置页显示数量）。 */
    fun count(context: Context, login: String): Int = listKeys(context, login).size

    /** 该账号的仓库键列表（`owner/repo`；迁移没搬走的旧键退化成 `repo`）。 */
    fun listKeys(context: Context, login: String): List<String> = keysIn(rootFor(context, login))

    /** 账号目录下的仓库键列表（纯文件操作，单测直接喂临时目录）。 */
    fun keysIn(root: File): List<String> {
        val out = mutableListOf<String>()
        root.listFiles()?.forEach { child ->
            if (!child.isDirectory || child.name.startsWith(".")) return@forEach
            if (File(child, ".git").exists()) {
                // 旧布局（没有 owner 维度）：owner 迁移没搬走的那些，仍然按旧键可用
                out += child.name
            } else {
                child.listFiles()?.forEach { grand ->
                    if (grand.isDirectory && !grand.name.startsWith(".") && File(grand, ".git").exists()) {
                        out += "${child.name}/${grand.name}"
                    }
                }
            }
        }
        return out.sorted()
    }

    /** 某仓库的绝对路径（参数是 [key] 或旧布局的 `repo`）。 */
    fun dirOf(context: Context, login: String, repo: String): String =
        File(rootFor(context, login), repo).absolutePath

    /** 某仓库的绝对路径（owner + 仓库名两个维度，v4 的唯一正确入口）。 */
    fun dirOf(context: Context, login: String, owner: String, repo: String): String =
        dirOf(context, login, key(owner, repo))

    /**
     * 删掉一个本地副本（[dirKey] 是 [key] 或旧键），顺带收掉为它建的空 owner 目录。
     *
     * 收空目录不是洁癖：`keysIn` 只认含 `.git` 的目录，空 owner 目录不会变成幽灵条目，
     * 但用户翻目录（或以后按目录遍历）时会看到一串空壳。只删**空**的那一层：
     * 里面还有别的仓库就什么都不做。
     */
    fun delete(context: Context, login: String, dirKey: String): Boolean {
        val root = rootFor(context, login)
        val dir = File(root, dirKey)
        val removed = dir.deleteRecursively()
        dir.parentFile?.takeIf { it != root }?.let { owner ->
            if (owner.listFiles()?.isEmpty() == true) owner.delete()
        }
        return removed
    }

    /** 一次性迁移的结果（启动日志用；[alreadyDone] = 这一版之前就搬过了）。 */
    data class MigrationResult(val moved: Int, val failed: Int, val alreadyDone: Boolean)

    /**
     * 把「外部存储时代」的仓库搬进内部存储（幂等，失败保留原目录、下次启动再试）。
     *
     * 为什么要搬：见 [base] 的说明（FUSE 子树的锁文件不兼容）。
     * 为什么不在切目录时直接丢掉旧的：用户可能已经拉过几个仓库、里面还有未推送的提交 ——
     * 换存储位置是**兼容处理**，不是清理。
     *
     * 每次只处理一层条目（账号目录，或 v2 迁移之前的平铺仓库目录）：
     * 平铺仓库搬过去之后由 [migrateFlatLayout] 收进账号目录，两条迁移各管一段，互不干扰。
     * 同名目标已存在时**不覆盖**（内部目录里已有的那棵树优先）。
     * 全部搬完才写标记；有失败就不写 —— 下一次启动继续搬剩下的。
     */
    fun migrateFromExternal(context: Context): MigrationResult {
        val to = base(context)
        val mark = File(to, INTERNAL_MARK)
        if (mark.exists()) return MigrationResult(0, 0, true)
        to.mkdirs()

        val from = context.getExternalFilesDir(null)?.let { File(it, BASE) }
        var moved = 0
        var failed = 0
        if (from != null && from.exists() && !samePath(from, to)) {
            from.listFiles()?.forEach { src ->
                // 布局标记属于旧根目录，跟着搬会误导新根目录的迁移判断
                if (src.name.startsWith(".layout-")) return@forEach
                val dst = File(to, src.name)
                if (dst.exists()) return@forEach
                if (moveTree(src, dst)) moved++ else failed++
            }
        }
        if (failed == 0) runCatching { mark.writeText("v3") }
        return MigrationResult(moved, failed, false)
    }

    private fun samePath(a: File, b: File): Boolean =
        runCatching { a.canonicalPath == b.canonicalPath }.getOrDefault(false)

    /**
     * 一次性把旧平铺布局搬进当前账号目录。
     *
     * 只搬「含 `.git` 子目录」的目录 —— 旧布局的仓库一定带 `.git`，
     * 而账号目录本身不会有，因此不会把别的账号目录误搬进来。
     *
     * **全部搬完才写标记；有失败就不写** —— 与 [migrateFromExternal] / [migrateOwnerLayout] 同一条口径。
     * 794 之前这里忽略 `renameTo` 的结果、失败也照样写标记：搬不走的仓库留在旧根目录，
     * 而账号目录里找不到它，用户眼里这个仓库（可能有未推送的提交）就永远消失了。
     */
    internal fun migrateFlatLayout(base: File, target: File) {
        val mark = File(base, LAYOUT_MARK)
        if (!base.exists()) {
            base.mkdirs()
            // 尽力而为：全新安装没有可搬的东西，标记写不进去下次再写（幂等）
            runCatching { mark.writeText("v2") }
            return
        }
        if (mark.exists()) return

        var failed = 0
        base.listFiles()?.forEach { f ->
            if (!f.isDirectory || f.name == target.name || f.name == GUEST) return@forEach
            if (!File(f, ".git").exists()) return@forEach
            val dest = File(target, f.name)
            if (!dest.exists()) {
                if (!target.exists()) target.mkdirs()
                if (!runCatching { f.renameTo(dest) }.getOrDefault(false)) failed++
            }
        }
        // 有失败就不写标记：下一次 rootFor 再扫一遍（几次 stat 的代价），搬不走的仓库下次还有机会
        if (failed == 0) runCatching { mark.writeText("v2") }
    }

    /**
     * 一次性把 `{login}/{repo}` 收成 `{login}/{owner}/{repo}`（v4，理由见类注释）。
     *
     * owner 只能从仓库自己的 `.git/config` 反推（旧目录里没有别的记录）：clone 写进去的
     * `remote "origin"` URL 里有 owner，这比「按目录名猜」可靠 —— 猜错就是把上游的提交
     * 记到 fork 名下。
     *
     * 三条失败处理，都是「宁可下次再试，也不动用户数据」：
     * - 读不出 owner（没有 `.git/config` / 没有 origin / URL 解析不出）→ 原地不动；
     * - 目标已存在 → **不覆盖**，两边都留着（用户能在列表里看见两份、自己决定删哪个）；
     * - 搬运失败 → 旧目录还在，`moveTree` 的 copy 路径也是先复制成功再删源。
     *
     * 有失败就不写标记：下一次 [rootFor] 再扫一遍。代价只是几次 `stat` + 读 config，
     * 换来的是「一次没搬成不会变成永远不搬」。
     */
    internal fun migrateOwnerLayout(loginRoot: File) {
        if (!loginRoot.isDirectory) return
        val mark = File(loginRoot, OWNER_MARK)
        if (mark.exists()) return
        var failed = 0
        loginRoot.listFiles()?.forEach { child ->
            // 只处理「本身就是仓库」的那一层；owner 目录里没有 `.git`，天然被跳过
            if (!child.isDirectory || child.name.startsWith(".")) return@forEach
            if (!File(child, ".git").exists()) return@forEach
            if (!migrateOneRepo(loginRoot, child)) failed++
        }
        if (failed == 0) runCatching { mark.writeText("owner") }
    }
}

/**
 * 把一个平铺仓库搬进 owner 子目录；成功返回 `true`。
 *
 * 失败的全部情形都**不删源**：读不出 owner、目标已存在、搬运本身失败。
 */
internal fun migrateOneRepo(loginRoot: File, repoDir: File): Boolean {
    val owner = ownerOfRepoDir(repoDir) ?: return false
    val ownerDir = File(loginRoot, owner)
    val dest = File(ownerDir, repoDir.name)
    if (dest.exists()) return false
    if (!ownerDir.exists() && !ownerDir.mkdirs()) return false
    return moveTree(repoDir, dest)
}

/** 从仓库的 `.git/config` 反推 owner（origin URL 的第一段）；读不到 → null。 */
internal fun ownerOfRepoDir(repoDir: File): String? {
    val cfg = File(repoDir, ".git/config")
    if (!cfg.isFile) return null
    val text = runCatching { cfg.readText() }.getOrNull() ?: return null
    return parseOwnerRepo(originUrl(text) ?: return null)?.first?.takeIf { it.isNotBlank() }
}

/**
 * 取 `.git/config` 里 `remote "origin"` 的 `url`。
 *
 * 只认 origin：别的 remote（`upstream` 等）不属于这个目录的归属 —— 拿它们反推 owner
 * 会把「fork 目录」认成上游。节名按 git 的写法（`[remote "origin"]`）比较，大小写不敏感。
 */
internal fun originUrl(configText: String): String? {
    var inOrigin = false
    configText.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.startsWith("[")) {
            inOrigin = line.filterNot { it.isWhitespace() }.equals("[remote\"origin\"]", ignoreCase = true)
        } else if (inOrigin && line.startsWith("url", ignoreCase = true)) {
            val value = line.substringAfter('=', "").trim()
            if (value.isNotEmpty()) return value
        }
    }
    return null
}

/**
 * 从远端 URL 反推 `owner/repo`（https 与 ssh 两种写法都认）；认不出 → null。
 *
 * 只用于「本地目录里没有别的地方记着 owner」的场合（迁移、旧数据的「进入」回落）。
 */
internal fun parseOwnerRepo(url: String): Pair<String, String>? {
    val m = Regex("""[/:]([^/:\s]+)/([^/\s]+?)(?:\.git)?$""").find(url.trim()) ?: return null
    val owner = m.groupValues[1]
    val repo = m.groupValues[2]
    return if (owner.isNotBlank() && repo.isNotBlank()) owner to repo else null
}

/**
 * 把一个文件 / 目录树搬到 [dst]：先试 `renameTo`（同一文件系统，瞬时完成），
 * 跨文件系统时退化成递归复制 + 删源。成功返回 `true`。
 *
 * 纯文件操作、不碰 Android API —— 单测直接喂临时目录（见 `LocalReposMigrationTest`）。
 */
internal fun moveTree(src: File, dst: File): Boolean {
    if (src.renameTo(dst)) return true
    if (!copyTree(src, dst)) return false
    return src.deleteRecursively()
}

/** 递归复制（`dst` 已存在时合并进去，不删除 `dst` 里多出来的东西）。 */
internal fun copyTree(src: File, dst: File): Boolean {
    if (src.isDirectory) {
        if (!dst.exists() && !dst.mkdirs()) return false
        src.listFiles()?.forEach { child ->
            if (!copyTree(child, File(dst, child.name))) return false
        }
        return true
    }
    return runCatching {
        dst.parentFile?.mkdirs()
        src.inputStream().use { input -> dst.outputStream().use { output -> input.copyTo(output) } }
        true
    }.getOrDefault(false)
}
