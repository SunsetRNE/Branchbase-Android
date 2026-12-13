package com.branchbase.translate

/**
 * 路由引擎：按**最新设置**在注册表里选后端（规格 `docs/specs/local-translation-editions-design.md` §4.2）。
 *
 * ## 为什么每次调用都重新选
 *
 * 用户在设置页换后端之后不应该还要重启 App。设置是进程内缓存的不可变快照
 * （[TranslateSettings.read]），这里每次调用现取，所以换后端 / 换 Key 之后**下一段**就是新的后端。
 *
 * ## 两道「绝不进 Rust」护栏里的第一道
 *
 * 本地码只会被交给本地后端自己的 [TranslateBackend.engine]。第二道在壳侧：
 * `RustTranslateEngine.translate` 开头再判一次 `kind == NETWORK`，否则返回
 * [FailKind.NOT_READY] 而不是发请求 —— 就算哪天有人绕过路由直连 Rust，也不会把本地码
 * 交给一个「对未知码回落 MyMemory 并真的发网络」的 `Provider::from_code`。
 *
 * ## `config` 参数
 *
 * `null` = 用当前设置（正常翻译）。非空 = 用调用方给的那份（设置页「测试翻译」要测**草稿**里的
 * Key / 模型 / 地址，而不是已保存的值）。路由照常按 `config.provider` 选后端，
 * 所以本地后端也能被测试 —— 探测不再硬编码「外部模型 + 直连 Rust」。
 */
class RoutingTranslateEngine(
    private val backends: List<TranslateBackend>,
    private val settings: () -> TranslateConfig,
) : TranslateEngine {

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig?,
    ): EngineResult {
        val current = config ?: settings()
        val backend = TranslateBackends.resolve(backends, current.provider) ?: return TranslateEngine.NONE.translate(text, from, to)
        return backend.engine.translate(text, from, to, current)
    }

    override suspend fun probe(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig,
        strictThinking: Boolean,
    ): EngineResult {
        val backend = TranslateBackends.resolve(backends, config.provider) ?: return TranslateEngine.NONE.translate(text, from, to)
        return backend.engine.probe(text, from, to, config, strictThinking)
    }
}
