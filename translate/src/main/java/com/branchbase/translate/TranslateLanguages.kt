package com.branchbase.translate

import org.json.JSONArray
import org.json.JSONObject

/**
 * 语言码常量（本模块唯一来源：设置、分片、缓存、页面脚本注入都从这里派生）。
 *
 * 清单与 App 的界面语料一致（`res/values-*`）：默认的中文（简体）+ English + 八种已有语料的语言
 * （繁体中文 / 日语 / 韩语 / 法语 / 西班牙语 / 俄语 / 阿拉伯语 / 印尼语）。
 * 码取 MyMemory 与大模型都认的 ISO 形态 —— 繁体是 `zh-TW`（不是 Android 资源目录的 `zh-Hant`）。
 */
const val LANG_ZH: String = "zh-CN"
const val LANG_EN: String = "en"
const val LANG_ZH_HANT: String = "zh-TW"
const val LANG_JA: String = "ja"
const val LANG_KO: String = "ko"
const val LANG_FR: String = "fr"
const val LANG_ES: String = "es"
const val LANG_ID: String = "id"
const val LANG_RU: String = "ru"
const val LANG_AR: String = "ar"

/**
 * 文字类别：一个字符属于哪种文字（[scriptOf]），或一种语言「自己的文字」是哪一类（[TranslateLang.script]）。
 *
 * [NONE] 有两个意思，都表示「不参与判定」：对字符是数字 / 标点 / 空白 / 占位符 / emoji；
 * 对语言是「没有哪种文字能认出它」—— 法语 / 西班牙语 / 印尼语与英语都是拉丁字母，
 * 字形上分不开，所以它们把拉丁字母也当外语送翻，译后与原文一致再由
 * [TranslateDecisionEngine.isIdentical] 兜住。
 */
enum class LangScript { HAN, LATIN, KANA, HANGUL, CYRILLIC, ARABIC, GREEK, NONE }

/**
 * 可选的**目标**语言。
 *
 * 中英两向（[ZH] / [EN]）是这功能最初的范围：源语言由目标反推（[sourceOf]），
 * 覆盖「读英文仓库」与「给英文读者看中文文档」。2026-12 起加入八种已有界面语料的语言：
 * 它们的**源语言按段落现判**（[detectSource]：正文以英文或中文为主，夹着日 / 韩 / 俄 / 阿文时也能认出来），
 * 判定引擎按 [script] 分「目标文字 / 外语」（见 [TranslateDecisionEngine]）。
 *
 * **这里只放与语言无关的 `code` 与 `script`**：语言名与说明是界面文案，走 app 层的字符串资源
 * （「English」在英文界面里不该写成「英语」这类问题就是由此收口的）。
 */
enum class TranslateLang(val code: String, val script: LangScript) {

    ZH(LANG_ZH, LangScript.HAN),
    EN(LANG_EN, LangScript.LATIN),
    ZH_HANT(LANG_ZH_HANT, LangScript.HAN),
    JA(LANG_JA, LangScript.KANA),
    KO(LANG_KO, LangScript.HANGUL),
    FR(LANG_FR, LangScript.NONE),
    ES(LANG_ES, LangScript.NONE),
    ID(LANG_ID, LangScript.NONE),
    RU(LANG_RU, LangScript.CYRILLIC),
    AR(LANG_AR, LangScript.ARABIC),
    ;

    /** 该语言下「已经是目标语言」的段落会长这样（只对中英两向有意义；其余八档见 [detectSource]）。 */
    val opposite: TranslateLang get() = if (this == ZH) EN else ZH

    /** 源语言是否要按段落现判：中英两向取反，其余八档看文字构成。 */
    val detectsSource: Boolean get() = this != ZH && this != EN

    companion object {

        val default: TranslateLang = ZH

        fun byCode(code: String?): TranslateLang =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: default

        /**
         * 目标语言 → 源语言。
         *
         * 中英两向取反；其余八档不看段落时给 [LANG_EN] 占位（正文以英文为主）——
         * 真正送翻时由 [sourceOf] 的三参形态按段落现判。
         */
        fun sourceOf(target: String): String {
            val lang = byCode(target)
            return if (lang.detectsSource) LANG_EN else lang.opposite.code
        }

        /**
         * 目标语言 + 这一段的文本 → 该从哪种语言翻过去。
         *
         * 中英两向原样返回调用方给的 [fallback]（调用方一直传的是「取反」的结果）；
         * 其余八档按文字构成判（[detectSource]）。判出来正好是目标语言时（这一段本来就是它）
         * 退回 [fallback] —— 判定引擎会在更早一步把整段跳过，这里只是不让 `ja|ja` 这种请求发出去。
         */
        fun sourceOf(target: String, text: String, fallback: String): String {
            val lang = byCode(target)
            if (!lang.detectsSource) return fallback
            return detectSource(text).takeIf { it != lang.code } ?: fallback
        }

        /** 源语言码（与 [sourceOf] 等价，语义更直白的别名）。 */
        fun sourceCode(target: String): String = sourceOf(target)

        /**
         * 一段文字主要是哪种语言（只看文字构成，不做词法分析）。
         *
         * 假名 / 谚文各要至少 [MIN_SCRIPT_RUN] 个才认 —— 中文段落里夹一个片假名间隔号「・」或
         * 一个韩文词是常事，不能因此把整段当成日文 / 韩文。
         */
        fun detectSource(text: String): String {
            var han = 0
            var latin = 0
            var kana = 0
            var hangul = 0
            var cyrillic = 0
            var arabic = 0
            for (c in text) {
                when (scriptOf(c)) {
                    LangScript.HAN -> han++
                    LangScript.LATIN -> latin++
                    LangScript.KANA -> kana++
                    LangScript.HANGUL -> hangul++
                    LangScript.CYRILLIC -> cyrillic++
                    LangScript.ARABIC -> arabic++
                    else -> Unit
                }
            }
            return when {
                kana >= MIN_SCRIPT_RUN -> LANG_JA
                hangul >= MIN_SCRIPT_RUN -> LANG_KO
                cyrillic > latin && cyrillic > han -> LANG_RU
                arabic > latin && arabic > han -> LANG_AR
                han > latin -> LANG_ZH
                else -> LANG_EN
            }
        }

        /** 假名 / 谚文至少几个才算「这段是日文 / 韩文」。 */
        private const val MIN_SCRIPT_RUN = 2
    }
}

/**
 * 页面里「哪一段值得翻」的判定参数。
 *
 * ## 为什么要序列化到页面脚本
 *
 * 判定分两处执行，但**规则只能有一个真源**：
 * - 页面脚本（`assets/translate/02-dom.js`）在收集段落时要先粗筛一遍，避免把一堆
 *   无需翻译的段落发回原生侧（省往返、也省额度）；
 * - 原生侧 [TranslateTextPolicy] 收到文本后再判定一次（权威判定，防止脚本版本漂移）。
 *
 * 若把阈值写死在 JS 里，两边就会各改各的、慢慢对不上。因此 Kotlin 侧定义参数，
 * 启动时随设置一起注入 `window.__bbTranslate.rules`，JS 只使用、不定义。
 *
 * ## 每个参数的来历（对齐网页版沉浸式翻译的实测取值）
 *
 * - [minLen] / [maxLen]：太短（"OK"、"v1.2"）没有翻译价值；太长基本是贴日志，
 *   翻出来也没人看，还会白烧额度（MyMemory 匿名额度按词计）；
 * - [latinRun]：目标中文时，段落里至少要有 3 个连续拉丁字母才认为「是英文」；
 * - [hanRatioMax]：汉字占比超过一半就认为本来就是中文（中英混排的中文段落再翻一次，
 *   译文质量反而更差）；
 * - [minHan]：目标英文时，段落里至少要有 4 个汉字才值得翻；
 * - [skipPatterns]：**一眼就不该翻**的短文本（纯数字、纯 URL、版本号、标签残留…），
 *   它们是正则**源码字符串**，Kotlin 与页面脚本各自编译一份、判定同一件事；
 * - [immediateLimit]：整页候选文本总长度不超过它时**不做视口优先**，一次性全翻
 *   （短页面「点一下整页就翻好了」的体验最好；长页面才需要按视口推进省额度）；
 * - [matchPolicy] / [matchMinLen] / [maxMatchParts]：**混排段落**（目标文字为主、
 *   段内夹着要翻的外语片段）怎么处理 —— 见 [MATCH_POLICY_MATCH] 等常量与
 *   `TranslateDecisionEngine` 的规则 ③④。
 */
data class PageRules(
    val minLen: Int = 2,
    val maxLen: Int = 1200,
    val latinRun: Int = 3,
    val hanRatioMax: Double = 0.5,
    val minHan: Int = 4,
    val immediateLimit: Int = 5_000,
    val skipPatterns: List<String> = DEFAULT_SKIP_PATTERNS,
    /**
     * 混排段落的使用规则：[MATCH_POLICY_MATCH] 只翻外语片段（默认）、
     * [MATCH_POLICY_WHOLE] 整段一起翻、[MATCH_POLICY_SKIP] 混排段落不翻。
     */
    val matchPolicy: String = MATCH_POLICY_MATCH,
    /**
     * 值得**单独**翻的片段最短长度。
     *
     * 中文段落里夹的短英文（`CI`、`PR`、`a`）翻出来只会更差，而且是白花额度：
     * 低于这个长度的片段不进匹配性翻译。默认 4（`npm` 这种三字母专有名词也放过）。
     */
    val matchMinLen: Int = 4,
    /**
     * 一段里最多列多少个匹配片段。
     *
     * 超过它说明这段其实以外语为主（只是夹了几个汉字），整段翻反而更通顺 ——
     * 判定引擎会把这种段落回退成 [TranslateDecision.Whole]。
     */
    val maxMatchParts: Int = 6,
) {

    /** 编译后的跳过规则（每段判定一次，避免重复编译正则）。 */
    val skipRegexes: List<Regex> by lazy { skipPatterns.mapNotNull { runCatching { Regex(it) }.getOrNull() } }

    /**
     * 注入页面脚本的 JSON。
     *
     * 用 `org.json` 而不是手拼字符串：`skipPatterns` 里全是正则，
     * 手拼要自己处理反斜杠转义，出错的样子是「JS 侧正则静默失效」——最难查的那种 bug。
     */
    fun toJson(): String = JSONObject()
        .put("minLen", minLen)
        .put("maxLen", maxLen)
        .put("latinRun", latinRun)
        .put("hanRatioMax", hanRatioMax)
        .put("minHan", minHan)
        .put("immediateLimit", immediateLimit)
        .put("skipPatterns", JSONArray(skipPatterns))
        .put("matchPolicy", matchPolicy)
        .put("matchMinLen", matchMinLen)
        .put("maxMatchParts", maxMatchParts)
        .toString()

    companion object {

        /**
         * 混排段落（目标文字为主、段内夹着外语片段）的处理方式。
         *
         * 三个取值是**用户可选的使用规则**，默认 [MATCH_POLICY_MATCH]：
         * - [MATCH_POLICY_MATCH]：只翻外语片段，按「片段 → 译文」配对展示（默认）；
         * - [MATCH_POLICY_WHOLE]：整段一起翻（旧行为：中文段落会被再翻一遍，只适合核对）；
         * - [MATCH_POLICY_SKIP]：混排段落不翻（最保守，一个请求都不发）。
         *
         * 判定在 [TranslateDecisionEngine] 的规则 ④，页面脚本里有一份同规则的镜像
         * （粗筛用，见 `01-core.js`）。
         */
        const val MATCH_POLICY_MATCH: String = "match"
        const val MATCH_POLICY_WHOLE: String = "whole"
        const val MATCH_POLICY_SKIP: String = "skip"

        /** 可选的混排规则（设置页按这个顺序展示）。 */
        val MATCH_POLICIES: List<String> = listOf(MATCH_POLICY_MATCH, MATCH_POLICY_WHOLE, MATCH_POLICY_SKIP)

        /** 认不出来的取值回落到默认（设置被手改坏时不会让判定失效）。 */
        fun matchPolicyOf(code: String?): String =
            code?.takeIf { it in MATCH_POLICIES } ?: MATCH_POLICY_MATCH

        /**
         * 语言切换行：**语言名 ×2 + 一个分隔符**，整行只由这些组成。
         *
         * 语言名写成 `[Ee]nglish` 这种首字母双写，而不是给正则加 `(?i)`：这条规则要**同时**
         * 在 Kotlin（`Regex`）和页面脚本（`new RegExp(源码)`，不带 flags）里跑，
         * 而 JS 不支持内联标志位 —— 加了 `(?i)` 在 JS 侧是「正则编译失败、这条规则静默失效」。
         */
        val LANGUAGE_SWITCH_PATTERN: String = run {
            val names = listOf(
                "English", "Chinese", "Japanese", "Korean", "Spanish", "French",
                "German", "Italian", "Portuguese", "Russian",
                "中文", "简体中文", "繁體中文", "日本語", "한국어",
            )
            val any = names.joinToString("|") { n ->
                if (n[0].code < 128) {
                    "[" + n[0].lowercaseChar() + n[0].uppercaseChar() + "]" + n.substring(1)
                } else {
                    n
                }
            }
            "^($any)\\s*[|｜/·]\\s*($any)$"
        }

        /** 网页版沉浸式翻译 `isNeedToTranslate` 的六条跳过规则（按 GitHub 正文场景裁剪）
         * + 一条「语言切换行」——后者要**先**声明：Kotlin 伴生对象的属性按书写顺序初始化，
         * 写在后面的话前者会读到 null（编译不报错，规则静默失效）。 */
        val DEFAULT_SKIP_PATTERNS: List<String> = listOf(
            // 纯数字（含千分位、小数、百分比、区间）
            "^[0-9\\s.,%+\\-~/×]+$",
            // 纯 URL（裸链接没有翻译价值，还容易被服务端改坏）
            "^https?://\\S+$",
            // 形如 v1.2.3 / 1.0.0-rc1 的版本号
            "^v?\\d+(\\.\\d+){1,3}([-+][0-9A-Za-z.-]+)?$",
            // 单个 @提及 / #编号（GitHub 正文里到处是，翻出来只会更糟）
            "^[@#][A-Za-z0-9_-]{1,40}$",
            // HTML 标签残留（GitHub 偶尔把 <style>/<script> 片段塞进正文）
            "<\\s*/?\\s*(script|style|link)\\b",
            // 语言切换行（`English | 中文`、`日本語 / English`）：它是**导航**不是正文，
            // 翻出来只会得到「英文| 中文」这种四不像（真机截图里就有一条）。
            LANGUAGE_SWITCH_PATTERN,
        )

        val DEFAULT: PageRules = PageRules()
    }
}

