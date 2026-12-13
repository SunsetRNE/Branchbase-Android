package com.branchbase.translate

/**
 * 翻译后端抽象。
 *
 * 模块里所有逻辑（分片、缓存、调度、页面脚本）都只依赖这个接口，
 * **具体用哪家服务是 :app 的事** —— 当前实现是 `RustTranslateEngine`
 * （Rust 侧 `core/src/translate/`，默认 MyMemory 匿名接口）。
 *
 * 这样切服务商 / 加服务商的代价是「新增一个实现类 + 改一行 install」：
 * - 换成 DeepL / 有道：实现 [translate] 即可；
 * - 换成大模型（带术语表、自定义提示词）：提示词属于实现内部，上层无感；
 * - 想在一次请求里翻多段：也是实现内部的事（[FailKind.QUOTA] 等分类保持不变）。
 *
 * 反过来说，**这里不做重试、不做并发、不做缓存**：那些是跨段落的全局策略，
 * 只有上层（[TranslateScheduler] / [Translator]）才看得到全貌。
 */
interface TranslateEngine {

    /**
     * 翻译一段（已由上层切片，长度符合后端上限）。
     *
     * @param config `null` = 用当前设置；非空 = 用调用方给的那份（设置页「测试翻译」测草稿）。
     *   路由层（[RoutingTranslateEngine]）按 `config.provider` 选后端后原样传下去。
     */
    suspend fun translate(text: String, from: String, to: String, config: TranslateConfig? = null): EngineResult

    /**
     * 「测试翻译」用的一次调用（**经路由**，不再直连 Rust；规格 §4.2）。
     *
     * 默认就是 [translate]：对后端来说「测试」与「真翻」没有区别。
     * [strictThinking] 只对会带思维深度字段的协议有意义 —— 严格模式下失败要如实暴露
     * （不做「去掉字段重试一次」的兜底），否则探测永远成功。
     */
    suspend fun probe(
        text: String,
        from: String,
        to: String,
        config: TranslateConfig,
        strictThinking: Boolean = false,
    ): EngineResult = translate(text, from, to, config)

    companion object {

        /** 未安装任何后端时的占位实现（返回可分类的失败，不会 NPE）。 */
        val NONE: TranslateEngine = object : TranslateEngine {
            override suspend fun translate(
                text: String,
                from: String,
                to: String,
                config: TranslateConfig?,
            ): EngineResult = EngineResult.Fail(FailKind.NETWORK, "未安装翻译引擎")
        }

        /**
         * 从后端错误文本里**猜**失败类别。
         *
         * 放在模块里而不是实现里：分类决定「要不要熔断 / 要不要重试」，是要被单测钉住的策略；
         * 而错误文本的形态由两侧约定保证 —— Rust 侧 `translate` 模块会产出带状态码与语义
         * 关键词的消息（如 `DeepSeek 认证失败（401）：…`、`翻译服务返回 403：ALL QUERIES EXHAUSTED`），
         * 再经 `core/src/bridge/jni.rs::into_jstring` 的 `ERROR:` 前缀回传。
         *
         * 判定顺序有讲究：
         * 1. `QUERY LENGTH LIMIT` 里也含 `LIMIT`，但它是**我们自己分片失败**的信号
         *    （不该熔断，熔断会掩盖 bug），所以先排掉；
         * 2. 认证类必须排在通用 `INVALID` 之前 —— `INVALID API KEY` 同时命中两者，
         *    而它要的是「去设置里改 Key」，不是「换个语言对重试」。
         */
        fun classify(message: String): FailKind {
            // ① 先看引擎的稳定码（1.4.24 起）：码是「为什么失败」的唯一真源
            val (code, rest) = splitErrorCode(message)
            if (code != null) {
                failKindOfCode(code)?.let { return it }
            }
            // ② 迁移期双读：旧 .so 只有正文，按关键词猜（顺序见下）
            val m = rest.uppercase()
            if (m.contains("QUERY LENGTH LIMIT")) return FailKind.UNKNOWN
            return when {
                m.contains("401") ||
                    m.contains("认证失败") ||
                    m.contains("AUTHENTICATION FAIL") ||
                    m.contains("API KEY") ||
                    m.contains("UNAUTHORIZED") -> FailKind.AUTH

                m.contains("ALL QUERIES EXHAUSTED") ||
                    m.contains("QUOTA") ||
                    m.contains("额度") ||
                    m.contains("余额") ||
                    m.contains("402") ||
                    m.contains("403") ||
                    m.contains("429") ||
                    m.contains("限流") ||
                    m.contains("TOO MANY REQUESTS") -> FailKind.QUOTA

                m.contains("TIMEOUT") ||
                    m.contains("超时") ||
                    m.contains("HTTP 5") ||
                    m.contains("连接") ||
                    m.contains("NETWORK") ||
                    m.contains("DNS") -> FailKind.NETWORK

                m.contains("INVALID") ||
                    m.contains("LANGPAIR") ||
                    m.contains("不支持") ||
                    m.contains("UNSUPPORTED") -> FailKind.UNSUPPORTED

                else -> FailKind.UNKNOWN
            }
        }

        /**
         * 把 `TRANSLATE_*` 稳定码映射成 [FailKind]（`null` = 不认识的码，交给正文判断）。
         *
         * `TRANSLATE_EMPTY` / `TRANSLATE_QUERY_LIMIT` 都归 `UNKNOWN`：
         * - 空译文是服务端偶发 → 不重试；
         * - `QUERY LENGTH LIMIT` 是我们自己的分片超限（bug），熔断会把它藏起来。
         */
        fun failKindOfCode(code: String): FailKind? = when (code) {
            "TRANSLATE_AUTH" -> FailKind.AUTH
            "TRANSLATE_QUOTA" -> FailKind.QUOTA
            "TRANSLATE_NETWORK" -> FailKind.NETWORK
            "TRANSLATE_UNSUPPORTED" -> FailKind.UNSUPPORTED
            "TRANSLATE_EMPTY", "TRANSLATE_QUERY_LIMIT", "TRANSLATE_UNKNOWN" -> FailKind.UNKNOWN
            else -> null
        }

        /**
         * 拆 `CODE:正文`（码是全大写 ASCII，至少 3 个字符）。
         *
         * 只认**串首**：中文/英文正文里出现的冒号不参与切割；
         * 旧文案（`DeepSeek 认证失败（401）：…`）首字母大写但后面有小写，不会误判成码。
         */
        fun splitErrorCode(message: String): Pair<String?, String> {
            val m = CODE_PREFIX.find(message) ?: return null to message
            return m.groupValues[1] to m.groupValues[2]
        }

        private val CODE_PREFIX = Regex("^([A-Z][A-Z0-9_]{2,}):([\\s\\S]*)$")
    }
}

/** 一次翻译调用的结果（成功 = [Ok]，失败 = [Fail]）。 */
sealed interface EngineResult {

    data class Ok(val text: String) : EngineResult

    data class Fail(val kind: FailKind, val message: String) : EngineResult
}

/** 失败类别（决定重试与熔断行为）。 */
enum class FailKind {

    /**
     * 凭据问题（API Key 没填 / 无效 / 过期）。
     *
     * 重试没有意义（每次都会得到同一个 401），也**不该**被当成「连续失败」去累计 ——
     * 用户要做的只有一件事：去设置里改 Key。所以调度器会像额度用尽那样停发请求，
     * 但把状态标成 [TranslateScheduler.State.pageStatus] 的 `auth`，页面提示「检查 API Key」。
     */
    AUTH,

    /** 额度用尽 / 被限流：**重试没有意义**，立刻熔断本会话的翻译。 */
    QUOTA,

    /** 网络类失败：值得退避重试。 */
    NETWORK,

    /** 语言对不支持等参数问题：重试无用，但不熔断（换一段可能就好了）。 */
    UNSUPPORTED,

    /**
     * 后端还没准备好（端侧模型未下载 / 下载中 / 存储不足 / 引擎不可用）。
     *
     * 与 [AUTH] 同样**停发且不累计连续失败**（重试只会拿到同一个答案），但状态字单独是 `model`：
     * 用户要做的是「去设置里把模型弄好」，不是「等会儿再试」。模型下载完成时由模型管理器
     * 调 `reset()` 恢复，不必等用户点重试（规格 §4.3）。
     */
    NOT_READY,

    /** 其它（含解析异常）：按单段失败处理。 */
    UNKNOWN,
}
