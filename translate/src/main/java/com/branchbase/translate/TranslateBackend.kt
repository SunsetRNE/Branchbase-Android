package com.branchbase.translate

import androidx.compose.runtime.Composable

/**
 * 翻译后端的**注册表条目**（B2；规格 `docs/specs/local-translation-editions-design.md` §4.1）。
 *
 * ## 为什么从枚举改成注册表
 *
 * 以前是「一个 [TranslateEngine] 由 :app 注入」+「[TranslateProvider] 枚举由设置页遍历」。
 * 加可选的端侧后端（`:translate-onnx` / `:translate-mlkit`）时，枚举会让**标准版也渲染出一行点了没反应的后端**
 * —— 能力缺席必须不留痕（`docs/specs/modules-design.md` §0 第 5 / 6 条）。
 * 所以「有哪些后端」改由壳在装配时给一份列表：网络两档由 `:app` 注册，本地一档由 flavor 源集注册
 * （`app/src/<edition>/`），标准版给空实现。壳只调 `TranslateRuntime.install(context, backends)`，
 * **不 import 两个可选模块的任何类型**。
 *
 * ## 字段的口径
 *
 * - [code]：落盘键 `translate.provider` 的取值，也是缓存变体的一段。**未知码必须安静回落**（见 [TranslateBackends.resolve]）。
 * - [kind]：决定「能不能进 Rust」—— 本地码绝不能进 `RustBridge.translateOrError`
 *   （Rust 的 `Provider::from_code` 对未知码**回落到 MyMemory 并真的发网络**，见规格 §4.2）。
 * - [requiresKey] / [requiresModel]：设置页凭据块是否展开、是否要求模型名（网络后端由壳给，本地后端都为 false）。
 * - [label] / [desc]：单选行文案键；壳侧穷尽 `when` 映射到 `R.string`（模块不碰 `R`）。
 * - [engine]：真正干活的实现。网络后端是 `RustTranslateEngine`，本地后端是各自的推理引擎。
 * - [configBlock]：选中后的展开块。网络后端是凭据表单（留在设置页，按 [requiresKey] 展开），
 *   本地后端是模型管理块（B3 / B4 落这个槽）。**默认空** —— 没有调用方之前不预先发明。
 * - [cacheVariant]：译文缓存变体。默认是网络后端那一套（键空间与 B2 之前逐字相同）；
 *   本地后端在 B3 / B4 覆写它，追加模型指纹（规格 §4.4）。
 */
interface TranslateBackend {

    /** 落盘键 `translate.provider` 的取值（小写，如 `mymemory` / `deepseek` / `onnx`）。 */
    val code: String

    /** 网络后端 / 本地（端侧）后端。 */
    val kind: BackendKind

    /** 设置页是否展开凭据块（外部模型接入 = true）。 */
    val requiresKey: Boolean

    /** 是否要求模型名（外部模型接入 = true；MyMemory 与本地后端 = false）。 */
    val requiresModel: Boolean

    /** 单选行名称。 */
    val label: TranslateTextKey

    /** 单选行说明（≤22 字，`docs/specs/settings-design.md` §十八）。 */
    val desc: TranslateTextKey

    /** 真正翻译的实现。 */
    val engine: TranslateEngine

    /** 选中后的展开块（模型管理）；没有时为 null。 */
    val configBlock: (@Composable () -> Unit)? get() = null

    /**
     * 这一份配置下的缓存变体（进缓存键）。
     *
     * 默认委托给 [TranslateConfig.cacheVariant]（网络后端：后端 + 协议 + 模型 + 地址 + 思维深度），
     * **键空间与 B2 之前逐字相同** —— 否则标准版升级后整库译文失效。
     */
    fun cacheVariant(config: TranslateConfig): String = config.cacheVariant()
}

/** 后端类别。 */
enum class BackendKind {

    /** 走网络（Rust core 的 MyMemory / 外部模型）。 */
    NETWORK,

    /** 端侧推理（ONNX Runtime / ML Kit）；**绝不进 Rust**。 */
    LOCAL,
}

/**
 * 后端名称 / 说明的文案键（壳侧穷尽 `when` 映射到 `R.string`，漏一个编译不过）。
 *
 * 与 [com.branchbase.translate.rail.TranslateRailText] 同一模式：模块只出 key，不建 `res`。
 * **只有标准版现在用得到的键**：本地后端的文案在 B3 / B4 随 flavor 源集一起加，
 * 标准版不带那些字符串（规格 §4.5）。
 */
enum class TranslateTextKey {
    PROVIDER_MYMEMORY_LABEL,
    PROVIDER_MYMEMORY_DESC,
    PROVIDER_EXTERNAL_LABEL,
    PROVIDER_EXTERNAL_DESC,

    /**
     * 端侧后端（ONNX）的名称 / 说明。
     *
     * **标准版不带这两个字符串**：壳侧的映射表把本地键交给 flavor 源集的 `localTextRes`
     * （`app/src/standard/` 给出「不该被调到」的占位，`app/src/onnx/` 才映射到自己的 `R.string`），
     * 所以主源集的穷尽 `when` 不用为它们准备资源。
     */
    PROVIDER_ONNX_LABEL,
    PROVIDER_ONNX_DESC,
}

/** 注册表的解析规则（纯函数，单测直接覆盖）。 */
object TranslateBackends {

    /** 未知码的回落目标：MyMemory（零配置、不会因为缺 Key 而卡死）。 */
    val FALLBACK_CODE: String = TranslateProvider.MYMEMORY.code

    /**
     * 按落盘码取后端；**认不出来的码安静回落到 MyMemory**。
     *
     * 覆盖安装场景：用户在三个 edition 之间换装后，旧设置里的 `onnx` / `mlkit` 码在标准版里
     * 查不到 —— 必须降级成 MyMemory，而不是卡死或渲染出一行点了没反应的后端。
     *
     * 回落顺序：同名码 → MyMemory → 第一个网络后端 → 第一个后端 → `null`（注册表为空 = 未装配）。
     */
    fun resolve(backends: List<TranslateBackend>, code: String?): TranslateBackend? {
        if (backends.isEmpty()) return null
        val c = code?.trim()?.lowercase().orEmpty()
        return backends.firstOrNull { it.code == c }
            ?: backends.firstOrNull { it.code == FALLBACK_CODE }
            ?: backends.firstOrNull { it.kind == BackendKind.NETWORK }
            ?: backends.first()
    }
}
