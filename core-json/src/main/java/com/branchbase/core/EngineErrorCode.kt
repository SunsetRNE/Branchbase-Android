package com.branchbase.core

/**
 * 引擎（Rust 核心）错误的**认码**与 HTTP 状态码提取 —— 纯函数，无资源、无 `Context`。
 *
 * ## 为什么在 `:core-json` 而不是 `:app`
 *
 * 「状态码是多少」只该有一处解析（401 的口径，替掉了 `AccountStore.HTTP_CODE` 与
 * `RepositoryListScreens` 里那几份手写正则）。`:feature-browse` 的搜索错误分级
 * （`friendlySearchError`）要用它，而功能模块不能依赖 `:app` —— 所以把**认码**这一半放到
 * 两个模块都依赖的最底层，`:app` 的 `EngineError.kt` 只留「码 → 资源」与渲染那一半
 * （`CODE_TABLE` / `engineErrorText` / `Context` 扩展）。
 *
 * ## 边界（与 401 定稿时一致，勿改）
 *
 * - **detail 不上屏**：它保留原文（GitHub 的 `message`、libgit2 的英文错误），供日志与排障；
 *   把它拼进界面就等于把刚翻译掉的英文又贴回去。
 * - **不要在这里做业务判断**：`HTTP 404` 到底是「不存在」还是「私有仓库没权限」是
 *   `repoAccessHint` 的事，这里只回答「码是什么」。业务判断用 [engineErrorStatus]。
 * - **未知码原样透出，不猜**（§9「用文案猜语气」那次事故）：猜错比不翻更坏。
 * - 解析器里的旧文案双读**永久保留**，它是这个实验的安全网。
 */
sealed interface EngineErrorCode {
    /** 稳定码；`null` = 没有认出来（[Raw]）。 */
    val code: String?

    /** 引擎给的原文（不含 `ERROR:` 前缀），供日志与排障；可能为空。 */
    val detail: String?

    /**
     * 认得出码的错误。
     *
     * [status] 只在 `HTTP_<status>` 码上有值（其余码为 `null`）—— 资源 ID 与参数由壳
     * （`:app` 的 `codedFor`）按码 / 状态码分组决定，模块不碰 `R`。
     */
    data class Coded(
        override val code: String,
        override val detail: String? = null,
        val status: Int? = null,
    ) : EngineErrorCode

    /** 认不出码的错误：**原样**透出（迁移期的中文文案、未知码、GitHub 原话都在这一档）。 */
    data class Raw(val text: String) : EngineErrorCode {
        override val code: String? get() = null
        override val detail: String get() = text
    }
}

/**
 * 引擎错误里出现过的稳定码（新增要同时改 [known] 与壳里的资源表）。
 *
 * 码由引擎侧定义（`core/src/lib.rs` 的 `CoreError::coded` 与 `core/src/git/mod.rs` 的
 * `classify_git_error`），这里只是同名的常量 —— 字符串必须**逐字一致**。
 *
 * 原本是 `:app` 的 `internal object`；搬进模块后转 **public**（`:app` 的 `KeyLogin.kt` 在用）。
 */
object EngineCodes {
    const val ENGINE_UNAVAILABLE = "ENGINE_UNAVAILABLE"
    const val NETWORK = "NETWORK"
    const val HTTP = "HTTP"

    // ── git 层（1.4.20 起：只给「用户能据此行动」的情况配码） ──
    const val NFF = "NFF"
    const val AUTH_FAILED = "AUTH_FAILED"

    /**
     * 远端以 **HTTP 403** 拒绝了这次请求（没有写权限 / 被限流）。
     *
     * 与 [AUTH_FAILED]（401 / 凭据失效）**分开**：壳侧靠这个码决定「推送被拒后重查一次权限、
     * 确认无写权限才走复刻补全」，以前两者同落 `AUTH_FAILED`、壳拿不到状态码，只能去猜文本。
     * 引擎侧：`core/src/git/mod.rs` 的 `is_remote_denied` / `map_push_error` / `rejection_error`。
     */
    const val REMOTE_DENIED = "REMOTE_DENIED"
    const val LOCKED = "LOCKED"
    const val NOT_GIT_REPO = "NOT_GIT_REPO"
    const val REPO_OPEN_FAILED = "REPO_OPEN_FAILED"
    const val CLONE_TARGET_NOT_EMPTY = "CLONE_TARGET_NOT_EMPTY"
    const val DIRTY_WORKTREE = "DIRTY_WORKTREE"
    const val CHECKOUT_BLOCKED = "CHECKOUT_BLOCKED"
    const val BRANCH_EXISTS = "BRANCH_EXISTS"
    const val BRANCH_NOT_FOUND = "BRANCH_NOT_FOUND"
    const val CURRENT_BRANCH = "CURRENT_BRANCH"
    const val MERGE_IN_PROGRESS = "MERGE_IN_PROGRESS"
    const val NO_MERGE_IN_PROGRESS = "NO_MERGE_IN_PROGRESS"
    const val CONFLICTS_REMAIN = "CONFLICTS_REMAIN"
    const val NO_PARENT_COMMIT = "NO_PARENT_COMMIT"
    const val REMOTE_REF_MISSING = "REMOTE_REF_MISSING"
    const val SHALLOW_CLONE = "SHALLOW_CLONE"
    const val NO_COMMON_ANCESTOR = "NO_COMMON_ANCESTOR"
    const val NOT_IN_CONFLICT = "NOT_IN_CONFLICT"

    /**
     * 这次撤销会产生冲突（引擎已回滚到操作前，仓库状态干净）。
     *
     * 与 [CONFLICTS_REMAIN] 的区别：那个是「merge 停在冲突里、等你去解决」；
     * 这个根本没有进入冲突流程 —— 应用没有 revert 的可视化解决界面，宁可整单退回。
     */
    const val REVERT_CONFLICT = "REVERT_CONFLICT"

    // ── git 内部失败的原因码（1.4.22 / §15：不归通用码，按原因给行动） ──
    const val SIGNATURE_MISSING = "SIGNATURE_MISSING"
    const val UNMERGED_INDEX = "UNMERGED_INDEX"
    const val REMOTE_MISSING = "REMOTE_MISSING"
    const val EMPTY_REPO = "EMPTY_REPO"
    const val REPO_WRITE_FAILED = "REPO_WRITE_FAILED"
    const val REPO_CORRUPT = "REPO_CORRUPT"
    const val CANCELLED = "CANCELLED"

    // ── auth 层（1.4.24）：OAuth 交换 / 拉取用户 / 续期的失败原因 ──
    const val AUTH_CLIENT_CREDENTIALS = "AUTH_CLIENT_CREDENTIALS"
    const val AUTH_BAD_CODE = "AUTH_BAD_CODE"
    const val AUTH_REDIRECT_MISMATCH = "AUTH_REDIRECT_MISMATCH"
    const val AUTH_GITHUB_ERROR = "AUTH_GITHUB_ERROR"
    const val AUTH_REFRESH_FAILED = "AUTH_REFRESH_FAILED"

    // ── auth 层 · Device Flow（2.0.0 / 397）：轮询状态与设备码错误 ──
    const val AUTH_DEVICE_PENDING = "AUTH_DEVICE_PENDING"
    const val AUTH_DEVICE_SLOW_DOWN = "AUTH_DEVICE_SLOW_DOWN"
    const val AUTH_DEVICE_EXPIRED = "AUTH_DEVICE_EXPIRED"
    const val AUTH_DEVICE_DENIED = "AUTH_DEVICE_DENIED"
    const val AUTH_DEVICE_FLOW_DISABLED = "AUTH_DEVICE_FLOW_DISABLED"

    // ── 网页会话（2.2.8 / 642）：带了 Cookie 但页面没登录 = 网页会话已失效 ──
    const val WEB_SESSION_EXPIRED = "WEB_SESSION_EXPIRED"

    /**
     * 认得出码的非 HTTP 码全集（`HTTP_<status>` 另算：数字后缀一律认）。
     *
     * 壳里的资源表（`:app` 的 `CODE_TABLE`）必须**逐码覆盖**这张集合 ——
     * `EngineErrorTest` 钉住「每个已知码都解析成 `Coded`」，漏一条资源会立刻红。
     */
    val known: Set<String> = setOf(
        ENGINE_UNAVAILABLE, NETWORK,
        NFF, AUTH_FAILED, REMOTE_DENIED, LOCKED, NOT_GIT_REPO, REPO_OPEN_FAILED, CLONE_TARGET_NOT_EMPTY,
        DIRTY_WORKTREE, CHECKOUT_BLOCKED, BRANCH_EXISTS, BRANCH_NOT_FOUND, CURRENT_BRANCH,
        MERGE_IN_PROGRESS, NO_MERGE_IN_PROGRESS, CONFLICTS_REMAIN, NO_PARENT_COMMIT,
        REMOTE_REF_MISSING, SHALLOW_CLONE, NO_COMMON_ANCESTOR, NOT_IN_CONFLICT,
        REVERT_CONFLICT,
        SIGNATURE_MISSING, UNMERGED_INDEX, REMOTE_MISSING, EMPTY_REPO, REPO_WRITE_FAILED,
        REPO_CORRUPT, CANCELLED,
        AUTH_CLIENT_CREDENTIALS, AUTH_BAD_CODE, AUTH_REDIRECT_MISMATCH, AUTH_GITHUB_ERROR,
        AUTH_REFRESH_FAILED,
        AUTH_DEVICE_PENDING, AUTH_DEVICE_SLOW_DOWN, AUTH_DEVICE_EXPIRED, AUTH_DEVICE_DENIED,
        AUTH_DEVICE_FLOW_DISABLED,
        WEB_SESSION_EXPIRED,
    )
}

private const val PREFIX = "ERROR:"
private const val LEGACY_ENGINE_UNAVAILABLE = "引擎不可用"

/**
 * `CODE:detail` / `CODE`。
 *
 * 只认「至少 2 个字符、全大写、数字与下划线」：`HTTP_404`、`ENGINE_UNAVAILABLE` 命中；
 * `HTTP 404 Not Found`（有空格）、`failed to lock file`（小写）不会误判成码。
 * `detail` 允许为空（`HTTP_404:`）。
 */
private val CODED = Regex("^([A-Z][A-Z0-9_]{1,})(?::([\\s\\S]*))?$")

/**
 * 旧文案里的状态码：`HTTP 404` / `HTTP 404 Not Found` / `HTTP 403: …`（只认**串首**）。
 *
 * 状态码后面必须是 ASCII 空白或冒号：中文说明句里的「HTTP 404：」是全角冒号，不会命中。
 */
private val LEGACY_HTTP = Regex("^HTTP\\s+(\\d{3})(?=[\\s:])")

/**
 * 剥掉引擎旧文案自己那层中文前缀（`未知错误: ` / `认证失败: `）。
 *
 * 只剥这两个：它们是 `core/src/lib.rs` 里 `CoreError` 的 Display 前缀，也是唯一会把
 * `HTTP <status>` 包在中间的两种写法（`未知错误: HTTP 404 Not Found`）。
 */
private fun stripLegacyWrapper(body: String): String = when {
    body.startsWith("未知错误: ") -> body.removePrefix("未知错误: ")
    body.startsWith("认证失败: ") -> body.removePrefix("认证失败: ")
    else -> body
}

/**
 * 解析引擎错误串（纯函数，JVM 可直接单测）。
 *
 * 接受的写法（按优先级）：
 *
 * | 输入 | 结果 |
 * |---|---|
 * | `ERROR:HTTP_404:{"message":"Not Found"}` | [EngineErrorCode.Coded] `HTTP_404`（`status = 404`） |
 * | `HTTP_404: {"message":…}`（引擎侧 `err()` 去掉前缀后） | 同上 |
 * | `未知错误: HTTP 404 Not Found`（还没换码的旧文案） | 同上（双读） |
 * | `ERROR:ENGINE_UNAVAILABLE` / `引擎不可用`（旧哨兵） | [EngineErrorCode.Coded] `ENGINE_UNAVAILABLE` |
 * | `ERROR:某个没见过的码:…` | [EngineErrorCode.Raw]（原样，不猜） |
 * | 其它任何文本 | [EngineErrorCode.Raw] |
 * | `null` / 空串 | `null`（**没有错误**，与「空错误消息」是两件事） |
 *
 * 为什么「未知码」不折成通用文案：新码意味着引擎那边有了这层还不知道的语义，
 * 硬套一句「请求失败」会把可行动信息（比如「分叉了」）吞掉。
 */
fun parseEngineErrorCode(raw: String?): EngineErrorCode? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    // `ERROR:` 前缀只在开头剥一次：`detail` 里可能还带着 `ERROR:` 字样（GitHub 原话）
    val body = if (text.startsWith(PREFIX)) text.removePrefix(PREFIX).trim() else text
    if (body.isEmpty()) return null

    // ① 旧哨兵（迁移期双读）。`引擎不可用` 是 JNI 层在 .so 缺失 / 调用抛异常时的原话。
    if (body == LEGACY_ENGINE_UNAVAILABLE) {
        return EngineErrorCode.Coded(code = EngineCodes.ENGINE_UNAVAILABLE, detail = body)
    }

    // ② 稳定码：`CODE` 或 `CODE:detail`。只认「全大写 + 下划线」的形状，别把普通英文句子当码。
    CODED.matchEntire(body)?.let { m ->
        val code = m.groupValues[1]
        val detail = m.groupValues[2].takeIf { it.isNotBlank() }
        codedFor(code, detail)?.let { return it }
        // 认得出「这是码」但码表里没有：原样透出（含 detail），不猜
        return EngineErrorCode.Raw(body)
    }

    // ③ 迁移期双读：旧文案里的 `HTTP 404` / `HTTP 404 Not Found`。
    //    先去引擎自己那层中文前缀（`未知错误: ` / `认证失败: `，见 core/src/lib.rs 的 thiserror 定义），
    //    再**从头**认 `HTTP <status>`：既不会把正文里出现的数字当状态码，也不会把
    //    `repoAccessHint` 那种以「HTTP 404：」开头的说明句误判成引擎错误（它用的是全角冒号，
    //    这里只认 ASCII 的空白/冒号）。
    val unwrapped = stripLegacyWrapper(body)
    LEGACY_HTTP.find(unwrapped)?.let { m ->
        val status = m.groupValues[1].toIntOrNull()
        if (status != null) return codedFor("${EngineCodes.HTTP}_$status", body)
    }

    return EngineErrorCode.Raw(body)
}

/** 码 → 认码结果（非 HTTP 查 [EngineCodes.known]，HTTP 按状态码分组）；认不出返回 `null`。 */
private fun codedFor(code: String, detail: String?): EngineErrorCode.Coded? {
    if (!code.startsWith("${EngineCodes.HTTP}_")) {
        if (code !in EngineCodes.known) return null
        return EngineErrorCode.Coded(code, detail = detail)
    }
    val status = code.removePrefix("${EngineCodes.HTTP}_").toIntOrNull() ?: return null
    return EngineErrorCode.Coded(code, detail = detail, status = status)
}

/**
 * 引擎错误里的 HTTP 状态码（纯函数；`null` = 不是 HTTP 错误 / 认不出）。
 *
 * 这替代了 `AccountStore.HTTP_CODE`、`RepositoryListScreens` 里那几份手写正则：
 * 业务判断（404 = 不存在还是私有？403 = 权限还是限流？）仍然是调用方的事，但「状态码是多少」
 * 只该有一处解析 —— 就是这里（`:app` 与 `:feature-browse` 共用）。
 */
fun engineErrorStatus(raw: String?): Int? = (parseEngineErrorCode(raw) as? EngineErrorCode.Coded)?.status
