package com.branchbase.translate

import android.content.Context
import java.io.File

/**
 * 进程内运行时（模块的装配点）。
 *
 * ## 为什么要有这一层
 *
 * [Translator] 需要三样东西：后端引擎、缓存（含磁盘文件）、设置。
 * 这三样里只有引擎来自 :app（Rust），其余都能由 Context 推出来。
 * 于是 :app 的 `Application.onCreate` 只需要一行：
 *
 * ```
 * TranslateRuntime.install(this, networkBackends(this) + localBackends(this))
 * ```
 *
 * B2 起装配的是**注册表**（[TranslateBackend] 列表）：网络两档由 `:app` 注册，本地一档由 flavor 源集
 * 注册（`app/src/<edition>/`，标准版给空实现）。引擎是 [RoutingTranslateEngine] —— 每次调用按最新设置选后端。
 *
 * 装配点收在这里的另一个好处是**降级安全**：未 install 时 [translator] 返回一个
 * 「无引擎」实例，所有翻译请求安静地失败（返回 null → 页面不插入任何东西），
 * 而不是抛 NPE 把正文页带崩。
 *
 * ## 缓存路径
 *
 * `filesDir/translate/cache.tsv`。放 `filesDir` 而不是 `cacheDir`：
 * 系统清理缓存目录时不打招呼，用户会发现「昨天翻过的今天又要重翻」；
 * 而这份文件很小（2000 条约 400KB），值得留在 files 下。
 */
object TranslateRuntime {

    /** 磁盘缓存条目上限（约 400KB）。 */
    private const val DISK_ENTRIES = 2000

    /** 内存缓存条目上限：一屏 README 大约 40~80 段，512 条足够覆盖几页内容。 */
    private const val MEMORY_ENTRIES = 512

    @Volatile
    private var instance: Translator? = null

    @Volatile
    private var registry: List<TranslateBackend> = emptyList()

    /** 当前注册表（设置页与侧栏按它渲染；未装配时为空）。 */
    val backends: List<TranslateBackend> get() = registry

    /**
     * 按落盘码取后端；认不出来的码回落到 MyMemory（见 [TranslateBackends.resolve]）。未装配时返回 null。
     */
    fun backendFor(code: String?): TranslateBackend? = TranslateBackends.resolve(registry, code)

    /** 装配时记住的 Context（只用于把「服务商不认思维深度」这种结论写进设置）。 */
    @Volatile
    private var appContext: Context? = null

    private val fallback: Translator by lazy { Translator(TranslateEngine.NONE) }

    /** 是否已经装配（关于页/日志用）。 */
    val installed: Boolean get() = instance != null

    /**
     * 装配运行时。重复调用会用新注册表重建实例（幂等，便于测试与热切换）。
     *
     * @param backends 后端注册表：网络两档由 `:app` 给，本地一档由 flavor 源集给（标准版为空）。
     *   空表也合法 —— 装配出来的实例用 [TranslateEngine.NONE]，所有请求安静失败。
     * @param diskCache 自定义磁盘缓存（单测传临时文件；默认用 `filesDir/translate/cache.tsv`）
     * @param log 每批翻译的一行汇总（命中 / 未命中 / 变体）。**:app 传日志器进来** ——
     *   这个模块不依赖 :app，所以只能由调用方注入；默认不记。
     */
    fun install(
        context: Context,
        backends: List<TranslateBackend>,
        diskCache: TranslateDiskCache? = null,
        log: (String) -> Unit = {},
    ): Translator {
        val app = context.applicationContext
        appContext = app
        registry = backends
        val engine: TranslateEngine = if (backends.isEmpty()) {
            TranslateEngine.NONE
        } else {
            RoutingTranslateEngine(backends) { TranslateSettings.read(app) }
        }
        val disk = diskCache ?: TranslateDiskCache(File(app.filesDir, "translate/cache.tsv"), DISK_ENTRIES)
        val cache = TranslateCache(MEMORY_ENTRIES) {
            // 开关每次读取：设置页关掉「本地缓存」后立刻停止落盘，无需重新 install
            if (TranslateSettings.read(app).persist) disk else null
        }
        val translator = Translator(
            engine = engine,
            cache = cache,
            protectTokens = { TranslateSettings.read(app).protect },
            // 变体每次读取：换后端 / 换模型 / 换网关之后，下一页就是新的键空间，
            // 不会拿旧后端的译文献数（改完设置不需要重启 App）
            // 变体按**注册表解析出来的后端**算：本地后端在 B3 / B4 覆写 cacheVariant 追加模型指纹，
            // 网络后端保持原样（规格 §4.4）；未知码在这里就已经回落成 MyMemory。
            engineVariant = {
                val cfg = TranslateSettings.read(app)
                TranslateBackends.resolve(backends, cfg.provider)?.cacheVariant(cfg) ?: cfg.cacheVariant()
            },
            // 判定规则同样每次读取：混排规则是用户设置，改完必须下一段就生效
            rules = { TranslateSettings.read(app).rules() },
            log = log,
        )
        instance = translator
        return translator
    }

    /**
     * 真实翻译走了一次「去掉思维深度字段」的兜底：把结论写进设置（界面据此标灰）。
     *
     * 只记「不支持」，**不改档位** —— 用户选的档位永远由用户自己改。
     * 未装配（没有 Context）时安静地什么都不做。
     */
    fun markThinkingUnsupported(config: TranslateConfig) {
        val ctx = appContext ?: return
        val scope = TranslateSettings.thinkingScope(config.protocolKind, config.baseUrl, config.model)
        TranslateSettings.setThinkingSupport(ctx, scope, false)
    }

    /** 当前实例（未装配时返回降级实例）。 */
    val translator: Translator get() = instance ?: fallback
}
