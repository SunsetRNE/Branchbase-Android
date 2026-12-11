package com.branchbase.messages.capability

/**
 * 这枚令牌在消息这一摊上**能做什么**（规格 `docs/specs/messages-module-design.md` §6）。
 *
 * 纯数据、无凭据、可序列化 —— 将来 L2 直接复用。**它描述的是模块这一轮的行为**：
 * 某一项为 `false` 时模块在退避窗口内不会再为它发请求（见 [CapabilityTracker.allows]），
 * 窗口过去会放一次探测请求，所以「false」是**降级**而不是拉黑。
 */
data class MessageCapabilities(
    /** 通知列表（`notifications` 或 `repo`）。 */
    val list: Boolean,
    /** 内容预览（同 `list` + 仓库可读）。 */
    val previews: Boolean,
    /** 评审富化（`repo`，GraphQL PR 元数据）。 */
    val review: Boolean,
    /** 安全告警详情（无统一 scope，只能探测）。 */
    val securityAlerts: Boolean,
    /** `false` = 细粒度 PAT / 网关滤掉了 `x-oauth-scopes`：**拿不到 ≠ 没权限**，按 `true` 试探。 */
    val scopesKnown: Boolean,
    /** 结论从哪来。 */
    val source: CapabilitySource,
)

/** [MessageCapabilities.source] 的取值（规格 §6；带 `UNKNOWN` 兜底，插件遇到新值不能崩）。 */
enum class CapabilitySource {
    /** 响应头 `x-oauth-scopes` 见过，结论按 scope 表推。 */
    SCOPES_HEADER,

    /** 有能力因**连续 403 / 404** 被降级（退避中）。 */
    PROBED,

    /** 什么都没见过：全按 `true` 试探。 */
    UNKNOWN,
}

/**
 * 模块内部的能力项（探测 / 退避按它分桶；不是对外字段）。
 *
 * `requiredScopes` 是「拿到其中任意一个就算有」（`repo` 覆盖 `notifications`，见壳里的 `ScopeCheck`）。
 * 空表 = 没有统一 scope，只能靠探测（安全告警）。
 */
enum class Capability(val requiredScopes: List<String>) {
    LIST(listOf("notifications", "repo")),
    PREVIEWS(listOf("notifications", "repo")),
    REVIEW(listOf("repo")),
    SECURITY_ALERTS(emptyList()),
}
