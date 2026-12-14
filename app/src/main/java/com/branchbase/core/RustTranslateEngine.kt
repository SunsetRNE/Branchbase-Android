package com.branchbase.core

import android.content.Context
import com.branchbase.R
import com.branchbase.translate.BackendKind
import com.branchbase.translate.EngineResult
import com.branchbase.translate.FailKind
import com.branchbase.translate.TranslateBackend
import com.branchbase.translate.TranslateBackends
import com.branchbase.translate.TranslateConfig
import com.branchbase.translate.TranslateEngine
import com.branchbase.translate.TranslateRuntime
import com.branchbase.translate.TranslateThinking

/**
 * 翻译后端的 Rust 实现（`:translate` 模块的 [TranslateEngine] 在 Android 侧的落地）。
 *
 * 这一层薄得几乎只剩三件事：
 * 1. 把当前设置翻译成 Rust 侧认识的**选项 JSON**（后端 + 凭据 + 协议，
 *    见 [TranslateConfig.engineOptionsJson]）；
 * 2. 把 `ERROR:` 前缀的错误文本交给 [TranslateEngine.classify] 分类；
 * 3. 在真正发请求之前拦掉「选了外部模型却没填 Key / 模型」这种必然失败的情况。
 *
 * ## 为什么构造参数是「取配置的函数」而不是配置本身
 *
 * 用户在设置页改 Key / 换后端之后，**不应该**还需要重启 App 或重建整条翻译链路：
 * 引擎持有的是 `() -> TranslateConfig`（内部读的是带进程内缓存的 `TranslateSettings`），
 * 每次调用取最新值。写设置的一方只要顺手 [com.branchbase.translate.Translator.resetFailures]
 * 清掉熔断，下一页就能用新 Key。
 *
 * ## `protocol` 会一路带到 Rust 的分派
 *
 * 方言表在 `:translate` 的 `TranslateProtocol`（四档：OpenAI Chat / OpenAI Responses /
 * Anthropic / Gemini）。Rust 侧 `translate::Protocol` 读同一个码，
 * 决定端点、鉴权头、请求体与响应体（见 `core/src/translate/{responses,anthropic,gemini}.rs`）。
 * **`.so` 必须随发版重建**：旧 `.so` 不认识新协议码 / 新地址，会按老路径跑
 * （serde 忽略未知字段），表现为「协议选了不生效」。
 *
 * ## 为什么分类不写在 Rust 里
 *
 * 分类决定的是**上层的重试与熔断策略**，属于 Kotlin 侧的问题；而且分类规则本身是纯函数，
 * 放在 :translate 模块里可以被 JVM 单测直接覆盖。
 *
 * ## B2：本地码绝不进 Rust（规格 §4.2 的第二道护栏）
 *
 * 路由层（`RoutingTranslateEngine`）只把网络码交给这里；这里再判一次注册表：
 * 落盘码若解析成 [BackendKind.LOCAL] 后端，直接返回 [FailKind.NOT_READY] 而不发请求。
 * 理由：Rust 的 `Provider::from_code` 对未知码**回落到 MyMemory 并真的发网络**，
 * 绕过路由直连时本地码会悄悄变成一次联网请求。钉子：`RustTranslateEngineGuardTest`。
 */
class RustTranslateEngine(
    /** 只用于取「还没配置 Key / 模型」这类**给用户看**的提示。 */
    private val appContext: Context,
    private val config: () -> TranslateConfig,
    /**
     * 后端注册表（延迟取）：只用来判「这个码是不是本地后端」与它要不要 Key / 模型。
     * 做成函数是因为装配顺序 —— 引擎要先于注册表条目存在（条目要引用它）。
     */
    private val backends: () -> List<TranslateBackend> = { emptyList() },
    /**
     * 真正发请求的出口（默认走 JNI）。做成可注入是为了让「本地码不进 Rust」这条护栏
     * 能在 JVM 单测里断言「一次都没被调用」。
     */
    private val call: suspend (String, String, String, String) -> String = { text, from, to, options ->
        RustBridge.translateOrError(text, from, to, options)
    },
) : TranslateEngine {

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig?,
    ): EngineResult = run(config ?: this.config(), text, from, to, strictThinking = false)

    override suspend fun probe(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig,
        strictThinking: Boolean,
    ): EngineResult = run(config, text, from, to, strictThinking)

    private suspend fun run(
        current: TranslateConfig,
        text: String,
        from: String,
        to: String,
        strictThinking: Boolean,
    ): EngineResult {
        // 护栏：本地码不发请求（见类注释）。空注册表（单测 / 未装配）时按网络后端处理，行为与 B2 之前一致。
        if (rejectsLocalBackend(backends(), current.provider)) {
            return EngineResult.Fail(
                FailKind.NOT_READY,
                appContext.getString(R.string.translate_error_local_not_ready),
            )
        }
        val backend = TranslateBackends.resolve(backends(), current.provider)
        val needsKey = backend?.requiresKey ?: current.providerKind.requiresKey
        val needsModel = backend?.requiresModel ?: current.providerKind.requiresKey

        // 没填 Key 就别发请求了：省一次往返，也给用户一句能照着做的提示。
        // 归到 AUTH（而不是 NETWORK）：调度器会停下来提示「去设置检查」，不会当成断网重试。
        if (needsKey && current.apiKey.isBlank()) {
            return EngineResult.Fail(FailKind.AUTH, appContext.getString(R.string.translate_error_no_api_key))
        }

        // 1.4.54 起所有**外部模型协议**都需要显式模型（默认模型只挂在「地址行」上，不再有全局默认）：
        // 与其发出去等一句 400，不如在这里就停下并说清去哪儿填。Rust 侧也有同一道兜底。
        //
        // 判据必须带 `requiresModel`：MyMemory 是**零配置**后端，设置里根本没有模型行 ——
        // 以前对所有后端都检查模型，默认的 MyMemory 一上来就被判成「尚未配置模型」，
        // 归 AUTH 后立刻熔断整条翻译链路（「开箱即坏」）。模型只属于外部模型接入。
        //
        // 585：归 [FailKind.NOT_READY] 而不是 AUTH —— 没填模型名不是「Key 无效」：归 AUTH 时侧栏显示
        // 「Key 无效」，用户会去查 Key，其实缺的是模型名。NOT_READY 的状态字是 `model`（侧栏显示「模型未就绪」）。
        if (needsModel && current.model.isBlank()) {
            return EngineResult.Fail(
                FailKind.NOT_READY,
                appContext.getString(R.string.translate_error_no_model),
            )
        }

        val raw = call(text, from, to, current.engineOptionsJson(strictThinking))
        return when {
            // JNI 调用本身失败（runCatching 兜住，含旧 .so 缺符号）→ 按网络类处理，值得重试
            raw.isBlank() -> EngineResult.Fail(FailKind.NETWORK, appContext.getString(R.string.translate_error_no_response))
            raw.startsWith(ERROR_PREFIX) -> {
                val message = raw.removePrefix(ERROR_PREFIX).trim()
                // 失败文案要上屏（「测试连接」的原始原因）：把稳定码前缀剥掉，
                // 码只用来分类；分类本身也是码优先、正文兜底。
                val (_, text) = TranslateEngine.splitErrorCode(message)
                EngineResult.Fail(TranslateEngine.classify(message), text)
            }
            else -> {
                // 兜底会「去掉字段重试一次」（翻译能成、思维深度没生效）：记下来给设置页标灰。
                // 只在成功路径消费，失败路径没有可信结论；严格探测不做兜底，所以也不消费。
                if (!strictThinking && isThinkingActive(current) && RustBridge.takeThinkingDropped()) {
                    TranslateRuntime.markThinkingUnsupported(current)
                }
                EngineResult.Ok(raw)
            }
        }
    }

    /** 当前配置是否真的会带思维深度字段（关着就不用关心兜底标记）。 */
    private fun isThinkingActive(config: TranslateConfig): Boolean =
        TranslateThinking.byCode(config.thinking).isActive(config.thinkingCustom)

    private companion object {
        /** 与 `core/src/bridge/jni.rs::into_jstring` 的约定保持一致。 */
        const val ERROR_PREFIX = "ERROR:"
    }
}

/**
 * 这份落盘码会不会被解析成**本地**后端（那样就不能进 Rust）。
 *
 * 抽成纯函数是为了让「本地码不进 Rust」这条护栏能在 JVM 单测里直接断言（引擎本身要 Context 才能取文案）。
 * 认不出来的码按 [TranslateBackends.resolve] 回落成 MyMemory（网络）→ 不拦；
 * 注册表为空（未装配）→ 不拦，行为与 B2 之前一致。
 */
internal fun rejectsLocalBackend(backends: List<TranslateBackend>, provider: String): Boolean =
    TranslateBackends.resolve(backends, provider)?.kind == BackendKind.LOCAL
