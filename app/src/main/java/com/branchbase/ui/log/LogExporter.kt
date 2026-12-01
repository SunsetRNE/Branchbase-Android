package com.branchbase.ui.log

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.branchbase.BuildConfig
import com.branchbase.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 日志导出：把当前日志（**已脱敏**）打成 zip 放到应用缓存，并给出可分享的 `content://` Uri。
 *
 * ## 为什么不写公共下载目录
 *
 * 旧实现把 zip 自动写进 `Download/Branchbase/`（API 29+ 走 MediaStore，≤28 申请存储权限）。
 * 日志包里可能含 token / Cookie / 私有仓库路径，而公共目录里**任何有存储权限的应用都能读**；
 * 更糟的是写盘发生在用户点「导出」之后，用户并没有选择「把它放在公共位置」。
 *
 * 现在只写 `cacheDir/log-export/`，由系统分享窗口决定发给谁（也可以在图库里选「保存到文件」）。
 * 不需要任何存储权限，也不会在用户不知情时留下长期副本；缓存目录只保留最近两个包。
 *
 * `FileProvider`（`LogFileProvider`）只暴露这一个缓存子目录，见 `res/xml/log_file_paths.xml`。
 */
object LogExporter {

    /** 压缩包里日志条目的文件名（与日志文件同名，便于对照）。 */
    const val LOG_ENTRY_NAME = "branchbase.log"

    /**
     * 压缩包里**索引/报告**条目的文件名。
     *
     * 一个包**两份文件**：`report.md`（给人看的概览：版本、条数、时间范围、怎么看、锚点词典）
     * 与 [LOG_ENTRY_NAME]（原始日志，全文检索用）。索引完全由同一批日志算出，不含额外信息。
     */
    const val REPORT_ENTRY_NAME = "report.md"

    const val MIME_ZIP = "application/zip"

    /** 临时包的缓存目录名（只在 `cacheDir` 下，不写公共下载目录）。 */
    private const val CACHE_DIR = "log-export"

    /** FileProvider authority（与 AndroidManifest 里的 `${applicationId}.logs.files` 一致）。 */
    private fun authority(context: Context) = "${context.packageName}.logs.files"

    /** 导出结果。 */
    sealed interface Result {
        /** @param displayDir 给用户看的位置描述（成功提示/日志用） */
        data class Ok(
            val uri: Uri,
            val fileName: String,
            val displayDir: String,
            val bytes: Long,
        ) : Result

        /** 导出失败的原因（不再有「存储权限」分支：包只落应用缓存，不需要任何存储权限）。 */
        data class Failed(val message: String) : Result
    }

    /**
     * 导出（IO 线程由内部切好）。
     *
     * ## 为什么不再写公共 `Download/Branchbase/`
     *
     * 旧实现会把 zip 落到公共下载目录（API 29+ 走 MediaStore，≤28 还要存储权限）——
     * 日志包里可能含 token / Cookie / 私有仓库路径，**自动写一个所有应用都读得到的位置**
     * 等于把泄露面从「用户主动分享」扩大到「任何有存储权限的应用」。现在只写应用缓存，
     * 由用户在分享窗口里**自己选择**发给谁；也可以选择「保存到文件」（系统分享面板里的入口）。
     *
     * 内容先经 [LogRedactor] 脱敏（文件在写入时已脱敏，这里再跑一次作为防御性兜底）。
     * 调用前不必自己 `LogManager.flush()` —— 这里会先把写盘队列刷下去。
     */
    suspend fun export(context: Context): Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        LogManager.flush()
        val raw = currentLogText()
        if (raw.isBlank()) return@withContext Result.Failed(context.getString(R.string.log_export_empty))

        val text = LogRedactor.redact(raw)
        val fileName = zipFileName(System.currentTimeMillis())
        // 一个包两份文件：索引在前（人先看到），原始日志在后
        val bytes = buildLogArchive(
            linkedMapOf(
                REPORT_ENTRY_NAME to LogRedactor.redact(
                    buildLogReport(
                        LogManager.all(),
                        System.currentTimeMillis(),
                        appInfo(),
                        // 导出这一刻的显示配置：用户可能在会话中途切过刷新率（见 §5 的说明）
                        liveDisplayLine(context),
                    ),
                ),
                LOG_ENTRY_NAME to text,
            ),
        )
        writeToCache(context, fileName, bytes)
    }

    /** 分享意图（调用方用 `Intent.createChooser` 包一层再 startActivity）。 */
    fun shareIntent(context: Context, ok: Result.Ok): Intent = Intent(Intent.ACTION_SEND).apply {
        type = MIME_ZIP
        putExtra(Intent.EXTRA_STREAM, ok.uri)
        putExtra(Intent.EXTRA_SUBJECT, ok.fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    // ── 内部：内容 ──

    /** 写进索引的版本信息（取自编译期注入的 BuildConfig）。 */
    private fun appInfo() = ExportAppInfo(
        engineeringVersion = BuildConfig.ENGINEERING_VERSION,
        standardVersion = BuildConfig.STANDARD_VERSION,
        buildTime = BuildConfig.BUILD_TIME,
        gitHash = BuildConfig.GIT_HASH,
        debug = BuildConfig.DEBUG,
    )

    /**
     * 当前日志文本：**文件优先，内存环形缓冲兜底**。
     *
     * 兜底这条不是多余：首次启动后立刻导出时文件可能还没落盘（写盘是异步的），
     * 没有它就会导出一个空包 —— 而「导出为空」比「导出失败」更难排查。
     */
    private fun currentLogText(): String {
        val fromFile = runCatching { LogManager.logFile()?.takeIf { it.isFile }?.readText() }.getOrNull()
        if (!fromFile.isNullOrBlank()) return fromFile
        return LogManager.all().asReversed().joinToString("\n") { logLine(it) }
    }

    // ── 内部：落盘（应用缓存 + FileProvider） ──

    private fun writeToCache(context: Context, fileName: String, bytes: ByteArray): Result =
        runCatching {
            val dir = File(context.cacheDir, CACHE_DIR)
            if (!dir.isDirectory && !dir.mkdirs()) {
                return Result.Failed(context.getString(R.string.log_export_failed, dir.absolutePath))
            }
            // 只留最近两个包：缓存不是归档，旧的让系统回收即可
            dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(2)?.forEach { it.delete() }

            val file = File(dir, fileName)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, authority(context), file)
            Result.Ok(uri, fileName, context.getString(R.string.log_export_cache_location), bytes.size.toLong())
        }.getOrElse { failureOf(it, context) }

    /** 把异常翻译成「用户能看懂」的失败。 */
    private fun failureOf(t: Throwable, context: Context): Result.Failed {
        val message = when (t) {
            is java.io.IOException -> context.getString(
                R.string.log_export_io_failed,
                t.message ?: context.getString(R.string.log_export_io_unknown),
            )
            else -> context.getString(
                R.string.log_export_failed,
                t.message ?: t::class.java.simpleName,
            )
        }
        return Result.Failed(message)
    }
}

/** 压缩包文件名（纯函数，便于单测）：`branchbase-logs-20260922-204530.zip`。 */
internal fun zipFileName(nowMs: Long): String =
    "branchbase-logs-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(java.util.Date(nowMs)) + ".zip"

/**
 * 打包成 zip（纯函数，便于单测）：每个条目一份文本，UTF-8。
 *
 * 用内存里的 [ByteArrayOutputStream]：日志只有几百 KB，一次写完比边写边落盘简单得多，
 * 也避免「写了一半失败」在下载目录里留下半截文件。
 */
internal fun buildLogArchive(entries: Map<String, String>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        entries.forEach { (name, text) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

// ── 索引（report.md） ──

/**
 * 最近一次启动的**整块**设备档案（`[设备]` 连续行）。
 *
 * 一份导出包可能横跨多个会话：取第一条会把「上次启动时的 60Hz」当成这次的状态。
 * 从最后一条 `机型 …` 往回找、向后收同一 tag 的连续行（最多 6 行，防脏数据把整份日志吞进来）。
 */
internal fun latestDeviceProfile(entries: List<LogEntry>): List<String> {
    if (entries.isEmpty()) return emptyList()
    // `LogManager.all()` 是「最新在前」（`addFirst`）：同一次启动的 5 行档案在列表里是**倒序**的。
    // 2026-11-30 的真机导出暴露过这个前提没写对：只摘到 1 行「机型」。
    // 这里按条目时间判断方向，两种顺序都能取整块（单测覆盖两个方向）。
    val newestFirst = entries.first().time >= entries.last().time
    val isHeader = { e: LogEntry -> e.tag == DeviceProfile.TAG && e.message.startsWith("机型 ") }
    val start = if (newestFirst) entries.indexOfFirst(isHeader) else entries.indexOfLast(isHeader)
    if (start < 0) return emptyList()
    val step = if (newestFirst) -1 else 1
    val out = ArrayList<String>(6)
    var i = start
    while (i in entries.indices && entries[i].tag == DeviceProfile.TAG && out.size < 6) {
        out += entries[i].message
        i += step
    }
    // 两个方向都**不需要**再反转：
    // - 最新在前时从「机型」往回扫，本身就是 机型→屏幕→…→App 的时间正序；
    // - 最旧在前时从「机型」往后扫，同样是时间正序。
    return out
}

/** 写进索引的 App 版本信息（在 `export()` 里由 `BuildConfig` 填，测试可直接构造）。 */
internal data class ExportAppInfo(
    val engineeringVersion: String,
    val standardVersion: String,
    val buildTime: String,
    val gitHash: String,
    val debug: Boolean,
)

private val reportTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
}
private val reportClockFmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
    timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
}

/**
 * 压缩包里的**索引/报告**（纯函数，便于单测）。
 *
 * 它是「同一批日志的另一种呈现」，不是新数据源：所有数字都从 [entries] 现算，
 * 所以**索引与原始日志不可能互相矛盾** —— 有疑问以原始日志为准。
 *
 * 三件事各有用处：
 * 1. **概览**（版本 / 条数 / 时间范围 / 类别分布）—— 收到日志的人先看这个，判断「是不是这份日志」；
 * 2. **怎么读**（行格式 + 检索词）—— 不必先读代码；
 * 3. **锚点词典**（[LOG_ANCHORS]）—— 关键路径打了哪些 tag，`grep` 一个词就能看到整条链路。
 */
internal fun buildLogReport(
    entries: List<LogEntry>,
    nowMs: Long,
    app: ExportAppInfo,
    liveDisplay: String? = null,
): String {
    val sb = StringBuilder()
    val levels = entries.groupingBy { it.level }.eachCount()
    val categories = entries.groupingBy { it.category }.eachCount()
    val topTags = entries.groupingBy { it.tag }.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(8)

    // ⚠️ 这段报告正文**按约定保持中文**（§7：导出包是排障产物，不是界面文案）：
    // 它引用的类别名（UI / 网络 / …）、锚点词（慢帧 / 启动 …）本身就是固定中文，
    // 翻译会让同一份包在不同语言下对不上锚点词典，也会让 grep 示例失效。
    // 要跟界面语言走的只有上面的 `Result.Failed` 提示。
    sb.appendLine("# Branchbase 日志包 · 索引")
    sb.appendLine()
    sb.appendLine("> 这个压缩包里是**两份文件**：本索引（概览，给人看）与 `branchbase.log`（原始日志，全文检索用）。")
    sb.appendLine("> 索引里的数字都从同一批日志现算，不含额外信息 —— **有疑问以原始日志为准**。")
    sb.appendLine()

    sb.appendLine("## 1. 这份包从哪来")
    sb.appendLine()
    sb.appendLine("| 项 | 值 |")
    sb.appendLine("|---|---|")
    sb.appendLine("| 导出时间 | ${reportTimeFmt.format(java.util.Date(nowMs))}（北京时间） |")
    sb.appendLine("| 工程版本 | ${app.engineeringVersion} |")
    sb.appendLine("| 标准版本号 | ${app.standardVersion} |")
    sb.appendLine("| 构建时间 | ${app.buildTime} |")
    sb.appendLine("| 提交 | ${app.gitHash} |")
    sb.appendLine("| 通道 | ${if (app.debug) "Debug（Beta）" else "Release"} |")
    sb.appendLine()

    sb.appendLine("## 2. 日志概览")
    sb.appendLine()
    sb.appendLine("| 项 | 值 |")
    sb.appendLine("|---|---|")
    sb.appendLine("| 条数 | ${entries.size}（ERROR ${levels[LogLevel.ERROR] ?: 0} / WARN ${levels[LogLevel.WARN] ?: 0}） |")
    val range = if (entries.isEmpty()) {
        "（空）"
    } else {
        // 缓冲是「最新在前」，这里按时间正序写，否则读起来像倒放
        "${reportClockFmt.format(java.util.Date(entries.minOf { it.time }))} → ${reportClockFmt.format(java.util.Date(entries.maxOf { it.time }))}"
    }
    sb.appendLine("| 时间范围 | $range |")
    sb.appendLine(
        "| 按类别 | " + LogCategory.entries.joinToString(" · ") { "${it.label} ${categories[it] ?: 0}" } + " |",
    )
    sb.appendLine(
        "| 出现最多的 tag | " +
            (if (topTags.isEmpty()) "（空）" else topTags.joinToString("、") { "${it.key}×${it.value}" }) + " |",
    )
    sb.appendLine()

    sb.appendLine("## 3. 包内文件")
    sb.appendLine()
    sb.appendLine("| 文件 | 是什么 |")
    sb.appendLine("|---|---|")
    sb.appendLine("| `${LogExporter.REPORT_ENTRY_NAME}` | 本文件：概览 + 怎么读 + 锚点词典 |")
    sb.appendLine("| `${LogExporter.LOG_ENTRY_NAME}` | 原始日志（UTF-8 文本，逐行） |")
    sb.appendLine()

    sb.appendLine("## 4. 怎么读")
    sb.appendLine()
    sb.appendLine("- 每行格式：`HH:mm:ss.SSS [类别] [tag] LEVEL 消息`，类别 ∈ UI / 网络 / 远端 / 本地。")
    sb.appendLine("- 常用检索：`ERROR`、`WARN`、`[网络]`、`慢帧`、`设备`、`启动`。")
    sb.appendLine("- 崩溃/卡顿类问题先搜 `慢帧`；接口类问题先搜 `[网络]`；本地 git 类问题先搜 `[本地]`。")
    sb.appendLine()

    // 设备档案取**最近一次启动**的整块（5 行），不是只取全文件第一条：
    // 一份包常常横跨多个会话/多次切换刷新率，拿最早那条会把结论带偏
    // （2026-11-30 现场：档案还是 60Hz，设备早已切到 120Hz）。
    val device = latestDeviceProfile(entries)
    sb.appendLine("## 5. 设备档案")
    sb.appendLine()
    sb.appendLine("```")
    if (device.isEmpty()) {
        sb.appendLine("（这份日志里没有设备档案：启动那条已被轮转覆盖，或本次是异常启动）")
    } else {
        device.forEach { sb.appendLine(it) }
    }
    sb.appendLine("```")
    sb.appendLine()
    sb.appendLine("**导出时（live）**：${liveDisplay ?: "（读不到）"}")
    sb.appendLine()
    sb.appendLine(
        "> 档案在每次 `App 启动` 记一次；运行中改「屏幕刷新率」会追加一条 " +
            "`[设备] 刷新率变化 60.0Hz → 120.0Hz（预算 16.0ms / 慢帧 32.0ms）`。" +
            "会话中途切换过刷新率时，以**导出时这行**与日志里的**变化行**为准，不要只看启动档案。",
    )
    sb.appendLine()

    sb.appendLine("## 6. 关键路径锚点（直接 grep 这些词）")
    sb.appendLine()
    sb.appendLine("| tag | 记录什么 |")
    sb.appendLine("|---|---|")
    LOG_ANCHORS.forEach { (tag, what) -> sb.appendLine("| `$tag` | $what |") }
    sb.appendLine()
    sb.appendLine("> 锚点表是**契约**：改 tag 等于改契约（旧日志会对不上这张表）。表里的每个 tag 都有单测确认它真的被用过。")

    return sb.toString()
}

