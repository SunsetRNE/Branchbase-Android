package com.branchbase.translate

import android.content.Context
import com.branchbase.core.RustTranslateEngine
import com.branchbase.translate.BackendKind
import com.branchbase.translate.TranslateBackend
import com.branchbase.translate.TranslateEngine
import com.branchbase.translate.TranslateSettings
import com.branchbase.translate.TranslateTextKey

/**
 * 壳注册的**网络后端**（B2；规格 `docs/specs/local-translation-editions-design.md` §4.1）。
 *
 * 本地一档由 flavor 源集给（`app/src/<edition>/` 里的 [localTranslateBackends]，标准版为空实现），
 * 装配时两份拼起来交给 `TranslateRuntime.install(context, backends)`。
 * **壳不 import 两个可选模块的任何类型** —— 这里只认 `:translate` 的 [TranslateBackend]。
 *
 * `code` 沿用落盘键（`mymemory` / `deepseek`），改了就读不回老配置（规格 D2）。
 */
fun allTranslateBackends(context: Context): List<TranslateBackend> {
    val app = context.applicationContext
    // 引擎要先于条目存在（条目要引用它），而引擎的「本地码护栏」又要读注册表 → 用延迟取值解开这个环
    lateinit var registry: List<TranslateBackend>
    val rust = RustTranslateEngine(app, { TranslateSettings.read(app) }, backends = { registry })
    registry = networkTranslateBackends(rust) + localTranslateBackends(app)
    return registry
}

/** 网络两档（MyMemory 零配置 / 外部模型接入要 Key）。 */
private fun networkTranslateBackends(rust: TranslateEngine): List<TranslateBackend> = listOf(
    object : TranslateBackend {
        override val code = "mymemory"
        override val kind = BackendKind.NETWORK
        override val requiresKey = false
        override val requiresModel = false
        override val label = TranslateTextKey.PROVIDER_MYMEMORY_LABEL
        override val desc = TranslateTextKey.PROVIDER_MYMEMORY_DESC
        override val engine: TranslateEngine = rust
    },
    object : TranslateBackend {
        override val code = "deepseek"
        override val kind = BackendKind.NETWORK
        override val requiresKey = true
        override val requiresModel = true
        override val label = TranslateTextKey.PROVIDER_EXTERNAL_LABEL
        override val desc = TranslateTextKey.PROVIDER_EXTERNAL_DESC
        override val engine: TranslateEngine = rust
    },
)
