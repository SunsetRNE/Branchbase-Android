package com.branchbase.ui.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.messages.model.SecurityDetail
import com.branchbase.messages.model.extractPathFromUrl
import com.branchbase.core.AccountStore
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.Primer
import org.json.JSONObject

/**
 * 安全警报落地页。
 *
 * 通知 `RepositoryVulnerabilityAlert` / `RepositoryAdvisory` 类型点击后直达本页；
 * 通过 subject.url 提取 path，拉取 Dependabot alerts / security-advisories 详情，
 * 展示严重级别 / 受影响范围 / 发现时间 / CVE / 描述。
 * 拉取失败或无权限时优雅回退到「横幅 + 仓库归属」骨架。
 *
 * M4 起**取数段搬进 `:messages` 的 `security/`**（壳薄封装 [SecurityAlerts]）：401 按账号单飞续期后重试一次、
 * 每轮一行 `消息守护` 日志都在模块里；本页只留 `detail` / `loading` 两个状态与失败时的骨架回退。
 */
@Composable
fun SecurityAlertScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    title: String,
    subjectUrl: String,
    onBack: () -> Unit,
    onOpenRepo: () -> Unit,
) {
    var detail by remember { mutableStateOf<SecurityDetail?>(null) }
    var loading by remember { mutableStateOf(true) }

    val context = LocalContext.current
    // subject.url → 告警接口路径（如 `/repos/o/r/dependabot/alerts/1`）；null = 无法从 URL 提取
    val path = remember(subjectUrl) { extractPathFromUrl(subjectUrl) }
    // 键选 profileKey 而非 notificationKey：同一告警路径的结果受**令牌权限**影响
    // （私有仓库的 Dependabot / code scanning 告警对无权限账号会返回骨架或 404），
    //   而 notificationKey 只按 path 建键，会让两个账号在同设备上互相污染缓存。
    //   profileKey 带 login，把结果绑定到当前账号；TTL 仍用 TYPE_NOTIFICATION（2 分钟）。
    val login = remember(sessionJson) {
        runCatching { JSONObject(sessionJson).getJSONObject("user").optNonNullString("login") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: AccountStore.currentLogin(context)
    }
    val cacheKey = remember(login, path) {
        path?.let { PageCache.profileKey(login, "security:$it") }
    }

    LaunchedEffect(owner, repo, subjectUrl, cacheKey) {
        loading = true
        detail = null
        if (path == null || cacheKey == null) {
            loading = false
            return@LaunchedEffect
        }
        // 本页没有下拉刷新 / 重试入口（未新增 UI），所以没有 force：直出 + 回源即可。

        // ① 先直出缓存（含过期）：从通知列表点同一条告警不再空转
        // 注意 parseSecurityDetail 恒非空（失败时返回空 SecurityDetail），所以用「本次是否直出成功」的标志位判定
        val cached = SecurityAlerts.cached(context, cacheKey)
        val shown = cached != null
        if (cached != null) {
            detail = cached
            loading = false
        }

        // ② 回源并写回（未过期时零请求；失败返回 null 且不覆盖旧缓存）
        val fresh = SecurityAlerts.refresh(context, path, cacheKey)
        if (fresh != null) {
            detail = fresh
        } else if (!shown) {
            // 无缓存可直出时才保留原有的「回退骨架」语义（detail 保持 null）
            detail = null
        }
        loading = false
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        // 顶部返回栏：统一顶栏（返回小卡 + 标题小卡），浮在内容之上、背后不画底色
        PageHeaderScaffold(
            title = stringResource(R.string.nav_security_alerts),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
        ) { pv ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv).padding(horizontal = 16.dp),
            ) {
                // 红色横幅（浅色取值 = `Primer.Red100`，深色下自动压暗）
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Primer.Red100).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(BranchbaseIcons.Filled.Warning, null, tint = Primer.Red500, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.state_security_risk), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Primer.DangerText)
                    }
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                    detail?.summary?.let {
                        Text(it, fontSize = 12.5.sp, color = Primer.TextSecondary, lineHeight = 18.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))

                when {
                    loading -> {
                        Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Primer.Blue500, strokeWidth = 2.dp)
                        }
                    }
                    detail != null -> {
                        val d = detail!!
                        InfoRow(stringResource(R.string.label_repository), "$owner/$repo")
                        InfoRow(stringResource(R.string.label_type), stringResource(R.string.nav_security_alerts))
                        d.severity?.let { InfoRow(stringResource(R.string.label_severity), it, valueColor = severityColor(it)) }
                        d.dependency?.let { InfoRow(stringResource(R.string.label_affected_scope), it) }
                        d.publishedAt?.let { InfoRow(stringResource(R.string.label_detected_at), it.take(10)) }
                        d.cveId?.let { InfoRow("CVE", it) }
                        d.description?.let { desc ->
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.label_description_plain), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(desc, fontSize = 13.sp, color = Primer.TextSecondary, lineHeight = 20.sp)
                        }
                    }
                    else -> {
                        // 拉取失败 / 无权限：回退骨架
                        InfoRow(stringResource(R.string.label_repository), "$owner/$repo")
                        InfoRow(stringResource(R.string.label_type), stringResource(R.string.nav_security_alerts))
                    }
                }

                Spacer(Modifier.height(24.dp))
                // 查看仓库按钮
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Primer.Blue500).clickable { onOpenRepo() }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.action_view_repository), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color = Primer.TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, fontSize = 13.sp, color = Primer.TextTertiary, modifier = Modifier.width(84.dp))
        Text(value, fontSize = 13.sp, color = valueColor, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

/** 严重级别 → 颜色（critical/high 红 · medium 橙 · 其余灰） */
@Composable
private fun severityColor(s: String): Color = when (s.lowercase()) {
    "critical", "high" -> Primer.Red500
    "medium", "moderate" -> Primer.Orange500
    else -> Primer.Gray600
}