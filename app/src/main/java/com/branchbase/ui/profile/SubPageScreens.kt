package com.branchbase.ui.profile

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.core.AccountStore
import com.branchbase.core.AuthKind
import com.branchbase.core.CloneProgress
import com.branchbase.core.LocalRepos
import com.branchbase.core.RepoCredentialStore
import com.branchbase.core.RustBridge
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.core.optNonNullString
import com.branchbase.core.parseOwnerRepo
import com.branchbase.uikit.LoadState
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.cardSurface
import com.branchbase.ui.decision.AuthorIdentityScreen
import com.branchbase.ui.decision.ForkDecisionScreen
import com.branchbase.ui.decision.GitStatus
import com.branchbase.ui.decision.LocalPushPreviewScreen
import com.branchbase.ui.decision.RepoStats
import com.branchbase.ui.decision.StageCommitScreen
import com.branchbase.ui.decision.StageFile
import com.branchbase.ui.decision.UndoCommitScreen
import com.branchbase.ui.decision.UpstreamSetupScreen
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.ui.decision.parseRepoStats
import com.branchbase.ui.home.MY_REPOS_PATH
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.loadStateOf
import com.branchbase.ui.repository.openInBrowser
import com.branchbase.ui.log.FrameWatch
import kotlin.math.roundToInt
import com.branchbase.ui.log.LogLevel
import com.branchbase.ui.log.LogManager
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.notification.NotifLayout
import com.branchbase.ui.notification.NotifLayoutRuntime
import com.branchbase.ui.notification.SystemNotificationState
import com.branchbase.ui.notification.rememberSystemNotificationState
import com.branchbase.ui.repository.CloneDialogState
import com.branchbase.ui.repository.CloneProgressDialog
import com.branchbase.ui.repository.GIT_WORKBENCH_LOG_TAG
import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.ui.repository.RepoRelation
import com.branchbase.ui.repository.labelRes
import com.branchbase.ui.repository.clonePhaseText
import com.branchbase.ui.repository.gitAuthorEmail
import com.branchbase.ui.repository.gitAuthorName
import com.branchbase.ui.repository.rememberMergeFlowState
import com.branchbase.ui.repository.runMerge
import com.branchbase.uikit.resolve
import com.branchbase.ui.settings.DangerRow
import com.branchbase.ui.settings.DisabledNavRow
import com.branchbase.ui.settings.LocalSettingsDensity
import com.branchbase.ui.settings.NavRow
import com.branchbase.ui.settings.SettingsDensity
import com.branchbase.ui.settings.SettingsProse
import com.branchbase.ui.settings.SettingsSection
import com.branchbase.ui.settings.StatusChip
import com.branchbase.ui.settings.StatusTone
import com.branchbase.ui.settings.SwitchRow
import com.branchbase.ui.settings.currentAppLanguageTag
import com.branchbase.ui.settings.frameWatchEnabled
import com.branchbase.ui.settings.languageRowValue
import com.branchbase.ui.settings.setFrameWatchEnabled
import com.branchbase.ui.settings.supportedAppLanguages
import com.branchbase.ui.task.TaskKind
import com.branchbase.ui.task.TaskStore
import com.branchbase.ui.theme.AppIcon
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.theme.LanguageColors
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.SkeletonRows
import com.branchbase.uikit.theme.ThemeMode
import com.branchbase.uikit.theme.ThemeRuntime
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.iconTap
import com.branchbase.ui.theme.labelRes
import com.branchbase.uikit.theme.selectionColor
import com.branchbase.uikit.theme.skeletonRowsFor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * More 菜单子页面（星标 / 软件包 / 项目 / 设置）。
 *
 * 由气泡弹窗选项直接跳转进入，不留存导航栏层级；返回回到「个人主页」。
 * 三个数据页（星标/软件包/项目）统一接入「缓存 + 快速预加载渲染 + 数据过期 + 强制刷新」机制，
 * 避免重复请求服务器导致限流/拉黑。
 */
enum class SubPage(val label: String) {
    Stars("星标"),
    Projects("项目"),
    EditProfile("编辑资料"),
    // 个人页概览的三张统计卡里，「关注者 / 正在关注」各开一页（仓库卡只切 Tab，不占子页）。
    // label 只进日志（界面文案走 R.string），所以这里是固定中文。
    Followers("关注者"),
    Following("正在关注"),
    Settings("设置"),
    LocalRepo("本地仓库"),
    About("关于"),
    Log("日志"),
    NotificationSettings("通知设置"),
    Translate("沉浸式翻译"),
    Tasks("任务"),
    Accounts("账号"),
    CommitMode("提交模式"),
    GitProxy("Git 代理"),
    RepoCredentials("仓库凭据"),
    Language("语言"),
    Theme("主题"),
    Monitor("应用监控"),
    DefaultBehavior("默认行为"),
    // 侧边工作栏（481）：停靠边的非手势出口（TalkBack 下握柄拖不动）。
    SideRail("侧边工作栏"),
}

// ───────────────────────── 缓存机制（内存缓存 + TTL 过期） ─────────────────────────

/** 内存级数据缓存：key -> (原始 JSON, 写入时间戳) */
internal object ProfileCache {
    /** 页面级 JSON 的内存缓存上限（419）。键按「用户 + 数据种类」增长，不设上限会随账号切换累积。 */
    private const val MAX_ENTRIES = 32

    private class Entry(val data: String, val time: Long)
    private val map = java.util.LinkedHashMap<String, Entry>(16, 0.75f, true)

    /** 命中未过期的缓存返回原始 JSON，否则返回 null */
    @Synchronized
    fun get(key: String, ttlMs: Long): String? {
        val e = map[key] ?: return null
        if (System.currentTimeMillis() - e.time > ttlMs) {
            map.remove(key)
            return null
        }
        return e.data
    }

    @Synchronized
    fun put(key: String, data: String) {
        map[key] = Entry(data, System.currentTimeMillis())
        if (map.size <= MAX_ENTRIES) return
        val it = map.entries.iterator()
        while (map.size > MAX_ENTRIES && it.hasNext()) {
            it.next()
            it.remove()
        }
    }
}

/** 各数据类型过期时长（毫秒），避免频繁请求 */
internal object ProfileTtl {
    const val STARS = 15L * 60 * 1000      // 15 分钟
    const val PACKAGES = 15L * 60 * 1000   // 15 分钟
    const val PROJECTS = 15L * 60 * 1000   // 15 分钟
}

// ───────────────────────── 数据模型 & 解析 ─────────────────────────

internal data class PackageItem(
    val name: String,
    val packageType: String,
    val visibility: String? = null,
    val versionCount: Long = 0,
)

internal data class ProjectItem(
    val name: String,
    val description: String? = null,
)

internal fun parsePackages(json: String): List<PackageItem> {
    return runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val it = arr.getJSONObject(i)
            PackageItem(
                name = it.optNonNullString("name"),
                packageType = it.optNonNullString("package_type"),
                visibility = it.optNonNullString("visibility").takeIf { v -> v.isNotBlank() },
                versionCount = it.optLong("version_count"),
            )
        }
    }.getOrDefault(emptyList())
}

internal fun parseProjects(json: String): List<ProjectItem> {
    return runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val it = arr.getJSONObject(i)
            ProjectItem(
                name = it.optNonNullString("name"),
                description = it.optNonNullString("body").takeIf { d -> d.isNotBlank() },
            )
        }
    }.getOrDefault(emptyList())
}

// ───────────────────────── 公共组件 ─────────────────────────

/** 子页面顶部返回导航（返回箭头 + 标题 + 可选右侧操作） */
@Composable
internal fun SubPageHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Primer.IconPrimary, modifier = Modifier.size(24.dp).iconTap { onBack() })
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

/** 强制刷新按钮（Material Refresh 图标，无 emoji） */
@Composable
private fun RefreshButton(onRefresh: () -> Unit) {
    Icon(
        BranchbaseIcons.Filled.Refresh,
        contentDescription = stringResource(R.string.action_refresh),
        tint = Primer.Blue500,
        modifier = Modifier.size(20.dp).iconTap { onRefresh() },
    )
}

// ───────────────────────── 星标页 ─────────────────────────

@Composable
fun StarsScreen(sessionJson: String, onBack: () -> Unit, onOpenRepo: (String) -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入星标页", "Compose") }
    val context = LocalContext.current
    val token = runCatching { JSONObject(sessionJson).getJSONObject("token").optNonNullString("access_token") }.getOrNull() ?: ""
    val host = runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com")
    // 关系判定要当前账号：星标里既有自己的仓库也有别人的，用于区分「我的 / 协作 / 他人」
    val me = remember(sessionJson, context) {
        runCatching { JSONObject(sessionJson).getJSONObject("user").optNonNullString("login") }
            .getOrNull()?.takeIf { it.isNotBlank() }
            ?: com.branchbase.core.AccountStore.currentLogin(context)
    }
    var repos by remember { mutableStateOf<List<RepoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        val cacheKey = "stars"
        // 快速预加载渲染：首次进入先读缓存
        if (refreshKey == 0) {
            val cached = ProfileCache.get(cacheKey, ProfileTtl.STARS)
            if (cached != null) {
                repos = parseRepos(cached, me = me)
                loading = false
                return@LaunchedEffect
            }
        }
        loading = true
        val json = withContext(Dispatchers.IO) { RustBridge.getStarredRepos(host, token) }
        Logger.net("GET /user/starred → ${if (json != null && !json.startsWith("ERROR:")) "200" else "失败"}", "GitHubAPI")
        if (json != null && !json.startsWith("ERROR:")) {
            repos = parseRepos(json, me = me)
            ProfileCache.put(cacheKey, json)
        } else {
            repos = emptyList()
        }
        loading = false
        // 预加载首屏几个仓库的详情（点进去直接命中缓存；计费网络自动跳过）
        com.branchbase.cache.RepoPrefetcher.warmList(
            context = context,
            host = host,
            token = token,
            entries = repos.map {
                it.fullName.substringBefore('/') to it.fullName.substringAfter('/', "")
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.nav_starred), onBack) {
            Text("${repos.size}", fontSize = 13.sp, color = Primer.TextTertiary)
            Spacer(Modifier.width(12.dp))
            RefreshButton { refreshKey++ }
        }
        // 原先这里是一个不可点的「搜索星标」占位框，已随占位清理移除；
        // 需要搜索时走首页的搜索入口（全局搜索页支持按仓库/代码等类型检索）。
        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.state_loading), color = Primer.TextTertiary) }
        } else if (repos.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.state_no_starred), fontSize = 13.sp, color = Primer.TextTertiary) }
        } else {
            BranchbaseLazyColumn {
                items(repos) { repo -> StarredRepoCard(repo, onClick = { onOpenRepo(repo.fullName) }) }
            }
        }
    }
}

/**
 * 星标页的仓库卡：与首页「常用仓库」/ 个人页「热门仓库」同一套（`ui/CardSurface.kt`）。
 *
 * 1.4.65 重构。原版是「32dp 蓝色字母圆 + 不限行数的描述 + 右侧『已星标』胶囊」，三个问题：
 *
 * 1. 描述**不限行**，一条长描述能把卡拉到 200dp，一屏只放得下两条半（用户原话「太丑了」）；
 * 2. 「已星标」在这页是**恒真的** —— 整页都是星标仓库，每行再挂一枚胶囊纯噪声；
 * 3. 蓝色字母圆是「仓库首字母」，与别处的图标牌不是同一种语言（圆 vs 方、字母 vs 图标），
 *    而且它占掉了描述本该有的横向空间。
 *
 * 现在与另外两处仓库卡逐项对齐：名字 14sp / 描述 12sp·15sp 行高·限 2 行 / 元信息行 12sp /
 * 卡距 6dp / 内边距 h14·v8。信息一点没少：语言与星数都还在元信息行里。
 */
@Composable
private fun StarredRepoCard(repo: RepoItem, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            repo.name,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Blue500,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (repo.description != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                repo.description,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = Primer.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (repo.language != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(LanguageColors.of(repo.language)))
                    Spacer(Modifier.width(4.dp))
                    Text(repo.language, fontSize = 12.sp, color = Primer.TextSecondary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    BranchbaseIcons.Filled.Star,
                    contentDescription = null,
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text("${repo.stars}", fontSize = 12.sp, color = Primer.TextSecondary)
            }
        }
    }
}

// ───────────────────────── 项目页 ─────────────────────────

@Composable
fun ProjectsScreen(sessionJson: String, onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入项目页", "Compose") }
    val token = runCatching { JSONObject(sessionJson).getJSONObject("token").optNonNullString("access_token") }.getOrNull() ?: ""
    val host = runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com")
    val login = runCatching {
        JSONObject(sessionJson).getJSONObject("user").optNonNullString("login")
    }.getOrNull().orEmpty()
    val projectContext = LocalContext.current
    var projects by remember { mutableStateOf<List<ProjectItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        val cacheKey = "projects"
        if (refreshKey == 0) {
            val cached = ProfileCache.get(cacheKey, ProfileTtl.PROJECTS)
            if (cached != null) {
                projects = parseProjects(cached)
                loading = false
                return@LaunchedEffect
            }
        }
        loading = true
        val json = withContext(Dispatchers.IO) { RustBridge.getMyProjects(host, token) }
        Logger.net("GET /user/projects → ${if (json != null && !json.startsWith("ERROR:")) "200" else "失败"}", "GitHubAPI")
        if (json != null && !json.startsWith("ERROR:")) {
            projects = parseProjects(json)
            ProfileCache.put(cacheKey, json)
        } else {
            projects = emptyList()
        }
        loading = false
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.nav_projects), onBack) {
            RefreshButton { refreshKey++ }
            Spacer(Modifier.width(12.dp))
            // 新建项目走 GitHub 网页：Projects V2 的创建是 GraphQL mutation，
            // 需要 owner id 与字段表单；这里给的是「在浏览器里继续」，比一个点了没反应的按钮诚实。
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Primer.Green500)
                    .clickable(enabled = login.isNotBlank()) {
                        openInBrowser(projectContext, "https://$host/users/$login/projects")
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BranchbaseIcons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(stringResource(R.string.action_new), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.state_loading), color = Primer.TextTertiary) }
        } else if (projects.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.state_no_projects), fontSize = 13.sp, color = Primer.TextTertiary) }
        } else {
            BranchbaseLazyColumn {
                items(projects) { project -> ProjectCard(project) }
            }
        }
    }
}

/**
 * 项目卡（决策五，原型见 `design/projects-tint-cards/`）。
 *
 * 原来是裸文字（名字 + 描述，无容器、行距 14dp）。现在与其它仓库卡同一套：
 * `cardSurface()`（白面 + 4dp 阴影、12dp 圆角）、内边距 h12·v8（比仓库卡紧一档，只有两行文本）、
 * 左侧 22dp 图标牌 `TintRole.DONE`（与 More 菜单「项目」同色）。
 *
 * 无描述时不省行：给一行灰字「此项目暂无描述」（复用仓库卡同一条资源），
 * 否则卡片比邻居矮一截、读起来像被截断。项目卡当前不可点，所以没有 `›`。
 */
@Composable
private fun ProjectCard(project: ProjectItem) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .cardSurface()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(BranchbaseIcons.Filled.Dashboard, TintRole.DONE)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                project.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            if (project.description != null) {
                Text(
                    project.description,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = Primer.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    stringResource(R.string.state_no_repo_description),
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
    }
}

// ───────────────────────── 设置页 ─────────────────────────

/**
 * 提交模式（三选项，对齐 commit-mode-decision-tree.md）。
 *
 * ## 为什么 `label` 必须短、长描述单独放 [title]
 *
 * 原来只有 `label` 一个字段，于是「本地仓库」模式把整句描述
 * （`文件拉取到本地仓库，由本地 git 管理提交推送`）当成了状态文案：设置页那一行、
 * 决策页副标题、编辑器底栏都直接用它 —— 这些位置是**单行状态位**，
 * 长文案挤掉同排的内容（设置页把「提交模式」这个名字压到换行、被 48dp 行高裁掉）。
 *
 * 现在按用途拆开：
 * - [labelRes]：短名，用于**状态位**（设置项右侧值 / 当前模式 / 编辑页底栏）；
 * - [titleRes]：完整说明，只用于**整行卡片**（提交模式页、首次引导页、提交时选择弹窗）；
 * - [descRes]：一句话补充，与 [titleRes] 搭配在卡片里显示；
 * - [drawerBodyRes]：抽屉里的展开说明（改动去了哪 / 什么时候该用它），只在「提交模式说明」抽屉里用。
 *
 * ## 三个字段都是 `@StringRes`，不是写死的中文
 *
 * 界面名走三个 `@StringRes`，日志名单独一个 [logLabel]（日志按约定固定中文，见 i18n 规范 §7）。
 * 原先这里是 `SINGLE_FILE("单个文件", …)`。枚举不是 `@Composable`，写死中文的后果是
 * **界面切英文后只有这三行还是中文**（2026-09 真机：英文模式下设置页「提交模式」右侧
 * 仍显示「单个文件」，提交模式页三张卡片也全是中文）。解析一律留给调用方（§5.1 路径 A′）。
 */
internal enum class CommitMode(
    @StringRes val labelRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    /** 抽屉里的展开说明：改动去了哪、什么时候该用它。 */
    @StringRes val drawerBodyRes: Int,
    /** **日志**专用的中文名（与 `ProfileTab.logLabel` / `RepoPage.logLabel` 同一个约定）。 */
    val logLabel: String,
) {
    SINGLE_FILE(
        R.string.commit_mode_single_file_label,
        R.string.commit_mode_single_file_title,
        R.string.commit_mode_single_file_desc,
        R.string.commit_mode_drawer_body_single_file,
        "单个文件",
    ),
    MULTI_FILE(
        R.string.commit_mode_multi_file_label,
        R.string.commit_mode_multi_file_title,
        R.string.commit_mode_multi_file_desc,
        R.string.commit_mode_drawer_body_multi_file,
        "多文件合并",
    ),
    LOCAL_REPO(
        R.string.commit_mode_local_repo_label,
        R.string.commit_mode_local_repo_title,
        R.string.commit_mode_local_repo_desc,
        R.string.commit_mode_drawer_body_local_repo,
        "本地仓库（Git）",
    ),
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLocalRepo: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenDefaultBehavior: () -> Unit,
    onOpenCommitMode: () -> Unit,
    onOpenRepoCredentials: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenSideRail: () -> Unit,
    onLogout: () -> Unit,
) {
    LaunchedEffect(Unit) { Logger.ui("进入设置页", "Compose") }
    val context = LocalContext.current

    // 提交模式决定「本地仓库」那一行**出不出现**（决策 2026-11-27：判定式出现，不是禁用态）。
    // 进 remember：`commitMode` 是读 SharedPreferences 的，裸调会在**每次重组**都读一遍
    // （设置页首帧那一帧里整棵树要重组好几次，见 2026-09-22 的设置页首帧绘制归因）。
    // 本页不进保活（PageSwitcher 每次进入重建），所以 remember 的时效性等价于「每次进入读一次」。
    val mode = remember { commitMode(context) }
    val themeMode by ThemeRuntime.mode.collectAsState()
    val notificationPermission = rememberSystemNotificationState()
    val account = remember { AccountStore.current(context) }

    // 仓库级凭据只在**令牌登录模式**（PAT）下登记 —— 产品口径：入口的显示条件是
    // `AccountStore.current(context)?.auth == AuthKind.PAT`，OAuth 账号下**整行不出现**（不是置灰）。
    // 之所以不置灰：禁用行必须给「怎么才能开」的出路（规范 §6.3），而这里的出路是重新登录，
    // 不属于设置页能代办的事 —— 一行点不动的死行只会变成噪音。
    val patMode = account?.auth == AuthKind.PAT
    // 条数是读 prefs，进 remember：设置页组合期读盘一律不裸调（每次重组都会再读一遍）
    val repoCredentialCount = remember { if (patMode) RepoCredentialStore.all(context).size else 0 }

    var confirmLogout by remember { mutableStateOf(false) }
    // 慢帧日志开关：只在这里读一次盘（默认值来自编译通道），之后由用户点击驱动
    var frameWatch by remember { mutableStateOf(frameWatchEnabled(context)) }

    // 错误数只取一次快照：设置页不做高频重组，没必要给「日志」行挂订阅
    val logErrors = remember { LogManager.all().count { it.level == LogLevel.ERROR } }

    // 语言行的取值。两条都是系统状态（LocaleConfig / LocaleManager），同上进 remember ——
    // 设置页组合期读系统服务一律不裸调。
    // ⚠️ 取键必须是 uiLocale：语言切换后值列要跟着变，用无参 remember 会停在切换前的语言上。
    // 可见性**不再**依赖 `languagePickerAvailable`：那一页现在还有字体卡（与 LocaleManager 无关），
    // 旧系统上也必须能进去；语言组在页内自己按可用性收起（见 `LanguageScreen`）。
    val uiLocale = LocalConfiguration.current.locales[0]
    val languageTag = remember(uiLocale) { currentAppLanguageTag(context) }
    val languageSupported = remember(uiLocale) { supportedAppLanguages(context) }

    // 紧凑档只作用于这棵树（L1）；二级页拿到的仍是 SettingsDensity.Comfort 的默认值。
    CompositionLocalProvider(LocalSettingsDensity provides SettingsDensity.Compact) {
        BranchbaseLazyColumn(
            // 惰性化：设置页有 8 组卡片、二十多行，`Column + verticalScroll` 会在**首帧**
            // 把整棵树组合出来（真机实测「进入设置页」首帧 43~89ms，其中重组≈绘制）；
            // 换成 LazyColumn 后首帧只组合可见的那几组，剩下的滚到才建。
            modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
        ) {

            item {
                SubPageHeader(stringResource(R.string.nav_settings), onBack)
            }

            item {
                Spacer(Modifier.height(4.dp))
            }

            // ── 分组标题全部下线（2026-11-27 决策五）──
            // 六张卡都不再画 12sp 小标签：组由「卡片边界 + 组内分隔线 + 8dp 间距」区分，
            // 与 §4.4「可以省掉、靠卡片边界分隔」是同一口径。顺带把整棵树**统一**了 ——
            // 之前只有「通知」那张卡没有标签（组名与行名都是「通知」），其余五张有，
            // 一半带标签一半不带正是 §4.4 禁止的形态。
            // 省下的垂直空间：5 ×（11sp 行 ≈14dp + 4dp 间距）≈ 90dp，主页首屏多露约一行。
            // 分组名资源（label_*_group）已随唯一调用点一并删除；组名仍留在规范 §3.2 里，
            // 供代码组织、文档与后续新增行「该挂哪一组」的判断使用。
            // ⚠️ 别在单张卡上把标签加回来：判定式出现在这里读不出来，要么全有要么全无。

            // ── ① 账户：只留入口，主页不回答「我是谁」 ──
            // 账号身份（头像 / 登录名 / 服务器 / 状态胶囊）在 2026-11 的主页压密里删掉了：
            // 多账号的真实形态是列表，主页那张卡只展示「当前是谁」，展示不了「怎么换」——
            // 想看身份就点进去（账号管理页本来就是列表 + 状态胶囊）。
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Person,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.nav_accounts_manage),
                        onClick = onOpenAccounts,
                        divider = false,
                    )
                    // 仓库级凭据：账户组内、紧挨账户入口之后（不新建分组，规范 §3.2）。
                    // 显示条件见上面的 `patMode`：OAuth 账号下整行不出现。
                    if (patMode) {
                        NavRow(
                            icon = BranchbaseIcons.Filled.Key,
                            tint = TintRole.WARNING,
                            name = stringResource(R.string.nav_repo_credentials),
                            // 值列只报条数：令牌与本机 host 一律不进值列（规范 §4.3 / §6.5）。
                            value = if (repoCredentialCount > 0) stringResource(R.string.label_credential_count, repoCredentialCount) else stringResource(R.string.state_not_set),
                            onClick = onOpenRepoCredentials,
                        )
                    }
                }
            }

            // ── ①.5 默认行为：**单独一张卡**（用户明确「这一点上不省」）──
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.History,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.settings_default_behavior),
                        onClick = onOpenDefaultBehavior,
                        divider = false,
                    )
                }
            }

            // ── ② 外观：主题入口（三档 + 底栏形态都在主题页里） ──
            item {
                SettingsSection {
                    // 主题与悬浮玻璃导航栏都是「外观」，2026-11 起收进**同一页**（规范 §十七）：
                    // 主页只留一行入口 + 当前值，不再就地展开三档、也不再放底栏开关 ——
                    // 否则以后每加一套 UI 风格，主页就要多一行，重新长回「设置项容器」。
                    NavRow(
                        icon = BranchbaseIcons.Filled.Palette,
                        tint = TintRole.DONE,
                        name = stringResource(R.string.label_theme),
                        // 值列与主题页的单选同源（`ThemeMode.labelRes`），切完语言这里跟着变
                        value = stringResource(themeMode.labelRes),
                        onClick = onOpenTheme,
                        divider = false,
                    )
                    // 语言行**始终出现**（1.4.x 时代是条件行：API 33 以下 / 单语言构建整行消失）。
                    // 现在这一页同时承载字体卡，而字体与 LocaleManager 无关 —— 行再按老条件消失，
                    // 旧系统用户就没有任何入口换字体。进来后语言组自己收起（见 `LanguageScreen`）。
                    NavRow(
                        icon = BranchbaseIcons.Filled.Language,
                        tint = TintRole.DONE,
                        name = stringResource(R.string.settings_language),
                        // 值列与语言页里的名称同源（都是母语自称），别一处写 English、一处写「英语」
                        value = languageRowValue(
                            languageTag,
                            languageSupported,
                            stringResource(R.string.language_follow_system),
                        ),
                        onClick = onOpenLanguage,
                    )
                }
            }

            // ── ③ 通知：单行卡片 ──
            // 这一行**不是**开关：系统通知权限不是 App 的布尔值，App 只能申请或跳系统设置。
            // 用导航行 + 状态胶囊，才不会让「开了但系统没授权」变成一个骗人的开关（规范 §4.3）。
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Notifications,
                        tint = TintRole.WARNING,
                        name = stringResource(R.string.nav_notifications),
                        statusChip = {
                            StatusChip(
                                stringResource(notificationPermission.labelRes),
                                notificationPermissionTone(notificationPermission),
                            )
                        },
                        onClick = onOpenNotificationSettings,
                        divider = false,
                    )
                }
            }

            // ── ④ 翻译：只剩一个入口行 ──
            // 「自动翻译正文」总开关 2026-11 从主页删掉（决策一）：它是**功能开关**而不是
            // 主页入口，且与「沉浸式翻译」页顶部那个开关读写同一份配置（`translate.enabled`）——
            // 两处各放一个开关，用户改一边后另一边得回主页才看得到，而 `modules-design.md` §1
            // 本来就写着「开启入口只有一个」。总开关留在翻译页里，与它解释的悬浮球同屏。
            // 主页行数 13 → 12；「翻译」组从「开关 + 入口」变成单行卡片。
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.AutoAwesome,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.translate_title),
                        onClick = onOpenTranslate,
                        divider = false,
                    )
                }
            }

            // ── ④′ 侧边工作栏：停靠边的非手势出口（TalkBack 下握柄拖不动）──
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Dashboard,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.rail_settings_title),
                        onClick = onOpenSideRail,
                        divider = false,
                    )
                }
            }

            // ── ⑤ 代码与提交 ──
            item {
                SettingsSection {
                    NavRow(
                        icon = BranchbaseIcons.Filled.Commit,
                        tint = TintRole.ACCENT,
                        name = stringResource(R.string.nav_commit_mode),
                        value = mode?.let { stringResource(it.labelRes) } ?: stringResource(R.string.state_not_set),
                        onClick = onOpenCommitMode,
                        divider = false,
                    )
                    // 本地仓库是**判定式出现**（2026-11-27 决策三）：非本地管理模式整行不渲染。
                    // 关掉本地管理、但仓库仍留在盘上的情况，出口不在这里 —— 在「提交模式」页
                    // 第三档右侧的「本地仓库」按钮（仓库相关动作的自然落点，也不会让设置主页
                    // 多出一行「点进去发现是另一件事」的入口）。
                    if (mode == CommitMode.LOCAL_REPO) {
                        NavRow(
                            icon = BranchbaseIcons.Filled.Folder,
                            tint = TintRole.DONE,
                            name = stringResource(R.string.nav_local_repo),
                            onClick = onOpenLocalRepo,
                        )
                    }
                }
            }

            // ⑥ 网络组已下线（2026-11-27 决策四）：Git 代理入口搬进「提交模式」页右上角徽标
            // 拉起的说明抽屉（`CommitModeSheet`）。主页不再有一行代理 —— 它是低频、易错的
            // 进阶项，和「提交模式」是同一件事的两半（都只作用于本地仓库的 clone / pull / push）。

            // ── ⑦ 关于与诊断：兜底组，位置固定（规范 §3.3） ──
            item {
                SettingsSection {
                    // 应用监控：诊断组的总入口（它汇总下面三行各自的数据）。
                    // 值列是「进门时读一次」的窗口快照（内存读，不读盘），不订阅每秒刷新 ——
                    // 订阅会把设置页也变成采样页。
                    val frameSnapshot = remember { com.branchbase.ui.log.FrameWatch.snapshot() }
                    val monitorPercent = com.branchbase.ui.monitor.overBudgetPercent(
                        frameSnapshot.overBudget,
                        frameSnapshot.frames,
                    )
                    NavRow(
                        icon = BranchbaseIcons.Filled.Dashboard,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.nav_app_monitor),
                        value = if (frameWatch && monitorPercent != null) {
                            stringResource(R.string.label_monitor_entry_value, monitorPercent.roundToInt())
                        } else {
                            stringResource(R.string.state_monitor_unchecked)
                        },
                        onClick = onOpenMonitor,
                        divider = false,
                    )
                    // 慢帧日志：诊断仪表。默认值随编译通道（Beta 开 / 正式版关，见 build.gradle.kts 的
                    // FRAME_WATCH_DEFAULT），这里可以随时覆盖 —— 正式版用户要抓一次卡顿就靠它。
                    SwitchRow(
                        icon = BranchbaseIcons.Filled.Speed,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.label_frame_watch),
                        checked = frameWatch,
                        onCheckedChange = {
                            frameWatch = it
                            setFrameWatchEnabled(context, it)
                            FrameWatch.setEnabled(it)
                        },
                    )
                    NavRow(
                        icon = BranchbaseIcons.AutoMirrored.Filled.Article,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.nav_logs),
                        value = if (logErrors > 0) pluralStringResource(R.plurals.label_error_count, logErrors, logErrors) else null,
                        onClick = onOpenLog,
                    )
                    NavRow(
                        icon = BranchbaseIcons.Filled.Info,
                        tint = TintRole.NEUTRAL,
                        name = stringResource(R.string.nav_about),
                        onClick = onOpenAbout,
                    )
                }
            }

            // ── 危险动作：单独一组、放最末（规范 §7.2） ──
            item {
                SettingsSection {
                    DangerRow(
                        icon = BranchbaseIcons.AutoMirrored.Filled.Logout,
                        name = if (account != null) stringResource(R.string.confirm_sign_out_title, account.login) else stringResource(R.string.action_sign_out),
                        hint = stringResource(R.string.label_irreversible),
                        onClick = { confirmLogout = true },
                        divider = false,
                    )
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // 二次确认：标题 = 动词 + 对象名；正文三条（会发生什么 / 影响范围 / 能否撤销）；
    // 确认按钮写**动词**，不写「确定」（规范 §7.2 / §7.3）
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = {
                Text(
                    if (account != null) stringResource(R.string.confirm_sign_out_title, account.login) else stringResource(R.string.action_sign_out),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.confirm_sign_out_body),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text(stringResource(R.string.action_sign_out), color = Primer.DangerText) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}


/**
 * 系统通知状态 → 胶囊语气。
 *
 * 三档都要能一眼分开：开着 = OK；还能弹系统授权框 = WARN（差一步）；被系统关掉 = BAD
 * （App 里怎么点都没用，只能去系统设置）。全是 MUTE 的话，用户分不出「差一步」和「没救了」。
 */
private fun notificationPermissionTone(state: SystemNotificationState): StatusTone = when {
    state.granted -> StatusTone.OK
    state.canRequest -> StatusTone.WARN
    else -> StatusTone.BAD
}

/** 通知设置子页面：系统通知权限入口 + 通知列表显示模式。 */
@Composable
fun NotificationSettingsScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入通知设置页", "Compose") }
    val context = LocalContext.current
    // 显示模式读**单一真源**（`NotifLayoutRuntime`），不是本地 `remember { readNotifLayout() }`：
    // 这里选的模式要能立刻反映到消息页，vice versa —— 两个入口各持一份时，
    // 「选了平铺还是按仓库分组」就是这么来的（详见 `NotifLayoutRuntime` 的注释）。
    val layout by NotifLayoutRuntime.layout.collectAsState()
    // 系统通知（权限 + 总开关）：与下载通知、通知页横幅读同一份状态
    val permission = rememberSystemNotificationState()

    Column(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        SubPageHeader(stringResource(R.string.nav_notifications), onBack)
        Spacer(Modifier.height(6.dp))

        SettingsSection(stringResource(R.string.label_system_notifications)) {
            // 已开启 → 进系统设置（可关掉 / 改渠道）；未开启 → 能弹授权框就弹，否则去设置页。
            // 两种形态**行型不同**（对齐「本地仓库」那一行）：
            // - 已开启：导航行 + 状态胶囊，状态是「好」；
            // - 未开启：禁用态（§6.3）—— 写清原因 + 给一条出路按钮，按钮的**动词随状态变**
            //   （还能弹授权框＝「开启」，被系统关掉＝「去设置」）。写成固定「开启」的话，
            //   系统里已关通知的用户点下去不会有任何反应。
            if (permission.granted) {
                NavRow(
                    icon = BranchbaseIcons.Filled.Notifications,
                    name = stringResource(R.string.label_allow_notifications),
                    sub = stringResource(permission.hintRes),
                    statusChip = {
                        StatusChip(
                            stringResource(permission.labelRes),
                            notificationPermissionTone(permission),
                        )
                    },
                    onClick = { permission.openSettings() },
                    divider = false,
                )
            } else {
                DisabledNavRow(
                    icon = BranchbaseIcons.Filled.Notifications,
                    name = stringResource(R.string.label_allow_notifications),
                    reason = stringResource(permission.hintRes),
                    fixLabel = stringResource(permission.actionRes),
                    onFix = { permission.request() },
                    divider = false,
                )
            }
        }

        SettingsSection(stringResource(R.string.label_notification_display_mode)) {
            NotifLayout.entries.forEachIndexed { i, l ->
                ModeOptionRow(
                    label = stringResource(l.labelRes),
                    desc = stringResource(l.descRes),
                    selected = layout == l,
                    divider = i != 0,
                ) {
                    NotifLayoutRuntime.set(context, l)
                }
            }
        }

        SettingsSection(stringResource(R.string.translate_notes_section)) {
            SettingsProse(
                stringResource(R.string.note_notification_settings_desc),
                divider = false,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}


/**
 * 二级页的单选行：18dp 圆点 + 名称 + 说明（规范 §5.4：「4–7 档枚举走 L2 单选列表」）。
 *
 * 每行**必须**有说明 —— 单选列表的选择质量完全取决于说明文案。
 *
 * [desc] 可空，但那是**例外**而不是退路：只有「名称本身已经用了读者自己的语言、
 * 再写一遍就是用说明复述名称」时才允许省略（规范 §6.2 禁止复述），
 * 语言页每种语言的**母语自称**就是这种情况。凡是能提供增量信息的，都必须写。
 *
 * 两处配色是**按对比度审计定的**，不是随手挑的：
 * - 未选中描边走 [Primer.BorderControl]（可交互控件边界，WCAG 1.4.11 要 ≥3:1）；
 *   `Primer.Border` 是装饰性描边，只有 1.80:1。
 * - 选中圆点走 [Primer.SuccessTextStrong]，不用 `Primer.Green500`：
 *   后者压在 `SuccessSurface` 上只有 2.79:1，而圆点是**唯一**表达「选了哪个」的图形。
 */
@Composable
internal fun ModeOptionRow(
    label: String,
    desc: String?,
    selected: Boolean,
    /**
     * 说明最多几行（默认不限）。
     *
     * 字体卡用 1：字体自带的许可可能是一整段 OFL 全文（`name` 表 ID 13），
     * 直接铺开会把一行撑成十几行；详情归「字体预览」二级页。
     */
    descMaxLines: Int = Int.MAX_VALUE,
    divider: Boolean = false,
    /** 选中反馈是否走弹簧（提交模式页用：三档之间的切换要「弹」一下）。 */
    bouncySelection: Boolean = false,
    /**
     * 是否由本行自己画选中底色。
     *
     * 提交模式页改成「一条高亮在行之间滑动」之后，底色由外层统一画，
     * 行自己再画一层就会出现两行同时绿的闪 —— 那里传 false。
     */
    drawSelectionBackground: Boolean = true,
    /** 是否画按压反馈（滑动高亮本身就承担了反馈时，行里不必再叠一层）。 */
    pressFeedback: Boolean = true,
    /**
     * 选中时单选点的颜色。默认是设置页的绿（全 App 的选中色）；
     * 提交模式页按 D-t 传该档色（蓝 / 紫 / 绿），与徽标同源。
     */
    selectedDot: Color = Primer.SuccessTextStrong,
    /**
     * 行尾的**附加入口**（不是选中态的一部分）。
     *
     * 提交模式页把它用来放「本地仓库」快捷按钮：选档是整行点击，进仓库列表是行尾这一小块，
     * 两件事不共享命中区。包一层 `Box(align(CenterVertically))` 是因为主轴是 Top 对齐
     * （说明折行时标题要贴顶），按钮若跟着 Top 会往标题上沿飘。
     */
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val d = LocalSettingsDensity.current
    // ⚠️ `modifier` 必须挂在这个**最外层 Column** 上，不能挂到里面的 Row：
    //    滑动高亮用 `positionInParent()` 量每行的纵坐标，挂在 Row 上量到的是内层 Column 的
    //    「相对父容器」坐标 —— 每行都是 0，高亮会永远停在第一行。
    Column(Modifier.fillMaxWidth().then(modifier)) {
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Gray200))
        // 按压反馈走**颜色动画**而不是 Material 的灰色涟漪：
        // 选中底色本身就是绿色，灰色涟漪在它淡入的过程中叠一层灰，看起来像「阴影闪一下」。
        // 现在按下时浅绿按 90ms 进、220ms 退，和选中底色的过渡同一套配色、同一条时间轴。
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        // 已选中行被按压是 no-op，不该再变色（否则绿底叠一层偏灰的浅绿，看起来还是「闪灰」）；
        // 未选中行用**与选中底色完全相同**的绿做预览，读起来是「这一行正要被选中」。
        val pressTint by animateColorAsState(
            targetValue = if (pressFeedback && pressed && !selected) Primer.SuccessSurface else Color.Transparent,
            animationSpec = tween(if (pressed) 90 else 220),
            label = "mode-option-press",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (drawSelectionBackground) selectionColor(selected, on = Primer.SuccessSurface) else Color.Transparent)
                .background(pressTint)
                .clickable(interactionSource = interaction, indication = null) { onClick() }
                // 尺寸取密度表（Comfort 16/12dp、Compact 14/8dp）：单选行不带图标，
                // 不走 SettingsRowShell，行高完全由这里决定 —— 翻译页能压下来就靠这两个数。
                .padding(horizontal = d.rowPaddingH, vertical = d.optionPadV),
            verticalAlignment = Alignment.Top,
        ) {
            // 单选圆点：外圈与填充一起渐变（设置页里每个开关都会走这条路径）；
            // 选中时再轻弹一下 —— 颜色渐变是「状态变了」，缩放是「刚刚点的就是它」。
            // 弹簧只在提交模式页启用：那里的三档是互斥选项，弹一下能读出「换档」的物理感。
            val dotScale by animateFloatAsState(
                targetValue = if (selected) (if (bouncySelection) 1.22f else 1.12f) else 1f,
                animationSpec = if (bouncySelection) {
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
                } else {
                    tween(160)
                },
                label = "mode-option-dot",
            )
            Box(
                modifier = Modifier
                    .size(d.optionDotSize)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .border(
                        2.dp,
                        selectionColor(selected, on = selectedDot, off = Primer.BorderControl),
                        CircleShape,
                    )
                    .background(selectionColor(selected, on = selectedDot)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = d.nameFontSize, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                // 没有增量信息时连 2dp 间距一起省掉：留一个空 Text 会让这一行比同级行矮不下去、
                // 也高不起来，视觉上像是「说明没加载出来」
                if (desc != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        desc,
                        fontSize = d.subFontSize,
                        lineHeight = d.subLineHeight,
                        color = Primer.TextTertiary,
                        maxLines = descMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
            }
        }
    }
}


// ───────────────────────── 本地仓库列表页 ─────────────────────────

/** 本地仓库页内页面状态机（列表 / 各决策页）。 */
private sealed interface LocalPage {
    data object List : LocalPage
    data class Fork(val name: String) : LocalPage

    /**
     * 合并的冲突详情页（阶段 5 的第三条入口：分叉页「合并远端」）。
     *
     * 这个宿主也能把合并**跑出冲突**（分叉页选了「合并远端」而两边改了同一个文件），
     * 所以「停止合并中 → 逐文件解决 → 提交合并 / 放弃合并」这条路必须在这一页里也走得通 ——
     * 没有它的话，用户只能回仓库页的 Git 面板才能收拾，而他人是站在「设置 → 本地仓库」里的。
     */
    data class MergeConflict(val name: String) : LocalPage
    data class Undo(val name: String) : LocalPage
    data class Upstream(val name: String) : LocalPage

    /** 推送预览：先看清要推哪些提交、和远端差多少，再由用户按推送。 */
    data class PushPreview(val name: String) : LocalPage
    data class Stage(val name: String) : LocalPage
    data class Identity(val name: String, val message: String) : LocalPage
    /** 本地分支管理（列表 / 切换 / 新建 / 删除） */
    data class Branches(val name: String) : LocalPage
}

/** 一次「拉取仓库」的现场：弹窗显示谁、失败重试要重放什么（`owner/repo` 就是目录键）。 */
private data class CloneRun(val fullName: String)

/**
 * 本地仓库列表行要用的两件事实（一轮 `gitStatus` 同时取回）。
 *
 * 放在一行里一起读是有意的：`branch` 给分支胶囊，`ownerRepo` 给「进入」的深链接 ——
 * 分两次读会让这一页每进一次列表就白跑 N 次 git（这一轮本来就慢）。
 */
private data class LocalRepoFacts(
    val branch: String,
    val ownerRepo: Pair<String, String>?,
    val ahead: Int = 0,
    val behind: Int = 0,
    val updatedAt: Long = 0L,
)

/**
 * clone 进度轮询间隔。
 *
 * 200ms 是「进度条看着连贯」与「不白烧电」的折中：读的是一份**进程内快照**
 * （`nativeGitCloneProgress` 不碰磁盘、不发网络），但轮询本身会唤醒 UI 线程。
 */
// 「＋拉取仓库」弹窗的列表区：**固定高度**（≈4 行），加载中 / 空 / 有内容都是它 ——
// 弹窗的高度因此不随取数结果变（`git-mode-design.md` §3.5）。行高 44 = 14sp 文字 + 上下 10dp。
private const val CLONE_POLL_MS = 200L

/**
 * 本地仓库列表页。每个仓库独立 Git（更新/删除），「＋拉取仓库」列出我的仓库并浅 clone。
 * clone 通过 `RustBridge.gitClone`（libgit2）。
 * 决策收口：pull/push 分叉 → Fork 页；删除升级警告；提交/撤销/上游/回退入口。
 *
 * **「进入」= 深链接到仓库内的 Git 面板**（阶段 2）：点仓库名打开该仓库的代码页，
 * 并把 Git 气泡**直接展开到视图档**（工作台）。这一页的定位是**统筹台**（拉了哪些、
 * 各在什么状态），真正的版本管理在面板里做（`git-mode-design.md` §1 / §3.4）。
 * 行内的动作按阶段逐个迁进面板，**行本身的重绘留到阶段 6**（§5）。
 *
 * @param onOpenInApp 交给宿主路由：本页不知道仓库页在哪，只负责说清「去哪个仓库、去干嘛」
 */
@Composable
fun LocalRepoScreen(
    sessionJson: String,
    onBack: () -> Unit,
    onOpenInApp: (RepoDeepLink) -> Unit = {},
) {
    LaunchedEffect(Unit) { Logger.ui("进入本地仓库页", "Compose") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountLogin = remember { AccountStore.currentLogin(context) }
    val repoRoot = remember(accountLogin) { LocalRepos.rootFor(context, accountLogin) }
    var repos by remember { mutableStateOf(listLocalRepos(repoRoot)) }
    val host = remember(sessionJson) { runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com") }
    val token = remember(sessionJson) {
        runCatching { JSONObject(sessionJson).optJSONObject("token")?.optNonNullString("access_token").orEmpty() }.getOrDefault("")
    }
    val login = remember(sessionJson) {
        runCatching { JSONObject(sessionJson).optJSONObject("user")?.optNonNullString("login").orEmpty() }.getOrDefault("")
    }

    var myRepos by remember { mutableStateOf<List<RepoItem>>(emptyList()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var loadingRepos by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    // 2026-11-28 原型：操作弹窗 / 曲线知识弹窗 / 删除确认 / 头像版本
    var sheetRepo by remember { mutableStateOf<String?>(null) }
    var sheetStatus by remember { mutableStateOf<GitStatus?>(null) }
    var showBasics by remember { mutableStateOf(false) }
    var basicsCard by remember { mutableStateOf<Int?>(null) }
    var avatarVersion by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var deleteStatus by remember { mutableStateOf<GitStatus?>(null) }

    // 「拉取仓库」的现场与进度弹窗（口径见 CloneProgressDialog 的说明）：
    // cloneRun = 弹窗显示谁（null = 不显示），cloneActive = 引擎里真的在跑，
    // cloneError = 失败态停留（非空即弹窗切到失败态，不再自动消失）。
    var cloneRun by remember { mutableStateOf<CloneRun?>(null) }
    var cloneActive by remember { mutableStateOf(false) }
    var cloneProgress by remember { mutableStateOf<CloneProgress?>(null) }
    var cloneError by remember { mutableStateOf<String?>(null) }
    var cloneCancelling by remember { mutableStateOf(false) }

    // 决策页状态机
    var page by remember { mutableStateOf<LocalPage>(LocalPage.List) }

    // 合并（阶段 5 的第三条入口）：分叉页的「合并远端」由**宿主**执行，用的是与代码页 /
    // 文件页同一个运行器（`MergeFlow.runMerge`）—— 合并的执行点全仓库只有那一处，
    // 冲突弹窗与冲突详情页也就跟着复用（`mergeFlow` 与页面路由同层，跨子页存活）。
    val mergeFlow = rememberMergeFlowState()
    // 合并返回冲突后自增：分叉页据此重读事实（那一刻仓库已停在合并中，那条出口必须变灰）
    var mergeReloadKey by remember { mutableIntStateOf(0) }
    // 发起合并的仓库名：冲突弹窗的「查看并解决」要用它跳转，而那一刻 page 可能已经不是分叉页
    var mergeRepo by remember { mutableStateOf<String?>(null) }

    // 返回键先消费「本页自己的决策页」：这一页内部有十来个子页（分叉 / 撤销 / 上游 / 回退 /
    // 删除警告 / 暂存提交 / 身份 / 分支 / 同步），它们的左上角返回都是「回本地仓库列表」，
    // 系统返回键必须走同一个目标。否则按返回会直接跳出整个「本地仓库」页，
    // 用户精心进入的决策页连同已填内容一起消失（与外层 ProfileScreen 的返回键相比，
    // 这里后注册、优先级更高，所以能抢到）。
    PageBackHandler(page != LocalPage.List || showBasics || pickerOpen || sheetRepo != null || deleteTarget != null) {
        when {
            deleteTarget != null -> deleteTarget = null
            showBasics -> showBasics = false
            pickerOpen -> pickerOpen = false
            sheetRepo != null -> sheetRepo = null
            else -> page = LocalPage.List
        }
    }

    // 提示统一走 Snackbar：浮在内容之上，不占用列表布局、不挤动页面
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        feedback = null
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
    }

    // 身份的两个 helper 搬去 `ui/repository/LocalRepoGitState.kt`：合并提交也要用同一个身份，
    // 两处各写一份键名的话，改了这里的称呼、合并提交还用旧名字（只有翻 git log 才看得出来）
    fun authorName() = gitAuthorName(context)

    fun authorEmail() = gitAuthorEmail(context)

    fun dirOf(name: String) = File(repoRoot, name).absolutePath

    // 各仓库当前分支（用于行内显示）+ 这个本地副本对应的 owner/repo（「进入」要它）。
    //
    // 键里**必须带 `page`**：`repos` 是目录集合，`mutableStateOf` 用结构相等 ——
    // 切过分支 / 同步过之后再回到列表，目录集合一个字都没变，分支胶囊就一直是旧分支名
    // （用户看到的是「切了分支但列表没变」）。带上 `page` 之后，「回到列表页」本身触发重读。
    //
    // owner/repo 从 `remoteUrl` 反推（本地目录里只有仓库名）：**没有额外 git 调用** ——
    // 这一轮 `gitStatus` 本来就要跑，顺手把 URL 解析掉，别为「进入」再读第二遍。
    var repoFacts by remember { mutableStateOf<Map<String, LocalRepoFacts>>(emptyMap()) }
    LaunchedEffect(repos, page) {
        // 只在列表页读：进子页时不重读（否则每进一次子页都白跑 N 次 gitStatus）
        if (page !is LocalPage.List) return@LaunchedEffect
        val m = mutableMapOf<String, LocalRepoFacts>()
        repos.forEach { r ->
            val st = withContext(Dispatchers.IO) {
                RustBridge.gitStatus(dirOf(r))?.let { parseGitStatus(it) }
            }
            m[r] = LocalRepoFacts(
                branch = st?.branch.orEmpty(),
                ownerRepo = st?.remoteUrl?.let { parseOwnerRepo(it) },
                ahead = st?.ahead ?: 0,
                behind = st?.behind ?: 0,
                updatedAt = File(dirOf(r)).lastModified(),
            )
        }
        repoFacts = m
    }
    fun branchOf(name: String) = repoFacts[name]?.branch?.takeIf { it.isNotBlank() } ?: "—"

    /**
     * 「进入」：打开这个本地副本对应的仓库页并展开 Git 面板。
     *
     * owner/repo 取不到时（没配 origin / URL 解析不出）回落到**当前账号 + 目录名** ——
     * 本地仓库是按账号存放的、clone 也是从「我的仓库」里拉的，所以这就是同一个仓库；
     * 而「解析不出就不给进入」只会让一个能用的入口凭空消失。
     */
    fun enterRepo(name: String) {
        val (owner, repoName) = repoFacts[name]?.ownerRepo ?: keyOwnerRepo(name, accountLogin)
        if (owner.isBlank() || repoName.isBlank()) return
        // 记一行「从统筹台进工作台」：这条路与「从仓库列表点进来」在日志里长得一样，
        // 不记的话出了「点了没反应」类的反馈就分不清是哪条入口（日志锚点「Git工作台」）
        Logger.ui(
            "Git 工作台 ▸ 设置列表进入：$name → $owner/$repoName（面板开到 View(Workspace)）",
            GIT_WORKBENCH_LOG_TAG,
        )
        onOpenInApp(RepoDeepLink(owner, repoName, openGitPanel = true))
    }

    /** pull 三态：成功 / 分叉（→ Fork 决策页）/ 失败。 */
    fun doPull(name: String) {
        scope.launch {
            feedback = null
            val taskId = TaskStore.start(context, TaskKind.PULL, context.getString(R.string.action_update_repo, name))
            val pullResult = withContext(Dispatchers.IO) { RustBridge.gitPullDetailed(dirOf(name), token) }
            // 错误同时落日志：UI 的 feedback 一闪而过无法回看，日志才能事后定位
            Logger.net("git pull ($name) → ${pullResult ?: "成功"}", "LocalGit")
            when (pullResult) {
                null -> { TaskStore.success(context, taskId, context.getString(R.string.state_updated)); feedback = context.getString(R.string.toast_updated, name) }
                "nff" -> { TaskStore.fail(context, taskId, context.getString(R.string.state_diverged_needs_decision)); page = LocalPage.Fork(name) }
                else -> {
                    TaskStore.fail(context, taskId, context.engineErrorOrRaw(pullResult))
                    feedback = context.getString(R.string.error_update_failed, context.engineErrorOrRaw(pullResult))
                }
            }
        }
    }

    /** push 三态：无 upstream 先引导设置（P2-2），被拒 → Fork 决策页。 */
    fun doPush(name: String) {
        scope.launch {
            feedback = null
            val st = withContext(Dispatchers.IO) { RustBridge.gitStatus(dirOf(name))?.let { parseGitStatus(it) } }
            if (st == null) { feedback = context.getString(R.string.error_repo_status_engine_unavailable); return@launch }
            if (!st.hasUpstream) { page = LocalPage.Upstream(name); return@launch }
            val taskId = TaskStore.start(context, TaskKind.PUSH, context.getString(R.string.action_push_repo, name))
            val pushResult = withContext(Dispatchers.IO) { RustBridge.gitPushDetailed(dirOf(name), token, st.branch) }
            Logger.net("git push ${st.branch} ($name) → ${pushResult ?: "成功"}", "LocalGit")
            when (pushResult) {
                null -> { TaskStore.success(context, taskId, context.getString(R.string.toast_pushed_branch, st.branch)); feedback = context.getString(R.string.toast_pushed, name) }
                "nff" -> { TaskStore.fail(context, taskId, context.getString(R.string.state_push_rejected)); page = LocalPage.Fork(name) }
                else -> {
                    TaskStore.fail(context, taskId, context.engineErrorOrRaw(pushResult))
                    feedback = context.getString(R.string.error_push_failed, context.engineErrorOrRaw(pushResult))
                }
            }
        }
    }

    /** 删除请求：统一弹出新确认框（未推送提交 + 工作区改动 + 先推送出口）。 */
    fun doDeleteRequest(name: String) {
        deleteStatus = null
        scope.launch {
            deleteStatus = withContext(Dispatchers.IO) {
                RustBridge.gitStatus(dirOf(name))?.let { parseGitStatus(it) }
            }
            deleteTarget = name
        }
    }

    /** 真删：整个目录（含 .git），随后重读列表。 */
    fun deleteRepo(name: String) {
        scope.launch {
            // 连空 owner 目录一起收：见 LocalRepos.delete 的说明
            withContext(Dispatchers.IO) { LocalRepos.delete(context, accountLogin, name) }
            repos = listLocalRepos(repoRoot)
            feedback = context.getString(R.string.toast_deleted, name)
        }
    }

    /** 本地提交入口：工作区有改动才进暂存页（P0-2）。 */
    fun doStageCommit(name: String) {
        scope.launch {
            val st = withContext(Dispatchers.IO) { RustBridge.gitStatus(dirOf(name))?.let { parseGitStatus(it) } }
            if (st == null || st.dirty.isEmpty()) { feedback = context.getString(R.string.error_nothing_to_commit); return@launch }
            page = LocalPage.Stage(name)
        }
    }

    /** 执行本地 git commit（identity 已就绪）。 */
    fun doGitCommit(repoName: String, message: String) {
        scope.launch {
            val taskId = TaskStore.start(context, TaskKind.COMMIT, context.getString(R.string.action_commit_local, repoName))
            val result = withContext(Dispatchers.IO) {
                RustBridge.gitCommit(dirOf(repoName), message, authorName(), authorEmail())
            }
            val reason = result.error?.let { context.engineErrorOrRaw(it) }
                ?: context.getString(R.string.error_commit_failed_engine)
            // 日志记**原始原因**（本地化后的那句只给用户看）：1.4.22 起 gitCommit 不再吞错误
            Logger.net("git commit ($repoName) → ${result.sha?.take(7) ?: "失败 ← ${result.error ?: "（引擎未返回原因）"}"}", "LocalGit")
            if (result.sha != null) {
                TaskStore.success(context, taskId, context.getString(R.string.toast_committed, result.sha))
            } else {
                TaskStore.fail(context, taskId, reason)
            }
            feedback = if (result.sha != null) context.getString(R.string.state_committed_local_git) else reason
            page = LocalPage.List
        }
    }

    /** 提交前身份检查（P0-3：首次无签名时先配置）。 */
    fun commitOrIdentity(name: String, message: String) {
        val prefs = com.branchbase.core.AppPrefs.get(context)
        if (prefs.getString("commit.author.name", null) == null || prefs.getString("commit.author.email", null) == null) {
            page = LocalPage.Identity(name, message)
        } else {
            doGitCommit(name, message)
        }
    }

    // ── 冲突弹窗（D-h：合并一返回冲突就出现） ──
    //
    // 它在**子页状态机之外**：合并虽然从分叉页发起，但用户在结果回来之前按了返回是常事
    // （那时列表页正显示着），弹窗放进分叉页那个分支里的话，那一刻它根本不会被组合 ——
    // 而仓库已经停在合并中，用户却什么都看不到。两个仓库宿主对它的要求也是「渲染在外层」。
    //
    // 路由要用**发起合并时那个仓库名**：那一刻 `page` 可能已经不是分叉页了。
    mergeFlow.conflict?.let { notice ->
        com.branchbase.ui.repository.MergeConflictDialog(
            notice = notice,
            onOpenDetail = {
                mergeFlow.conflict = null
                mergeRepo?.let { page = LocalPage.MergeConflict(it) }
            },
            onLater = { mergeFlow.conflict = null },
        )
    }

    // ── 决策页分发 ──
    when (val p = page) {
        is LocalPage.Fork -> {
            ForkDecisionScreen(
                repoName = p.name,
                repoDir = dirOf(p.name),
                token = token,
                onBack = { page = LocalPage.List },
                onResolved = { msg -> feedback = msg; page = LocalPage.List },
                // 第三条出口：把上游合进本地。跑动作的是**宿主**（`runMerge`）——
                // 成功/快进/已包含 → 回列表并给一行反馈；失败 → 留在本页，原因走 Snackbar；
                // 冲突 → 运行器自己弹窗（`mergeFlow.conflict`，上面那位渲染），本页只重读一次事实
                onMergeRemote = { target ->
                    // 记下是哪个仓库发起的：冲突弹窗的「查看并解决」要靠它跳转（那时 page 可能已变）
                    mergeRepo = p.name
                    scope.runMerge(
                        context = context,
                        flow = mergeFlow,
                        repoDir = dirOf(p.name),
                        repoName = p.name,
                        target = target,
                        token = token,
                        onFeedback = { text, ok ->
                            feedback = text
                            if (ok) page = LocalPage.List
                        },
                        onChanged = {
                            repos = listLocalRepos(repoRoot)
                            mergeReloadKey++
                        },
                    )
                },
                mergeRunning = mergeFlow.running,
                reloadKey = mergeReloadKey,
            )
            return
        }
        is LocalPage.MergeConflict -> {
            com.branchbase.ui.repository.MergeConflictScreen(
                repoDir = dirOf(p.name),
                repoName = p.name,
                startedWith = mergeFlow.startedWith,
                flow = mergeFlow,
                onBack = { page = LocalPage.List },
                onFeedback = { text, _ -> feedback = text },
                onChanged = {
                    repos = listLocalRepos(repoRoot)
                    mergeReloadKey++
                },
            )
            return
        }
        is LocalPage.PushPreview -> {
            LocalPushPreviewScreen(
                repoName = p.name,
                repoDir = dirOf(p.name),
                onBack = { page = LocalPage.List },
                onPush = {
                    page = LocalPage.List
                    doPush(p.name)
                },
                onUpdate = {
                    page = LocalPage.List
                    doPull(p.name)
                },
                onUpstream = { page = LocalPage.Upstream(p.name) },
            )
            return
        }
        is LocalPage.Undo -> {
            UndoCommitScreen(
                repoName = p.name,
                repoDir = dirOf(p.name),
                onBack = { page = LocalPage.List },
                onResolved = { msg -> feedback = msg; page = LocalPage.List },
            )
            return
        }
        is LocalPage.Upstream -> {
            UpstreamSetupScreen(
                repoName = p.name,
                repoDir = dirOf(p.name),
                token = token,
                onBack = { page = LocalPage.List },
                onResolved = { msg, fork ->
                    if (fork) page = LocalPage.Fork(p.name)
                    else { feedback = msg; page = LocalPage.List }
                },
            )
            return
        }
        is LocalPage.Stage -> {
            var dirtyFiles by remember(p.name) { mutableStateOf<List<StageFile>>(emptyList()) }
            LaunchedEffect(p.name) {
                val st = withContext(Dispatchers.IO) { RustBridge.gitStatus(dirOf(p.name))?.let { parseGitStatus(it) } }
                dirtyFiles = st?.dirty?.map { StageFile(it.path, it.status, checked = true) } ?: emptyList()
            }
            StageCommitScreen(
                repoName = p.name,
                files = dirtyFiles,
                mode = CommitMode.LOCAL_REPO,
                onBack = { page = LocalPage.List },
                onPickMode = { /* 已由弹窗固化 */ },
                onCommit = { message, _ -> commitOrIdentity(p.name, message) },
            )
            return
        }
        is LocalPage.Identity -> {
            AuthorIdentityScreen(
                suggestedName = login.ifBlank { "Branchbase" },
                suggestedEmail = "${login.ifBlank { "branchbase" }}@users.noreply.github.com",
                onBack = { page = LocalPage.List },
                onConfirm = { name, email, save ->
                    if (save) {
                        com.branchbase.core.AppPrefs.get(context)
                            .edit().putString("commit.author.name", name).putString("commit.author.email", email).apply()
                    }
                    doGitCommit(p.name, p.message)
                },
            )
            return
        }
        is LocalPage.Branches -> {
            var branchList by remember(p.name) { mutableStateOf<List<LocalBranch>>(emptyList()) }
            var branchDirty by remember(p.name) { mutableIntStateOf(0) }
            var branchBusy by remember(p.name) { mutableStateOf(false) }
            var branchError by remember(p.name) { mutableStateOf<String?>(null) }
            var reloadKey by remember(p.name) { mutableIntStateOf(0) }

            LaunchedEffect(p.name, reloadKey) {
                branchList = withContext(Dispatchers.IO) { parseLocalBranches(RustBridge.localBranches(dirOf(p.name))) }
                branchDirty = withContext(Dispatchers.IO) {
                    RustBridge.gitStatus(dirOf(p.name))?.let { parseGitStatus(it) }?.dirty?.size ?: 0
                }
            }

            BranchesScreen(
                repoName = p.name,
                branches = branchList,
                dirtyCount = branchDirty,
                busy = branchBusy,
                error = branchError,
                onBack = { page = LocalPage.List },
                onRefresh = { reloadKey++ },
                onCheckout = { target ->
                    scope.launch {
                        branchBusy = true
                        branchError = null
                        // 脏工作区：用户已在对话框确认「撤销并切换」
                        if (branchDirty > 0) {
                            val discardErr = withContext(Dispatchers.IO) { RustBridge.discardAllChanges(dirOf(p.name)) }
                            if (discardErr != null) {
                                branchError = context.engineErrorOrRaw(discardErr)
                                branchBusy = false
                                return@launch
                            }
                        }
                        val err = withContext(Dispatchers.IO) { RustBridge.checkoutBranch(dirOf(p.name), target) }
                        Logger.net("git checkout $target (${p.name}) → ${err ?: "成功"}", "LocalGit")
                        branchBusy = false
                        if (err == null) {
                            feedback = context.getString(R.string.toast_switched, target)
                            page = LocalPage.List
                        } else {
                            branchError = context.engineErrorOrRaw(err)
                        }
                    }
                },
                onDelete = { target ->
                    scope.launch {
                        branchBusy = true
                        branchError = null
                        val err = withContext(Dispatchers.IO) { RustBridge.deleteBranchLocal(dirOf(p.name), target) }
                        Logger.net("git branch -d $target (${p.name}) → ${err ?: "成功"}", "LocalGit")
                        branchBusy = false
                        if (err == null) {
                            feedback = context.getString(R.string.toast_deleted_branch, target)
                            reloadKey++
                        } else {
                            branchError = context.engineErrorOrRaw(err)
                        }
                    }
                },
                onCreate = { newBranch ->
                    scope.launch {
                        branchBusy = true
                        branchError = null
                        val err = withContext(Dispatchers.IO) {
                            RustBridge.createBranchLocal(dirOf(p.name), newBranch, "")
                        }
                        Logger.net("git switch -c $newBranch (${p.name}) → ${err ?: "成功"}", "LocalGit")
                        branchBusy = false
                        if (err == null) {
                            feedback = context.getString(R.string.toast_created_and_switched, newBranch)
                            page = LocalPage.List
                        } else {
                            branchError = context.engineErrorOrRaw(err)
                        }
                    }
                },
            )
            return
        }
        is LocalPage.List -> Unit
    }

    // 拉取我的仓库
    fun loadMyRepos() {
        if (loadingRepos) return
        loadingRepos = true
        scope.launch {
            // 走显式 sort=pushed 的路径（与首页「常用仓库」同一个查询串）：默认排序是
            // full_name 升序，且 Rust 的 Repository 模型不带 pushed_at，客户端排序会退化成不排。
            val json = withContext(Dispatchers.IO) { RustBridge.getJson(host, token, MY_REPOS_PATH) }
            myRepos = json?.takeIf { !it.startsWith("ERROR:") }?.let { parseRepos(it, me = accountLogin) } ?: emptyList()
            loadingRepos = false
        }
    }

    // clone 一个仓库：进度弹窗 + 可取消；失败停在原地给原因与重试。
    //
    // 这里**不再**提前判「目标目录已存在」：含 `.git` 的目录是另一个仓库（拒绝、不代删），
    // 不含 `.git` 的是上次中断留下的半成品（清掉重建）——两种处置不同，
    // 判据的唯一真源在引擎侧（`core/src/git/mod.rs` 的 `prepare_clone_target`）。
    fun doClone(fullName: String) {
        if (cloneActive) return // 引擎同一时刻只允许一次拉取：重复点击直接忽略
        pickerOpen = false
        // repos 根目录必须存在（libgit2 clone 不会自动创建父目录）
        if (!repoRoot.exists() && !repoRoot.mkdirs()) {
            feedback = context.getString(R.string.error_cannot_create_repo_dir)
            return
        }
        // 目录键就是 `owner/repo`（`{login}/{owner}/{repo}`）：上游与 fork 同名也能各存一份。
        // owner 那层要自己建 —— libgit2 只保证末级目录
        val target = File(repoRoot, fullName)
        target.parentFile?.mkdirs()
        cloneRun = CloneRun(fullName)
        cloneProgress = null
        cloneError = null
        cloneCancelling = false
        scope.launch {
            cloneActive = true
            feedback = null
            val taskId = TaskStore.start(context, TaskKind.CLONE, context.getString(R.string.action_clone_repo, fullName))
            // 进度：clone 是阻塞调用，进度只能从引擎的快照里轮询（见 core/src/git/progress.rs）。
            // 三个终态（idle / done / failed）不参与：它们属于上一次拉取，
            // 读到只会让进度条在弹窗刚打开时闪一下 100%（或打回不确定态）。
            val ticker = launch {
                while (isActive) {
                    val p = RustBridge.gitCloneProgress()?.takeIf {
                        it.phase != CloneProgress.Phase.IDLE &&
                            it.phase != CloneProgress.Phase.DONE &&
                            it.phase != CloneProgress.Phase.FAILED
                    }
                    if (p != null) {
                        cloneProgress = p
                        TaskStore.progress(context, taskId, p.percent ?: -1, clonePhaseText(context, p))
                    }
                    delay(CLONE_POLL_MS)
                }
            }
            val error = RustBridge.gitCloneDetailed("https://github.com/$fullName", target.absolutePath, "", token)
            ticker.cancel()
            cloneActive = false
            when {
                error == null -> {
                    TaskStore.success(context, taskId, context.getString(R.string.toast_cloned_to, fullName))
                    Logger.remote("git clone $fullName 完成", "libgit2")
                    cloneRun = null
                    feedback = context.getString(R.string.toast_cloned, fullName)
                }
                // 用户自己按的取消：不再弹一条红字失败，说清「已取消」就够
                cloneCancelling -> {
                    TaskStore.cancel(context, taskId)
                    Logger.remote("git clone $fullName 已取消", "libgit2")
                    cloneRun = null
                    feedback = context.getString(R.string.toast_clone_cancelled, fullName)
                }
                // 失败：弹窗停在失败态把原因摊开（不再走三秒就消失的 Snackbar）
                else -> {
                    TaskStore.fail(context, taskId, context.engineErrorOrRaw(error))
                    Logger.remote("git clone $fullName 失败：$error", "libgit2")
                    cloneError = context.engineErrorOrRaw(error)
                }
            }
            cloneProgress = null
            cloneCancelling = false
            repos = listLocalRepos(repoRoot)
        }
    }

    // 操作弹窗需要最新的仓库状态（未推送 / 工作区改动）
    LaunchedEffect(sheetRepo) {
        val n = sheetRepo ?: return@LaunchedEffect
        sheetStatus = withContext(Dispatchers.IO) {
            RustBridge.gitStatus(dirOf(n))?.let { parseGitStatus(it) }
        }
    }

    // 首次进入自动弹一次 Git 基础（一次安装一次；之后只从右上 ⓘ 打开）
    val basicsPrefs = remember { com.branchbase.core.AppPrefs.get(context) }
    LaunchedEffect(Unit) {
        if (!basicsPrefs.getBoolean("local_repo_basics_seen", false)) {
            delay(500)
            basicsCard = null
            showBasics = true
            basicsPrefs.edit().putBoolean("local_repo_basics_seen", true).apply()
        }
    }

    // Box 包裹：Snackbar / 弹层浮在内容之上
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
        ) {
            SubPageHeader(stringResource(R.string.nav_local_repo), onBack) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.label_repo_count, repos.size), fontSize = 12.sp, color = Primer.TextTertiary)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        BranchbaseIcons.Filled.Info,
                        stringResource(R.string.action_git_basics),
                        tint = Primer.IconSecondary,
                        modifier = Modifier.size(20.dp).iconTap {
                            basicsCard = null
                            showBasics = true
                        },
                    )
                }
            }

            LocalRepoCloneCard(onClick = {
                pickerOpen = true
                if (myRepos.isEmpty()) loadMyRepos()
            })

            if (repos.isEmpty()) {
                LocalRepoEmptyState()
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        stringResource(R.string.label_local_copies).uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Primer.TextTertiary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.label_account_isolated), fontSize = 10.5.sp, color = Primer.TextTertiary)
                }

                BranchbaseLazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(repos) { name ->
                        val facts = repoFacts[name]
                        LocalRepoListCard(
                            name = repoNameOfKey(name),
                            // owner 优先取远端 URL（权威）；还没读到就用键里的那一段
                            owner = facts?.ownerRepo?.first ?: keyOwnerRepo(name, accountLogin).first,
                            fullName = facts?.ownerRepo?.let { "${it.first}/${it.second}" }
                                ?: keyOwnerRepo(name, accountLogin).let { "${it.first}/${it.second}" },
                            branch = facts?.branch.orEmpty(),
                            ahead = facts?.ahead ?: 0,
                            behind = facts?.behind ?: 0,
                            updatedAt = facts?.updatedAt ?: 0L,
                            host = host,
                            token = token,
                            onClick = { sheetRepo = name },
                        )
                    }
                }

                Text(
                    stringResource(R.string.note_local_cards_foot),
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
        }

        // 仓库操作弹窗
        sheetRepo?.let { name ->
            val facts = repoFacts[name]
            val keyOwner = keyOwnerRepo(name, accountLogin)
            val owner = facts?.ownerRepo?.first ?: keyOwner.first
            val fullName = facts?.ownerRepo?.let { "${it.first}/${it.second}" } ?: "${keyOwner.first}/${keyOwner.second}"
            LocalRepoActionSheet(
                repoName = name,
                owner = owner,
                fullName = fullName,
                branch = facts?.branch.orEmpty().ifBlank { "—" },
                host = host,
                token = token,
                status = sheetStatus,
                avatarVersion = avatarVersion,
                onDismiss = { sheetRepo = null },
                onOpenWorkbench = {
                    sheetRepo = null
                    enterRepo(name)
                },
                onUpdate = {
                    sheetRepo = null
                    doPull(name)
                },
                onPush = {
                    sheetRepo = null
                    page = LocalPage.PushPreview(name)
                },
                onCommit = {
                    sheetRepo = null
                    doStageCommit(name)
                },
                onUndo = {
                    sheetRepo = null
                    page = LocalPage.Undo(name)
                },
                onBranches = {
                    sheetRepo = null
                    page = LocalPage.Branches(name)
                },
                onUpstream = {
                    sheetRepo = null
                    page = LocalPage.Upstream(name)
                },
                onDelete = {
                    sheetRepo = null
                    doDeleteRequest(name)
                },
                onSeeBranchCard = {
                    sheetRepo = null
                    basicsCard = 2
                    showBasics = true
                },
                onRefreshAvatar = { avatarVersion++ },
            )
        }

        // 曲线知识弹窗
        if (showBasics) {
            GitBasicsSheet(
                onDismiss = { showBasics = false },
                onStartClone = {
                    showBasics = false
                    pickerOpen = true
                    if (myRepos.isEmpty()) loadMyRepos()
                },
                initialCard = basicsCard,
            )
        }

        // 选择仓库（整高抽屉）
        if (pickerOpen) {
            RepoPickerSheet(
                repos = myRepos,
                localNames = repos.toSet(),
                loading = loadingRepos,
                host = host,
                token = token,
                onRefresh = { loadMyRepos() },
                onPick = { repo ->
                    pickerOpen = false
                    doClone(repo.fullName)
                },
                onDismiss = { pickerOpen = false },
            )
        }

        // 删除确认
        deleteTarget?.let { name ->
            LocalRepoDeleteDialog(
                repoName = name,
                status = deleteStatus,
                onDismiss = { deleteTarget = null },
                onPushFirst = {
                    deleteTarget = null
                    doPush(name)
                },
                onDelete = {
                    deleteTarget = null
                    deleteRepo(name)
                },
            )
        }

        SnackbarHost(
            snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }

    // 拉取仓库进度弹窗：运行中不可点外部/返回键关闭（关掉不等于停止，要停就点取消）
    cloneRun?.let { run ->
        val err = cloneError
        CloneProgressDialog(
            repoFullName = run.fullName,
            state = if (err != null) {
                CloneDialogState.Failed(err)
            } else {
                CloneDialogState.Running(cloneProgress, cloneCancelling)
            },
            onCancel = {
                cloneCancelling = true
                RustBridge.gitCloneCancel()
            },
            onRetry = { doClone(run.fullName) },
            onDismiss = {
                cloneRun = null
                cloneError = null
                cloneProgress = null
                cloneCancelling = false
            },
        )
    }

}

private fun listLocalRepos(root: File): List<String> = com.branchbase.core.LocalRepos.keysIn(root)

/** 清单里的显示名：键是 `owner/repo`，行里只画仓库名（owner 在第二行）。 */
private fun repoNameOfKey(key: String): String = key.substringAfterLast('/')

/**
 * 键 → `(owner, repo)`；旧布局里没有 owner 的键（迁移没搬走的那些）回落到当前账号。
 *
 * 回落是**有据**的：本地副本按账号存放、克隆也只在「我的仓库」里选，所以旧键的 owner
 * 就是当前账号；解析不出就不给进入只会让一个能用的入口凭空消失。
 */
private fun keyOwnerRepo(key: String, fallbackOwner: String): Pair<String, String> {
    val owner = key.substringBefore('/', "")
    return if (owner.isNotBlank() && key.contains('/')) owner to key.substringAfterLast('/')
    else fallbackOwner to key
}

/**
 * 删除本地仓库前的「挽留」统计（P1-3）。
 *
 * 本地仓库目录里**没有** owner/repo，只有 git 配置里的 origin URL —— 从这里反推；
 * 任何一步拿不到（没配 origin / URL 解析不出 / 接口失败）就返回 null，
 * 页面据此**不显示**统计行 —— 宁可少一行，也不摆一串写死的假数字（本轮修掉的正是后者）。
 */
private suspend fun fetchRepoStats(remoteUrl: String?, host: String, token: String): RepoStats? {
    val (owner, repo) = parseOwnerRepo(remoteUrl ?: return null) ?: return null
    val json = RustBridge.getRepoInfo(host, token, owner, repo) ?: return null
    return parseRepoStats(json)
}

/** 从 `https://github.com/o/r(.git)` / `git@github.com:o/r.git` 取 owner/repo；解析不出返回 null。 */

/**
 * 一行本地仓库。
 *
 * 「进入」落在**仓库名**上（蓝色 = 全 App 一致的链接样式，不加新控件、不动行结构）——
 * §5 要的行重绘（名称 / 状态 / 动作按语义边界分开、外加一枚显式「进入」）留到阶段 6，
 * 这里只把入口接上，**不硬加边界**（那是用户明确否掉的做法）。
 */
// ───────────────────────── 本地分支管理 ─────────────────────────

/** 本地分支（nativeLocalBranches 的 JSON 解析结果）。 */
internal data class LocalBranch(
    val name: String,
    val isHead: Boolean,
    val upstream: String,
    val ahead: Int,
    val behind: Int,
)

private fun parseLocalBranches(json: String?): List<LocalBranch> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            LocalBranch(
                name = o.optNonNullString("name"),
                isHead = o.optBoolean("is_head", false),
                upstream = o.optNonNullString("upstream"),
                ahead = o.optInt("ahead", 0),
                behind = o.optInt("behind", 0),
            )
        }
    }.getOrDefault(emptyList())
}

/** main / master 视为受保护分支：删除入口置灰不可点。 */
private fun isProtectedBranch(name: String) = name == "main" || name == "master"

/**
 * 本地分支管理页。
 *
 * 交互约定（对齐本轮确定的规则）：
 * - 脏工作区切换：先弹确认，确认后**撤销所有改动再切换**（不做隐式 stash）
 * - 删除：当前分支不显示删除入口；main/master 置灰
 * - 新建：基于当前分支，创建后自动切换
 */
@Composable
private fun BranchesScreen(
    repoName: String,
    branches: List<LocalBranch>,
    dirtyCount: Int,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onCheckout: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCreate: (String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var confirmSwitch by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.label_branches_of_repo, repoName), onBack) { RefreshButton { onRefresh() } }

        if (dirtyCount > 0) {
            Text(
                stringResource(R.string.note_dirty_blocks_switch, dirtyCount),
                fontSize = 11.5.sp,
                color = Primer.WarningTextStrong,
                lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Primer.WarningSurface)
                    .padding(10.dp),
            )
        }
        error?.let {
            Text(
                it,
                fontSize = 12.sp,
                color = Primer.Red500,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        BranchbaseLazyColumn(Modifier.weight(1f)) {
            items(branches) { b ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = !b.isHead && !busy) {
                            if (dirtyCount > 0) confirmSwitch = b.name else onCheckout(b.name)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (b.isHead) "●" else "○",
                        fontSize = 11.sp,
                        color = if (b.isHead) Primer.Green500 else Primer.TextTertiary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                b.name,
                                fontSize = 13.5.sp,
                                fontWeight = if (b.isHead) FontWeight.SemiBold else FontWeight.Normal,
                                color = Primer.TextPrimary,
                            )
                            if (b.isHead) {
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.label_current), fontSize = 10.sp, color = Primer.Green500)
                            }
                        }
                        val meta = buildString {
                            if (b.upstream.isNotBlank()) append(b.upstream)
                            if (b.ahead > 0) { if (isNotEmpty()) append(" · "); append("↑${b.ahead}") }
                            if (b.behind > 0) { if (isNotEmpty()) append(" · "); append("↓${b.behind}") }
                        }
                        if (meta.isNotBlank()) {
                            Text(meta, fontSize = 10.5.sp, color = Primer.TextTertiary, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    if (!b.isHead) {
                        val protected = isProtectedBranch(b.name)
                        Text(
                            stringResource(R.string.action_delete),
                            fontSize = 12.sp,
                            color = if (protected) Primer.TextTertiary else Primer.Red500,
                            modifier = Modifier.clickable(enabled = !protected && !busy) { confirmDelete = b.name },
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Primer.Border, RoundedCornerShape(10.dp))
                        .clickable { showCreate = true }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.action_new_branch_plus), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.action_new_branch), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.note_new_branch_from_current),
                        fontSize = 12.sp, color = Primer.TextTertiary, lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_branch_name), fontSize = 12.sp, color = Primer.TextTertiary) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && !busy,
                    onClick = { val n = newName.trim(); showCreate = false; newName = ""; onCreate(n) },
                ) { Text(stringResource(R.string.action_create_and_switch), color = Primer.Blue500) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.confirm_delete_branch, target), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary) },
            text = {
                Text(
                    stringResource(R.string.note_delete_local_branch),
                    fontSize = 12.sp, color = Primer.TextTertiary, lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDelete(target) }) { Text(stringResource(R.string.action_delete), color = Primer.Red500) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    confirmSwitch?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmSwitch = null },
            title = { Text(stringResource(R.string.confirm_discard_first_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary) },
            text = {
                Text(
                    stringResource(R.string.confirm_discard_before_switch_body, dirtyCount),
                    fontSize = 12.sp, color = Primer.TextTertiary, lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmSwitch = null; onCheckout(target) }) {
                    Text(stringResource(R.string.action_discard_and_switch), color = Primer.Red500)
                }
            },
            dismissButton = { TextButton(onClick = { confirmSwitch = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

// ───────────────────────── 关于页 ─────────────────────────

/**
 * 关于页（**紧凑版**）：一屏看完「这是什么版本 / 是不是官方包 / 去哪儿反馈」。
 *
 * ## 旧版为什么显得空
 *
 * - 顶部把图标与文字**竖向堆叠**（80dp 图标 + 24/12/4/20 四段间距，约 150dp 只放了个 logo）；
 * - 信息行上下各 12dp 留白、行间没有分隔线，9 行版本信息占掉约 380dp；
 * - 校验结论在页面末尾又用一张独立横幅重复了一遍（横幅标题 + 说明 ≈ 70dp）；
 * - 段落间距 24 / 20 / 16 / 28 各来一次。
 * 加起来约 780dp —— 常见机型上要滑一屏半，而这一页真正要看的就是「版本 + 校验结论」。
 *
 * ## 紧凑版改了什么（内容一项没少）
 *
 * 1. **身份行**：图标 80 → 52dp，与名称同一行（名称 + 副标题右对齐成一列），
 *    右侧直接挂**校验结论胶囊** —— 结论从页尾横幅提前到第一屏第一眼；
 * 2. **信息行**：上下留白 12 → 8dp、行间补 1dp 分隔线（紧了也不会糊成一片），
 *    拆成「版本信息」「构建校验」两张卡片；
 * 3. **去重**：原独立横幅的「标题 + 说明」压成「胶囊短标签 + 一行说明」，说明并进校验卡片；
 * 4. 段落间距 24 / 20 / 16 / 28 → 统一 10dp（页尾 16dp）。
 *
 * 高度从约 780dp 降到约 590dp：常见机型**不用滚动**即可看全，
 * 版本 / 标准版本 / 构建时间 / 七位哈希 / Git 配置包 / 代码编辑器 /
 * 发布版本 / 签名校验 / 远程校验 / 校验说明 / 两个入口链接全部保留。
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("AboutScreen 进入，展示版本号与校验结果", "Compose") }
    val context = LocalContext.current
    val variant = remember { resolveReleaseVariant(context) }
    val localFingerprint = remember { signatureFingerprint(context) }
    var remoteFingerprint by remember { mutableStateOf<String?>(null) }
    var remoteChecking by remember { mutableStateOf(true) }
    // 校验说明默认收起：结论已由胶囊 + 签名/远程两行给出，这段是依据（指纹对照 / 失败原因），
    // 展开才铺开。收起态让「校验」这一段只留结论，关于页真正能一屏看完。
    var noteExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        remoteChecking = true
        remoteFingerprint = withContext(Dispatchers.IO) {
            val sig = when (variant) {
                ReleaseVariant.BETA -> fetchRemoteSignature("SunsetRNE", "Branchbase-Android", "beta", "verify/signature.txt")
                ReleaseVariant.RELEASE -> fetchLatestReleaseSignature("SunsetRNE", "Branchbase-Android")
                else -> null
            }
            sig?.let { parseSignatureFingerprint(it) }
        }
        remoteChecking = false
    }

    val state = buildVerifyState(
        variant = variant,
        localFingerprint = localFingerprint,
        remoteFingerprint = remoteFingerprint,
        checking = remoteChecking,
    )
    val copy = verifyCopy(state, stringResource(variant.labelRes), localFingerprint, remoteFingerprint)
    // 配色按状态取（绿=通过、红=不一致、蓝=进行中、琥珀=取不到远端、灰=本地编译）；
    // 底色走 Primer 的浅色块（深浅主题各自成立），描边由前景色降透明度推得，不再写死浅色 RGB
    val (fg, bg) = when (state) {
        BuildVerifyState.Checking -> Primer.Blue500 to Primer.InfoSurface
        BuildVerifyState.LocalBuild -> Primer.TextSecondary to Primer.Gray100
        BuildVerifyState.RemoteUnavailable -> Primer.WarningText to Primer.WarningSurface
        BuildVerifyState.Matched -> Primer.SuccessTextStrong to Primer.SuccessSurface
        BuildVerifyState.Mismatched -> Primer.Red500 to Primer.DangerSurface
    }
    // 语义图标牌与胶囊同一套判定：绿=通过、琥珀=取不到远端、红=不一致、灰=本地编译。
    val verifyRole = when (state) {
        BuildVerifyState.Checking -> TintRole.ACCENT
        BuildVerifyState.LocalBuild -> TintRole.NEUTRAL
        BuildVerifyState.RemoteUnavailable -> TintRole.WARNING
        BuildVerifyState.Matched -> TintRole.SUCCESS
        BuildVerifyState.Mismatched -> TintRole.DANGER
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.nav_about), onBack)
        Column(
            // weight(1f)：与顶部 SubPageHeader 同级；fillMaxSize() 会超出容器，底部内容被压住
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        ) {
            // 身份行：图标 + 名称/副标题 + 校验结论胶囊（原来结论在页尾横幅，这里第一眼就能看到）
            AboutIdentityRow(copy.chip.resolve(), fg, bg)

            // 版本信息：一行一张浮层小卡（`cardSurface` 10dp 圆角 / 2dp 阴影，卡距 4dp）。
            // 事实行用中性灰：颜色只留给「有结论」（绿/琥珀/红）与「能点」（蓝）。
            AboutRowGroup {
                AboutRow(BranchbaseIcons.Filled.Tag, TintRole.NEUTRAL, stringResource(R.string.label_engineering_version), BuildConfig.ENGINEERING_VERSION)
                AboutRow(BranchbaseIcons.Filled.ConfirmationNumber, TintRole.NEUTRAL, stringResource(R.string.label_standard_version), BuildConfig.STANDARD_VERSION)
                AboutRow(BranchbaseIcons.Filled.Schedule, TintRole.NEUTRAL, stringResource(R.string.label_build_time), BuildConfig.BUILD_TIME)
                AboutRow(BranchbaseIcons.Filled.Fingerprint, TintRole.NEUTRAL, stringResource(R.string.label_short_hash), BuildConfig.GIT_HASH)
                // Git 配置包版本来自构建期注入（app/build.gradle.kts 的 LIBGIT2_VERSION），不再写死
                AboutRow(BranchbaseIcons.Filled.Merge, TintRole.NEUTRAL, stringResource(R.string.label_git_bundle), "libgit2 ${BuildConfig.LIBGIT2_VERSION}")
                // 第三方代码编辑器痕迹：独立模块 :editor 封装，移除时删这行 + 该模块
                AboutRow(
                    BranchbaseIcons.Filled.Code,
                    TintRole.NEUTRAL,
                    stringResource(R.string.label_code_editor),
                    stringResource(R.string.label_editor_module_info, com.branchbase.editor.EditorModuleInfo.NAME, com.branchbase.editor.EditorModuleInfo.VERSION, com.branchbase.editor.EditorModuleInfo.MODULE),
                )
            }

            // 构建校验：三行原始值 + 一行结论说明（原独立横幅的去重落点）。
            // 图标取校验态本身（绿 / 琥珀 / 红），与右上角胶囊同一口径。
            AboutRowGroup {
                AboutRow(BranchbaseIcons.Filled.NewReleases, TintRole.NEUTRAL, stringResource(R.string.label_release_build), stringResource(variant.labelRes))
                AboutRow(
                    BranchbaseIcons.Filled.VerifiedUser,
                    if (variant != ReleaseVariant.UNKNOWN) TintRole.SUCCESS else TintRole.WARNING,
                    stringResource(R.string.label_signature_check),
                    if (variant != ReleaseVariant.UNKNOWN) stringResource(R.string.label_match) else stringResource(R.string.state_signature_abnormal),
                )
                AboutRow(
                    BranchbaseIcons.Filled.CloudDone,
                    verifyRole,
                    stringResource(R.string.label_remote_check),
                    when {
                        remoteChecking -> stringResource(R.string.state_checking)
                        remoteFingerprint.isNullOrBlank() -> stringResource(R.string.error_checksum_unavailable)
                        remoteFingerprint.equals(localFingerprint, ignoreCase = true) -> stringResource(R.string.label_match)
                        else -> stringResource(R.string.state_mismatch)
                    },
                )
                AboutVerifyNote(
                    text = copy.detail.resolve(),
                    fg = fg,
                    expanded = noteExpanded,
                    onToggle = { noteExpanded = !noteExpanded },
                )
            }

            // 开源协议 + 第三方声明：关于页是用户核对「这个包是什么、里面装了什么」的地方，
            // 所以声明也放在这里 —— 而不是只躺在仓库根目录（用户装的是 APK，不是仓库）。
            // 两份文件都是仓库根的真源：LICENSE（MIT）与 THIRD-PARTY-NOTICES.md（非 MIT 内容逐条列来源）
            AboutRowGroup {
                AboutRow(BranchbaseIcons.Filled.Description, TintRole.LINK, stringResource(R.string.label_open_source_license), "MIT") {
                    openExternal(context, LICENSE_URL)
                }
                AboutRow(BranchbaseIcons.Filled.Article, TintRole.LINK, stringResource(R.string.label_third_party_notices), "THIRD-PARTY-NOTICES.md") {
                    openExternal(context, NOTICES_URL)
                }
            }

            // 项目主页 + 开发交流群：关于页是用户找「去哪儿反馈」的地方，链接统一从这里出去。
            // QQ 群链接里的 authKey 会过期，所以群号也直接写在行里（过期了按号搜索即可）。
            AboutRowGroup {
                AboutRow(BranchbaseIcons.Filled.OpenInNew, TintRole.LINK, stringResource(R.string.label_project_home), "SunsetRNE/Branchbase-Android") {
                    openExternal(context, REPO_URL)
                }
                AboutRow(BranchbaseIcons.Filled.Groups, TintRole.LINK, stringResource(R.string.label_community_qq), "790735040") {
                    openExternal(context, QUN_URL)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 身份行：52dp 图标 + 名称/副标题 + 右侧校验结论胶囊。 */
@Composable
private fun AboutIdentityRow(chip: String, fg: Color, bg: Color) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 应用图标：与桌面完全一致的那枚（PackageManager 合成自适应图标两个图层；
        // 曾经的手搓近似只画 foreground + 硬编码 #0d1117，与真实图标并不一致，已移除）。
        // 紧凑版缩到 52dp 并与文字同行 —— 关于页的图标是识别用的，不需要占掉 1/5 屏。
        AppIcon(size = 52.dp, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Branchbase", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(stringResource(R.string.app_tagline), fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            chip,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(bg)
                .border(1.dp, fg.copy(alpha = 0.30f), RoundedCornerShape(9.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * 关于页的一组浮层行。
 *
 * 为什么不沿用「描边大卡 + 分隔线」：信息行本身只有一行高，大卡片把唯一的分组信号交给外框，
 * 行与行之间只能靠 1dp 灰线硬分；改成**一行一张浮层小卡**后，间距自己就是节奏 ——
 * 与账号管理页、消息页抽屉同一套语言（`cardSurface` + `TintChip`）。
 *
 * 行内上下各 2dp ⇒ 相邻卡距 4dp；组与组之间补 10dp（视觉 14dp），让「版本 / 校验 / 声明 / 入口」
 * 四段读得出来 —— 6dp 那版与卡距只差 2dp，肉眼分不出组。
 */
@Composable
private fun AboutRowGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), content = content)
}

/**
 * 一行浮层卡：语义图标牌 + 标题 + 右对齐值（给了 [onClick] 才画 `›`，值走链接蓝）。
 *
 * 图标只用三套语义色（[TintRole]）：**中性灰**=只读事实（版本号 / 构建时间 / libgit2…）、
 * **绿 / 琥珀 / 红**=校验结论（通过 / 取不到远端 / 不一致，与右上角胶囊同一套判定）、
 * **蓝**=可点入口。事实不染色，颜色只在「有结论」和「能点」的地方出现 —— 14 枚蓝牌会让
 * 颜色失去含义，分组也读不出来。
 *
 * 图标牌 18dp（默认 22dp 小一档）：本页一行只有 12.5sp 文字，22dp 的牌会把行高顶上去。
 */
@Composable
private fun AboutRow(
    icon: ImageVector,
    role: TintRole,
    title: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface(shape = shape, level = CardShadowLevel.Subtle)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon = icon, role = role, size = 18.dp, corner = 6.dp, iconSize = 11.dp)
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 12.5.sp, color = Primer.TextSecondary, maxLines = 1)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (onClick != null) Primer.Blue500 else Primer.TextPrimary,
            textAlign = TextAlign.End,
            // 标准版本号（版本-时间-哈希）与仓库全名偏长：允许折成两行，而不是截断或挤掉标题
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Text("›", fontSize = 14.sp, color = Primer.TextTertiary)
        }
    }
}

/**
 * 校验说明（原横幅的 detail）：**默认收起**，点整行展开（含右侧箭头）。
 *
 * 为什么收起：结论已经由右上角胶囊 + 「签名校验 / 远程校验」两行给出，这段只是**依据**
 * （指纹对照、取不到远端的原因）。一开始就铺开，等于让证据抢在结论前面占掉一行半，
 * 而且这一页（13 行）本来就以「一屏看完」为目标。
 *
 * 动效沿用首页「待处理」那一套：`expandVertically(spring(0.55, 420))` + 120ms 淡入 ——
 * 弹簧带过冲才读作「弹出来」，等高 tween 是生硬那一版；收起仍走 260ms tween，
 * 避免回弹把下面两张卡顶得发飘。箭头用同一颗 spring 转 180°，与展开同一拍。
 *
 * 读屏：整行是一个按钮（`角色 = Button`），`onClickLabel` 给动作（展开 / 收起），
 * `stateDescription` 给当前态（已展开 / 已折叠）—— 与首页折叠头同一套语义。
 */
@Composable
private fun AboutVerifyNote(text: String, fg: Color, expanded: Boolean, onToggle: () -> Unit) {
    // 读屏两段文案：动作（展开 / 收起）与当前态（已展开 / 已折叠），复用全局同一批资源
    val actionLabel = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand)
    val stateText = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "aboutVerifyNoteChevron",
    )
    // 它自己也是一张浮层卡：校验说明不属于「结论」，但**属于这一列的排版**。
    // 之前做成卡片外的一行小字，左缘比所有卡片内缩 10dp、上下悬在留白里 —— 全页只有它
    // 不是卡，读起来像一条走丢的链接。现在与其它行同宽同高（28dp），只是没有右值、右侧是箭头。
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(onClickLabel = actionLabel, onClick = onToggle)
            .semantics {
                role = Role.Button
                stateDescription = stateText
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(BranchbaseIcons.Filled.Info, TintRole.NEUTRAL, size = 18.dp, corner = 6.dp, iconSize = 11.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.label_verify_note), fontSize = 12.5.sp, color = Primer.TextSecondary)
            Spacer(Modifier.weight(1f))
            Icon(
                BranchbaseIcons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = Primer.TextTertiary,
                modifier = Modifier.size(16.dp).rotate(rotation),
            )
        }
        // 展开体在同一张卡里向下长：卡外的间距/圆角/阴影都不用重算，弹簧过冲也不会溢出圆角
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(120)),
            exit = shrinkVertically(animationSpec = tween(260)) + fadeOut(animationSpec = tween(150)),
        ) {
            Text(
                text,
                fontSize = 11.5.sp,
                color = fg.copy(alpha = 0.9f),
                lineHeight = 16.sp,
                // 与标题文字左缘对齐（10 内边距 + 18 图标牌 + 8 间距），不跟图标牌并排
                modifier = Modifier.fillMaxWidth().padding(start = 36.dp, end = 10.dp, bottom = 8.dp),
            )
        }
    }
}

/** 项目主页（仓库地址，同时说明只做 Android）。 */
private const val REPO_URL = "https://github.com/SunsetRNE/Branchbase-Android"

/** 开源协议全文（仓库根 `LICENSE`，MIT）。 */
private const val LICENSE_URL = "$REPO_URL/blob/main/LICENSE"

/**
 * 第三方内容声明（仓库根 `THIRD-PARTY-NOTICES.md`）。
 *
 * 逐条列出非自研内容 + 上游仓库，其中 Sora Editor（LGPL-2.1）与 libgit2（GPL-2.0 + 链接例外）
 * 是本项目里仅有的两处非 MIT —— 关于页给的是**直达入口**，真正的真源在那份文件里，
 * 不要在 UI 里另抄一份清单（抄一份就有一份会过期）。
 */
private const val NOTICES_URL = "$REPO_URL/blob/main/THIRD-PARTY-NOTICES.md"

/**
 * 开发交流 QQ 群的加群链接（群「Branchbase开发交流」· 790735040）。
 *
 * ⚠️ 链接里的 `authKey` / `data` 是腾讯签发的**会过期**的票据：过期后这个链接会失效，
 * 所以界面上把群号一并显示出来，过期了按群号搜索同样能进群。
 */
private const val QUN_URL =
    "https://qun.qq.com/universal-share/share?ac=1&authKey=pvJE5SaHMaTeBU%2BNqt2VJBfeAGY0eLg%2BGHUTz2TDjsxe0aeS3L32m6Cg0NEnMCmg" +
        "&busi_data=eyJncm91cENvZGUiOiI3OTA3MzUwNDAiLCJ0b2tlbiI6ImN4bGZ6WnBiUHVRZ0JOWFlmTVloV1R6S1o3NnIyV212RExzeTdtdUs4TVdqamVaNjR0V2xDRGJvNkI1N1RvV3ciLCJ1aW4iOiIxNTM5MDA3NDYwIn0%3D" +
        "&data=U0Umjl8BD3SwVhcezyilAhDNcA1MUL3HSJAq3dI4hCfZywecQmAbK4yqvgp-3FkggT-Sq4hqJivTho3p4TrhEQ&svctype=4&tempid=h5_group_info"

/** 用系统浏览器（或能处理该 scheme 的应用）打开外部链接；失败就静默忽略（不崩）。 */
private fun openExternal(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)),
        )
    }
}

/**
 * 仓库关系徽章（账号仓库 / 协作仓库 / 非账号仓库 / 非协作仓库）。
 *
 * 颜色按「能不能写」分档：能写的用绿色（与提交/推送入口一致），只能读的用中性灰，
 * 无权限的用红色 —— 一眼看出这个仓库我能做什么。
 */
@Composable
internal fun RepoRelationBadge(relation: RepoRelation?, modifier: Modifier = Modifier) {
    if (relation == null) return
    val (fg, bg) = when (relation) {
        RepoRelation.OWN, RepoRelation.COLLABORATOR -> Primer.SuccessText to Primer.SuccessSurface
        RepoRelation.FOREIGN -> Primer.TextTertiary to Primer.Gray150
        RepoRelation.NOT_COLLABORATOR -> Primer.Red500 to Primer.DangerSurface
    }
    Text(
        stringResource(relation.labelRes),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
