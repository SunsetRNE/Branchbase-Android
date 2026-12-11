package com.branchbase.messages.model

import com.branchbase.core.optNonNullString
import org.json.JSONObject

// ───────────────────────── 安全警报详情（Dependabot alerts / security-advisories） ─────────────────────────

/** 从完整 API URL 提取 path（去掉 host 前缀，供壳的网络端口复用） */
fun extractPathFromUrl(url: String): String? {
    val idx = url.indexOf("/repos/")
    return if (idx >= 0) url.substring(idx) else null
}

/** 安全警报详情（跨 Dependabot alerts / security-advisories 两种数据源的统一字段） */
data class SecurityDetail(
    val severity: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val dependency: String? = null,
    val publishedAt: String? = null,
    val cveId: String? = null,
)

/** 解析安全警报详情 JSON（兼容 Dependabot alerts 的 `security_advisory` 嵌套与 security-advisories 的平铺字段） */
fun parseSecurityDetail(json: String): SecurityDetail = runCatching {
    val o = JSONObject(json)
    val advisory = o.optJSONObject("security_advisory")
    fun pick(key: String): String? =
        advisory?.optNonNullString(key)?.takeIf { it.isNotBlank() }
            ?: o.optNonNullString(key).takeIf { it.isNotBlank() }
    val severity = pick("severity")
    val summary = pick("summary")
    val description = pick("description")
    val cveId = o.optNonNullString("cve_id").takeIf { it.isNotBlank() }
        ?: advisory?.optNonNullString("cve_id")?.takeIf { it.isNotBlank() }
    val dependency = o.optJSONObject("dependency")?.optJSONObject("package")?.optNonNullString("name")?.takeIf { it.isNotBlank() }
    val publishedAt = o.optNonNullString("published_at").takeIf { it.isNotBlank() }
        ?: o.optNonNullString("created_at").takeIf { it.isNotBlank() }
    SecurityDetail(severity, summary, description, dependency, publishedAt, cveId)
}.getOrDefault(SecurityDetail())
