package com.branchbase.translate.onnx

import com.branchbase.translate.BackendKind
import com.branchbase.translate.TranslateBackend
import com.branchbase.translate.TranslateConfig
import com.branchbase.translate.TranslateEngine
import com.branchbase.translate.TranslateTextKey

/**
 * 端侧后端的注册表条目（`:translate` 的 [TranslateBackend] 实现）。
 *
 * 由 `:app` 的 `onnx` flavor 源集注册（`app/src/onnx/`），标准版不带它 —— 能力缺席不留痕
 * （`docs/specs/modules-design.md` §0 第 5 / 6 条）。
 *
 * **缓存变体**（规格 §4.4）：网络后端那一套（[TranslateConfig.cacheVariant]）后面追加模型指纹
 * 「模型 id + 量化档 + 权重 SHA-256 前 8 位」。换模型 / 换量化档 / 权重重导后译文必须重翻；
 * 三个 edition 的译文缓存不共享（D7），所以标准版的键空间不受影响。
 *
 * 模型管理块（下载 / 取消 / 删除 + 状态行）由壳在 flavor 源集里给 `configBlock`，
 * 本模块不建 `res`、不碰 `R`。
 */
class OnnxBackend(
    private val store: ModelStore,
) : TranslateBackend {

    override val code: String = "onnx"

    override val kind: BackendKind = BackendKind.LOCAL

    override val requiresKey: Boolean = false

    override val requiresModel: Boolean = false

    override val label: TranslateTextKey = TranslateTextKey.PROVIDER_ONNX_LABEL

    override val desc: TranslateTextKey = TranslateTextKey.PROVIDER_ONNX_DESC

    override val engine: TranslateEngine = OnnxTranslateEngine(store)

    // 两个方向的模型都算进指纹：任何一个换权重 / 换量化档，旧译文都不该再命中
    override fun cacheVariant(config: TranslateConfig): String {
        val fingerprint = ModelDirection.entries.joinToString("+") { store.fingerprint(it.id) }
        return config.cacheVariant() + "|onnx=" + fingerprint
    }
}
