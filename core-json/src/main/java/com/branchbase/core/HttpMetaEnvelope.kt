package com.branchbase.core

import org.json.JSONObject

/**
 * 一次「带响应头元数据」的 GET 结果（`docs/specs/github-api-ports.md` §2.2）。
 *
 * ## 为什么在 `:core-json`
 *
 * 信封是引擎（Rust）与 Kotlin 之间的**数据契约**，`:app` 与未来的 `:messages` 都要解析它；
 * 与 [parseEngineErrorCode] 同一个理由 —— 解析只该有一处（`:core-json` 是两个模块都依赖的最底层）。
 *
 * ## 字段口径
 *
 * - [status]：`null` = 没发出去 / 没回来 / panic；**304 是正常结局**（[notModified]），不是错误；
 * - [body]：2xx 的原文；304 与失败时为 `null`（错误 body 引擎侧已截到 8 KiB，只进日志）；
 * - [headers]：白名单内的响应头，**名统一小写；缺失的头不出现**（不要空串 —— 上层要分得清「缺失」与「空」）；
 * - [code]：失败时的稳定码（`HTTP_401` / `NETWORK` / `INTERNAL_PANIC`）；成功为 `null`；
 * - [message]：给人看的旧文案，**只进日志**，界面按 [code] 换文案。
 */
data class HttpMetaResult(
    val status: Int?,
    val body: String?,
    val headers: Map<String, String>,
    val code: String?,
    val message: String?,
) {
    /** 304：条件请求命中，零 body。 */
    val notModified: Boolean get() = status == 304

    /** 2xx。 */
    val isSuccess: Boolean get() = status != null && status in 200..299

    /** 取一个头（大小写不敏感；缺失返回 `null`）。 */
    fun header(name: String): String? = headers[name.lowercase()]
}

/** 稳定码的形状：`ERROR:` 后面那一段（全大写 + 下划线 / 数字）。 */
private val LEGACY_CODE = Regex("""^([A-Z][A-Z0-9_]*)""")

/**
 * 解析引擎的**信封**；不是信封（不以 `{` 开头）或损坏（没有 `status` 键 / 不是 JSON）返回 `null`。
 *
 * 只认信封形状，不做业务判断：状态码怎么用（401 续期、429 退避、304 续缓存）是调用方的事。
 */
fun parseHttpMetaEnvelope(raw: String?): HttpMetaResult? {
    val text = raw?.trim().orEmpty()
    if (!text.startsWith("{")) return null
    return runCatching {
        val o = JSONObject(text)
        if (!o.has("status")) return@runCatching null
        val status = if (o.isNull("status")) null else o.optInt("status").takeIf { it > 0 }
        // 四个字符串字段一律走 optNonNullString（JSON null 约定的唯一入口，`:app` 的
        // JsonNullConventionTest 扫「全仓 0 处裸 optString」）：JSON null 时给空串而不是字面量 "null"。
        // 三个有 isNull 守卫的字段结果与原先逐字相同；headers 里若真出现 null 值，从 "null" 变成 ""。
        val body = if (o.isNull("body")) null else o.optNonNullString("body")
        val headers = LinkedHashMap<String, String>()
        o.optJSONObject("headers")?.let { h ->
            h.keys().forEach { k -> headers[k.lowercase()] = h.optNonNullString(k) }
        }
        HttpMetaResult(
            status = status,
            body = body,
            headers = headers,
            code = if (o.isNull("code")) null else o.optNonNullString("code").takeIf { it.isNotEmpty() },
            message = if (o.isNull("message")) null else o.optNonNullString("message").takeIf { it.isNotEmpty() },
        )
    }.getOrNull()
}

/**
 * 引擎回串 → [HttpMetaResult]（[RustBridge] 之外的调用方一般直接用这个）。
 *
 * 三种输入：
 * 1. 信封 → [parseHttpMetaEnvelope]；
 * 2. **旧格式** `ERROR:<CODE>:<message>`（panic 仍由 `jni_guard_string!` 折成 `ERROR:INTERNAL_PANIC:…`，
 *    以及任何还没换码的旧错误）→ 折成 `code` / `message`，状态码走 [engineErrorStatus]；
 * 3. 空串 → `null`（什么都没有，与「空错误」是两回事）。
 *
 * `null` 的另一种来源在 [RustBridge.getJsonWithMeta]：老 `.so` 没有这个符号。
 */
fun httpMetaOf(raw: String?): HttpMetaResult? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    return parseHttpMetaEnvelope(text) ?: legacyHttpMeta(text)
}

/** 旧格式（`ERROR:…` 或任意非信封文本）折成 [HttpMetaResult]：没有 body、没有响应头。 */
private fun legacyHttpMeta(text: String): HttpMetaResult = HttpMetaResult(
    status = engineErrorStatus(text),
    body = null,
    headers = emptyMap(),
    code = LEGACY_CODE.find(text.removePrefix("ERROR:"))?.groupValues?.get(1),
    message = text,
)

/**
 * `nativeGetJsonWithMeta` 的 `options` 入参（JSON 串）。
 *
 * 走 JSON 而不是继续加形参：以后加字段不用再动 JNI 签名（ABI）。
 * 全为 `null` 时给 `{}` —— 引擎侧「字段缺失 / JSON 损坏都退化成不带该头，不会失败」。
 */
fun metaOptionsJson(
    ifNoneMatch: String? = null,
    ifModifiedSince: String? = null,
    accept: String? = null,
): String = JSONObject()
    .putOpt("ifNoneMatch", ifNoneMatch)
    .putOpt("ifModifiedSince", ifModifiedSince)
    .putOpt("accept", accept)
    .toString()
