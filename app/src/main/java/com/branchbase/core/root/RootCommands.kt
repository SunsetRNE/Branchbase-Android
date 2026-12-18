package com.branchbase.core.root

/**
 * root 能力的**命令拼法与输出解析**（纯函数，能单测；执行在 [RootAccess]）。
 *
 * 三条命令都交给 `su -c "<命令>"` —— 那一层是 sh，所以路径一律 [shellQuote]。
 */

/** 单引号包起来；里面的单引号按 `'\''` 收尾再起（sh 的标准写法）。 */
internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

/** 清理范围：只碰这个目录的**顶层**。 */
internal const val TMP_DIR = "/data/local/tmp"

/** 「无用」的判据：最后修改超过这么多天（用户裁决 2026-12-17）。 */
internal const val TMP_MAX_AGE_DAYS = 7

/**
 * 扫描：顶层、超过 [TMP_MAX_AGE_DAYS] 天没改过的**普通文件**。
 *
 * 不递归进子目录、不跟随符号链接（`-type f` 看的是链接本身）—— `/data/local/tmp` 是 adb、Shizuku
 * 和其他 root 工具共用的目录，子目录里是别人的工作区。输出每行 `字节 纪元秒 路径`。
 */
internal fun tmpScanCommand(): String =
    "find $TMP_DIR -maxdepth 1 -type f -mtime +$TMP_MAX_AGE_DAYS -printf '%s %T@ %p\\n'"

/** 扫描出来的一个文件。 */
internal data class TmpJunk(val path: String, val bytes: Long, val modifiedEpochSec: Long)

/**
 * 解析扫描输出。路径可以含空格（取前两段之后剩下的全部）；对不上的行直接丢掉 ——
 * 宁可少删一个，不可删错一个。路径必须落在 [TMP_DIR] 里面。
 */
internal fun parseTmpScan(output: String): List<TmpJunk> = output.lineSequence().mapNotNull { line ->
    val match = Regex("^(\\d+) (\\d+)(?:\\.\\d+)? (.*)$").find(line) ?: return@mapNotNull null
    val path = match.groupValues[3]
    if (!path.startsWith("$TMP_DIR/") || path.any { it.isISOControl() }) return@mapNotNull null
    TmpJunk(path, match.groupValues[1].toLong(), match.groupValues[2].toLong())
}.toList()

/**
 * 删除：只删扫描列出来的那些路径，**不重新 find** ——
 * 免得两次之间刚好又老了一天的文件被顺带删掉（用户确认的是看到的那一批）。
 */
internal fun tmpDeleteCommand(paths: List<String>): String =
    "rm -f -- " + paths.joinToString(" ") { shellQuote(it) }

/**
 * 静默安装：固定装到 0 号用户（不装到 999 / 998 / 997 等分身用户目录，用户裁决 2026-12-17）。
 *
 * **流式**（`-S <字节数>` + 标准输入重定向到安装包）：包不按路径交给 system_server —— 下载落在
 * `getExternalFilesDir`（FUSE，`u:object_r:fuse:s0`），system_server 按路径读会被 SELinux 拒
 * （2026-12-18 真机日志：`System server has no access to read file context u:object_r:fuse:s0`，
 * root 与 Shizuku 两档都因此退回系统安装器）。流式下路径只由这条命令自己打开，字节经标准输入
 * 交给 `pm`，system_server 读的是它自己会话里的文件。
 */
internal fun rootInstallCommand(apkPath: String, sizeBytes: Long): String =
    "pm install -r --user 0 -S $sizeBytes < ${shellQuote(apkPath)}"
