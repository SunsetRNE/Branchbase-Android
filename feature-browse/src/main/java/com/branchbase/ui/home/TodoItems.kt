package com.branchbase.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.core.optNonNullString
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.repository.relativeTimeText
import com.branchbase.ui.search.ownerRepoOf
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.icons.BranchbaseIcons
import org.json.JSONObject

/** 待处理条目的三路来源：通知 / 待我审查的 PR / 分配给我的议题。 */
enum class TodoKind { NOTIFICATION, REVIEW, ASSIGNED }

/**
 * 一条待处理（首页「待处理」展开体里的一行）。
 *
 * 三路合并后按 [updatedAtMs] 倒序取前几条（见 [todoVisibleItems]）；[why] 是**原因码**
 * （通知的 reason，或固定的 `review_requested` / `assign`），文案由调用方映射 —— 模块不碰调用方的资源。
 * [repo] 是 `owner/repo`，解析不出来时为空串；[number] 是 PR / issue 号，通知没有（0）。
 */
data class TodoItem(
    val kind: TodoKind,
    val title: String,
    val why: String,
    val repo: String,
    val number: Long = 0L,
    /** 原始 ISO-8601 时间（展示用，相对时间由模块自己算）。 */
    val updatedAt: String = "",
    /** 排序用的毫秒值；解析不出来为 0（排在最后）。 */
    val updatedAtMs: Long = 0L,
)

/**
 * 搜索接口返回的 `items` → 条目：只取前 [limit] 条，解析失败返回空表。
 *
 * 计数那一路仍读 `total_count`（可能远大于这里解析出来的条数），所以「还剩多少条没显示」
 * 由 [todoHiddenCounts] 按计数减已显示算，不按这里的条数算。
 */
fun parseTodoItems(json: String, kind: TodoKind, limit: Int = 5): List<TodoItem> = runCatching {
    val items = JSONObject(json).optJSONArray("items") ?: return@runCatching emptyList()
    (0 until minOf(items.length(), limit)).mapNotNull { i ->
        val o = items.optJSONObject(i) ?: return@mapNotNull null
        val title = o.optNonNullString("title")
        if (title.isBlank()) return@mapNotNull null
        val pair = ownerRepoOf(o.optNonNullString("repository_url"))
        val iso = o.optNonNullString("updated_at")
        TodoItem(
            kind = kind,
            title = title,
            why = if (kind == TodoKind.REVIEW) "review_requested" else "assign",
            repo = pair?.let { "${it.first}/${it.second}" }.orEmpty(),
            number = o.optLong("number"),
            updatedAt = iso,
            updatedAtMs = isoToMs(iso),
        )
    }
}.getOrDefault(emptyList())

/** 三路合并、按时间倒序，取前 [limit] 条；没取到的路按空表算。 */
fun todoVisibleItems(
    unread: List<TodoItem>?,
    reviews: List<TodoItem>?,
    assigned: List<TodoItem>?,
    limit: Int = 3,
): List<TodoItem> = (unread.orEmpty() + reviews.orEmpty() + assigned.orEmpty())
    .sortedByDescending { it.updatedAtMs }
    .take(limit)

/**
 * 收起的那几路各还剩多少条没显示（按路；计数为 `null` 的路不计入）。
 *
 * 用**计数**减已显示，而不是数条目：搜索接口只解析了前几条，`total_count` 才是这一路的总量。
 */
fun todoHiddenCounts(
    unreadCount: Int?,
    reviewsCount: Int?,
    assignedCount: Int?,
    visible: List<TodoItem>,
): List<Pair<TodoKind, Int>> {
    val shown = visible.groupingBy { it.kind }.eachCount()
    return listOf(
        TodoKind.NOTIFICATION to unreadCount,
        TodoKind.REVIEW to reviewsCount,
        TodoKind.ASSIGNED to assignedCount,
    ).mapNotNull { (kind, count) ->
        val hidden = (count ?: 0) - (shown[kind] ?: 0)
        if (hidden > 0) kind to hidden else null
    }
}

/** ISO-8601 UTC → 毫秒；解析失败为 0。格式与模块里相对时间那份一致。 */
private fun isoToMs(iso: String): Long = runCatching {
    java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        .parse(iso)?.time ?: 0L
}.getOrDefault(0L)

/**
 * 待处理条目行：22dp 图标牌 + 标题（14sp / 19sp，最多两行）+ 预览行（为什么找你 · 仓库 · 时间）。
 *
 * [whyText] 由调用方按 [TodoItem.why] 的原因码映射（模块不碰调用方的资源）；仓库与相对时间由模块自己算。
 * 三路的图标与语义色在这里定：通知蓝 / 待审绿 / 指派橙 —— 调用处不传色值。
 */
@Composable
fun TodoItemRow(
    item: TodoItem,
    whyText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(
            icon = when (item.kind) {
                TodoKind.NOTIFICATION -> BranchbaseIcons.Filled.Notifications
                TodoKind.REVIEW -> BranchbaseIcons.Filled.RateReview
                TodoKind.ASSIGNED -> BranchbaseIcons.Filled.Checklist
            },
            role = when (item.kind) {
                TodoKind.NOTIFICATION -> TintRole.ACCENT
                TodoKind.REVIEW -> TintRole.SUCCESS
                TodoKind.ASSIGNED -> TintRole.WARNING
            },
            modifier = Modifier.padding(top = 1.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(whyText, fontSize = 12.sp, lineHeight = 16.sp, color = Primer.TextTertiary, maxLines = 1)
                if (item.repo.isNotBlank()) {
                    Text(
                        item.repo,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Primer.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (item.updatedAt.isNotBlank()) {
                    Text(
                        relativeTimeText(item.updatedAt),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Primer.TextTertiary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
