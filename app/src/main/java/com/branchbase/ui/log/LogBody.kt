package com.branchbase.ui.log

/**
 * 把一条日志的正文**解析成结构化片段**，供列表做「进一步输出」。
 *
 * ## 为什么要解析
 *
 * 日志本身是给人 `grep` 的一行文本（`FrameWatch` 的慢帧、`GitHubAPI` 的请求），
 * 直接把它整段塞进列表，用户只能读字。解析成结构化片段后，列表可以只展示**结论**
 * 与**关键分段**：
 *
 * - `慢帧 124.5ms（等待 112.8* / 输入 0.0 / …）· 页面「进入设置页」`
 *   → 总耗时 + 一段比例条 + 最长分段（占多少）+ 页面标签；
 * - `近 373s 慢帧 17 次（最慢 158.7ms，进入设置页）；超 16ms 55/743 帧`
 *   → 次数 + 窗口 / 最慢 / 超预算三枚小标签；
 * - `GET /user/repos → 200（20 个仓库）`
 *   → 方法 + 路径 + 状态码（按 2xx / 4xx / 5xx 取语义色）+ 括号里的说明。
 *
 * ## 契约
 *
 * - **解析失败一律退回 [LogBody.Plain]**：日志格式是外部约定（还有异常栈等多行正文），
 *   解析器只认自己确定能认的形状，绝不吞字、绝不猜测；
 * - 纯函数、无 Compose 依赖：`LogBodyTest` 直接跑 JVM 单测；
 * - 「慢帧」与「近 Ns 慢帧」的文案由 `FrameWatch.formatSlowFrame` / `formatSummary` 生成，
 *   正则跟着那两处走（改格式必须两边一起改）。
 */
internal sealed interface LogBody {

    /** 认不出来的正文：原样展示。 */
    data class Plain(val text: String) : LogBody

    /** 单帧慢帧明细（`FrameWatch.formatSlowFrame`）。 */
    data class SlowFrame(
        val totalMs: Double,
        val segments: List<Segment>,
        /** 这一帧发生时最近一条 UI 日志（页面名 / 动作名）。 */
        val page: String?,
        /** 系统回调来不及消费、被丢掉的帧数。 */
        val dropped: Int?,
    ) : LogBody

    /** 每分钟小结（`FrameWatch.formatSummary`）。 */
    data class Summary(
        val windowSec: Long,
        val count: Int,
        val worstMs: Double,
        val worstPage: String?,
        val overBudget: Int,
        val frames: Int,
    ) : LogBody

    /** 网络请求行（`GitHubAPI` / 缓存层打的 `METHOD path → status（说明）`）。 */
    data class Http(
        val method: String,
        val path: String,
        val status: Int,
        val detail: String?,
    ) : LogBody

    /**
     * 带上下文的探测行：`METHOD path (login@host tok=… @时刻) → 正常｜原始 {JSON}`。
     *
     * 账号复核（`AccountChecks`）就是这么写的 —— 状态是**中文结论**而不是 HTTP 码，
     * 后面还跟一段原始 JSON。把它当普通正文，一屏里全是一样的三行长文；结构化之后
     * 至少方法 / 路径 / 结论能扫，JSON 只留一行。
     */
    data class Request(
        val method: String,
        val path: String,
        /** 括号里的探测上下文（账号 / 令牌指纹 / 探测时刻）。 */
        val context: String?,
        /** 中文结论（正常 / 令牌已失效 / 无法连接 …）。 */
        val status: String,
        val detail: String?,
    ) : LogBody

    /**
     * `前缀 路径 → 200（说明）` 的校验/拉取行（`SigningVerify` 等）。
     *
     * 前缀是中文动作（「拉取校验文件」），所以不能按 HTTP 动词解析；路径与状态码才是要突出
     * 的关键数据 —— 列表里把它们渲染成「方块标签」。
     */
    data class Resource(
        val prefix: String,
        val path: String,
        val status: Int,
        val detail: String?,
    ) : LogBody

    /** 慢帧的一个耗时分段；[dominant] = 最长的那一段（原始日志里带 `*`）。 */
    data class Segment(val label: String, val ms: Double, val dominant: Boolean)
}

// 分段条里 labels 的顺序由 `FrameWatch` 决定；这里只按 ` / ` 拆，不假设有哪几段。
private val SLOW_FRAME = Regex("""^慢帧 ([0-9]+(?:\.[0-9]+)?)ms（(.+)）(.*)$""")
private val SEGMENT = Regex("""^(.+?) ([0-9]+(?:\.[0-9]+)?)(\*)?$""")
private val SLOW_PAGE = Regex("""页面「(.*?)」""")
private val SLOW_DROPPED = Regex("""漏采 (\d+)""")
private val SUMMARY = Regex(
    """^近 (\d+)s 慢帧 (\d+) 次（最慢 ([0-9]+(?:\.[0-9]+)?)ms(?:，(.+?))?）；超 16ms (\d+)/(\d+) 帧$""",
)
// 方法名限定 3~7 个大写字母，避免把普通正文里带 `→` 的行误判成请求
private val HTTP = Regex("""^([A-Z]{3,7}) (\S+) → (\d{3})(?:（(.+)）)?$""")
// 账号复核：`GET /user (SunsetRNE@github.com tok=… @时刻) → 正常｜原始 {…}`
private val REQUEST = Regex("""^([A-Z]{3,7}) (\S+) \((.+?)\) → (.+?)(?:｜(.+))?$""")
// 校验/拉取：`拉取校验文件 verify/signature.txt → 200（说明）`；前缀必须非空，状态必须是三位数
private val RESOURCE = Regex("""^(.+?) (\S+) → (\d{3})(?:（(.+)）)?$""")

internal fun parseLogBody(message: String): LogBody {
    if (message.startsWith("慢帧 ")) parseSlowFrame(message)?.let { return it }
    parseSummary(message)?.let { return it }
    parseHttp(message)?.let { return it }
    parseRequest(message)?.let { return it }
    parseResource(message)?.let { return it }
    return LogBody.Plain(message)
}

private fun parseSlowFrame(message: String): LogBody.SlowFrame? {
    val match = SLOW_FRAME.matchEntire(message) ?: return null
    val total = match.groupValues[1].toDoubleOrNull() ?: return null
    val segments = match.groupValues[2].split(" / ").mapNotNull { part ->
        val seg = SEGMENT.matchEntire(part.trim()) ?: return@mapNotNull null
        val ms = seg.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
        LogBody.Segment(seg.groupValues[1], ms, seg.groupValues[3] == "*")
    }
    // 一段都解析不出来说明不是 `formatSlowFrame` 的形状：整行退回原文，别只剩一个「慢帧」
    if (segments.isEmpty()) return null
    val rest = match.groupValues[3]
    return LogBody.SlowFrame(
        totalMs = total,
        segments = segments,
        page = SLOW_PAGE.find(rest)?.groupValues?.get(1),
        dropped = SLOW_DROPPED.find(rest)?.groupValues?.get(1)?.toIntOrNull(),
    )
}

private fun parseSummary(message: String): LogBody.Summary? {
    val match = SUMMARY.matchEntire(message) ?: return null
    return LogBody.Summary(
        windowSec = match.groupValues[1].toLongOrNull() ?: return null,
        count = match.groupValues[2].toIntOrNull() ?: return null,
        worstMs = match.groupValues[3].toDoubleOrNull() ?: return null,
        worstPage = match.groupValues[4].takeIf { it.isNotBlank() },
        overBudget = match.groupValues[5].toIntOrNull() ?: return null,
        frames = match.groupValues[6].toIntOrNull() ?: return null,
    )
}

private fun parseHttp(message: String): LogBody.Http? {
    val match = HTTP.matchEntire(message) ?: return null
    return LogBody.Http(
        method = match.groupValues[1],
        path = match.groupValues[2],
        status = match.groupValues[3].toIntOrNull() ?: return null,
        detail = match.groupValues[4].takeIf { it.isNotBlank() },
    )
}

private fun parseRequest(message: String): LogBody.Request? {
    val match = REQUEST.matchEntire(message) ?: return null
    return LogBody.Request(
        method = match.groupValues[1],
        path = match.groupValues[2],
        context = match.groupValues[3].takeIf { it.isNotBlank() },
        status = match.groupValues[4].trim(),
        detail = match.groupValues[5].takeIf { it.isNotBlank() },
    )
}

private fun parseResource(message: String): LogBody.Resource? {
    val match = RESOURCE.matchEntire(message) ?: return null
    val prefix = match.groupValues[1]
    // 纯英文前缀交给 HTTP 那条；这里只接中文动作开头的行，避免把普通正文误判
    if (prefix.none { it.code > 0x2E80 }) return null
    return LogBody.Resource(
        prefix = prefix,
        path = match.groupValues[2],
        status = match.groupValues[3].toIntOrNull() ?: return null,
        detail = match.groupValues[4].takeIf { it.isNotBlank() },
    )
}
