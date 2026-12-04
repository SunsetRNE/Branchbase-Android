package com.branchbase.core

import android.content.Context
import com.branchbase.R
import com.branchbase.translate.EngineResult
import com.branchbase.translate.FailKind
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
 */
class RustTranslateEngine(
    /** 只用于取「还没配置 Key / 模型」这类**给用户看**的提示。 */
    private val appContext: Context,
    private val config: () -> TranslateConfig,
) : TranslateEngine {

    override suspend fun translate(text: String, from: String, to: String): EngineResult {
        val current = config()

        // 没填 Key 就别发请求了：省一次往返，也给用户一句能照着做的提示。
        // 归到 AUTH（而不是 NETWORK）：调度器会停下来提示「去设置检查」，不会当成断网重试。
        if (current.providerKind.requiresKey && current.apiKey.isBlank()) {
            return EngineResult.Fail(FailKind.AUTH, appContext.getString(R.string.translate_error_no_api_key))
        }

        // 1.4.54 起所有**外部模型协议**都需要显式模型（默认模型只挂在「地址行」上，不再有全局默认）：
        // 与其发出去等一句 400，不如在这里就停下并说清去哪儿填。Rust 侧也有同一道兜底。
        //
        // 判据必须带 `requiresKey`：MyMemory 是**零配置**后端，设置里根本没有模型行 ——
        // 以前对所有后端都检查模型，默认的 MyMemory 一上来就被判成「尚未配置模型」，
        // 归 AUTH 后立刻熔断整条翻译链路（「开箱即坏」）。模型只属于外部模型接入。
        if (current.requiresModel) {
            return EngineResult.Fail(
                FailKind.AUTH,
                appContext.getString(R.string.translate_error_no_model),
            )
        }

        val raw = RustBridge.translateOrError(text, from, to, current.engineOptionsJson())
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
                // 只在成功路径消费，失败路径没有可信结论。
                if (isThinkingActive(current) && RustBridge.takeThinkingDropped()) {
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
