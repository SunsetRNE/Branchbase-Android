package com.branchbase.ui.settings

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import com.branchbase.editor.EditorHighlightFailure
import com.branchbase.editor.EditorHighlightStage
import com.branchbase.editor.EditorLanguage
import com.branchbase.editor.EditorSyntaxCache
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.log.decodeExitTrace
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch

/** 崩溃提示的两种（用户裁决）：应用闪退开屏提示；后台静默崩溃进编辑器设置页才提示。 */
internal enum class HighlightCrashKind { CRASH, SILENT }

/**
 * 一条崩溃提示。同一类 = 崩溃种类 + 语种 + 异常类型（[key]），只弹一次。
 *
 * [language] 为空表示「预缓存整体出事」（没有具体语种）。
 */
internal data class HighlightNotice(
    val kind: HighlightCrashKind,
    val stage: EditorHighlightStage?,
    val language: EditorLanguage?,
    val errorType: String,
) {
    val key: String get() = listOf(kind.name, stage?.name ?: "-", language?.name ?: "-", errorType).joinToString("|")

    fun encode(): String = key

    companion object {
        fun decode(line: String): HighlightNotice? {
            val parts = line.split('|')
            if (parts.size != 4) return null
            val kind = HighlightCrashKind.entries.firstOrNull { it.name == parts[0] } ?: return null
            val stage = EditorHighlightStage.entries.firstOrNull { it.name == parts[1] }
            val language = EditorLanguage.entries.firstOrNull { it.name == parts[2] }
            return HighlightNotice(kind, stage, language, parts[3])
        }
    }
}

/**
 * 语法高亮的崩溃守望（versionCode 603；728 换内核时删掉，782 按新内核接回）。
 *
 * ## 两种崩溃
 *
 * - **应用闪退**：进程真的死了。靠**面包屑**归因 —— 挂上高亮时落盘「哪个进程、哪个语种」，
 *   下次启动读系统留的退出记录（`ApplicationExitInfo`）：上一程是闪退、崩溃栈里有高亮引擎的帧、
 *   且当时挂着那个语种，三者齐了才归因到高亮。否则别的闪退也会弹高亮的窗。
 * - **后台静默崩溃**：被兜住了、App 没死（预缓存整体失败 / 渲染期分词出错 / 后台分词卡死）。
 *
 * ## 自动关闭（默认开，用户可关）
 *
 * 「崩溃后自动关闭」开着时：预缓存崩溃 → 关预缓存；归因到某语种 → 关**该语种**的高亮
 * （从语种列表里取消勾选，其余语种照常）。关掉后应用不替用户关任何东西。
 *
 * 所有方法都可在任意线程调用（模块的失败回调在主线程，守望自己的活在一根单线程上）。
 */
internal object HighlightCrashWatch {

    private const val BREADCRUMB = "highlight-active"
    private const val TRACE_LIMIT = 256 * 1024

    /** 面包屑与上报专用：单线程，保证写入不交错。 */
    private val scope = CoroutineScope(
        SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher(),
    )

    /** 当前进程里挂着高亮的页面 → 语种（面包屑的内容）。 */
    private val active = ConcurrentHashMap<String, EditorLanguage>()

    /**
     * 归因只看栈里有没有高亮引擎自己的帧（分词器 / 正则层 / 语法模型 / 主题 / 后台分词）。
     *
     * 刻意**不**认整个 `:editor`：编辑器别处出的错（与高亮无关）栈里也有 `com.branchbase.editor` 的帧，
     * 认了就误报。类名在 `HighlightWiringTest` 里钉着 —— 内核改了类名要同步这里。
     */
    private val HIGHLIGHT_FRAMES = listOf(
        "EditorToken", "EditorScopeStack", "EditorStateStack",
        "JavaUtilRegexEngine", "EditorRegex", "EditorTranslatedRegex",
        "EditorSyntax", "EditorPatternList", "EditorCompiledCapture",
        "EditorMatchRule", "EditorBeginEndRule", "EditorBeginWhileRule",
        "EditorGrammar", "EditorCapture",
        "EditorTheme", "EditorStyle", "EditorStyledRange",
        "EditorHighlightSession", "EditorHighlightWorker", "EditorHighlightBatch", "EditorHighlightWindow",
    ).map { "com.branchbase.editor.$it" }

    private val ERROR_TYPE = Regex("""[\w.$]*?(\w+(?:Exception|Error))""")

    /**
     * 兜底留痕（785）：失败只记一条日志（步骤 + 异常类型），不记异常消息。
     *
     * 面包屑写不进去、读不到退出记录、提示记不下来，都不该让高亮页面或启动跟着出事。
     */
    private inline fun <T> logged(step: String, block: () -> T): Result<T> =
        runCatching(block).onFailure {
            Logger.warn(LogCategory.LOCAL_TASK, "高亮守望", "$step 失败：${it.javaClass.simpleName}")
        }

    // ───────────────── 面包屑 ─────────────────

    /** 某页挂上了 [language] 的高亮（主线程）。 */
    fun markActive(context: Context, token: String, language: EditorLanguage) {
        active[token] = language
        val app = context.applicationContext
        scope.launch { logged("写面包屑") { writeBreadcrumb(app) } }
    }

    /** 某页不再挂着高亮（离开页面 / 换语种 / 降级）。 */
    fun markInactive(context: Context, token: String) {
        active.remove(token)
        val app = context.applicationContext
        scope.launch { logged("写面包屑") { writeBreadcrumb(app) } }
    }

    private fun breadcrumbFile(context: Context) = File(context.filesDir, BREADCRUMB)

    private fun writeBreadcrumb(context: Context) {
        val file = breadcrumbFile(context)
        if (active.isEmpty()) {
            file.delete()
            return
        }
        val now = System.currentTimeMillis()
        val text = active.values.joinToString("\n") { "${Process.myPid()} ${it.name} $now" }
        // 先写临时文件再改名：进程在写的过程中被杀，也不会留下半截内容
        val tmp = File(file.parentFile, "$BREADCRUMB.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private data class Breadcrumb(val pid: Int, val language: EditorLanguage)

    private fun parseBreadcrumb(line: String): Breadcrumb? {
        val parts = line.split(' ')
        if (parts.size != 3) return null
        val pid = parts[0].toIntOrNull() ?: return null
        val language = EditorLanguage.entries.firstOrNull { it.name == parts[1] } ?: return null
        return Breadcrumb(pid, language)
    }

    // ───────────────── 启动：上一程是不是挂着高亮时闪退 ─────────────────

    /** 启动后调一次（IO 线程）：归因上一程的闪退，成立则记一条 [HighlightCrashKind.CRASH]。 */
    fun checkPreviousCrash(context: Context) {
        val app = context.applicationContext
        val file = breadcrumbFile(app)
        if (!file.exists()) return
        val previous = logged("读面包屑") { file.readLines() }
            .getOrNull().orEmpty().mapNotNull { parseBreadcrumb(it) }
        file.delete()
        // 同一进程留下的（上次没清干净）：不是上一程
        val fromPreviousProcess = previous.filter { it.pid != Process.myPid() }
        if (fromPreviousProcess.isEmpty()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val exits = logged("读退出记录") {
            manager.getHistoricalProcessExitReasons(app.packageName, 0, 8)
        }.getOrNull().orEmpty()
        val last = fromPreviousProcess.last()
        val info = exits.firstOrNull { it.pid == last.pid } ?: return
        val crashed = info.reason == ApplicationExitInfo.REASON_CRASH ||
            info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
        if (!crashed) return
        val trace = logged("读崩溃栈") {
            info.traceInputStream?.use { decodeExitTrace(it.readNBytes(TRACE_LIMIT)) }
        }.getOrNull().orEmpty()
        if (HIGHLIGHT_FRAMES.none { trace.contains(it) }) return
        record(
            app,
            HighlightNotice(HighlightCrashKind.CRASH, null, last.language, errorTypeOf(trace)),
        )
    }

    private fun errorTypeOf(trace: String): String =
        ERROR_TYPE.find(trace)?.groupValues?.get(1) ?: "Crash"

    // ───────────────── 静默崩溃（被兜住的） ─────────────────

    /**
     * 模块的高亮失败回调。
     *
     * 单个语种的语法文件加载失败（普通 `Exception`）**不算崩溃** —— 只记它不可用，不提示、不自动关闭。
     * 渲染期出错、后台分词卡死（看门狗踩了）、或任何 `Error` 级（OOM / 栈溢出）才算。
     */
    fun reportSilent(context: Context, failure: EditorHighlightFailure) {
        val crashLevel = failure.stage == EditorHighlightStage.RENDER ||
            failure.stage == EditorHighlightStage.STALL ||
            failure.error is Error
        if (!crashLevel) return
        val app = context.applicationContext
        val notice = HighlightNotice(
            HighlightCrashKind.SILENT,
            failure.stage,
            failure.language,
            failure.error.javaClass.simpleName,
        )
        scope.launch { logged("记提示") { record(app, notice) } }
    }

    /** 预缓存整体出事（`Error` 级，或预缓存任务本身失败）。 */
    fun reportPreCacheCrash(context: Context, error: Throwable) {
        val app = context.applicationContext
        val notice = HighlightNotice(
            HighlightCrashKind.SILENT,
            EditorHighlightStage.LOAD,
            null,
            error.javaClass.simpleName,
        )
        scope.launch { logged("记提示") { record(app, notice) } }
    }

    // ───────────────── 预缓存 ─────────────────

    /** 启动后预热「最近打开过、且勾着」的语种（阻塞，须在 IO 线程）。开关关着什么都不做。 */
    fun warm(context: Context) {
        val app = context.applicationContext
        if (!HighlightPrefs.preCache(app)) return
        val recent = HighlightPrefs.recentLanguages(app)
            .filter { HighlightPrefs.isEnabled(app, it) }
            .take(EditorSyntaxCache.MAX_ENTRIES)
        EditorSyntaxCache.warm(app, recent)
    }

    /** 在后台线程预热（给设置页刚打开开关时用）。失败按预缓存崩溃记。 */
    fun warmAsync(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { warm(app) }.onFailure { reportPreCacheCrash(app, it) }
        }
    }

    // ───────────────── 记录：自动关闭 + 入队提示 ─────────────────

    private fun record(context: Context, notice: HighlightNotice) {
        if (HighlightPrefs.autoCloseOnCrash(context)) {
            val language = notice.language
            if (language != null) {
                HighlightPrefs.setLanguageEnabled(context, language, false, commit = true)
            } else {
                HighlightPrefs.setPreCache(context, false, commit = true)
            }
        }
        if (HighlightPrefs.crashDialog(context)) {
            HighlightPrefs.queueNotice(context, notice)
        }
    }
}
