package com.branchbase.editor

import android.content.Context
import java.io.IOException

/**
 * 语法缓存（versionCode 773）：按语种加载编译过的语法，缓存最近用过的几份。
 *
 * 方法是**阻塞**的（读资产、解析 JSON），只能在后台线程调用 —— 编辑器在主线程上用
 * [BranchbaseEditorView.applyHighlight] 要语法，调用方负责把它放到后台线程上。
 *
 * 782 起对外开了 [warm]（设置页的「语法高亮预缓存」按「最近打开过的语种」预热）。
 */
object EditorSyntaxCache {

    /** 最近用过的语种最多留这么多个（与 603 的口径一致）。 */
    const val MAX_ENTRIES = 6

    private val lock = Any()

    /** 语种 → 语法（按访问顺序排，最久没用的在最前面）。 */
    private val entries = LinkedHashMap<EditorLanguage, EditorSyntax>(16, 0.75f, true)

    /** 本次运行里已经判定不可用的语种（加载失败）：不再重试。 */
    private val unavailable = HashSet<EditorLanguage>()

    /**
     * 取一个语种的语法：缓存里有就直接给，没有就现场加载（连它 `include` 的那几个语种一起读进同一个注册表）。
     * 依赖的语法文件读不到只跳过那一份（那一段不高亮），主语种读不到才算这个语种加载失败（见 [readSyntaxSources]）。
     *
     * 失败分两种：
     * - 普通失败（资产读不到、JSON 坏了……`Exception` 级）返回 null 并把该语种记成本次运行不可用 ——
     *   调用方按「这个语种不高亮」处理，不弹提示、不崩；
     * - `Error` 级（内存不够 / 栈溢出）记完不可用后**原样抛出**：那不是某个语法的问题，调用方要按事故上报。
     */
    internal fun load(context: Context, language: EditorLanguage): EditorSyntax? {
        synchronized(lock) {
            entries[language]?.let { return it }
            if (language in unavailable) return null
        }
        return try {
            val sources = readSyntaxSources(language) { next ->
                context.assets.open(next.assetPath).use { it.readBytes().toString(Charsets.UTF_8) }
            }
            val syntax = EditorSyntaxRegistry.fromSources(sources).get(language.scopeName)
                ?: error("${language.label} 的语法没有加载出结果")
            synchronized(lock) {
                entries[language] = syntax
                while (entries.size > MAX_ENTRIES) {
                    val eldest = entries.entries.first()
                    entries.remove(eldest.key)
                }
            }
            syntax
        } catch (e: Exception) {
            synchronized(lock) { unavailable += language }
            null
        } catch (t: Error) {
            synchronized(lock) { unavailable += language }
            throw t
        }
    }

    /**
     * 预缓存（versionCode 782）：把给定的语种（调用方按「最近打开过的」给）逐个加载进缓存。阻塞，后台线程。
     *
     * 单个语种加载失败（`Exception` 级，比如某个语法文件有问题）只记它不可用、继续下一个；
     * `Error` 级（OOM / 栈溢出）原样抛出 —— 那不是某个语法的问题，是预缓存整体出事了。
     */
    fun warm(context: Context, languages: List<EditorLanguage>) {
        for (language in languages) load(context, language)
    }
}

/**
 * 读一个语种和它 `include` 的那几个语种的语法全文（依赖的依赖一并带上），每个语种只读一次。
 *
 * 主语种读不到（[read] 抛 [IOException]）原样抛出去 —— 调用方按「这个语种加载失败」处理。
 * 依赖读不到只跳过它和它的依赖：缺一个被引用的语法只是那一段不高亮，不该让整个语种不可用
 * （与注册表跳过解析不了的语法是同一个口径）。
 */
internal fun readSyntaxSources(language: EditorLanguage, read: (EditorLanguage) -> String): List<String> {
    val sources = ArrayList<String>()
    val queue = ArrayDeque<EditorLanguage>()
    val seen = HashSet<EditorLanguage>()
    queue.add(language)
    while (queue.isNotEmpty()) {
        val next = queue.removeFirst()
        if (!seen.add(next)) continue
        val text = try {
            read(next)
        } catch (e: IOException) {
            if (next == language) throw e
            continue
        }
        sources += text
        queue.addAll(next.includes)
    }
    return sources
}
