package com.branchbase.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.core.optNonNullString
import com.branchbase.ui.repository.formatCount
import com.branchbase.theme.Primer

/**
 * 首页的**模型 + 解析 + 两枚只读小件**（versionCode 460 / B6d）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：仓库摘要模型 `RepoSummary`、解析函数 `parseRepoList`
 * （只依赖 `org.json` 与模块已有的真源）、仓库徽标 `RepoBadges`（+ 私有的 `RepoBadge`），
 * 以及首页与管理页共用的语言色映射 `langColor`。
 *
 * 留在壳里的是**取数与页面骨架**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：会话解析、
 * 缓存直出与回源、三路取数、预取、日志、置顶选择与折叠记忆的读写、标题 / 搜索 / 待处理 /
 * 进行中 / 目的地行 / 仓库清单 / 空态这些组合函数。壳经「数据 + 回调」把行卡接回去。
 *
 * ## 文案
 *
 * 全部走 `browseText`：「私有」徽标读模块自己的资源；「复刻」徽标是共享键
 * （壳里的仓库卡与个人页还在用同一句），由壳映射。
 *
 * ## 活动那一半去哪了
 *
 * 首页重设计（versionCode 477）删掉了「最近活动」段，活动模型 / 解析 / 行卡随之没有调用方 ——
 * 按「不给没有调用方的 API 留形状」一起删掉（模块 ABI 少 3 个公开声明 + 6 个独占键）。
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
