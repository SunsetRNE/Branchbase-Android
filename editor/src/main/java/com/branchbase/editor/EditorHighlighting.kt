package com.branchbase.editor

import android.content.Context
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager
import io.github.rosemoe.sora.lang.analysis.AsyncIncrementalAnalyzeManager
import io.github.rosemoe.sora.lang.analysis.IncrementalAnalyzeManager.LineTokenizeResult
import io.github.rosemoe.sora.lang.completion.CompletionPublisher
import io.github.rosemoe.sora.lang.smartEnter.NewlineHandler
import io.github.rosemoe.sora.lang.styling.CodeBlock
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.langs.textmate.MyState
import io.github.rosemoe.sora.langs.textmate.TextMateAnalyzer
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.GrammarDefinition
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentReference
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import java.io.ByteArrayInputStream
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.eclipse.tm4e.core.grammar.IGrammar
import org.eclipse.tm4e.core.registry.IGrammarSource
import org.eclipse.tm4e.core.registry.IThemeSource
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration

/**
 * 语法高亮（TextMate）—— **可选增强**：任何一步失败都退回无高亮的代码视图，不崩、不留痕。
 *
 * ## 三层隔离（用户裁决：某个语法的渲染崩了，不能让整个 App 崩）
 *
 * | 环节 | 在哪跑 | 谁兜 |
 * |---|---|---|
 * | 加载语法 / 生成主题 | 后台线程（调用方保证，[EditorGrammarCache] 的方法都是阻塞的） | 调用方 `catch (Throwable)` |
 * | 逐行分词 | Sora 的分析线程 | [SafeTextMateAnalyzer]（Sora 自己只兜 `Exception`，**不兜 `Error`**） |
 * | 挂语言 / 配色 | 主线程 | 只挂已经建好的对象；自动缩进 / 符号配对 / 补全三条主线程路径不走 TextMate |
 *
 * ## 为什么每个语种一份注册表
 *
 * Sora 的语法注册表没有「卸载单个语法」的接口，但可以整体 `dispose()`。每个语种一份
 * [GrammarRegistry]，缓存上限到了就淘汰最久没用且没人占着的那份（[EditorGrammarCache.MAX_ENTRIES]）。
 *
 * 主题**不用** Sora 的全局单例，自持一个 [ThemeRegistry]：换主题只通知自己这一圈（分析器与配色方案）。
 * 代价是语法注册表**不在**这一圈里 —— Sora 的 `GrammarRegistry(parent)` 构造器不挂任何主题监听
 * （只有单例 `getInstance()` 挂全局的），而 tm4e 是在分词时按**注册表**里的主题算 token 颜色的，
 * 所以每挂一次高亮都要显式把主题交给它（[EditorHighlighting.prepare]）。漏了这一步不报错，
 * 只是所有 token 都退回正文色。
 */

/** 语法令牌的颜色（ARGB）。由调用方从主题令牌给（例如 App 的 `CodeSyntax`），模块不自带色值。 */
data class EditorHighlightColors(
    val keyword: Int,
    val string: Int,
    val comment: Int,
    val function: Int,
    val number: Int,
)

/** 高亮在哪一步出的错。 */
enum class EditorHighlightStage {
    /** 加载语法 / 生成主题 / 挂语言。单个语种的语法文件有问题属于这一类。 */
    LOAD,

    /** 分词或代码块分析（渲染期）。 */
    RENDER,
}

/** 一次高亮失败。[error] 是原始异常（`Error` 级说明是 OOM / 栈溢出这类真事故）。 */
data class EditorHighlightFailure(
    val stage: EditorHighlightStage,
    val language: EditorLanguage,
    val error: Throwable,
)

/** 一个语种加载好的语法（注册表 + 语法本体）。用完要 [EditorGrammarCache.release]。 */
class EditorGrammar internal constructor(
    val language: EditorLanguage,
    internal val registry: GrammarRegistry,
    internal val grammar: IGrammar,
)

/**
 * 语法缓存：按需加载 + 最近用过的上限 + 预缓存。
 *
 * 方法都是**阻塞**的（读 assets、编译语法），必须在后台线程调用。
 */
object EditorGrammarCache {

    /** 缓存上限：最近打开过的语种最多留这么多个（用户裁决「先按最近 6 个」）。 */
    const val MAX_ENTRIES = 6

    private class Entry(val registry: GrammarRegistry, val grammar: IGrammar) {
        /** 正在用它的编辑器数；有人占着的不淘汰。 */
        var inUse: Int = 0
    }

    private val lock = ReentrantLock()
    private val entries = LinkedHashMap<EditorLanguage, Entry>(16, 0.75f, true)
    private val loadLocks = HashMap<EditorLanguage, ReentrantLock>()
    private val unavailable = LinkedHashSet<EditorLanguage>()
    private var fileProviderReady = false

    /** 这个语种本次运行里是否已经判定不可用（加载失败或渲染出错）。 */
    fun isUnavailable(language: EditorLanguage): Boolean = lock.withLock { language in unavailable }

    /** 把一个语种记成「本次运行不可用」—— 之后它不再高亮，也不再重试。 */
    fun markUnavailable(language: EditorLanguage) {
        lock.withLock { unavailable += language }
    }

    /**
     * 取一个语种的语法：缓存里有就直接给，没有就现场加载。
     *
     * 失败时**抛出**原始异常（调用方按 [EditorHighlightStage.LOAD] 上报）；同一个语种第二次来
     * 直接抛 [EditorLanguageUnavailableException]，不再编译一遍。
     */
    fun acquire(context: Context, language: EditorLanguage): EditorGrammar {
        cached(language)?.let { return it }
        val loadLock = lock.withLock {
            if (language in unavailable) throw EditorLanguageUnavailableException(language)
            loadLocks.getOrPut(language) { ReentrantLock() }
        }
        return loadLock.withLock {
            cached(language) ?: run {
                val entry = try {
                    load(context, language)
                } catch (t: Throwable) {
                    markUnavailable(language)
                    throw t
                } finally {
                    lock.withLock { loadLocks.remove(language) }
                }
                lock.withLock {
                    evictLocked()
                    entries[language] = entry
                    entry.inUse = 1
                }
                EditorGrammar(language, entry.registry, entry.grammar)
            }
        }
    }

    /** 归还一个语法（编辑器卸载或换语种时）。 */
    fun release(grammar: EditorGrammar) {
        lock.withLock { entries[grammar.language]?.let { if (it.inUse > 0) it.inUse-- } }
    }

    /**
     * 预缓存：把给定的语种（调用方按「最近打开过的」给）逐个加载进缓存。
     *
     * 单个语种加载失败（`Exception` 级，比如某个语法文件有问题）只记它不可用、继续下一个；
     * `Error` 级（OOM / 栈溢出）原样抛出 —— 那不是某个语法的问题，是预缓存整体出事了。
     */
    fun warm(context: Context, languages: List<EditorLanguage>) {
        for (language in languages) {
            if (isUnavailable(language)) continue
            try {
                release(acquire(context, language))
            } catch (e: EditorLanguageUnavailableException) {
                // 已经被记成不可用：跳过
            } catch (e: Exception) {
                markUnavailable(language)
            }
        }
    }

    private fun cached(language: EditorLanguage): EditorGrammar? = lock.withLock {
        entries[language]?.let { entry ->
            entry.inUse++
            EditorGrammar(language, entry.registry, entry.grammar)
        }
    }

    /** 淘汰：缓存满了就丢掉最久没用、且没人占着的那份（它的注册表连同语法一起释放）。 */
    private fun evictLocked() {
        while (entries.size >= MAX_ENTRIES) {
            val victim = entries.entries.firstOrNull { it.value.inUse == 0 } ?: return
            entries.remove(victim.key)
            runCatching { victim.value.registry.dispose() }
        }
    }

    private fun load(context: Context, language: EditorLanguage): Entry {
        val assets = context.assets
        lock.withLock {
            if (!fileProviderReady) {
                FileProviderRegistry.getInstance().addFileProvider(AssetsFileResolver(assets))
                fileProviderReady = true
            }
        }
        // 每个语种一份注册表：淘汰时可以整体 dispose（Sora 没有卸载单个语法的接口）
        val registry = GrammarRegistry(GrammarRegistry.getInstance())
        val loaded = LinkedHashSet<EditorLanguage>()

        fun definition(target: EditorLanguage) = object : GrammarDefinition {
            override fun getName(): String = target.label
            override fun getLanguageConfiguration(): String? = null
            override fun getScopeName(): String = target.scopeName
            override fun getGrammar(): IGrammarSource {
                // 先整段读进内存：Sora 的语法源拿着流延后读，assets 的流一关就没了
                val bytes = assets.open(target.assetPath).use { it.readBytes() }
                return IGrammarSource.fromInputStream(ByteArrayInputStream(bytes), target.assetPath, Charsets.UTF_8)
            }
        }

        fun loadWithIncludes(target: EditorLanguage): IGrammar? {
            if (!loaded.add(target)) return null
            target.includes.forEach { loadWithIncludes(it) }
            return registry.loadGrammar(definition(target))
        }

        val grammar = loadWithIncludes(language)
            ?: error("${language.label} 的语法没有加载出结果")
        return Entry(registry, grammar)
    }
}

/** 这个语种本次运行里已经判定不可用（见 [EditorGrammarCache.markUnavailable]）。 */
class EditorLanguageUnavailableException(val language: EditorLanguage) :
    IllegalStateException("${language.label} 本次运行不可用")

/**
 * 主题：把五种令牌色写成一份 TextMate 主题（tmTheme JSON），**不带主题文件**。
 *
 * 颜色由调用方给（App 的 `CodeSyntax`），所以换皮肤 / 切明暗都跟着走；
 * TextMate 的几十种 scope 归并到这五种颜色上。
 */
internal object EditorTheme {

    fun json(colors: EditorHighlightColors, foreground: Int, dark: Boolean): String {
        fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)
        fun rule(scopes: List<String>, color: Int, italic: Boolean = false, bold: Boolean = false): String {
            val style = when {
                italic && bold -> ",\"fontStyle\":\"italic bold\""
                italic -> ",\"fontStyle\":\"italic\""
                bold -> ",\"fontStyle\":\"bold\""
                else -> ""
            }
            val list = scopes.joinToString(",", "[", "]") { "\"" + it + "\"" }
            return "{\"scope\":" + list + ",\"settings\":{\"foreground\":\"" + hex(color) + "\"" + style + "}}"
        }
        val mode = if (dark) "dark" else "light"
        return buildString {
            append("{\"name\":\"branchbase-" + mode + "\",\"type\":\"" + mode + "\",")
            append("\"colors\":{\"editor.foreground\":\"" + hex(foreground) + "\"},\"tokenColors\":[")
            // 前缀匹配：`keyword` 命中 `keyword.control.rust`；越具体的规则越优先
            append(rule(listOf("comment", "punctuation.definition.comment"), colors.comment, italic = true))
            append(",")
            append(rule(listOf("string", "constant.character", "punctuation.definition.string"), colors.string))
            append(",")
            append(rule(listOf("constant.numeric", "constant.language", "constant.other", "entity.name.tag.yaml"), colors.number))
            append(",")
            append(rule(listOf("keyword", "storage", "punctuation.definition.keyword"), colors.keyword))
            append(",")
            append(
                rule(
                    listOf(
                        "entity.name.function", "support.function", "meta.function-call", "variable.function",
                        "entity.name.type", "support.type", "support.class", "entity.name.class",
                        "entity.other.attribute-name", "variable.parameter.function-call",
                    ),
                    colors.function,
                ),
            )
            // Markdown（609）：标题蓝色加粗、列表符号关键字色、引用与分隔线注释色、行内代码与围栏块字符串色、
            // 链接蓝色；加粗 / 斜体只换字形、不换颜色。`string.other.link` 比 `string` 更具体，链接标题跟着链接走。
            append(",")
            append(rule(listOf("markup.heading", "punctuation.definition.heading"), colors.number, bold = true))
            append(",")
            append(rule(listOf("markup.list", "punctuation.definition.list"), colors.keyword))
            append(",")
            append(rule(listOf("markup.quote", "punctuation.definition.quote", "meta.separator", "markup.strikethrough"), colors.comment))
            append(",")
            append(rule(listOf("markup.inline.raw", "markup.raw", "markup.fenced_code"), colors.string))
            append(",")
            append(rule(listOf("markup.underline.link", "string.other.link"), colors.number))
            append(",")
            append(rule(listOf("markup.bold", "punctuation.definition.bold"), foreground, bold = true))
            append(",")
            append(rule(listOf("markup.italic", "punctuation.definition.italic"), foreground, italic = true))
            append("]}")
        }
    }
}

/**
 * 自持的主题注册表：明暗两套 [ThemeModel] 按需建（颜色变了就换 key 重建），当前那套
 * 通知监听者（分析器与配色方案）。**语法注册表不是监听者** —— 由 [EditorHighlighting.prepare] 显式设。
 *
 * 不用 Sora 的全局单例的原因见文件头。
 */
internal object EditorThemeRegistry {

    private val lock = ReentrantLock()
    private val registry = ThemeRegistry()
    private val models = LinkedHashMap<String, ThemeModel>()
    private var currentKey: String? = null

    /** 取（必要时建）一套主题并设为当前。抛异常时调用方按加载失败处理。 */
    fun apply(colors: EditorHighlightColors, dark: Boolean): ThemeModel = lock.withLock {
        val foreground = EditorPalette.forDark(dark).textNormal
        val key = "$dark|${colors.keyword}|${colors.string}|${colors.comment}|${colors.function}|${colors.number}"
        val model = models.getOrPut(key) {
            ThemeModel(IThemeSource.fromString(IThemeSource.ContentType.JSON, EditorTheme.json(colors, foreground, dark)))
                .also { it.setDark(dark) }
        }
        if (key != currentKey) {
            registry.loadTheme(model)
            registry.setTheme(model)
            currentKey = key
        }
        model
    }

    /** 分析器与配色方案共用的那个注册表（当前主题就在这里）。 */
    fun registry(): ThemeRegistry = registry
}

/**
 * 分词器的安全层：TextMate 的分词是规则递归，坏语法或超长行可能抛 `StackOverflowError` /
 * `OutOfMemoryError` —— Sora 的分析线程只兜 `Exception`，`Error` 会带走整个进程。
 *
 * 这里把三条会跑进 tm4e 的路都包上 `catch (Throwable)`：出错即回调（调用方把该语种降级为
 * 无高亮），本次编辑器里后续的行直接给空结果，不再重试同一段坏输入。
 *
 * ⚠️ 覆写 Sora 的方法时，参数只要 Sora 可能传 `null`，就必须声明成可空：Kotlin 把非空检查插在方法
 * **最前面**，那一下抛在 `try` 之外，这里兜不住。`tokenizeLine` 的 `state` 正是这样 —— Sora 的
 * `getInitialState()` 返回 `null`，第一行是带着空状态进来的；声明成非空时，每挂一次高亮分析线程就抛
 * `NullPointerException`（Sora 自己兜住，只打一条 `AsyncAnalysis` 警告），样式永远出不来（真机根因，632）。
 */
internal class SafeTextMateAnalyzer(
    language: TextMateLanguage,
    grammar: IGrammar,
    themes: ThemeRegistry,
    private val onFailure: (Throwable) -> Unit,
) : TextMateAnalyzer(language, grammar, LanguageConfiguration(), themes) {

    @Volatile
    private var degraded = false

    private fun fail(t: Throwable) {
        if (degraded) return
        degraded = true
        onFailure(t)
    }

    /** `state` 必须可空：Sora 的第一行就是带着 `null` 进来的（见类注释）。 */
    override fun tokenizeLine(text: CharSequence, state: MyState?, line: Int): LineTokenizeResult<MyState, Span> {
        if (!degraded) {
            try {
                return super.tokenizeLine(text, state, line)
            } catch (t: Throwable) {
                fail(t)
            }
        }
        // 降级：空 span，状态原样带回。Sora 那边结果里的状态要非空，空的给一个不带标识符的占位。
        return LineTokenizeResult<MyState, Span>(
            state ?: MyState(null, null, 0, emptyList()),
            emptyList(),
            emptyList(),
        )
    }

    override fun computeBlocks(
        content: Content,
        delegate: AsyncIncrementalAnalyzeManager<MyState, Span>.CodeBlockAnalyzeDelegate,
    ): List<CodeBlock> {
        if (!degraded) {
            try {
                return super.computeBlocks(content, delegate)
            } catch (t: Throwable) {
                fail(t)
            }
        }
        return emptyList()
    }

    override fun analyzeCodeBlocks(
        content: Content,
        blocks: io.github.rosemoe.sora.util.ArrayList<CodeBlock>,
        delegate: AsyncIncrementalAnalyzeManager<MyState, Span>.CodeBlockAnalyzeDelegate,
    ) {
        if (degraded) return
        try {
            super.analyzeCodeBlocks(content, blocks, delegate)
        } catch (t: Throwable) {
            fail(t)
        }
    }
}

/**
 * 包住 [TextMateLanguage] 的语言对象：分析器换成 [SafeTextMateAnalyzer]；
 * 自动缩进、补全与符号配对这三条**主线程**上的路不走 TextMate（首批不带语言配置）。
 *
 * 父类构造器会自建一个 `TextMateAnalyzer`（没人用：[getAnalyzeManager] 返回的是安全分析器），而它的
 * `destroy()` 不销毁这个分析器 —— 它挂在主题注册表上的监听也就没人摘，每挂一次高亮漏一个。
 * 所以给父类看的是 [UnregisteredThemeRegistry]：主题照给，监听不收。
 */
internal class SafeTextMateLanguage(
    grammar: IGrammar,
    registry: GrammarRegistry,
    themes: ThemeRegistry,
    onFailure: (Throwable) -> Unit,
) : TextMateLanguage(grammar, LanguageConfiguration(), registry, UnregisteredThemeRegistry(themes), false) {

    private val safeAnalyzer = SafeTextMateAnalyzer(this, grammar, themes, onFailure)

    override fun getAnalyzeManager(): AnalyzeManager = safeAnalyzer

    override fun getNewlineHandlers(): Array<NewlineHandler> = emptyArray()

    override fun requireAutoComplete(
        text: ContentReference,
        cursorPosition: CharPosition,
        publisher: CompletionPublisher,
        extraArguments: android.os.Bundle,
    ) {
        // 首批不带语言配置，没有可补全的东西
    }

    override fun destroy() {
        runCatching { safeAnalyzer.destroy() }
        super.destroy()
    }
}

/**
 * 只给父类构造器里那个用不到的分析器看的主题注册表：当前主题照给（它构造时要读），监听一律不登记 ——
 * 登记了也没人会摘（见 [SafeTextMateLanguage]）。
 */
private class UnregisteredThemeRegistry(private val real: ThemeRegistry) : ThemeRegistry() {

    override fun getCurrentThemeModel(): ThemeModel = real.getCurrentThemeModel()

    /** 装作已经挂上：分析器看到 `true` 就不再调 [addListener]。 */
    override fun hasListener(listener: ThemeRegistry.ThemeChangeListener): Boolean = true

    override fun addListener(listener: ThemeRegistry.ThemeChangeListener) = Unit
}

/**
 * 带 TextMate 主题的配色方案：语法令牌的颜色来自主题（[EditorTheme]），
 * 其余每一项仍走 [EditorPalette]（纯黑 / 纯白与表面的那份契约）。
 */
internal class BranchbaseTextMateColorScheme(
    themes: ThemeRegistry,
    model: ThemeModel,
) : TextMateColorScheme(themes, model) {

    /** 调用方给的表面色（画布 + 行号栏）；`null` = 用 [EditorPalette] 自带的底色。 */
    private var surface: Int? = null

    override fun applyDefault() {
        super.applyDefault()
        EditorPalette.forDark(isDark()).assignments().forEach { (id, color) -> setColor(id, color) }
        // Sora 的 setTheme 先 colors.clear() 再 applyDefault()，而 setColorScheme → attachEditor 与每次换主题
        // 都会走一遍：调用方给的表面色得跟着重刷，否则一挂上高亮画布就退回 EditorPalette 的底色
        // （浅色纯白 / 深色 #0D1117），和页面那块代码表面不是同一个颜色。
        surface?.let { applySurface(it) }
    }

    /** 画布与行号栏刷成调用方的表面色（两边必须同色，否则行号栏会成一条色带）。 */
    fun applySurface(background: Int) {
        surface = background
        setColor(EditorColorScheme.WHOLE_BACKGROUND, background)
        setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, background)
    }
}

/** 挂在一个编辑器上的高亮会话（语言对象 + 它占着的语法）。 */
internal class EditorHighlighting private constructor(
    private val grammar: EditorGrammar,
    private val language: SafeTextMateLanguage,
) {
    fun destroy() {
        runCatching { language.destroy() }
        EditorGrammarCache.release(grammar)
    }

    companion object {
        /**
         * 给编辑器挂上 [grammar] 的高亮（主线程）。任何一步抛异常都原样抛出，由调用方降级。
         */
        fun attach(
            editor: CodeEditor,
            grammar: EditorGrammar,
            colors: EditorHighlightColors,
            dark: Boolean,
            background: Int?,
            onFailure: (Throwable) -> Unit,
        ): EditorHighlighting {
            val model = prepare(grammar, colors, dark)
            val language = SafeTextMateLanguage(grammar.grammar, grammar.registry, EditorThemeRegistry.registry(), onFailure)
            return try {
                editor.setEditorLanguage(language)
                val scheme = BranchbaseTextMateColorScheme(EditorThemeRegistry.registry(), model)
                editor.setColorScheme(scheme)
                // 必须在 setColorScheme 之后：attachEditor 会把整套颜色清掉重铺（见 applyDefault）
                background?.let { scheme.applySurface(it) }
                EditorHighlighting(grammar, language)
            } catch (t: Throwable) {
                runCatching { language.destroy() }
                throw t
            }
        }

        /**
         * 把主题交给 [grammar] 的注册表并返回它（主线程；失败原样抛出，由 [attach] 的调用方降级）。
         *
         * tm4e 在**分词时**按语法注册表里的主题算每个 token 的前景色（`Grammar.themeProvider.themeMatch`），
         * 不是按分析器手里那份 —— 这一步漏了，注册表里就是 tm4e 的空默认主题，所有 token 都退回正文色：
         * 界面不报错、不崩，只是「高亮没有颜色」。Sora 的 `GrammarRegistry(parent)` 构造器不挂主题监听，
         * 没人显式 `setTheme` 就永远收不到主题（603 起就是这样，24 个语种一个颜色都不出）。
         */
        internal fun prepare(grammar: EditorGrammar, colors: EditorHighlightColors, dark: Boolean): ThemeModel {
            val model = EditorThemeRegistry.apply(colors, dark)
            grammar.registry.setTheme(model)
            return model
        }
    }
}
