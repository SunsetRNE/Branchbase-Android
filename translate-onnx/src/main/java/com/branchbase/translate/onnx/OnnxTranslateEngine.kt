package com.branchbase.translate.onnx

import com.branchbase.translate.EngineResult
import com.branchbase.translate.FailKind
import com.branchbase.translate.TranslateConfig
import com.branchbase.translate.TranslateEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 端侧翻译引擎（`:translate` 的 [TranslateEngine] 实现）。
 *
 * - 方向：只做中英两向（`en → zh-CN` / `zh-CN → en`）—— 端侧模型只有这两个方向；
 *   `:translate` 2026-12 起的其余八种目标语言没有对应模型，归 [FailKind.UNSUPPORTED]（不熔断）。
 *   目标语言按 [ModelDirection.of] **精确匹配**：选 `zh-TW` 不走端侧（573，此前会被翻成简体）。
 * - 模型没下载好 / 清单没拉到 / 存储不足：一律 [FailKind.NOT_READY]（调度器停发、状态字 `model`，
 *   用户去设置里处理；模型下载完成后由壳调 `resetFailures()` 恢复）。
 * - 推理在 `Dispatchers.Default`（CPU 密集；全局串行闸门在调度器里）。
 * - session 懒加载并按模型 id 缓存；换模型 / 删除模型后调 [release]。
 */
class OnnxTranslateEngine(
    private val store: ModelStore,
) : TranslateEngine {

    @Volatile
    private var loadedId: String? = null

    @Volatile
    private var loaded: Pair<OpusMtModel, OpusMtTokenizer>? = null

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig?,
    ): EngineResult {
        val direction = ModelDirection.of(from, to)
            ?: return EngineResult.Fail(FailKind.UNSUPPORTED, "本地翻译只支持中英互译（收到 $from → $to）")
        if (!store.isReady(direction.id)) {
            return EngineResult.Fail(FailKind.NOT_READY, "本地翻译模型尚未就绪：${direction.id}（到「设置 → 沉浸式翻译」下载）")
        }
        return withContext(Dispatchers.Default) {
            try {
                val (model, tokenizer) = obtain(direction.id)
                EngineResult.Ok(model.translate(tokenizer, text))
            } catch (e: Exception) {
                // 推理失败（模型损坏 / 内存不足 / ORT 报错）不重试：同一段会得到同一个答案
                EngineResult.Fail(FailKind.UNKNOWN, "本地翻译失败：${e.message ?: e::class.java.simpleName}")
            }
        }
    }

    /** 释放已载入的 session（删模型 / 换模型 / 退出时调）。 */
    fun release() {
        synchronized(this) {
            loaded?.first?.close()
            loaded = null
            loadedId = null
        }
    }

    private fun obtain(id: String): Pair<OpusMtModel, OpusMtTokenizer> {
        loaded?.takeIf { loadedId == id }?.let { return it }
        synchronized(this) {
            loaded?.takeIf { loadedId == id }?.let { return it }
            loaded?.first?.close()
            val dir = store.directoryOf(id)
            val tokenizer = OpusMtModel.loadTokenizer(dir)
            val model = OpusMtModel.load(dir, tokenizer.startId)
            val pair = model to tokenizer
            loaded = pair
            loadedId = id
            return pair
        }
    }
}

/** 模型方向（模型 id 与 `:translate` 的语言码一一对应）。 */
enum class ModelDirection(val id: String, val from: String, val to: String) {
    EN_ZH("opus-mt-en-zh", "en", "zh-CN"),
    ZH_EN("opus-mt-zh-en", "zh-CN", "en"),
    ;

    companion object {
        /**
         * 源语言按前缀匹配（`zh` / `zh-CN` / `zh-Hans` / `zh-TW` 都算中文）；**目标语言精确匹配**（不分大小写）。
         *
         * 573：目标原先也按前缀匹配 —— 选「繁体中文（`zh-TW`）」时 `zh-TW`.startsWith(`zh`) 命中 `en → zh-CN` 模型，
         * 端侧把英文翻成**简体**给用户。模型只会输出 `zh-CN`，目标不是 `zh-CN` 就是不支持
         * （[FailKind.UNSUPPORTED]，不熔断），由大模型 / MyMemory 那些后端去翻。
         */
        fun of(from: String, to: String): ModelDirection? {
            val f = from.lowercase()
            val t = to.lowercase()
            return entries.firstOrNull {
                f.startsWith(it.from.substringBefore('-')) && t == it.to.lowercase()
            }
        }
    }
}
