package com.branchbase.ui.log

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 「上一程是怎么结束的」上报。
 *
 * ## 为什么需要它（2026-09-27 真机闪退）
 *
 * 用户反馈「莫名其妙的闪退」，导出的日志包里**一行异常都没有**（39 条，ERROR 0 / WARN 0）：
 * 最后一行是 `09:12:24.205 L1 直出 repo-list:releases:…`（刚切到「发布」Tab），下一条就是
 * `09:12:28.890 启动 ▸ 日志初始化` —— 进程在中间那 4.7 秒里**直接没了**，而我们没有任何通道
 * 知道它是怎么没的：
 * 1. 进程被 `SIGKILL` / OOM 杀掉时，Java 层根本没有机会执行任何代码（写不进日志）；
 * 2. 未捕获异常虽然能写，但这个 App **从未安装** `Thread.setDefaultUncaughtExceptionHandler`；
 * 3. 容器里拿不到 logcat / tombstone（设备 shell 通道未授权），用户也不可能天天抓 bugreport。
 *
 * 系统其实**一直记着**：`ActivityManager.getHistoricalProcessExitReasons(pkg, 0, n)`（API 30+）保留最近
 * 若干次进程退出的**原因、时间、优先级、内存占用，以及崩溃/ANR 时的调用栈**（`getTraceInputStream()`）。
 * 这份记录是系统写的，不需要我们当时活着 —— 所以它既能补上「上一次已经发生过的闪退」，
 * 也能覆盖「进程被杀得一句话都来不及说」的那一类。
 *
 * ## 上报策略
 * - **不只是最新一条**：装新包时旧进程会以「包被更新」结束，那才是最新一条；只报最新一条会把
 *   真正的闪退挤掉。所以按时间**逐个**报「比上次报过的时间戳新」的异常退出（上限 [EXIT_REPORT_LIMIT] 条）。
 * - **跨进程去重**：上报到哪一刻记在 `log_runtime` 这份**独立** prefs 里（不是设置项 —— 它没有
 *   用户可见的语义，塞进 `branchbase` 命名空间会污染「设置键只在 SettingsKeys 里声明」的规矩）。
 * - **主进程与渲染进程分开**：系统会把自己拉起的 WebView isolated / sandboxed 渲染进程的退出
 *   记录也一起还给我们（2026-11-29 现场：`[ISOLATED NOT NEEDED] isolated not needed`，
 *   reason 13 / importance 300）。它不是 App 主进程：正常回收记 **INFO「渲染进程」**；
 *   只有渲染进程自己的闪退 / ANR 才按 **ERROR「异常退出」** 报（抬头会写清是渲染进程）。
 * - **栈进日志时逐行补表头**（[logFileLines]）：日志格式契约是「一行一条、每行都有表头」，
 *   栈直接写进去会留下没有表头的裸行，`grep` 立刻就错行。
 */
internal const val EXIT_LOG_TAG = "异常退出"

/** 非事故的进程退出（系统回收 / 用户划掉 / 装包更新…）用的标签 —— 与「异常退出」分开，便于过滤。 */
internal const val EXIT_END_TAG = "进程结束"

/**
 * **WebView 渲染进程**（isolated / sandboxed）的退出标签。
 *
 * 它不是 App 主进程：宿主 App 还在跑、下一程启动时系统却会把渲染进程的退出记录一起带出来
 * （2026-11-29 现场：`[ISOLATED NOT NEEDED] isolated not needed`，reason 13、importance 300）。
 * 这类回收是**正常**的，不能和「上次进程结束」混用，更不能算 WARN —— 否则每次 WebView 回收
 * 都会在下一次启动刷一条假警报。
 */
internal const val EXIT_RENDER_TAG = "渲染进程"

/** 一次最多回溯上报几次异常退出：够覆盖「装新包杀旧进程」这一档，又不至于把陈年旧账全翻出来。 */
internal const val EXIT_REPORT_LIMIT = 3

/** 向系统一次要多少条历史退出记录（要得越多越过期，取 8 条足够覆盖上面那 [EXIT_REPORT_LIMIT] 条）。 */
internal const val EXIT_REPORT_HISTORY = 8

/** 栈最多留多少行。 */
internal const val EXIT_TRACE_MAX_LINES = 60

/** 栈最多留多少字符（native tombstone 动辄上百 KB，全写进去会把导出包撑爆）。 */
internal const val EXIT_TRACE_MAX_CHARS = 8000

/** 一次最多从系统那份 trace 里读多少字节：它是全局环形缓冲里的文件，可能很大，不值得整份读进来。 */
internal const val EXIT_TRACE_READ_MAX_BYTES = 64 * 1024

/**
 * 「已上报到哪个时刻」的落盘位置。
 *
 * 单独一份 prefs（而不是 `SettingsKeys.PREFS`）：这是**运行时状态**，不是设置项。
 */
private const val EXIT_PREFS = "log_runtime"
private const val KEY_EXIT_REPORTED_UPTO = "exit_reported_upto"

/**
 * 一次进程退出的**事实**：从 `ApplicationExitInfo` 抄出来的纯数据。
 *
 * 抽成 data class 是为了让「挑哪些上报 / 怎么写成日志正文」这两件事能在纯 JVM 单测里钉住 ——
 * `ApplicationExitInfo` 本身在单测里造不出来（final 类、无公开构造函数）。
 */
internal data class ExitFacts(
    val timestampMs: Long,
    val reason: Int,
    val importance: Int,
    val pid: Int,
    val processName: String,
    val description: String?,
    val pssKb: Long,
    val rssKb: Long,
    val trace: String?,
    /**
     * 是否是**宿主进程**（主进程，或本包 manifest 里声明的 `:xxx` 子进程）。
     *
     * WebView 的 isolated / sandboxed 渲染进程在这里是 `false`：它由 Chromium 拉起、
     * 由系统回收，「App 是怎么死的」这件事与它无关。字段带默认值 `true`，老调用点
     * （含单测）不用改；只在 [ExitWatch.toFacts] 里按真实进程名填。
     */
    val isHostProcess: Boolean = true,
)

/**
 * 一次进程退出的**场景**（纯数据，便于单测）。
 *
 * ## 为什么在「原因码」之上再分一层
 *
 * `REASON_OTHER(13)` 是一个**垃圾桶**：系统 / OEM 把后台缓存进程直接杀掉时给的就是它。
 * 真机现场（2026-11-24）：
 *
 * ```
 * 上次异常退出：… · 其它（原因码 13）
 * 进程 com.branchbase pid 3182 · 退出时 后台缓存（400） / RSS 197MB
 * 系统描述 [UNKNOWN] o-kill(4010)
 * （系统没有留下栈…）
 * ```
 *
 * 这一条**不是崩溃**，却和闪退一样记成 `ERROR · 异常退出` —— 日志里就分不清
 * 「真出事了」和「被系统回收了」。所以按 (原因码, 优先级, 系统描述) 判一个**场景**，
 * 级别、标签、措辞都跟着场景走：
 *
 * | 场景 | 级别 | 算不算事故 |
 * |---|---|---|
 * | 闪退 / native 崩溃 / ANR | ERROR | 是（「异常退出」） |
 * | 低内存回收 / 被信号杀 / OEM 结束后台 / 占用过高 | WARN | 否（「进程结束」） |
 * | 冻结回收 / 用户划掉 / 装包更新 / 自己退出 / 权限变更 | INFO | 否 |
 */
internal enum class ExitScenario(
    val label: String,
    val level: LogLevel,
    /** 这类退出**正常会带调用栈**吗？没有栈时的措辞按它分档。 */
    val expectsTrace: Boolean,
    /** 算不算「事故」——决定正文用「异常退出」还是「进程结束」、以及日志标签。 */
    val isIncident: Boolean,
) {
    CRASH("闪退（未捕获异常）", LogLevel.ERROR, true, true),
    NATIVE_CRASH("闪退（native 崩溃）", LogLevel.ERROR, true, true),
    ANR("无响应（ANR）", LogLevel.ERROR, true, true),
    LOW_MEMORY("低内存回收（LMK）", LogLevel.WARN, false, false),
    SIGNALED("被信号杀死", LogLevel.WARN, false, false),
    OEM_KILL("被系统 / OEM 结束后台进程", LogLevel.WARN, false, false),
    EXCESSIVE_USAGE("被系统判定占用过高", LogLevel.WARN, false, false),
    FREEZER("被系统冻结回收", LogLevel.INFO, false, false),
    USER_STOPPED("用户主动结束（划掉 / 强制停止）", LogLevel.INFO, false, false),
    APP_UPDATE("应用更新（装包替换旧进程）", LogLevel.INFO, false, false),
    SELF_EXIT("自己退出", LogLevel.INFO, false, false),
    SYSTEM_OTHER("系统结束（原因不明）", LogLevel.WARN, false, false),
    UNKNOWN("未知", LogLevel.WARN, false, false),
}

/** 「后台缓存」档的优先级数值（`IMPORTANCE_CACHED`），用于判断 13 号是不是后台回收。 */
private const val IMPORTANCE_CACHED = 400

/**
 * (原因码, 优先级, 系统描述) → 场景（纯函数，`ExitReportTest` 钉住）。
 *
 * 13 号的判据：**后台缓存态**（`importance >= 400`）或系统描述里带 `kill`（真机是 `o-kill(4010)`）
 * → 系统 / OEM 回收；前台态下的 13 号仍按「系统结束（原因不明）」处理（那种更可疑）。
 */
internal fun classifyExit(reason: Int, importance: Int, description: String?): ExitScenario = when (reason) {
    1 -> ExitScenario.SELF_EXIT
    2 -> ExitScenario.SIGNALED
    3 -> ExitScenario.LOW_MEMORY
    4 -> ExitScenario.CRASH
    5 -> ExitScenario.NATIVE_CRASH
    6 -> ExitScenario.ANR
    8 -> ExitScenario.SYSTEM_OTHER
    9 -> ExitScenario.EXCESSIVE_USAGE
    10, 11 -> ExitScenario.USER_STOPPED
    12 -> ExitScenario.SYSTEM_OTHER
    13 -> {
        val killedBySystem = importance >= IMPORTANCE_CACHED ||
            description?.contains("kill", ignoreCase = true) == true
        if (killedBySystem) ExitScenario.OEM_KILL else ExitScenario.SYSTEM_OTHER
    }
    14 -> ExitScenario.FREEZER
    15 -> ExitScenario.SYSTEM_OTHER
    16 -> ExitScenario.APP_UPDATE
    else -> ExitScenario.UNKNOWN
}

/**
 * 原因码 → 中文标签（纯函数）。
 *
 * 参数是 `ApplicationExitInfo.getReason()` 的**原始数值**（这里故意不引 `REASON_*` 常量：
 * 常量在单测里要依赖 android.jar，而这张表只回答「这个数字是什么意思」）。
 * 数值已对着 `platforms/android-35/android.jar` 的 `javap -constants` 核过。
 */
internal fun exitReasonLabel(reason: Int): String = when (reason) {
    0 -> "未知"
    1 -> "自己退出（exit / System.exit）"
    2 -> "被信号杀死"
    3 -> "系统低内存回收（LMK）"
    4 -> "Java/Kotlin 未捕获异常（闪退）"
    5 -> "native 崩溃（闪退）"
    6 -> "无响应（ANR）"
    7 -> "初始化失败"
    8 -> "运行时权限变更"
    9 -> "系统判定占用过高"
    10 -> "用户从最近任务划掉"
    11 -> "被强制停止"
    12 -> "依赖被卸载或停用"
    13 -> "其它"
    14 -> "被系统冻结（缓存进程）"
    15 -> "包状态变化"
    16 -> "包被更新（装了新版本）"
    else -> "未知原因码 $reason"
}

/**
 * 值得上报的退出：把「正常的、用户主动的」那几种排掉，剩下的都是我们想知道的。
 *
 * 排掉：`1` 自己退出、`8` 权限变更（用户授权时系统会杀掉进程再拉起，属正常）、
 * `10` 用户划掉、`11` 被强制停止、`12` 依赖被卸载、`14` 被冻结、`15`（包状态变化）与 `16`（装新包）。
 *
 * 保留里最要紧的是 `4/5`（闪退）、`6`（ANR）、`3`（被 LMK 杀）、`2`（被信号杀）、`13`（其它 ——
 * 系统归不了类的那一类往往最可疑）。`0` 未知也保留：总比漏掉强。
 */
internal fun isAbnormalExit(reason: Int): Boolean = when (reason) {
    1, 8, 10, 11, 12, 14, 15, 16 -> false
    else -> true
}

/**
 * 退出时的进程优先级 → 人话。
 *
 * 分档取自 `ActivityManager.RunningAppProcessInfo.IMPORTANCE_*`：前台 100、
 * 前台服务 125、可见 200、可感知 230、常驻服务 300/325、后台缓存 400、空进程 500、不要了 1000。
 * 它一起说明了「它是**在什么处境下**被杀的」—— 后台缓存态被杀大多是系统回收，前台被杀则是闪退。
 */
internal fun exitImportanceLabel(importance: Int): String = when {
    importance <= 125 -> "前台"
    importance <= 230 -> "可见"
    importance <= 325 -> "服务 / 可感知"
    importance <= 400 -> "后台缓存"
    else -> "空进程 / 系统不要了"
}

/**
 * 挑出**这次启动该上报**的退出记录（纯函数）。
 *
 * @param facts 本次读到的全部记录（系统给的顺序是新→旧，这里不依赖顺序）
 * @param reportedUpto 上次上报到的时间戳（`0` = 从没报过）
 * @return 该上报的记录，按时间**正序**（读日志的人从旧看到新）、最多 [limit] 条
 */
internal fun pickExitFacts(
    facts: List<ExitFacts>,
    reportedUpto: Long,
    limit: Int = EXIT_REPORT_LIMIT,
): List<ExitFacts> = facts
    .filter { it.timestampMs > reportedUpto && isAbnormalExit(it.reason) }
    // 取**最近的** limit 条（同一次启动里旧账翻太多会淹掉真正要紧的那条），再按时间正序排
    .sortedByDescending { it.timestampMs }
    .take(limit)
    .sortedBy { it.timestampMs }

/**
 * 系统留下的那份 trace 的**原始字节** → 可读行（纯函数）。
 *
 * 两种形态：
 * - **文本**（Java 崩溃栈 / ANR traces）：没有 NUL 字节，直接按 UTF-8 读。
 * - **native tombstone**（API 31+ 的 `REASON_CRASH_NATIVE` 给的是 **protobuf**）：直接当文本写进
 *   日志是一片乱码。只抽可打印串 —— tombstone 里最要紧的那几样（`signal 11 (SIGSEGV)`、
 *   崩溃地址、`backtrace:` 后面那一串符号）本来就是 ASCII 可打印段。
 */
internal fun decodeExitTrace(bytes: ByteArray): String {
    if (bytes.isEmpty()) return ""
    if (bytes.none { it == 0.toByte() }) return bytes.toString(Charsets.UTF_8)
    return printableRuns(bytes).joinToString("\n")
}

/**
 * 从字节流里抽可打印串（`0x20`~`0x7E`，长度 ≥ [minLen]），按出现顺序返回。
 *
 * 上界取 [EXIT_TRACE_MAX_CHARS] 的两倍：留给 [exitTraceLines] 去截，这里只保证不把内存撑大。
 */
internal fun printableRuns(bytes: ByteArray, minLen: Int = 6): List<String> {
    val out = mutableListOf<String>()
    var total = 0
    val sb = StringBuilder()
    fun flush() {
        if (sb.length >= minLen) {
            out += sb.toString()
            total += sb.length
        }
        sb.setLength(0)
    }
    for (b in bytes) {
        if (total >= EXIT_TRACE_MAX_CHARS * 2) break
        if (b in 0x20..0x7E) sb.append(b.toInt().toChar()) else flush()
    }
    flush()
    return out
}

/**
 * 栈的整理（纯函数）：按行截断、按字符截断，被丢掉的量在末尾交代清楚。
 *
 * 不截断不行：native 崩溃的 tombstone 上百 KB，全塞进日志既撑爆导出包，
 * 也让「最近 1000 条」的内存环形缓冲被一条日志挤掉一大截。
 */
internal fun exitTraceLines(
    trace: String?,
    maxLines: Int = EXIT_TRACE_MAX_LINES,
    maxChars: Int = EXIT_TRACE_MAX_CHARS,
): List<String> {
    val text = trace?.trim().orEmpty()
    if (text.isEmpty()) return emptyList()
    val out = mutableListOf<String>()
    var used = 0
    var dropped = 0
    text.split('\n').forEach { raw ->
        val line = raw.trimEnd()
        if (out.size >= maxLines || used + line.length > maxChars) {
            dropped++
            return@forEach
        }
        out += line
        used += line.length
    }
    if (out.isEmpty()) {
        // 第一行就超限（没有换行的巨行）：宁可截半行，也别一条都不留
        val head = text.take(maxChars)
        out += if (head.length < text.length) "$head…" else head
        dropped = 0
    }
    if (dropped > 0) out += "…（还有 $dropped 行没记：只留前 $maxLines 行 / $maxChars 字）"
    return out
}

/**
 * 一次异常退出的日志正文（**多行**，由 [logFileLines] 逐行补表头）。
 */
internal fun exitReportMessage(f: ExitFacts): String {
    val scenario = classifyExit(f.reason, f.importance, f.description)
    val lines = mutableListOf<String>()
    // 措辞按「是否宿主进程 + 是否事故」分档：
    // - 渲染进程崩溃 = 明确报错，但要说清不是 App 主进程；
    // - 渲染进程被回收 = 正常情况，单独一种抬头；
    // - 宿主进程：只有闪退 / ANR 才叫「异常退出」，其余叫「进程结束」。
    val subProcess = !f.isHostProcess
    val head = when {
        scenario.isIncident && subProcess -> "上次渲染进程崩溃"
        scenario.isIncident -> "上次异常退出"
        subProcess -> "上次 WebView 渲染进程结束"
        else -> "上次进程结束"
    }
    lines += "$head：${logDayStamp(f.timestampMs)} ${formatLogTime(f.timestampMs)}" +
        " · ${scenario.label}（原因码 ${f.reason}）"
    val where = buildString {
        append("进程 ").append(f.processName.ifBlank { "（无名）" })
        append(" pid ").append(f.pid)
        append(" · 退出时 ").append(exitImportanceLabel(f.importance)).append("（${f.importance}）")
        if (f.pssKb > 0) append(" · 内存 PSS ").append(f.pssKb / 1024).append("MB")
        if (f.rssKb > 0) append(" / RSS ").append(f.rssKb / 1024).append("MB")
    }
    lines += where
    if (!f.description.isNullOrBlank()) lines += "系统描述 ${f.description}"
    val trace = exitTraceLines(f.trace)
    if (trace.isEmpty()) {
        lines += when {
            subProcess && !scenario.isIncident ->
                "（渲染进程正常回收，不是 App 主进程退出：系统不提供调用栈）"
            scenario.expectsTrace -> "（系统没有留下栈：这类退出只有原因，没有调用栈）"
            else -> "（非崩溃退出，系统本来就不提供调用栈：${scenario.label}）"
        }
    } else {
        lines += "栈 ${trace.size} 行："
        lines += trace
    }
    return lines.joinToString("\n")
}

/**
 * 这次退出该记什么级别（纯函数，单测钉住）。
 *
 * - 明确的报错（闪退 / native / ANR）：无论哪个进程都记 `ERROR`；
 * - **渲染进程**被系统回收：正常情况，记 `INFO`（场景本身可能被归成 WARN 的 `SYSTEM_OTHER`，
 *   但那是「App 主进程被杀才可疑」的判据，套到 WebView 子进程上就是假警报）；
 * - 其余宿主进程：沿用 [ExitScenario.level]（LMK / OEM kill = WARN，用户结束 / 更新 = INFO）。
 */
internal fun exitReportLevel(f: ExitFacts): LogLevel {
    val scenario = classifyExit(f.reason, f.importance, f.description)
    return if (!f.isHostProcess && !scenario.isIncident) LogLevel.INFO else scenario.level
}

/**
 * 这次退出该用哪个 tag（纯函数）：
 * `异常退出`（明确报错）/ `渲染进程`（WebView 回收，正常）/ `进程结束`（宿主进程非事故）。
 */
internal fun exitReportTag(f: ExitFacts): String {
    val scenario = classifyExit(f.reason, f.importance, f.description)
    return when {
        scenario.isIncident -> EXIT_LOG_TAG
        !f.isHostProcess -> EXIT_RENDER_TAG
        else -> EXIT_END_TAG
    }
}

/**
 * 进程名是不是**宿主进程**（纯函数，`ExitReportTest` 钉住）。
 *
 * 拿不到进程名（空白）时按宿主处理：宁可多报一条，也不静默丢掉真正的主进程退出。
 */
internal fun isHostProcessName(processName: String, packageName: String): Boolean {
    if (processName.isBlank()) return true
    return processName == packageName || processName.startsWith("$packageName:")
}

/**
 * 读系统记录并写日志。
 *
 * 调用点只有一个：`BranchbaseApp.onCreate` 里 `LogManager.init` 之后（写盘线程已就绪、
 * 而且这是启动路径上唯一一个「早于任何业务代码」的稳定插入点）。
 *
 * 级别给 `ERROR`：导出的 `report.md` 会统计 ERROR 条数，用户看到「ERROR 1」就知道这次导出里
 * 有事故可看，不用逐行翻。
 */
internal object ExitWatch {

    /** 上报专用 IO scope：只在需要时起一个协程，不占主线程。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 异步上报（主线程调用只入队）。
     *
     * 416 及以前这里是同步的：`getHistoricalProcessExitReasons` + 最多 8 条记录各自的
     * `traceInputStream` 读取都压在主线程。现在先按时间戳 / 原因筛出**最多 3 条**要报的记录，
     * 再只为它们读 trace —— 读栈本来就不该出现在首帧路径上。
     */
    fun report(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val app = context.applicationContext
        // 读不到上一程的退出记录只影响日志完整性，不能让启动跟着出事（EXEMPTED #5）
        scope.launch { runCatching { reportNow(app) } }
    }

    private fun reportNow(context: Context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        // 只查自己的包（查别人的包要 REAL_GET_TASKS，而且这是「我的进程怎么死的」这件事，
        // 别的包与我们无关）；pid 传 0 = 本包的所有进程。
        val infos = runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, EXIT_REPORT_HISTORY)
        }.getOrNull() ?: return
        // 先只抄「便宜」的字段（原因 / 时间 / 优先级 / 进程名），不读栈；
        // pickExitFacts 按时间戳与原因筛出真正要报的那几条，再回读它们的 trace。
        val facts = infos.map { it.toFacts(context.packageName, includeTrace = false) }
        val prefs = context.applicationContext.getSharedPreferences(EXIT_PREFS, Context.MODE_PRIVATE)
        val reportedUpto = prefs.getLong(KEY_EXIT_REPORTED_UPTO, 0L)
        val infoByKey = infos.associateBy { it.timestamp to it.pid }
        pickExitFacts(facts, reportedUpto).forEach { basic ->
            val info = infoByKey[basic.timestampMs to basic.pid]
            val f = if (info != null) {
                basic.copy(trace = runCatching { info.readTraceCapped() }.getOrNull())
            } else {
                basic
            }
            // 级别与标签都跟「场景 + 是否宿主进程」走：闪退 / ANR 才是 ERROR「异常退出」；
            // 宿主进程被回收 / 用户划掉记 WARN/INFO「进程结束」；WebView 渲染进程正常回收
            // 记 INFO「渲染进程」—— 否则日志里永远分不清「真出事了」「后台被回收」
            // 与「渲染进程正常回收」（2026-11-24 的 o-kill / 2026-11-29 的 isolated 现场）。
            LogManager.log(
                LogCategory.LOCAL_TASK,
                exitReportLevel(f),
                exitReportTag(f),
                exitReportMessage(f),
            )
        }
        // 标记推到「现在」而不是「最后一条记录的时间」：这次启动之前的所有退出都已经处理过，
        // 之后的退出必然带着更大的时间戳（那属于下一个进程），不会被这次的上报吞掉。
        prefs.edit().putLong(KEY_EXIT_REPORTED_UPTO, System.currentTimeMillis()).apply()
    }

    /**
     * 只抄需要的那几样。`trace` 默认不读（[includeTrace] = false）：先按时间戳 / 原因筛出
     * 真正要上报的几条，再只为它们回读 `getTraceInputStream()`。读失败（系统已回收 /
     * 被别家崩溃覆盖）不该让上报整体失败 —— 原因为主，栈是加分项。
     *
     * `pss` / `rss` 的单位是 **kB**（AOSP `ApplicationExitInfo.getPss` 的注释：「in kB」），
     * 所以这里存的已经是 kB，打印时才换算成 MB。
     */
    private fun ApplicationExitInfo.toFacts(packageName: String, includeTrace: Boolean): ExitFacts {
        val name = processName.orEmpty()
        return ExitFacts(
            timestampMs = timestamp,
            reason = reason,
            importance = importance,
            pid = pid,
            processName = name,
            description = description,
            pssKb = runCatching { pss }.getOrDefault(0L),
            rssKb = runCatching { rss }.getOrDefault(0L),
            trace = if (includeTrace) runCatching { readTraceCapped() }.getOrNull() else null,
            isHostProcess = isHostProcessName(name, packageName),
        )
    }

    /** 读系统留的 trace，最多 [EXIT_TRACE_READ_MAX_BYTES] 字节（超出部分本来也会被截掉）。 */
    private fun ApplicationExitInfo.readTraceCapped(): String? {
        val stream = traceInputStream ?: return null
        val bytes = stream.use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            while (buffer.size() < EXIT_TRACE_READ_MAX_BYTES) {
                val read = input.read(chunk)
                if (read <= 0) break
                buffer.write(chunk, 0, minOf(read, EXIT_TRACE_READ_MAX_BYTES - buffer.size()))
            }
            buffer.toByteArray()
        }
        return decodeExitTrace(bytes)
    }
}
