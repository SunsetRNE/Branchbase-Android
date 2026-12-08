package com.branchbase.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.AccountStore
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.theme.Primer
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.PageResumeEffect
import org.json.JSONObject

/**
 * 主界面的「仓库」Tab：**当前登录账号的仓库列表**（`/user/repos`）。
 *
 * 列表本体（搜索浮层卡 + 语言筛选抽屉 + 仓库卡）与个人页的「仓库」Tab 是**同一份**
 * [ProfileRepositories] —— 「主 Tab 显示仓库列表」开着时列表住在这里、个人页那枚 Tab 不出现；
 * 关掉时这一格不渲染，列表回到个人页。同一能力只在一处（`docs/specs/modules-design.md` §0.1）。
 *
 * 取数口径与个人页一致（同一份缓存键 `profile:<login>:repos`、先直出再回源、回源走
 * [PageCache.refreshDetached] 暖缓存），所以两边切换不会多打一次请求；这里只是把
 * 「谁在拿这份数据」从个人页换成主界面。
 */
@Composable
fun MyReposTab(
    sessionJson: String,
    onOpenRepo: (String) -> Unit,
) {
    val context = LocalContext.current
    // sessionJson 只解析一次（与个人页同一条理由：它每重组一次就整份解析一遍）
    val session = remember(sessionJson) { runCatching { JSONObject(sessionJson) }.getOrNull() }
    val token = remember(session) {
        runCatching { session?.getJSONObject("token")?.optNonNullString("access_token") }.getOrNull() ?: ""
    }
    val host = remember(session) { session?.optNonNullString("host", "github.com") ?: "github.com" }
    // login 兜底顺序与个人页一致：session.user.login → 当前账号（多账号表）→ 空
    val accountLogin = remember { AccountStore.currentLogin(context) }
    val login = session?.optJSONObject("user")?.optNonNullString("login")?.takeIf { it.isNotBlank() }
        ?: accountLogin.takeIf { it.isNotBlank() }
        ?: ""
    val cacheManager = remember(context) {
        SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
    }
    var repos by remember { mutableStateOf<List<RepoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    suspend fun loadRepos() {
        val key = if (login.isBlank()) null else PageCache.profileKey(login, "repos")

        // ① 先直出缓存（含过期数据）
        if (key != null) {
            PageCache.cachedFirst(cacheManager, key, PageCache.TYPE_PROFILE)?.let { cached ->
                parseRepos(cached, me = login).takeIf { it.isNotEmpty() }?.let {
                    repos = it
                    loading = false
                }
            }
        }

        // ② 回源并写回（离开页面也照样落缓存，见 refreshDetached 的注释）
        val json = if (key != null) {
            PageCache.refreshDetached(cacheManager, key, PageCache.TYPE_PROFILE) {
                RustBridge.getMyRepos(host, token)
            }
        } else {
            RustBridge.getMyRepos(host, token)?.takeIf { !it.startsWith("ERROR:") }
        }
        json?.let { repos = parseRepos(it, me = login) }
        Logger.net("GET /user/repos → ${if (json == null) "失败/空" else "200（${repos.size} 个仓库）"}", "GitHubAPI")
    }

    // Tab 保活 ⇒ effect 只跑一次；切回这一格时重新校验（cachedFirst → refresh，TTL 内不联网）。
    PageResumeEffect(host, token, login) {
        loadRepos()
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // 覆盖式切换要求每一层都不透明（下面那页会从上层卡片之间的空隙里透出来）
            .background(Primer.BackgroundPrimary),
    ) {
        // 大标题与首页同一套（28sp Bold），主界面的三格读起来才是同一种页面
        Text(
            stringResource(R.string.profile_tab_repositories),
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
            color = Primer.TextPrimary,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp),
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            ProfileRepositories(repos, loading, onOpenRepo)
        }
    }
}
