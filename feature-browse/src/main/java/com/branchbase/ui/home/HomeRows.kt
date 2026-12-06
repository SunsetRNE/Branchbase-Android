package com.branchbase.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseText
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.repository.formatCount
import com.branchbase.ui.repository.relativeTimeText
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole

/**
 * 首页的**模型 + 解析 + 两枚只读小件**（versionCode 460 / B6d）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：仓库摘要模型 `RepoSummary` 与活动模型 `Activity`、
 * 两个解析函数（`parseRepoList` / `parseActivities`，只依赖 `org.json` 与模块已有的真源）、
 * 仓库徽标 `RepoBadges`（+ 私有的 `RepoBadge`）、活动项 `ActivityItem`，以及首页与管理页共用的
 * 语言色映射 `langColor`。
 *
 * 留在壳里的是**取数与页面骨架**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：会话解析、
 * 缓存直出与回源、三路计数、预取、日志、置顶选择与折叠记忆的读写、搜索栏 / 问候 / 待处理 /
 * 进行中 / 区块标题 / 仓库卡 / 空态这些组合函数。壳经「数据 + 回调」把行卡接回去。
 *
 * ## 文案
 *
 * 全部走 `browseText`：6 句活动文案与「私有」徽标读模块自己的资源；「复刻」徽标是共享键
 * （壳里的仓库卡与个人页还在用同一句），由壳映射。活动那句话是**整句资源 + 两个参数**，
 * 语序由资源决定，模块不拼字符串。
 *
 * ## 为什么 `Activity` / `ActivityItem` 必须跟着 `parseActivities` 一起搬
 *
 * 解析函数在非组合里造「资源 + 参数」的文案模型，而模块造不出带壳资源 ID 的那种模型 ——
 * 改成 [BrowseText] 之后 `Activity.text` 的类型就变了，留在壳里的渲染函数读不了它
 * （壳只能转共享键，独占键由模块自己解析）。所以渲染这一行的那枚小件一起搬进来。
 */
@Composable
fun RepoBadges(repo: RepoSummary) {
    if (!repo.isPrivate && !repo.isFork) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (repo.isPrivate) RepoBadge(browseText(BrowseOwnedKey.LABEL_REPO_PRIVATE))
            // 复刻沿用仓库页动作按钮的文案（同一条资源，两种语言下都念得通）
            if (repo.isFork) RepoBadge(browseText(BrowseTextKey.ACTION_FORK))
        }
    }
}

@Composable
private fun RepoBadge(text: String) {
    val shape = RoundedCornerShape(4.dp)
    Text(
        text = text,
        fontSize = 10.sp,
        color = Primer.TextSecondary,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, Primer.Border, shape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/**
 * 活动项。
 *
 * 容器与首页仓库卡同一套（[cardSurface]）；图标从「白圆 + 黑图标」换成 28dp 图标牌 ——
 * 活动列表是**混类型**的，颜色在这里比在区块标题上更有用：一眼能分出星标 / 复刻 / 议题 / 推送。
 */
@Composable
fun ActivityItem(act: Activity) {
    Row(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            .fillMaxWidth()
            .cardSurface()
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(act.icon, act.tint, size = 28.dp, corner = 8.dp, iconSize = 16.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(browseText(act.text), fontSize = 13.sp, color = Primer.TextSecondary)
            Spacer(Modifier.height(3.dp))
            Text(relativeTimeText(act.createdAt), fontSize = 11.sp, color = Primer.TextTertiary)
        }
    }
}

/** 仓库摘要（来自 `/user/repos` 或 `/user/starred`；首页与管理页共用） */
data class RepoSummary(
    val fullName: String,
    val desc: String,
    val language: String?,
    val stars: String,
    val forks: String? = null,
    /** 私有仓库（`private`）：同一列里混着组织仓库与别人的仓库，用户需要一眼看出「这条谁能打开」。 */
    val isPrivate: Boolean = false,
    /** 复刻（`fork`）：复刻的「最近推送」常来自上游，和自有仓库是两回事。 */
    val isFork: Boolean = false,
)

/** 活动（来自 received_events） */
data class Activity(
    val icon: ImageVector,
    /** 图标牌的语义色：由事件类型决定，渲染处不传色值。 */
    val tint: TintRole,
    /** 模型只带「文案键 + 参数」，渲染时才按当前语言解析（见 [BrowseText]）。 */
    val text: BrowseText,
    /** 事件的 ISO 时间。相对时间在**渲染时**算，否则语言切换后旧文案会停在内存里。 */
    val createdAt: String,
)

/** 解析 `/user/repos` 或 `/user/starred` 返回的 JSON 数组（首页与管理页共用） */
fun parseRepoList(json: String): List<RepoSummary> {
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            RepoSummary(
                fullName = obj.optNonNullString("full_name"),
                // description / language 在 GitHub 上大量为 JSON null：
                // 走 optNonNullString（唯一口径）才不会被印成字面量「null」。
                desc = obj.optNonNullString("description"),
                language = obj.optNonNullString("language").takeIf { it.isNotBlank() },
                stars = obj.optLong("stargazers_count").let { formatCount(it) },
                forks = obj.optLong("forks_count").let { formatCount(it) },
                // 这两个字段两份响应（/user/repos 与 /user/starred）都有；缺字段时是 false，
                // 与「没读到」在界面上没法区分 —— 但徽标只是提示，不参与任何判断，代价可接受
                isPrivate = obj.optBoolean("private", false),
                isFork = obj.optBoolean("fork", false),
            )
        }
    }.getOrDefault(emptyList())
}

/** 解析 received_events 返回的 JSON 数组 */
fun parseActivities(json: String): List<Activity> {
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.getJSONObject(i)
            val type = obj.optNonNullString("type")
            val actor = obj.optJSONObject("actor")?.optNonNullString("login") ?: return@mapNotNull null
            val repoName = obj.optJSONObject("repo")?.optNonNullString("name") ?: ""
            val createdAt = obj.optNonNullString("created_at")
            // 整句资源：原来拼 "$actor $verb $repoName"，只有中文语序拼得对
            val (icon, tint, text) = when (type) {
                // 色按「动作的性质」分，与 More 菜单同一套语义：星=警告橙、复刻/PR=紫、
                // 议题=危险红、推送=主蓝、新建=成功绿。
                "WatchEvent" -> Triple(BranchbaseIcons.Filled.Star, TintRole.WARNING, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_STARRED, listOf(actor, repoName)))
                "ForkEvent" -> Triple(BranchbaseIcons.Filled.CallSplit, TintRole.DONE, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_FORKED, listOf(actor, repoName)))
                "IssuesEvent" -> Triple(BranchbaseIcons.Filled.ErrorOutline, TintRole.DANGER, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_ISSUE, listOf(actor, repoName)))
                "PullRequestEvent" -> Triple(BranchbaseIcons.Filled.CallSplit, TintRole.DONE, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_PR, listOf(actor, repoName)))
                "PushEvent" -> Triple(BranchbaseIcons.Filled.Code, TintRole.ACCENT, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_PUSH, listOf(actor, repoName)))
                "CreateEvent" -> Triple(BranchbaseIcons.Filled.Add, TintRole.SUCCESS, BrowseText(BrowseOwnedKey.HOME_ACTIVITY_CREATED, listOf(actor, repoName)))
                else -> return@mapNotNull null
            }
            Activity(
                icon = icon,
                tint = tint,
                text = text,
                createdAt = createdAt,
            )
        }
    }.getOrDefault(emptyList())
}

/** GitHub 语言色映射（首页与管理页共用） */
fun langColor(lang: String?): Color = when (lang) {
    "Kotlin" -> Color(0xFFA97BFF)
    "Rust" -> Color(0xFFDEA584)
    "Java" -> Color(0xFFB07219)
    "Python" -> Color(0xFF3572A5)
    "JavaScript" -> Color(0xFFF1E05A)
    "TypeScript" -> Color(0xFF3178C6)
    "Go" -> Color(0xFF00ADD8)
    "Swift" -> Color(0xFFF05138)
    "C++" -> Color(0xFFF34B7D)
    "C" -> Color(0xFF555555)
    "Dart" -> Color(0xFF00B4AB)
    else -> Color(0xFF8B949E)
}
