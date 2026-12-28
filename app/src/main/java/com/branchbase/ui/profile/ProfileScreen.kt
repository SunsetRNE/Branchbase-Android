package com.branchbase.ui.profile

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.AccountStore
import com.branchbase.core.AvatarCache
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.CardDrawer
import com.branchbase.uikit.CardElevation
import com.branchbase.uikit.CardSegments
import com.branchbase.uikit.CardShape
import com.branchbase.uikit.FloatCardRowHeight
import com.branchbase.uikit.FloatCardShape
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.LocalizedText
import com.branchbase.uikit.PageHeaderGap
import com.branchbase.uikit.PageHeaderPadding
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.TintTag
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.plusTop
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.LogScreen
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BACK_LOG_TAG
import com.branchbase.ui.navigation.BackStackController
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.GlassBar
import com.branchbase.ui.navigation.GlassBarItem
import com.branchbase.ui.navigation.FloatingBar
import com.branchbase.ui.navigation.NavigationShell
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.navigation.SpringCoverSwitcher
import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.ui.repository.RepoRelation
import com.branchbase.ui.repository.UserPeopleScreen
import com.branchbase.ui.repository.repoRelationOf
import com.branchbase.ui.settings.AppFrameRateScreen
import com.branchbase.ui.settings.DeviceSettingsScreen
import com.branchbase.ui.settings.GeneralSettingsScreen
import com.branchbase.ui.settings.GitProxyScreen
import com.branchbase.ui.settings.PrivilegeSettingsScreen
import com.branchbase.ui.settings.StorageSettingsScreen
import com.branchbase.ui.settings.GlassNavigationRuntime
import com.branchbase.ui.settings.LanguageScreen
import com.branchbase.ui.settings.MessageStreamScreen
import com.branchbase.ui.settings.RepoCredentialsScreen
import com.branchbase.ui.settings.ReposTabRuntime
import com.branchbase.ui.theme.Avatar
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.uikit.theme.MotionRuntime
import com.branchbase.theme.LanguageColors
import com.branchbase.uikit.theme.PlaceholderSwap
import com.branchbase.theme.Primer
import com.branchbase.theme.ProfileColors
import com.branchbase.uikit.theme.ProvideShimmer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.bubbleEnter
import com.branchbase.uikit.theme.bubbleExit
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.theme.color
import com.branchbase.uikit.theme.iconTap
import com.branchbase.uikit.theme.rememberPressFeedback
import com.branchbase.uikit.theme.skeletonBlock
import com.branchbase.theme.textColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

private const val ACTIVITY_DAY_MS = 24L * 60 * 60 * 1000

/**
 * 个人主页 Profile（对标 GitHub Profile 信息架构）。
 *
 * 概览 / 仓库 / 动态 三个主页面，由底部气泡导航栏（基础形态 ④）切换；
 * More 菜单（项目/任务/设置）收纳到手柄弹出的面板中；登出在主页右上角的浮层图标卡里。
 * 动态页的贡献图与雷达图为 🔧 本地渲染解析。
 */
@Composable
fun ProfileScreen(
    sessionJson: String,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onOpenRepo: (String) -> Unit,
    /**
     * 深链接进仓库页（个人页里的子页用）。
     *
     * 与 [onOpenRepo] 分开：那个只说得清「哪个仓库」（`owner/repo`），落点是仓库首页；
     * 「设置 → 本地仓库」的进入还要说清「去干嘛」—— 打开代码页并把 Git 面板展开到工作台
     * （[RepoDeepLink.openGitPanel]）。合成一个回调就得在这里塞一个「要不要开面板」的布尔参数，
     * 而那个意图属于深链接自己。
     */
    onOpenRepoDeepLink: (RepoDeepLink) -> Unit = {},
    /**
     * 从寄存点恢复的初始子页（例如「设置 → 账号管理」）。
     *
     * 场景：「添加账号」的登录页整屏接管时本页会被销毁，返回时重建 —— 没有它就会落在个人页主页，
     * 而用户的直觉是「回到我离开的那一页」。
     */
    initialSubPage: SubPage? = null,
    /** 消费掉初始子页后回调，宿主据此清空寄存点（否则下次进个人页会被拽回旧子页）。 */
    initialSubPageConsumed: () -> Unit = {},
    /** 初始 Tab（「首页 → 我的仓库」直达仓库列表）；null = 概览。 */
    initialTab: ProfileTab? = null,
    /** 消费掉初始 Tab 后回调，宿主据此清空寄存点。 */
    initialTabConsumed: () -> Unit = {},
    /**
     * 仓库列表**在主 Tab** 时，概览页那张「仓库」统计卡点了去哪：退出个人页、落到主界面的「仓库」Tab。
     *
     * 与 [initialTab] 互斥：列表搬走后个人页没有这一格，再在页内切 Tab 等于切到一个不存在的落点。
     */
    onOpenReposTab: () -> Unit = {},
    /**
     * 打开「本地仓库」（2026-12-24 起它是主界面的独立页，不再是个人页的子页）。
     *
     * 设置 → 存储 / 提交模式里的入口走这里：页面由宿主那一层路由渲染，压在本页之上，
     * 返回时回到调用它的这一页（存储 / 提交模式），而不是绕回个人主页。
     */
    onOpenLocalRepo: () -> Unit = {},
) {
    val loggedProfile = remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (!loggedProfile.value) {
            loggedProfile.value = true
            Logger.ui("进入个人主页", "Compose")
        }
    }
    // 共享仓库数据：个人页加载一次，Overview/Repositories 复用（避免重复请求）
    //
    // sessionJson 只解析**一次**：原先是三处各自 `JSONObject(sessionJson)`，而且都没进 remember
    // —— 这个页面每重组一次就要把整份 session 解析三遍，而它在 Main ↔ 子页切换时会反复重组。
    val session = remember(sessionJson) { runCatching { JSONObject(sessionJson) }.getOrNull() }
    val token = remember(session) {
        runCatching { session?.getJSONObject("token")?.optNonNullString("access_token") }.getOrNull() ?: ""
    }
    val host = remember(session) { session?.optNonNullString("host", "github.com") ?: "github.com" }
    var repos by remember { mutableStateOf<List<RepoItem>>(emptyList()) }
    var reposLoading by remember { mutableStateOf(true) }
    val user = remember(session) { runCatching { session?.getJSONObject("user") }.getOrNull() }
    // login 兜底顺序：session.user.login → 当前账号（多账号表）→ 空
    // （OAuth 交换的 session 原本只有 token，user 由 LoginViewModel 登录后补全）
    val accountLogin = remember { AccountStore.currentLogin(context) }
    val login = user?.optNonNullString("login")?.takeIf { it.isNotBlank() }
        ?: accountLogin.takeIf { it.isNotBlank() }
        ?: ""
    // 个人主页缓存（仓库列表 / 贡献日历 / 活动，TTL 10 分钟）
    val cacheManager = remember(context) {
        SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
    }

    /**
     * 我的仓库列表（`/user/repos`）。
     *
     * 保持原来的**单次请求**（不翻页）：翻页会让首次进入从 1 次请求变成最多 5 次，
     * 与「加缓存是为了更快」相悖。这里只做「先直出缓存 → 再回源」。
     *
     * 回源走 [PageCache.refreshDetached]（不是 [PageCache.refresh]）：这一页最常见的动作是
     * 「进来一眼就点进某个仓库」，而那样会在结果回来之前就离开、取消掉整个 effect ——
     * 旧写法下这一趟**既没写缓存也没打日志**，于是下一次进主页还是冷启动。
     */
    suspend fun loadRepos() {
        val key = if (login.isBlank()) null else PageCache.profileKey(login, "repos")

        // ① 先直出缓存（含过期数据）
        if (key != null) {
            PageCache.cachedFirst(cacheManager, key, PageCache.TYPE_PROFILE)?.let { cached ->
                parseRepos(cached, me = login).takeIf { it.isNotEmpty() }?.let {
                    repos = it
                    reposLoading = false
                }
            }
        }

        // ② 回源并写回（页面离开也照样落缓存，见 refreshDetached 的注释）
        //
        // `wentToNetwork` 只在**真的**进到 fetch lambda 时置位（与动态页贡献日历同一套做法）：
        // TTL 内 refresh 直接返回缓存、不发请求，日志不能照旧写「→ 200」—— 读日志的人会把缓存命中
        // 当成一次真实请求（2026-12-18 真机日志：59 条里绝大多数在 L1 命中后 1–8ms 就出「200」）。
        var wentToNetwork = false
        val json = if (key != null) {
            PageCache.refreshDetached(cacheManager, key, PageCache.TYPE_PROFILE) {
                wentToNetwork = true
                RustBridge.getMyRepos(host, token)
            }
        } else {
            wentToNetwork = true
            RustBridge.getMyRepos(host, token)?.takeIf { !it.startsWith("ERROR:") }
        }
        json?.let { repos = parseRepos(it, me = login) }
        Logger.net(
            "GET /user/repos → " + when {
                json == null -> "失败/空"
                !wentToNetwork -> "缓存未过期，零请求（${repos.size} 个仓库）"
                else -> "200（${repos.size} 个仓库）"
            },
            "GitHubAPI",
        )
    }

    // Tab 保活 ⇒ `LaunchedEffect(Unit)` 只跑一次；挂上「重新可见」的 effect，
    // 切回个人页时重新校验仓库列表（`loadRepos` 内部 cachedFirst → refresh，TTL 10 分钟内不联网）。
    // 可见性只在 effect 里读，切页不会让个人页重组。
    PageResumeEffect {
        loadRepos()
        reposLoading = false
    }
    val name = user?.optNonNullString("name")?.takeIf { it.isNotBlank() }
    val avatarUrl = user?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() }
    val bio = user?.optNonNullString("bio")?.takeIf { it.isNotBlank() }
    val followers = user?.optLong("followers") ?: 0L
    val following = user?.optLong("following") ?: 0L
    val publicRepos = user?.optLong("public_repos") ?: 0L

    // `rememberSaveable`：设置是 Tab 之后，「设置 → 账号管理」被系统回收再恢复时，
    // 栈（下面那行）恢复成账号页、Tab 也得跟着回到设置 —— 否则返回键弹栈后落在概览。
    var tab by rememberSaveable { mutableStateOf(ProfileTab.Overview) }
    // 「主 Tab 显示仓库列表」（设置 → 默认行为管理）：开着时列表住在主界面，个人页不再有这一格。
    val reposOnMainTab by ReposTabRuntime.enabled.collectAsState()
    // 开关刚被打开（或宿主仍带着旧的 initialTab 进来）时别停在一个没有入口的 Tab 上 —— 落回概览。
    LaunchedEffect(reposOnMainTab) {
        if (reposOnMainTab && tab == ProfileTab.Repositories) tab = ProfileTab.Overview
    }
    // 宿主带过来的初始 Tab（「首页 → 我的仓库」）：只生效一次，消费后由宿主清空。
    LaunchedEffect(initialTab) {
        initialTab?.let {
            tab = it
            initialTabConsumed()
        }
    }
    // 悬浮玻璃导航栏（设置 → 外观）：与主界面、仓库页**同一个开关、同一份运行时状态**，
    // 开关一动这里立刻跟着换栏，不需要退出重进。
    val glassNavigation by GlassNavigationRuntime.enabled.collectAsState()
    // 子页返回栈（唯一真源）：空栈 = 个人主页；push = 进子页，pop = 返回上一层。
    //
    // 之前是单个 `remember { mutableStateOf(SubPage?) }` + 写死的返回目标：
    // 设置 → 提交模式 → Git 代理，在 Git 代理按返回会跳回设置，而不是刚才的提交模式。
    // 用栈之后「从哪来」由历史回答，页面不用再为每一对父子关系各写一份返回目标。
    //
    // 初始深链接（例如「设置 → 账号管理」）按层级补出设置页，保持原来「返回先回设置」的路径。
    // `rememberSaveable`：添加账号这类整屏接管会销毁本页子树，恢复时要能回到同一层。
    val subPageStack = rememberSaveable(saver = BackStackController.saver(SubPageSaver)) {
        BackStackController(initialProfileStack(initialSubPage))
    }

    // 一次性落点（寄存点 / 仓库对比页的 0 文件入口）：消费后回调宿主清空，避免下次又被拽回来。
    //
    // 必须**显式覆盖**返回栈：`rememberSaveable` 恢复出来的旧历史优先于初始化参数，
    // 不覆盖的话「设置 → 账号管理」这类深链接会被上次停留的子页顶掉。
    LaunchedEffect(initialSubPage) {
        initialSubPage?.let { page ->
            subPageStack.resetTo(initialProfileStack(page))
            // 设置的下级页（账号管理 / 提交模式…）深链接进来时，底层 Tab 跟着落在「设置」——
            // 返回键弹栈后回到的是设置页，而不是概览。返回栈已经显式覆盖了，Tab 也要显式覆盖
            // （`rememberSaveable` 恢复出来的旧 Tab 同样优先于这次深链接）。
            profileTabForSubPage(page)?.let { tab = it }
            Logger.ui("个人页恢复子页：${page.label}", "Compose")
            initialSubPageConsumed()
        }
    }

    /** 进子页（压栈）。 */
    fun openSubPage(page: SubPage) {
        subPageStack.push(page)
    }

    /** 返回上一层（系统返回 / 左上角箭头）。 */
    fun backSubPage() {
        // 670：返回操作自己留痕 —— 慢帧注脚只说「进了哪一页」，不说「怎么退回来的」。
        Logger.ui("返回 · 子页退栈", BACK_LOG_TAG)
        subPageStack.pop()
    }

    /** 回到个人主页（一级子页 / 编辑完成）。 */
    fun backToMain() {
        subPageStack.clear()
    }

    val subPage: SubPage? = subPageStack.current

    // 右上角登出卡的二次确认：点一下**只开确认框**，不直接执行（破坏性动作必须过确认）。
    var confirmLogout by remember { mutableStateOf(false) }

    // 唯一路由：子页栈（depth>0）或主页三 Tab（depth=0）。
    // 原来是 `if (currentSubPage != null) { when(...); return }` —— 状态一变整棵树换掉、无过渡；
    // 现在交给 PageSwitcher：进子页从右滑入、返回向右滑出，主页三个 Tab 之间淡入淡出。
    val route: ProfileRoute = subPage?.let { ProfileRoute.Sub(it, depth = subPageStack.depth) } ?: ProfileRoute.Main

    // 子页面跳转时拦截系统返回，**逐层退回**（不是一律回主页）：
    // 设置的下级页（关于 / 日志 / 通知设置 / 翻译 / 账号 / 提交模式 / 仓库凭据）压在
    // 「设置」Tab 之上，返回弹栈后回到设置 Tab；一级子页（项目 / 任务 / 编辑资料）弹栈后回到原来的 Tab。
    // 曾经这里写死 `subPage = null` —— 页面左上角返回是回设置、系统返回键却直接跳回个人页，
    // 同一个返回意图给出两个结果（返回键跳层）。
    // 现在返回交给返回栈：`pop()` 弹一层，栈空就是个人主页；
    // 层级（[subPageDepth]）只决定「深链接进来时底层 Tab 落在哪」（[profileTabForSubPage]）。

    /**
     * 返回缓存：当前页按返回会依次落到的页（近的在前）。
     *
     * 子页栈就是真实返回栈：弹一层回到上一层，栈空回到个人主页。每一层带它当初的栈深
     * （`depth` 决定切换方向），所以连推两级再退回时两层都还在组合里。
     */
    val backCache: (ProfileRoute) -> List<ProfileRoute> = { current ->
        val pages = subPageStack.snapshot()
        when (current) {
            ProfileRoute.Main -> emptyList()
            is ProfileRoute.Sub -> if (pages.lastOrNull() == current.page) {
                pages.dropLast(1).asReversed().mapIndexed { i, page ->
                    ProfileRoute.Sub(page, depth = pages.size - 1 - i)
                } + ProfileRoute.Main
            } else {
                listOf(ProfileRoute.Main)
            }
        }
    }

    // 底部气泡导航栏由 [NavigationShell] 持有（**不在**下面的 PageSwitcher 里）：
    // 放进切换器里的话，切 Tab 会被同级动效连着整条栏一起播（2026-09 之前那 2% 垂直位移就是这样
    // 把「切页面时导航栏上下跳」带出来的：旧栏上移、新栏上浮、两栏错位叠着）。
    NavigationShell(
        bar = {
            // 同一个组合函数两种材质：`glass = true` 走液态玻璃胶囊，否则走实心悬浮胶囊 ——
            // 两者都接共用实现（GlassBar / FloatingBar）。栏里只有主项：⋮ 手柄与 More 面板已随
            // 项目 / 任务 / 设置各自搬走而删除。
            ProfileNavigationBar(
                selected = tab,
                onSelect = { tab = it; Logger.ui("切换到「${it.logLabel}」", "Compose") },
                glass = glassNavigation,
                // 列表搬去主 Tab 时这一格不在个人页出现（同一能力只在一处）
                tabs = ProfileTab.entries.filter { it != ProfileTab.Repositories || !reposOnMainTab },
            )
        },
        // 只有个人主页有底部导航；设置 / 任务等子页都是全屏页
        barVisible = route is ProfileRoute.Main,
        // 侧滑返回时跟着露出来的栏：一级子页的上一页就是个人主页
        barVisibleBelow = route is ProfileRoute.Sub && subPageStack.depth == 1,
        modifier = Modifier.fillMaxSize(),
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            PageSwitcher(
                state = route,
                onBack = { backSubPage() },
                modifier = Modifier.fillMaxSize(),
                label = "profile-page",
                // 返回缓存（708）：返回时上一页原地变当前页，不再从零组合（见 PageBackCache.kt）。
                backCache = backCache,
            ) { r ->
                when (r) {
                    is ProfileRoute.Sub -> when (r.page) {
                        SubPage.Projects -> ProjectsScreen(sessionJson, onBack = { backSubPage() })
                        SubPage.About -> AboutScreen(onBack = { backSubPage() })
                        SubPage.Log -> LogScreen(onBack = { backSubPage() })
                        SubPage.General -> GeneralSettingsScreen(onBack = { backSubPage() }, onOpenDefaultBehavior = { openSubPage(SubPage.DefaultBehavior) }, onOpenTheme = { openSubPage(SubPage.Theme) }, onOpenLanguage = { openSubPage(SubPage.Language) }, onOpenTranslate = { openSubPage(SubPage.Translate) }, onOpenCommitMode = { openSubPage(SubPage.CommitMode) }, onOpenMessageStream = { openSubPage(SubPage.MessageStream) }, onOpenFrameRate = { openSubPage(SubPage.AppFrameRate) })
                        SubPage.Storage -> StorageSettingsScreen(onBack = { backSubPage() }, onOpenLocalRepo = onOpenLocalRepo, onOpenLanguage = { openSubPage(SubPage.Language) })
                        SubPage.Device -> DeviceSettingsScreen(onBack = { backSubPage() })
                        SubPage.Privilege -> PrivilegeSettingsScreen(onBack = { backSubPage() }, onOpenUpdate = { openSubPage(SubPage.Update) })
                        SubPage.Translate -> TranslateSettingsScreen(onBack = { backSubPage() })
                        SubPage.Tasks -> com.branchbase.ui.task.TaskScreen(onBack = { backSubPage() })
                        // onAdd 不再接 onLogout：那等于「点添加账号就把自己登出」。新增流程由
                        // 账号页自己用 LoginViewModel.addAccount() 触发（它持有同一实例的 viewModel），
                        // 这里的 onAdd 只留给宿主做别的钩子。
                        // ⚠️ 必须写成**单行**：SettingsSpecTest 会断言「二级页的返回目标与路由同一行」，
                        //    那是防止返回目标与路由走散的既有约定，别为了排版拆行。
                        SubPage.DefaultBehavior -> DefaultBehaviorScreen(onBack = { backSubPage() })
                        // 应用内消息流：从通用页深入，返回弹回通用页（单行写法，见上面 DefaultBehavior 的提醒）。
                        SubPage.MessageStream -> MessageStreamScreen(onBack = { backSubPage() })
                        // 应用帧率：从通用页深入，返回弹回通用页（单行写法，见上面 DefaultBehavior 的提醒）。
                        SubPage.AppFrameRate -> AppFrameRateScreen(onBack = { backSubPage() })
                        SubPage.Accounts -> AccountsScreen(onBack = { backSubPage() }, onAdd = {})
                        SubPage.CommitMode -> CommitModeScreen(onBack = { backSubPage() }, onOpenLocalRepo = onOpenLocalRepo, onOpenGitProxy = { openSubPage(SubPage.GitProxy) })
                        // 它从提交模式深入，返回弹回**实际上一层**（通常是提交模式），
                        // 而不是写死回设置（issue #3 P1-11 的「CommitMode→GitProxy 跳层」）。
                        SubPage.GitProxy -> GitProxyScreen(onBack = { backSubPage() })
                        SubPage.Language -> LanguageScreen(onBack = { backSubPage() })
                        SubPage.Theme -> com.branchbase.ui.settings.ThemeScreen(onBack = { backSubPage() })
                        SubPage.Update -> com.branchbase.ui.update.UpdateSettingsScreen(onBack = { backSubPage() })
                        // 返回目标不写死：弹到设置页（本页 depth = 2；栈里通常就有设置）。
                        // 与系统返回键同一条规则（规范 §3.1）
                        SubPage.RepoCredentials -> RepoCredentialsScreen(onBack = { backSubPage() })
                        SubPage.EditProfile -> ProfileEditScreen(sessionJson, onBack = { backSubPage() }, onSaved = { backToMain() })
                        // 关注者 / 正在关注：一级子页，返回弹回个人主页（空栈）
                        SubPage.Followers -> UserPeopleScreen(sessionJson, following = false, onBack = { backSubPage() })
                        SubPage.Following -> UserPeopleScreen(sessionJson, following = true, onBack = { backSubPage() })
                    }

                    ProfileRoute.Main -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Primer.BackgroundPrimary)
                            // 底部「手势条」内边距由栏自己负责（见 ProfileBubbleNavigationBar），
                            // 这里只管状态栏 —— 两处都取会叠成两层
                            .statusBarsPadding(),
                    ) {
                        // 顶部导航：统一顶栏（返回小卡 + 标题小卡），**浮在内容之上、背后不画底色** ——
                        // 列表滚起来从卡片底下穿过去。标题说的是「这一格是什么」：设置 Tab 上是「设置」，
                        // 其余 Tab 是「个人」—— 用户名原先占着这个位置，但它是账号名不是页面名，
                        // 与内容区里那一大个用户名重复。
                        PageHeaderScaffold(
                            title = if (tab == ProfileTab.Settings) stringResource(R.string.nav_settings) else stringResource(R.string.profile_title),
                            onBack = onBack,
                            backLabel = stringResource(R.string.action_back),
                            // 项目 / 任务 / 登出：右上角的浮层图标卡（与返回卡同一套卡面），不再住在 More 面板里
                            actions = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProfileProjectsButton(onClick = { openSubPage(SubPage.Projects) })
                                    Spacer(Modifier.width(PageHeaderGap))
                                    ProfileTasksButton(onClick = { openSubPage(SubPage.Tasks) })
                                    Spacer(Modifier.width(PageHeaderGap))
                                    ProfileLogoutButton(onClick = { confirmLogout = true })
                                }
                            },
                        ) { pv ->
                            // 内容（随底部气泡导航栏切换）铺满整块：顶栏让出的高度由 pv 交给各页的列表，
                            // 滚起来从顶栏小卡底下穿过去。
                            // 切 Tab 的动效只作用在这里：顶部导航与底部导航栏都不参与（壳子不动）
                            //
                            // 三枚 Tab 之间也走**弹簧覆盖**（与主界面首页 ⇄ 消息同一套 `CoverMotion`）：
                            // 底部导航的每一枚都是「左右并列的一个世界」，不是同一页里的筛选。
                            // 原来是 fade-through，中段那 110ms 空白读作「卡了一下」——
                            // 用户的原话是「三个页面切换动画比较生硬」。
                            //
                            // ⚠️ 覆盖要求**每一层都不透明**：下面那页会从上层卡片之间的空隙里透出来。
                            // 这三页自己都没铺底色（底一直是外层容器画的），所以这一层自己补。
                            SpringCoverSwitcher(
                                state = tab,
                                order = { it.ordinal },
                                modifier = Modifier.fillMaxSize(),
                                label = "profile-tab",
                            ) { t ->
                                Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
                                    when (t) {
                                        ProfileTab.Overview -> ProfileOverview(
                                            login, name, avatarUrl, bio, followers, following, publicRepos, repos, reposLoading, onOpenRepo,
                                            onEdit = { openSubPage(SubPage.EditProfile) },
                                            onOpenFollowers = { openSubPage(SubPage.Followers) },
                                            onOpenFollowing = { openSubPage(SubPage.Following) },
                                            // 仓库卡只切 Tab，不新开页：同一份仓库列表已经在下一页里了；
                                            // 列表搬去主 Tab 时那一格不在本页，改为交给宿主落到主界面的「仓库」Tab
                                            onOpenRepositories = {
                                                if (reposOnMainTab) onOpenReposTab() else tab = ProfileTab.Repositories
                                            },
                                            contentPadding = pv,
                                        )
                                        ProfileTab.Repositories -> ProfileRepositories(repos, reposLoading, onOpenRepo, contentPadding = pv)
                                        ProfileTab.Activity -> ProfileActivity(host, token, login, onOpenRepo, contentPadding = pv)
                                        // 设置是 Tab，不是子页：它自己没有返回头（顶栏标题就是「设置」），
                                        // 也没有登出行（登出在顶栏右上角的图标卡里，二次确认走 ProfileLogoutDialog）。
                                        // ⚠️ 必须写成**单行**：`SettingsSpecTest` 会从这一行反推「设置开了哪些二级页」。
                                        ProfileTab.Settings -> SettingsScreen(onOpenGeneral = { openSubPage(SubPage.General) }, onOpenStorage = { openSubPage(SubPage.Storage) }, onOpenDevice = { openSubPage(SubPage.Device) }, onOpenPrivilege = { openSubPage(SubPage.Privilege) }, onOpenAccounts = { openSubPage(SubPage.Accounts) }, onOpenRepoCredentials = { openSubPage(SubPage.RepoCredentials) }, onOpenUpdate = { openSubPage(SubPage.Update) }, onOpenLog = { openSubPage(SubPage.Log) }, onOpenAbout = { openSubPage(SubPage.About) }, contentPadding = pv)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 登出的二级确认（放在切换器外面：它是主页右上角那颗卡的确认框，不属于任何一页的内容）。
            if (confirmLogout) {
                ProfileLogoutDialog(
                    login = login,
                    onDismiss = { confirmLogout = false },
                    onSignOut = {
                        confirmLogout = false
                        onLogout()
                    },
                    onSwitchAccount = {
                        confirmLogout = false
                        openSubPage(SubPage.Accounts)
                    },
                )
            }
        }
    }
}

/**
 * 个人页路由。
 *
 * 层级：主页（0：概览 / 仓库 / 动态 / 设置四个 Tab）→ 子页（1：项目 / 任务 / 编辑资料，以及
 * 设置开的关于 / 日志 / 通知设置 / 沉浸式翻译 / 账号 / 提交模式 / 仓库凭据）→
 * 更深一层（2：提交模式 → Git 代理）。
 * 「设置」本身是 Tab 不是子页，所以「设置 → 关于」是推进，「关于 → 设置」是返回，方向都对得上用户的操作。
 */
private sealed interface ProfileRoute : PageLevel {

    /**
     * 个人主页（四个 Tab）。
     *
     * **刻意不带「当前 Tab」**：Tab 是内容区自己的维度（内容区那层 [SpringCoverSwitcher] 渲染），
     * 不是换页。塞进路由的话切 Tab 就等于换路由，外层 [PageSwitcher] 会把整块内容连
     * 导航栏一起播位移 + 交叉淡入（内层还会再播一次）—— 那是「导航栏上下跳」的来源。
     */
    data object Main : ProfileRoute {
        override val depth: Int get() = 0
    }

    data class Sub(
        val page: SubPage,
        /**
         * 在返回栈里的深度（1 = 子页，2 = 子页里再开的一层…）。
         *
         * 用**栈深**而不是 `subPageDepth(page)`：同为 depth 2 的「提交模式 → Git 代理」
         * 也要有前进 / 返回的位移方向；按语义层级算的话两者相等，退回时会播成同级淡化，
         * 看起来像「换了一页」而不是「退回上一层」。
         */
        override val depth: Int = subPageDepth(page),
    ) : ProfileRoute
}

/**
 * [SubPage] 在 Bundle 里的表示：只存 `name`。
 *
 * 不存 `ordinal`：枚举顺序一变，旧 Bundle 恢复出来就是另一个页面（规范 §8.2 同一条理由）。
 */
private val SubPageSaver: Saver<SubPage, Any> = Saver(
    save = { it.name },
    restore = { saved ->
        (saved as? String)?.let { name -> SubPage.entries.firstOrNull { it.name == name } }
    },
)

/**
 * 初始子页 → 返回栈的初始内容（纯函数，便于单测）。
 *
 * 只有它自己：返回 = 弹栈，栈空就是个人主页。「设置」是 Tab 不是子页，
 * 所以深链接落进「账号管理」时不再往栈里补一层设置页 —— 底层 Tab 直接落在设置（[profileTabForSubPage]）。
 */
internal fun initialProfileStack(page: SubPage?): List<SubPage> = listOfNotNull(page)

/**
 * 哪些子页住在「设置」下面（唯一的登记处）。
 *
 * 「从哪来」由返回栈回答（弹一层；栈空 = 回到个人主页，Tab 停在哪由 [ProfileScreen] 的 `tab` 决定），
 * 层级不再决定返回目标。它只剩一个用途：深链接直接落进这些页时（设置 → 账号管理），
 * 底层 Tab 要落在「设置」而不是概览（[profileTabForSubPage]）。
 */
internal fun subPageDepth(page: SubPage): Int = when (page) {
    SubPage.About, SubPage.Log, SubPage.General, SubPage.Storage,
    SubPage.Device, SubPage.Privilege, SubPage.Translate, SubPage.Accounts, SubPage.CommitMode,
    SubPage.GitProxy, SubPage.RepoCredentials, SubPage.Language, SubPage.Theme,
    SubPage.DefaultBehavior, SubPage.MessageStream, SubPage.AppFrameRate,
    SubPage.Update,
    -> 2

    // ⚠️ `else -> 1` 是**默认，不是许可证**：任何从「设置」里打开的页都必须显式列在上面，
    // 否则它会静默地变成「和个人主页同级」—— 深链接直接落进它时，底层 Tab 停在概览，
    // 返回键弹栈后跳回概览（跳过设置）。
    // 「默认行为管理」就这么漏了一版（2026-11-29 用户报「动画没统一 + 返回回资料页」）。
    // `SettingsSpecTest` 里现在有一条**从路由反推**的钉子盯着它：新增二级页漏登记会直接红。
    else -> 1
}

/**
 * 深链接落进某个子页时，底层 Tab 该落在哪（纯函数，便于单测）。
 *
 * 设置是底栏的一个 Tab，它开的页（账号 / 提交模式 / 主题…）压在 Tab 之上；
 * 深链接直接落进这些页时（设置 → 账号管理）Tab 要在「设置」，返回键弹栈后才回到设置而不是概览。
 * 其余子页（项目 / 任务 / 编辑资料 / 关注者…）从哪个 Tab 进来都行，不改 Tab（返回 `null`）。
 */
internal fun profileTabForSubPage(page: SubPage?): ProfileTab? =
    if (page != null && subPageDepth(page) >= 2) ProfileTab.Settings else null

/**
 * 底部导航的主项（声明次序 = 屏幕上的左右次序）。
 *
 * [labelRes] 是**显示**文案，跟随界面语言；[logLabel] 是**日志**专用的中文名。
 * 两者不能合并：日志按约定固定中文（`tools/perf/frame-baseline.py` 的段落分类
 * 直接匹配这些中文词），界面语言一换，日志侧的分析脚本就会失配。
 */
enum class ProfileTab(@StringRes val labelRes: Int, val logLabel: String, val icon: ImageVector) {
    Overview(R.string.profile_tab_overview, "概览", BranchbaseIcons.Filled.Person),
    Repositories(R.string.profile_tab_repositories, "仓库", BranchbaseIcons.Filled.Folder),
    Activity(R.string.profile_tab_activity, "动态", BranchbaseIcons.Filled.Timeline),
    Settings(R.string.nav_settings, "设置", BranchbaseIcons.Filled.Settings),
}

// ───────────────────────── Overview 页 ─────────────────────────

@Composable
private fun ProfileOverview(
    login: String,
    name: String?,
    avatarUrl: String?,
    bio: String?,
    followers: Long,
    following: Long,
    publicRepos: Long,
    repos: List<RepoItem>,
    loading: Boolean,
    onOpenRepo: (String) -> Unit,
    onEdit: () -> Unit,
    /**
     * 三张统计卡的落点。
     *
     * 决策：卡片是**按钮**，不是装饰 —— 点下去必须有目的地，否则三个「能按但没反应」的
     * 卡比一行纯文字更糟（按下去有涟漪、松手什么也没发生，读作 App 卡了）。
     * 关注者 / 正在关注各开一页列表（`UserPeopleScreen`），仓库卡切到本页的「仓库」Tab。
     */
    onOpenFollowers: () -> Unit,
    onOpenFollowing: () -> Unit,
    onOpenRepositories: () -> Unit,
    /** 顶栏让出的顶部留白（宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val pinnedRepos = repos.sortedByDescending { it.stars }.take(4)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 长按头像强制刷新后 +1，驱动 Avatar 重读本地缓存
    var avatarTick by remember { mutableIntStateOf(0) }

    BranchbaseLazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
        // 用户信息
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Avatar(
                        url = avatarUrl,
                        login = login,
                        size = 64.dp,
                        version = avatarTick,
                        // 长按头像 → 强制重新拉取（网页端换头像后手动刷新）。
                        // 用 iconTap（而非 combinedClickable）：clip 必须在点击节点之前，否则反馈是方的
                        modifier = Modifier.iconTap(
                            onClick = {},
                            onLongClick = {
                                scope.launch {
                                    val ok = AvatarCache.refresh(context, login, avatarUrl)
                                    if (ok) {
                                        avatarTick++
                                        Toast.makeText(context, context.getString(R.string.toast_avatar_refreshed), Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.error_refresh_failed_network), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        ),
                    )
                    Spacer(Modifier.width(14.dp))
                    // weight(1f)：名字列吃掉「头像与编辑卡之间」的全部宽度 ——
                    // 不写的话，长名字会把右上角的小卡挤出屏幕（Row 里定长元素先占位、剩余才给可伸缩的）。
                    Column(Modifier.weight(1f)) {
                        Text(name ?: login, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
                        Spacer(Modifier.height(2.dp))
                        Text("@$login", fontSize = 16.sp, fontWeight = FontWeight.Light, color = Primer.TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    // 编辑资料：右上角的小号浮层卡（决策②：从通宽按钮挪到头部右侧，缩到一行字的高度）
                    FloatingCardButton(
                        onClick = onEdit,
                        shape = EditProfileCardShape,
                        level = CardShadowLevel.Subtle,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.action_edit_profile), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Primer.TextPrimary)
                    }
                }
                if (bio != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(bio, fontSize = 14.sp, color = Primer.TextSecondary, lineHeight = 20.sp)
                }
                Spacer(Modifier.height(10.dp))
                // 三张统计卡：一项一张浮层卡（决策③），各自点开自己的落点（决策①：不留死按钮）
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatCard(followers, stringResource(R.string.label_followers_list), onOpenFollowers, Modifier.weight(1f))
                    StatCard(following, stringResource(R.string.label_following_list), onOpenFollowing, Modifier.weight(1f))
                    StatCard(publicRepos, stringResource(R.string.profile_tab_repositories), onOpenRepositories, Modifier.weight(1f))
                }
            }
        }
        // 热门仓库
        item {
            SectionTitle(stringResource(R.string.label_popular_repos))
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (loading) {
                    // 骨架屏：结构和尺寸与 [RepoCard] 一一对应（同 6dp 圆角 / 同边框 / 同 12dp 内边距）。
                    // 原先是「加载中…」一行灰字：卡片的真实高度要等数据回来才知道，内容到达时整段往下跳一次。
                    // ProvideShimmer 只包一层 —— 三张卡共用一条微光动画（见 ui/theme/Motion.kt）。
                    ProvideShimmer {
                        repeat(PROFILE_REPO_SKELETON_COUNT) { RepoCardSkeleton() }
                    }
                } else if (pinnedRepos.isEmpty()) {
                    Text(stringResource(R.string.state_no_pinned_repos), fontSize = 13.sp, color = Primer.TextTertiary)
                } else {
                    pinnedRepos.forEach { repo -> RepoCard(repo, onClick = { onOpenRepo(repo.fullName) }) }
                }
            }
        }
    }
}

/** 编辑资料卡的圆角：比统计卡的 12dp 小一档 —— 它只有一行字高，同半径会读成「胶囊」。 */
private val EditProfileCardShape: Shape = RoundedCornerShape(9.dp)

/**
 * 一张统计卡：**数字与名称同一行**的矮卡（`4 关注者`），整张卡是点击目标。
 *
 * 为什么换形态：两行版（数字在上、名称在下）无论怎么压，卡里始终有「上下两段 +
 * 行间空隙」三截，压到 42dp 后两截字挤在一起、留白又没地方去，读起来就是那条
 * 「奇奇怪怪」的细长条。同一行之后卡片只剩一行字的高度（36dp），比例恢复正常：
 * 数字是被扫视的一层，名称跟在后面当注释，中间不再有第二段基线。
 *
 * 基线对齐（[alignByBaseline]）而不是 `CenterVertically`：16sp 与 11sp 居中对齐时，
 * 小字的视觉重心会偏高（字面底部对不上），一行里看起来像名称「浮」在数字上面。
 *
 * 36dp 低于 Android 的 48dp 触控建议，这里接受：卡宽约 110dp，落点远大于方形 48dp，
 * 三张卡之间还留了 6dp 间距。再小就只剩「3 个数字一行」——那不值得做成按钮。
 */
@Composable
private fun StatCard(
    count: Long,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingCardButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 36.dp),
        // 左右 8dp：同一行放两段字，不再需要上下留白（上面只剩一行字的高度）
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                count.toString(),
                modifier = Modifier.alignByBaseline(),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
                maxLines = 1,
            )
            Text(
                label,
                modifier = Modifier.alignByBaseline(),
                fontSize = 11.sp,
                color = Primer.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, sub: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
        Spacer(Modifier.weight(1f))
        if (sub != null) {
            Text(sub, fontSize = 12.sp, color = Primer.Blue500)
        }
    }
}

// ───────────────────────── Repositories 页 ─────────────────────────

/**
 * 仓库页顶部两枚**浮层小卡**共用的一行高度：32dp。
 *
 * 旧搜索框是 36dp 的灰底（`Gray150` + 纯黑描边），没有卡片、也没有落点；换成浮层卡后
 * 阴影与圆角已经承担了「这是一块可操作的面」，高度就能再收 4dp，横向内边距从 12dp 收到 9dp。
 * 这一行省下的高度与留白全给下面的仓库列表 —— 一屏能多看见一张卡。
 */
private val RepoFilterRowHeight = FloatCardRowHeight

/** 头部浮层的上边呼吸：与列表卡的卡距同为 6dp。 */
private val RepoHeaderTopGap = 6.dp

/**
 * 头部浮层让掉的竖向高度 = 上边 6dp + 搜索卡 32dp + 下边 6dp。
 *
 * 列表拿它做 `contentPadding.top`：**第一次进来**第一张卡正好落在浮层下面、一张都不被遮；
 * **滚动起来**则从浮层底下穿过去（见 [ProfileRepositories] 的「头部是浮层」）。
 */
private val RepoHeaderContentPadding =
    PaddingValues(top = RepoHeaderTopGap + RepoFilterRowHeight + 6.dp)

/** 搜索行（展开态）与列表共用的左右边距：14dp。 */
private val RepoRowInset = 14.dp

/** 搜索行里两枚卡的卡距：展开态 6dp（与列表卡距同），收起态 8dp（与顶栏卡距同）。 */
private val RepoRowGap = 6.dp
private val RepoRowCollapsedGap = 8.dp

/** 收起态的左边距 = 顶栏左边距 12dp + 标题卡实测宽度 + 顶栏卡距 8dp（`PageHeaderCards` 的口径）。 */
private val RepoRowCollapsedStartGap = 8.dp

/**
 * 单行浮层小卡的圆角：**9dp**，比页面卡片的 12dp 小一档。
 *
 * 沿用 1.4.84「编辑资料」那颗小卡的结论：只有一行字高的卡用 12dp 会读成胶囊，9dp 才还是「一张卡」。
 *
 * ## 阴影必须与列表卡同层（[CardElevation]）
 *
 * 1.4.88 第一版给这两枚小卡用了 3dp。真机上「头部 ↔ 列表」的交界处立刻读出一条**悬空灰带**：
 * 3dp 的阴影尾（约 5.5dp）够不到 8dp 外的第一张仓库卡，于是阴影整条摊在空白上、下面还剩 2dp 纯白，
 * 而每张卡自己的顶边又是白压白（看不见）—— 全页只有这一处接缝「没有接住者」，读作断层。
 * 另外 3dp 与 4dp 的光晕半径差约 2dp，列表看起来比头部宽一点点，左右各出现一道台阶。
 * 现在两枚小卡走 [CardElevation]，卡距也收到与列表卡一致（6dp）：接缝的读法与「卡与卡之间」同构。
 */
private val RepoMiniCardShape: Shape = FloatCardShape

/**
 * 顶栏宿主（[ProfileRepositories] 的 [header]）拿到的两样东西。
 *
 * - [onTitleWidth]：标题卡**实测宽度**的回报口，宿主转给顶栏组件（收起态的搜索行按它算左边距）。
 * - [progress]：搜索行的折叠进度（0 = 展开，1 = 收进顶栏），给顶栏里跟着一起收缩的东西用
 *   （来源切换槽）。只在量阶段读。
 *
 * 为什么合成一个对象而不是给 header 两个参数：两个参数的函数类型在调用点没法用尾随 lambda 写
 * （`header { … }` 会把 lambda 绑到最后一个参数上），合成一个就没有这个坑。
 */
internal class RepoHeaderScope(
    val onTitleWidth: (Int) -> Unit,
    val progress: () -> Float,
)

/**
 * 「仓库」Tab：**搜索是浮层卡、语言筛选收进浮窗**。
 *
 * 个人页的「仓库」Tab 与主界面的「仓库」Tab（[MyReposTab]）**共用这一份**：
 * 「主 Tab 显示仓库列表」开着时它由主界面渲染、个人页那枚 Tab 不出现；关掉时回到个人页。
 *
 * ## 这一版改了什么（1.4.88）
 *
 * | 原状 | 现在 | 为什么 |
 * |---|---|---|
 * | 36dp 灰底搜索框，里面只有一行占位文字（点了没反应） | 32dp 浮层卡 + 真输入框（名称 / 全名 / 描述，大小写不敏感） | 搜索框占着这页最显眼的位置却不能搜，是唯一「看着能用、其实不能用」的东西 |
 * | 五个语言胶囊平铺在搜索框下面，恒定占一整行 | 收进抽屉：浮层卡分段控件（全部 / 应用 / 脚本 / 底层）+ 浮层卡语言列表 | 语言只是**一个**筛选维度，不该和搜索框平级吃一整行；抽屉还能容纳更多语言 |
 * | 搜索框↔筛选条 10dp、筛选条↔列表 12dp | 8dp / 8dp | 同一屏只保留一处节奏，列表因此多出一行的高度 |
 *
 * ## 语言筛选从抽屉改成浮窗（2.3.3，versionCode 721）
 *
 * 1.4.92 起语言筛选是一块贴底抽屉（`CardDrawer`：全屏 Dialog + 遮罩 + 240ms 升降）。它盖住半屏、
 * 还把背后的列表压暗，而它只做「换个语言」这一件事。721 起换成贴入口下沿的浮窗（`Popup`），
 * 与 issue 页筛选、发布页数量卡同一套：入口在哪、浮窗就从哪冒出来，背后列表照常可滚。
 * 标题「按语言筛选」随之撤掉（入口卡上写着「语言」），遮罩也没有了。
 *
 * ## 语言选项常驻补全（2.3.3，versionCode 722）
 *
 * 浮窗里的分段与语言行不再按账号裁剪：三档大类（应用 / 脚本 / 底层）与它们声明的 18 种语言始终在列，
 * 账号没有的语言行尾写 0；账号里未归类的语言仍接在「全部」末尾。选了 0 条的语言，列表走「没有匹配的仓库」。
 *
 * ## 头部是浮层，不是「列表上方另起一段」（1.4.90）
 *
 * 1.4.89 用的是 `Column { 头部; 列表 }`：列表在头部**下面另起一段**，于是滚动时第一张卡
 * 正好在搜索卡下面 6dp 处被 `LazyColumn` 的视口上沿**硬切一刀** —— 切线上方一整片白（头部区），
 * 下方是半行被切掉的描述。真机读作「搜索框有一层硬白底，内容从它下面漏出来」
 * （用户原话「搜索框有一层硬白底」，圈的就是那条切线）。
 *
 * 现在反过来：`Box { 列表（铺满）; 头部（最后画） }`，列表用 [RepoHeaderContentPadding] 让出头部高度。
 * 好处是**分层是真的**：滚动的卡从搜索卡（带 4dp 阴影）底下穿过去，而不是在它下面被裁掉；
 * 那条「白底」的下沿回到标题行的下沿（标题行在 `ProfileScreen` 里，本来就带页面底色、
 * 且把内容裁在自己下沿）—— 也就是用户要的「白底只到返回那一行的下面」。
 *
 * 为什么不干脆把白底继续往上抬：再往上就是标题行本身，滚动内容会从「← 用户名」下面直接穿过，
 * 那才是真的怪（用户原话已经预判了这一点）。
 *
 * ## 状态
 *
 * [filter] 是 `String?` 而不是哨兵字符串「全部」：展示文案抽成资源并翻译后，
 * `filter == "全部"` 在英文界面下永不成立，筛选会**静默失效**（不崩溃，只是点了没反应）。
 * [query] / [filter] 都用 `rememberSaveable`：Tab 保活之外，进程被杀后重建也能回到原样
 * （[com.branchbase.ui.navigation.SpringCoverSwitcher] 的 `rememberSaveableStateHolder`）。
 *
 * ## 搜索行随内容上抬，抬到与标题卡平齐（形变，2026-12-09）
 *
 * 宿主给了 [header]（主界面「仓库」Tab）时，搜索行不再只是「浮在列表上面的一行」：
 * **内容上抬时它先吃掉这段位移（1:1），一路抬进顶栏、落在标题卡右侧的空位里**
 * （搜索卡吃满空位、语言入口钉在右缘），与「仓库」标题卡同一行、同为 32dp。
 *
 * - **同一枚组件连续形变**，不是「展开态淡出 + 收起态淡入」：搜索卡与语言入口自始至终
 *   是同一个节点，只改**左边距 / 右边距 / 卡距 / 纵向位置**四个量 —— 展开态（14dp 边距、
 *   6dp 卡距、标题下面一行）到收起态（标题卡右缘起、12dp 右边距、8dp 卡距）之间线性插值。
 *   所以中途任何一帧都是一张完整的卡，没有两枚卡叠在一起的半透明段。
 * - **折叠量是手势位移的函数**（`NestedScrollConnection`：上滑先由这一截吃掉、吃完列表才滚；
 *   下滑列表先回到顶、剩下的位移才把它放回来），规则见 `docs/specs/ui-design.md` §3
 *   「滚动驱动的折叠」。进度只在**量阶段**读（[RepoFilterRow] 的 `Layout`），滚动时零重组。
 * - **顶栏画在搜索行之上**：搜索卡是斜着收进去的，中途会从标题卡底下穿过 ——
 *   标题卡被遮住一截读作「卡片乱飞」，从底下穿过去才读作「收进顶栏」。
 * - 收起态的落点按**实测值**算：顶栏高度（`onGloballyPositioned`）与标题卡宽度
 *   （`PageHeaderCards` 的 `onTitleWidth`）。展开态那一行比 `center` 槽宽，
 *   塞进槽里会把标题卡挤走，所以它不占槽、只按槽的起点算自己的左边距。
 *
 * 没给 [header]（个人页的「仓库」Tab：它上面是「← 用户名」那一行，没有可收进去的空位）时
 * 行程为 0，搜索行与以前逐像素相同。
 *
 * @param header 顶栏。给它，搜索行才形变；宿主从 [RepoHeaderScope] 里拿「标题卡宽度的回报」
 *        与折叠进度（见 [RepoHeaderScope]）。主界面「仓库」Tab 给的是 [RepoSourceHeader]。
 * @param source 当前列表来源（[RepoSource]）；`null` = 不分来源（个人页那一格）。
 *        换来源时关键词与语言筛选清零 —— 新来源是一份完整的列表，不带着旧筛选条件。
 *        来源卡本身由宿主画在顶栏里（它要拿 [RepoHeaderScope.progress]）。
 * @param failed 取数失败且手里一条数据都没有（与「真的没有」分开显示）。
 * @param onRetry 失败态里的重试。
 * @param contentPadding 宿主顶栏让出的顶部留白（个人页那一格由 `PageHeaderScaffold` 给）：
 *        列表的顶部留白与搜索行的落点都按它往下让。主界面「仓库」Tab 没有宿主顶栏，不给。
 * @param trailingIcon 顶栏右端的**图标入口**（2026-12-24）：与标题卡同一行、贴右缘。
 *        画在列表之上、搜索行**之下** —— 列表滚起来搜索行收进顶栏时正好从它身上盖过去，
 *        收到底就不再摆放（不画、不吃触控）。不给（个人页那一格）就没有入口。
 */
@Composable
internal fun ProfileRepositories(
    repos: List<RepoItem>,
    loading: Boolean,
    onOpenRepo: (String) -> Unit,
    header: (@Composable (RepoHeaderScope) -> Unit)? = null,
    source: RepoSource? = null,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    var filter by rememberSaveable(source) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(source) { mutableStateOf("") }

    // 语言清单 / 条数 / 过滤结果都只在数据或条件变化时重算 —— 一次组合里三处都读它们
    val languages = remember(repos) { filterableLanguages(repos) }
    val counts = remember(repos) { repoLanguageCounts(repos) }
    val shown = remember(repos, query, filter) { filterRepos(repos, query, filter) }

    // ── 形变：搜索行从「标题下面那一行」抬到「与标题卡平齐」 ──
    // 顶栏高度与标题卡宽度都是**实测**的（首帧量出来之前是 0，量完同一帧内重排）。
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var titleWidthPx by remember { mutableIntStateOf(0) }
    // 宿主顶栏（个人页那一格）让出的高度：列表的顶部留白与搜索行的落点都按它往下让。
    val outerInsetPx = with(density) { contentPadding.calculateTopPadding().roundToPx() }
    // 行程 = 展开态的顶（顶栏高 + 6dp）到收起态的顶（顶栏上边距 8dp）
    val travelPx = if (header == null) 0f else with(density) {
        (headerHeightPx + RepoHeaderTopGap.roundToPx() - PageHeaderPadding.calculateTopPadding().roundToPx())
            .toFloat().coerceAtLeast(0f)
    }
    // 折叠量只在这个连接里读写；读取点都在量阶段（[RepoFilterRow] 的 Layout），滚动时**零重组**。
    var collapsedPx by remember { mutableFloatStateOf(0f) }
    val collapseConnection = remember(travelPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero
                val room = travelPx - collapsedPx
                if (room <= 0f) return Offset.Zero
                val consumed = (-available.y).coerceAtMost(room)
                collapsedPx += consumed
                return Offset(0f, -consumed)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || collapsedPx <= 0f) return Offset.Zero
                val give = available.y.coerceAtMost(collapsedPx)
                collapsedPx -= give
                return Offset(0f, give)
            }
        }
    }
    val progress = { if (travelPx <= 0f) 0f else (collapsedPx / travelPx).coerceIn(0f, 1f) }

    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        // 列表**铺满整块内容区**（顶栏与搜索行的高度都由 contentPadding 让出来），两者浮在它上面：
        // 滚动的卡从搜索卡、顶栏小卡底下穿过去，而不是在它们下方被硬切一刀。
        val headerInset = with(density) { headerHeightPx.toDp() }
        Box(Modifier.fillMaxSize().padding(horizontal = RepoRowInset)) {
            when {
                loading -> {
                    // 骨架屏：搜索卡与筛选入口是**不依赖数据**的静态结构，照常渲染（用户能先看清这页有什么）；
                    // 只把下面的列表换成与 [RepoCard] 同构的占位卡，数据到达时列表在原位长出来。
                    ProvideShimmer {
                        BranchbaseLazyColumn(
                            modifier = Modifier.fillMaxSize().nestedScroll(collapseConnection),
                            contentPadding = RepoHeaderContentPadding.plusTop(headerInset + contentPadding.calculateTopPadding()),
                        ) {
                            items(PROFILE_REPO_SKELETON_COUNT) { RepoCardSkeleton() }
                        }
                    }
                }
                // 取数失败：与「真的没有」分开 —— 失败给重试的路，空态不给
                failed -> Box(Modifier.fillMaxSize().padding(top = headerInset)) { RepoLoadFailed(onRetry = onRetry) }
                // 空结果只在**有筛选条件**时才是「没匹配到」：仓库本来就是空的时候，
                // 画一句「没有匹配的仓库」等于指向一个用户没做过的动作
                shown.isEmpty() && (query.isNotBlank() || filter != null) -> Box(Modifier.fillMaxSize().padding(top = headerInset)) {
                    RepoNoMatch(
                        onClear = {
                            query = ""
                            filter = null
                        },
                    )
                }
                // 星标来源一条都没有：这是「还没星标过任何仓库」，不是空白页
                shown.isEmpty() && source == RepoSource.Starred -> Box(Modifier.fillMaxSize().padding(top = headerInset)) { RepoSourceEmpty() }
                else -> BranchbaseLazyColumn(
                    modifier = Modifier.fillMaxSize().nestedScroll(collapseConnection),
                    contentPadding = RepoHeaderContentPadding.plusTop(headerInset + contentPadding.calculateTopPadding()),
                ) {
                    items(shown) { repo ->
                        RepoCard(repo, onClick = { onOpenRepo(repo.fullName) })
                    }
                }
            }
        }
        // 顶栏右端的图标入口：画在列表之上、搜索行**之下**（z 序）—— 搜索行收进顶栏时盖在它身上。
        // 顶栏高度量出来之前不画（否则第一帧会落在左上角）。
        if (trailingIcon != null && headerHeightPx > 0) {
            RepoHeaderTrailing(headerHeightPx = headerHeightPx, progress = progress, content = trailingIcon)
        }
        // 搜索行：展开态是「上边 6dp 呼吸 + 32dp 卡」那一行；随内容上抬一路收进顶栏（见 KDoc）。
        RepoFilterRow(
            progress = progress,
            headerHeightPx = headerHeightPx + outerInsetPx,
            titleWidthPx = titleWidthPx,
            query = query,
            onQueryChange = { query = it },
            selected = filter,
            languages = languages,
            counts = counts,
            onSelect = { filter = it },
        )
        // 顶栏画在搜索行**之上**：搜索卡是斜着收进去的，中途从标题卡底下穿过。
        if (header != null) {
            Box(Modifier.onGloballyPositioned { headerHeightPx = it.size.height }) {
                header(
                    RepoHeaderScope(
                        onTitleWidth = { width -> if (width != titleWidthPx) titleWidthPx = width },
                        progress = progress,
                    ),
                )
            }
        }
    }
}

/**
 * 顶栏右端的图标入口：贴右缘、在顶栏那一行里垂直居中（与标题卡同一行平齐）。
 *
 * ## 为什么画在搜索行下面
 *
 * 用户要的是「列表滚动起来被覆盖收起」：搜索行收进顶栏时落在标题卡右侧的空位里，语言入口钉在右缘 ——
 * 正好盖在这枚入口上。z 序放在搜索行**下面**，入口就是被搜索行盖住的；放在上面会反过来盖住语言入口、
 * 露出一角。节点自己占满整块内容区但不带手势，命中区只有入口自己那枚卡。
 *
 * ## 收到底就不再摆放
 *
 * 折叠进度到 1 时不摆放（与来源阴影卡同一条规则）：既不画、也不吃触控 —— 否则收起态下
 * 用户点「语言」入口的边缘会被一枚看不见的入口截走。进度只在**摆放阶段**读，滚动时零重组。
 */
@Composable
private fun RepoHeaderTrailing(
    headerHeightPx: Int,
    progress: () -> Float,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val end = PageHeaderPadding.calculateEndPadding(layoutDirection).roundToPx()
        val x = constraints.maxWidth - end - placeable.width
        val y = ((headerHeightPx - placeable.height) / 2).coerceAtLeast(0)
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (progress() < 1f) placeable.place(x, y)
        }
    }
}

/**
 * 搜索行：搜索卡 + 语言入口，**展开态与收起态是同一组节点**。
 *
 * 四个量随 [progress]（0 = 展开，1 = 收进顶栏）线性插值，全在量阶段算：
 * 左边距（14dp → 标题卡右缘）、右边距（14dp → 12dp）、卡距（6dp → 8dp）、
 * 顶（顶栏高 + 6dp → 顶栏上边距 8dp）。两枚卡的高度 / 圆角 / 阴影都不变 ——
 * 变的是它占的位置与宽度，所以中途每一帧都是一张完整的卡。
 *
 * 节点自己占满整块内容区（子节点按绝对坐标摆），这样收起态落在顶栏那一行时，
 * 触控命中区也跟着落在那里。
 */
@Composable
private fun RepoFilterRow(
    progress: () -> Float,
    headerHeightPx: Int,
    titleWidthPx: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    selected: String?,
    languages: List<String>,
    counts: Map<String, Int>,
    onSelect: (String?) -> Unit,
) {
    Layout(
        contents = listOf(
            { RepoSearchCard(query = query, onQueryChange = onQueryChange) },
            {
                RepoFilterEntry(
                    selected = selected,
                    languages = languages,
                    counts = counts,
                    onSelect = onSelect,
                )
            },
        ),
        modifier = Modifier.fillMaxSize(),
    ) { (search, entry), constraints ->
        val p = progress()
        fun mix(expanded: Float, collapsed: Float) = lerp(expanded, collapsed, p).roundToInt()
        val start = mix(RepoRowInset.toPx(), PageHeaderPadding.calculateStartPadding(layoutDirection).toPx() + titleWidthPx + RepoRowCollapsedStartGap.toPx())
        val end = mix(RepoRowInset.toPx(), PageHeaderPadding.calculateEndPadding(layoutDirection).toPx())
        val gap = mix(RepoRowGap.toPx(), RepoRowCollapsedGap.toPx())
        val top = mix((headerHeightPx + RepoHeaderTopGap.toPx()), PageHeaderPadding.calculateTopPadding().toPx())
        // 语言入口先量（它钉右缘、宽度随内容走），剩下的宽度全给搜索卡
        val entryPlaceable = entry.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val searchMax = (constraints.maxWidth - start - end - gap - entryPlaceable.width).coerceAtLeast(0)
        val searchPlaceable = search.first().measure(
            constraints.copy(minWidth = 0, minHeight = 0, maxWidth = searchMax),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            searchPlaceable.place(start, top + (RepoFilterRowHeight.toPx() - searchPlaceable.height).toInt() / 2)
            entryPlaceable.place(
                constraints.maxWidth - end - entryPlaceable.width,
                top + (RepoFilterRowHeight.toPx() - entryPlaceable.height).toInt() / 2,
            )
        }
    }
}

/** 阴影卡的高度：**26dp**，比大标题卡（[FloatCardRowHeight] 32dp）小一号。 */
private val RepoShadowHeight = 26.dp

/** 阴影卡的横向内边距 8dp；大标题卡 10dp（与 `PageHeaderCards` 的标题卡同）。 */
private val RepoShadowPad = 8.dp
private val RepoTitlePad = 10.dp

/**
 * 「仓库」Tab 的顶栏：**一明一阴影**的两枚来源卡。
 *
 * 当前来源是**大标题**（明：白面浮层卡，16sp SemiBold）；另一份来源是紧跟其右的**阴影卡**
 * （小一号、灰底贴平、12sp Medium，只有它是按钮）。点阴影卡不是换页，是列表主体整体换数据来源
 * （[ProfileRepositories] 的 `repos`）—— 而两枚卡**当场翻转着把身份换过来**：被点的阴影卡翻成
 * 大标题、盖住原来那枚；原来的大标题翻着缩成阴影卡。目标是让「这俩列表在互换」一眼可读。
 *
 * ## 翻转怎么播
 *
 * [swap] 是互换进度（0 = 「仓库」是大标题，1 = 「星标」是大标题），走 [ElementMotion.SOURCE_SWAP_MS] 的 tween：
 *
 * - **几何连续**：每枚卡的高度 / 内边距 / 字号与左右位置都按 [swap] 线性插值 —— 两枚卡始终是同一组节点，
 *   没有「旧标题淡出 + 新标题淡入」；
 * - **绕竖轴翻半圈**：前半程（0 → 0.5）旧面孔转到 90°（侧立、看不见），后半程（0.5 → 1）新面孔从
 *   -90° 转回正面 —— 换脸（明 ↔ 阴影）发生在侧立那一帧，看不到突变；
 * - **被点的那枚画在上面**：它翻过来时盖住原来的大标题。
 *
 * 动效关闭档（[MotionRuntime.duration] 返回 0）下当帧到位，不播翻转。
 *
 * ## 阴影卡随搜索行一起收缩到消失
 *
 * 搜索行收进顶栏时落点正是阴影卡的位置，所以它跟着**同一段折叠进度** [collapse] 向大标题一侧
 * 等比缩到 0，收到底就不再摆放 —— 既不画、也不吃触控（收进来的搜索卡不会被一枚看不见的卡挡住）。
 * 量阶段读进度（与 [RepoFilterRow] 同一条理由），滚动时零重组。
 *
 * ## 为什么不用 `PageHeaderCards`
 *
 * 统一顶栏的标题槽与中间槽各量各的，两枚卡没法跨槽互换位置与大小；这里要的是**同一组节点**在两个
 * 落点之间连续形变，所以整条顶栏自己排。外边距、卡面、字号仍借用同一套参数。
 *
 * @param onTitleWidth 大标题**实测宽度**的回报口（收起态的搜索行按它算左边距），量阶段回调。
 */
@Composable
internal fun RepoSourceHeader(
    source: RepoSource,
    onSelect: (RepoSource) -> Unit,
    collapse: () -> Float,
    onTitleWidth: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val swap by animateFloatAsState(
        targetValue = if (source == RepoSource.Starred) 1f else 0f,
        animationSpec = tween(MotionRuntime.duration(ElementMotion.SOURCE_SWAP_MS), easing = FastOutSlowInEasing),
        label = "repo-source-swap",
    )
    val density = LocalDensity.current
    val mineLabel = stringResource(RepoSource.Mine.labelRes)
    val starredLabel = stringResource(RepoSource.Starred.labelRes)
    Layout(
        contents = listOf(
            { RepoSourceCard(mineLabel, bigness = 1f - swap, onClick = { onSelect(RepoSource.Mine) }) },
            { RepoSourceCard(starredLabel, bigness = swap, onClick = { onSelect(RepoSource.Starred) }) },
        ),
        modifier = modifier.fillMaxWidth().padding(PageHeaderPadding),
    ) { (mine, starred), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val mineP = mine.first().measure(loose)
        val starredP = starred.first().measure(loose)
        val gap = PageHeaderGap.roundToPx()

        // 每枚卡「当大标题时」有多宽：当前量到的宽度 + 两侧内边距从当前值涨到大标题值的那一截。
        // 静止态下当前值就是大标题值，所以两端的落点是精确的，中间只是过渡。
        fun bigWidth(p: Placeable, bigness: Float): Int {
            val pad = RepoShadowPad + (RepoTitlePad - RepoShadowPad) * bigness
            return p.width + 2 * (RepoTitlePad - pad).roundToPx()
        }
        val mineBig = bigWidth(mineP, 1f - swap)
        val starredBig = bigWidth(starredP, swap)
        val titleWidth = lerp(mineBig.toFloat(), starredBig.toFloat(), swap)
        val slotX = titleWidth + gap
        onTitleWidth(titleWidth.roundToInt())

        val rowHeight = maxOf(mineP.height, starredP.height)
        val folded = collapse().coerceIn(0f, 1f)
        // 绕竖轴的翻转角：前半程旧面孔 0° → 90°，后半程新面孔 -90° → 0°
        val angle = if (swap < 0.5f) 180f * swap else -180f * (1f - swap)

        fun Placeable.PlacementScope.place(p: Placeable, x: Float, shrink: Float) {
            val scale = 1f - shrink
            if (scale <= 0f) return
            p.placeWithLayer(x.roundToInt(), (rowHeight - p.height) / 2) {
                // 相机距离跟着卡宽走：太近的话近侧半边会跑到相机后面被裁掉
                cameraDistance = (3f * p.width).coerceAtLeast(8f * density.density)
                rotationY = angle
                scaleX = scale
                scaleY = scale
                // 绕中心缩放后往左补回一半行程：缩的是「靠大标题那一侧」，左缘不动
                translationX = -p.width * (1f - scale) / 2f
            }
        }

        layout(constraints.maxWidth, rowHeight) {
            val mineX = lerp(0f, slotX, swap)
            val starredX = lerp(mineBig + gap.toFloat(), 0f, swap)
            // 阴影卡才跟着搜索行收缩：大标题那枚不动
            val mineShrink = folded * swap
            val starredShrink = folded * (1f - swap)
            if (source == RepoSource.Starred) {
                // 「星标」翻上来：它画在上面，盖住退下去的大标题
                place(mineP, mineX, mineShrink)
                place(starredP, starredX, starredShrink)
            } else {
                place(starredP, starredX, starredShrink)
                place(mineP, mineX, mineShrink)
            }
        }
    }
}

/**
 * 来源卡：同一枚卡按 [bigness]（0 = 阴影小卡，1 = 明大标题）连续变形。
 *
 * 高度 / 内边距 / 字号随 [bigness] 线性插值；**明 ↔ 阴影**这一档在 0.5 处切换 —— 那正是它绕竖轴
 * 转到侧立、看不见的一帧（见 [RepoSourceHeader]）。
 *
 * 只有阴影卡是按钮：大标题是标题，套按钮会被读屏念成按钮。
 */
@Composable
private fun RepoSourceCard(label: String, bigness: Float, onClick: () -> Unit) {
    val lit = bigness >= 0.5f
    val press = rememberPressFeedback()
    Box(
        modifier = Modifier
            .height(RepoShadowHeight + (FloatCardRowHeight - RepoShadowHeight) * bigness)
            .graphicsLayer {
                val scale = if (lit) 1f else press.scale.value
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (lit) {
                    Modifier.cardSurface(shape = FloatCardShape, level = CardShadowLevel.Subtle)
                } else {
                    Modifier.background(Primer.Gray150, FloatCardShape).clip(FloatCardShape)
                },
            )
            .then(
                if (lit) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = press.interaction,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                },
            )
            .padding(horizontal = RepoShadowPad + (RepoTitlePad - RepoShadowPad) * bigness),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = (12f + 4f * bigness).sp,
            fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Medium,
            color = if (lit) Primer.TextPrimary else Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 取数失败的落点：与「真的没有」分开，给一条**重试**的路。
 *
 * 位置与 [RepoNoMatch] 一致（让开头部浮层，落在第一张卡该在的地方）。
 */
@Composable
private fun RepoLoadFailed(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = RepoHeaderContentPadding.calculateTopPadding() + 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.error_load_failed),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = Primer.TextSecondary,
        )
        Spacer(Modifier.height(10.dp))
        FloatingCardButton(
            onClick = onRetry,
            shape = RepoMiniCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(R.string.action_retry),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Primer.Blue500,
            )
        }
    }
}

/** 星标来源一条都没有：一句「暂无星标」，位置与 [RepoNoMatch] / [RepoLoadFailed] 一致。 */
@Composable
private fun RepoSourceEmpty() {
    Box(
        Modifier.fillMaxWidth().padding(top = RepoHeaderContentPadding.calculateTopPadding() + 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(stringResource(R.string.state_no_starred), fontSize = 13.sp, color = Primer.TextTertiary)
    }
}

/**
 * 搜索卡：左侧一枚语义色图标牌（[TintRole.ACCENT]，与「最近活动」同一个蓝）、中间真输入框、右侧清除。
 *
 * 为什么是 `TintChip` 而不是裸图标：这一行有两枚卡并排，两边左缘各有一枚 20dp 图标牌才读得成
 * 「同一种部件」；裸图标夹在两张卡里会显得左边那张少了点什么。
 *
 * 字号 13sp / 单行：这一行的职责是「快速收窄列表」，不是编辑器。占位文案也换成不带 🔍 的那一句 ——
 * 图标已经说过「这是搜索」，旧文案把 emoji 画进了文本框，真图标出现后就变成两个放大镜。
 */
@Composable
private fun RepoSearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = modifier
            .height(RepoFilterRowHeight)
            .cardSurface(shape = RepoMiniCardShape, level = CardElevation)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.Search, role = TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(7.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = themedTextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            // 本地过滤没有「提交」这一步：回车只收键盘，不给它一个看起来要发请求的动作
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.hint_find_repo),
                            fontSize = 13.sp,
                            color = Primer.TextTertiary,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Icon(
                BranchbaseIcons.Filled.Close,
                contentDescription = stringResource(R.string.action_clear_search),
                tint = Primer.IconSecondary,
                modifier = Modifier.size(15.dp).iconTap { onQueryChange("") },
            )
        }
    }
}

/** 浮窗宽度：四段分段控件 + 语言行，300dp 放得下（与 issue 筛选浮窗同宽）。 */
private val RepoFilterPanelWidth = 300.dp

/** 浮层卡圆角（与 issue / 发布页浮窗同档）。 */
private val RepoFilterPanelShape = RoundedCornerShape(16.dp)

/** 浮窗外圈留给阴影的边距（浮窗窗口比内容大一圈，阴影不被裁）。 */
private val RepoFilterShadowRoom = 8.dp

/** 入口卡（32dp）与浮窗之间 4dp 的缝：浮窗顶边落在入口的下沿。 */
private val RepoFilterAnchorGap = 4.dp

/** 语言列表的限高：与抽屉时代同一条上限（面板不长得比半屏还高）。 */
private val RepoFilterListMaxHeight = 400.dp

/**
 * 浮窗的分段：**固定四段** —— 全部 + 三档大类（722 起不再按账号里有没有该类仓库裁剪）。
 * 「全部」永远是第 0 段：它的内容 = 所有语言（含未归类的）。
 */
private val RepoLangSegmentOrder: List<RepoLangClass?> = listOf<RepoLangClass?>(null) + RepoLangClass.entries

/**
 * 筛选入口卡：图标牌 [TintRole.DONE] 紫，与「常用仓库」同色（都是「挑选 / 归纳」那一族）。
 *
 * 宽度只随「有没有筛选」变：未筛选时固定显示「语言」两个字，选了语言才换成语言名。
 * 语言名长短差得很多（`C++` / `TypeScript`），不做截断上限的话，搜索框会被这枚卡
 * 按当前语言名一挤一挤地改宽度。
 *
 * ## 浮窗（721）
 *
 * 点这枚卡，[RepoFilterPanel] 从它的下沿冒出来：`Popup` 贴入口下方、右对齐、缩放原点取右上角，
 * 与 issue 页筛选、发布页数量卡同一套。浮窗挂在入口自己的 `Box` 里（`Popup` 以它为锚），
 * 所以搜索行收进顶栏时浮窗跟着入口走。
 */
@Composable
private fun RepoFilterEntry(
    selected: String?,
    languages: List<String>,
    counts: Map<String, Int>,
    onSelect: (String?) -> Unit,
) {
    val press = rememberPressFeedback()
    // 显隐走 MutableTransitionState（与 issue / 发布页浮窗同一套）：收起动画播完才卸载，
    // 卸载后不留一个透明窗口吃点击。也不落盘：进程重建后浮窗不该自己弹出来。
    val popupState = remember { MutableTransitionState(false) }
    val density = LocalDensity.current
    Box {
        Row(
            modifier = Modifier
                .height(RepoFilterRowHeight)
                // 缩放放在 cardSurface **之前**：缩的是整张卡（含阴影），见 [FloatingCardButton] 的注释
                .graphicsLayer {
                    scaleX = press.scale.value
                    scaleY = press.scale.value
                }
                .cardSurface(shape = RepoMiniCardShape, level = CardElevation)
                .clickable(
                    interactionSource = press.interaction,
                    indication = LocalIndication.current,
                    onClick = { popupState.targetState = true },
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(BranchbaseIcons.Filled.FilterList, role = TintRole.DONE, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
            Spacer(Modifier.width(5.dp))
            Text(
                selected ?: stringResource(R.string.label_language),
                fontSize = 12.sp,
                fontWeight = if (selected == null) FontWeight.Medium else FontWeight.SemiBold,
                color = if (selected == null) Primer.TextSecondary else Primer.Blue500,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 76.dp),
            )
        }
        if (popupState.currentState || popupState.targetState) {
            Popup(
                alignment = Alignment.TopEnd,
                // 横向 +8dp：浮窗外圈留给阴影的那一圈垫在入口与窗口之间，抵消掉之后卡面右缘正好与入口右缘对齐
                offset = IntOffset(
                    with(density) { RepoFilterShadowRoom.roundToPx() },
                    with(density) { (RepoFilterRowHeight + RepoFilterAnchorGap).roundToPx() },
                ),
                onDismissRequest = { popupState.targetState = false },
                properties = PopupProperties(focusable = true),
            ) {
                // 外层 Column：给 AnimatedVisibility 一个明确的 ColumnScope 接收者
                Column {
                    AnimatedVisibility(
                        visibleState = popupState,
                        enter = bubbleEnter(TransformOrigin(1f, 0f)),
                        exit = bubbleExit(TransformOrigin(1f, 0f)),
                    ) {
                        RepoFilterPanel(
                            languages = languages,
                            counts = counts,
                            selected = selected,
                            // 先落筛选，再收起 —— 缩回去的那 180ms 里后面的列表已经是新结果
                            onSelect = { language -> onSelect(language); popupState.targetState = false },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 语言筛选浮窗：[RepoFilterEntry] 里那块 `Popup` 的内容（721 起；此前是贴底抽屉 `CardDrawer`）。
 *
 * ## 为什么不再是抽屉
 *
 * 1.4.92 把 M3 的 `ModalBottomSheet` 换成自绘的 `CardDrawer`（全屏 Dialog + 遮罩 + 240ms 升降），
 * 是为了把收起的时长与时机拿回来。721 起整块面板改成贴入口下沿的浮窗（与 issue 页筛选、
 * 发布页数量卡同一套 `Popup`）：它只占自己那 300dp 宽，背后的列表照常可滚、不再被遮罩压暗，
 * 面板也不设标题 —— 入口卡上本来就写着「语言」。
 *
 * ## 结构
 *
 * 1. **浮层卡分段控件**：`全部 / 应用 / 脚本 / 底层` 四段常驻（722），选中段是一枚**会滑动的蓝胶囊**
 *    （`animateDpAsState` + `spring(ζ=0.72, stiffness=420)`，与仓库页「历史 / 工作流」同一套曲线）。
 *    不做成「换哪段就给哪段描边」：那样切换时两段同时变色、没有方向感，读起来是「跳了一下」；
 * 2. **不限语言**一行常驻在分段控件下面：它是「取消筛选」的出口。放进「全部」段里的话，
 *    选了 Kotlin 之后出口就藏起来了 —— 用户得先学会这套分类，才找得到「不用分类」；
 * 3. 该大类下的语言，**每行一张浮层卡**：圆角 10dp / 阴影 2dp，比页面卡降两档 ——
 *    面板里行距只有 3dp，用 12dp + 4dp 会让相邻阴影糊成一片，反而看不出「一行一行」；
 * 4. 行尾数字是该语言的仓库条数。账号里没有的语言也列、行尾写 0（722）：它说明「这一类我没有」，比藏起来更有信息。
 *
 * ## 怎么收
 *
 * 三条路径（选语言 / 点浮窗外 / 返回键）都只做一件事：把过渡态的目标设为 `false`。
 * `Popup` 一直挂到退场播完才由入口摘掉 —— 选语言时**先落筛选**再收，
 * 缩回去的那 180ms 里后面的列表已经是新结果，收完不会再跳一下。
 */
@Composable
private fun RepoFilterPanel(
    languages: List<String>,
    counts: Map<String, Int>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val segments = RepoLangSegmentOrder
    // 打开时停在「当前筛选所属的大类」：选了 Kotlin 却停在「全部」段的话，用户还得自己再找一次
    var segment by remember {
        mutableStateOf(
            segments.firstOrNull { cls -> cls != null && selected != null && selected in cls.languages }
                ?: segments.first(),
        )
    }

    Column(Modifier.padding(RepoFilterShadowRoom).width(RepoFilterPanelWidth)) {
        Column(
            Modifier
                .cardShadow(CardShadowLevel.Float, RepoFilterPanelShape)
                .background(Primer.BackgroundPrimary, RepoFilterPanelShape)
                .border(1.dp, Primer.Border, RepoFilterPanelShape)
                .padding(8.dp),
        ) {
            RepoLangSegments(segments = segments, segment = segment, onSelect = { segment = it })
            Spacer(Modifier.height(8.dp))
            // 限高滚动：语言全集最多可能到十几行，面板不能长到顶出屏幕下沿。上限取 400dp 与
            // 「窗口可见高度的一半」里的小者 —— 浮窗是独立窗口，分屏 / 横屏时窗口变矮，按窗口算才不会被裁掉。
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val listMax = minOf(RepoFilterListMaxHeight, maxHeight * 0.5f)
                Box(Modifier.heightIn(max = listMax).verticalScroll(rememberScrollState())) {
                    Column(Modifier.fillMaxWidth()) {
                        RepoLangRow(
                            label = stringResource(R.string.label_all_languages),
                            icon = BranchbaseIcons.Filled.Clear,
                            role = TintRole.NEUTRAL,
                            count = null,
                            selected = selected == null,
                            onClick = { onSelect(null) },
                        )
                        AnimatedContent(
                            targetState = segment,
                            // 分段之间是「同一张清单换了内容」，不是翻页：只做淡入 + 极短的纵向位移，
                            // 与滑动的胶囊一起读成「换了一格」，而不是「列表被整块替换」
                            transitionSpec = {
                                (fadeIn(tween(160)) + slideInVertically { it / 10 }) togetherWith fadeOut(tween(120))
                            },
                            label = "repo-lang-rows",
                        ) { cls ->
                            Column(Modifier.fillMaxWidth()) {
                                // 「全部」= 目录 + 账号里未归类的语言；各档 = 该档声明的全部语言（722 起常驻）
                                val rows = if (cls == null) languages else cls.languages
                                rows.forEach { language ->
                                    val rowClass = langClassOf(language)
                                    RepoLangRow(
                                        label = language,
                                        icon = rowClass?.icon ?: BranchbaseIcons.Filled.Circle,
                                        role = rowClass?.role ?: TintRole.NEUTRAL,
                                        count = counts[language] ?: 0,
                                        selected = language == selected,
                                        onClick = { onSelect(language) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 浮层卡分段控件：**等分**的 2~4 段 + 一枚会滑动的选中胶囊。
 *
 * 选中块用 `animateDpAsState` + `spring(ζ=0.72, stiffness=420)` 位移；文字色同步 180ms
 * （[ElementMotion.COLOR_MS]）—— 否则胶囊到了、字还是旧颜色，切换读起来是「两件事在动」。
 *
 * 段数不是写死的 2：仓库页浮窗里是固定的四段（全部 / 应用 / 脚本 / 底层，722 起不再按账号裁剪）。
 */
@Composable
private fun RepoLangSegments(
    segments: List<RepoLangClass?>,
    segment: RepoLangClass?,
    onSelect: (RepoLangClass?) -> Unit,
) {
    CardSegments(
        labels = segments.map { cls -> stringResource(cls?.labelRes ?: R.string.filter_all) },
        selectedIndex = segments.indexOf(segment).coerceAtLeast(0),
        onSelect = { index -> onSelect(segments[index]) },
    )
}

/**
 * 浮窗里的一行语言：图标牌 + 语言名 + 条数 + 选中勾，整行是一张浮层卡。
 *
 * 颜色只从 [RepoLangClass] 取，调用处不传色值 —— 语义色板的唯一真源在 `TintRole`；
 * 未归类的语言走 [TintRole.NEUTRAL]（它没有「哪一类」可说，硬染色反而是假信息）。
 */
@Composable
private fun RepoLangRow(
    label: String,
    icon: ImageVector,
    role: TintRole,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 图标牌读屏名为 null：右边的语言名已经把这行说完了，装饰不给读屏添噪
        TintChip(icon, role = role, size = 22.dp, corner = 7.dp, iconSize = 13.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Primer.Blue500 else Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text("$count", fontSize = 11.sp, color = Primer.TextTertiary)
            Spacer(Modifier.width(6.dp))
        }
        if (selected) {
            Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * 「有筛选条件但一条都没匹配上」的空态。
 *
 * 不写成纯灰字：用户刚在搜索框里敲了字，需要一条**能退回去**的路 ——
 * 「清除筛选」是一枚浮层小卡按钮，点一下**同时**清掉关键词与语言。
 * 只清一个的话列表还是空的，用户会以为按钮坏了。
 */
@Composable
private fun RepoNoMatch(onClear: () -> Unit) {
    Column(
        // 让开头部浮层：空态是「列表的替身」，落点必须和第一张卡一致
        Modifier.fillMaxWidth().padding(top = RepoHeaderContentPadding.calculateTopPadding() + 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.state_no_repo_match),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = Primer.TextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.note_no_repo_match_hint),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        FloatingCardButton(
            onClick = onClear,
            shape = RepoMiniCardShape,
            level = CardShadowLevel.Subtle,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(R.string.action_clear_filters),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Primer.Blue500,
            )
        }
    }
}

// ───────────────────────── Activity 页（真实事件数据） ─────────────────────────

/**
 * 动态事件（由 `/user/events`、`/users/{login}/events` 解析）。
 *
 * ## 为什么是这些字段（而不是「四个字段拼一句话」）
 *
 * 原先只有 type / repo / detail / createdAt，`detail` 是**解析期就拼好的一句中文**。
 * 后果是行渲染里没有任何**真实对象**可用：头像、PR / issue / 发布的标题、
 * 折叠后的次数与最新 sha 全在解析层就被丢掉了。
 * 于是真机上的观感是「不像真实数据」——最近 30 条里 28 条是 PushEvent，
 * 而 events 接口把 PushEvent 的 payload 裁剪到只剩 `ref` / `head` / `before`
 * （没有提交数、没有提交信息），逐条渲染必然是一屏几乎一样的「推送到 main · <sha>」。
 *
 * 现在把显示真正需要的东西从 payload 里取出来：谁做的（[actor] / [actorAvatar]）、
 * 真实对象标题（[title]）、推送折叠用的分支与短 sha（[branch] / [head]）。
 */
internal data class ActivityEvent(
    val type: String,
    val repo: String,
    /** 行动描述；[LocalizedText] 而不是 String —— 解析期不认识 Context，见其 KDoc。 */
    val detail: LocalizedText,
    val createdAt: Long,
    /** 触发者登录名（`actor.login`）——「哪个仓库」之外，活动流还要能读出「谁做的」。 */
    val actor: String = "",
    /** 触发者头像（`actor.avatar_url`），直接交给统一头像组件。 */
    val actorAvatar: String? = null,
    /** 真实对象标题：PR / issue / 评论所属 issue / 发布 / 复刻目标 / 协作者 / wiki 页面。 */
    val title: String? = null,
    /** 推送分支（`payload.ref` 去掉 `refs/heads/`），折叠判定与文案都用它。 */
    val branch: String? = null,
    /** 推送的短 sha（`payload.head` 前 7 位）。 */
    val head: String? = null,
    /** 连续同类推送被 [collapsePushes] 折叠后的条数（1 = 未折叠）。 */
    val pushCount: Int = 1,
)

/**
 * 解析事件流。
 *
 * `internal` 是为了单测能钉住 payload → 字段的映射：payload 是**外部契约**
 * （字段被 GitHub 裁剪过，见 [ActivityEvent] 的说明），映射错一处就是整块显示错。
 */
internal fun parseEvents(json: String?): List<ActivityEvent> {
    if (json.isNullOrBlank() || json.startsWith("ERROR:")) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        val seen = HashSet<String>()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // 分页拉取可能重叠，按事件 id 去重
                val id = o.optNonNullString("id")
                if (id.isNotBlank() && !seen.add(id)) continue
                val type = o.optNonNullString("type")
                val repo = o.optJSONObject("repo")?.optNonNullString("name").orEmpty()
                val payload = o.optJSONObject("payload")
                val actor = o.optJSONObject("actor")
                // events API 的 PushEvent payload 被裁剪：只有 ref/head/before，
                // 没有 size / commits（旧实现读 size 恒为 0，显示「推送了 0 个提交」）
                val branch = payload?.optNonNullString("ref").orEmpty()
                    .removePrefix("refs/heads/")
                    .removePrefix("refs/tags/")
                    .takeIf { it.isNotBlank() }
                val head = payload?.optNonNullString("head").orEmpty().take(7).takeIf { it.isNotBlank() }
                val detail = when (type) {
                    "PushEvent" -> pushDetail(branch, 1, head)
                    "CreateEvent" -> createdOrDeleted(
                        res = R.string.activity_created_named,
                        plainRes = R.string.activity_created,
                        kindRes = when (payload?.optNonNullString("ref_type").orEmpty()) {
                            "branch" -> R.string.activity_kind_branch
                            "tag" -> R.string.activity_kind_tag
                            "repository" -> R.string.activity_kind_repository
                            else -> R.string.activity_kind_content
                        },
                        name = payload?.optNonNullString("ref").orEmpty(),
                    )
                    "DeleteEvent" -> createdOrDeleted(
                        res = R.string.activity_deleted_named,
                        plainRes = R.string.activity_deleted,
                        kindRes = when (payload?.optNonNullString("ref_type").orEmpty()) {
                            "branch" -> R.string.activity_kind_branch
                            "tag" -> R.string.activity_kind_tag
                            else -> R.string.activity_kind_ref
                        },
                        name = payload?.optNonNullString("ref").orEmpty(),
                    )
                    "WatchEvent" -> LocalizedText(R.string.activity_starred_repo)
                    "ForkEvent" -> LocalizedText(R.string.activity_forked_repo)
                    "IssueCommentEvent" -> LocalizedText(
                        R.string.activity_commented_issue,
                        listOf(payload?.optJSONObject("issue")?.optInt("number") ?: 0),
                    )
                    // 编号在 payload 顶层（payload.pull_request.number 未必存在）
                    "PullRequestEvent" -> {
                        val n = payload?.optInt("number") ?: payload?.optJSONObject("pull_request")?.optInt("number") ?: 0
                        LocalizedText(
                            R.string.activity_pull_request_action,
                            listOf(eventActionText(payload?.optNonNullString("action").orEmpty()), n),
                        )
                    }
                    "PullRequestReviewEvent" -> {
                        val n = payload?.optJSONObject("pull_request")?.optInt("number") ?: 0
                        if (n > 0) {
                            LocalizedText(R.string.activity_reviewed_pr, listOf(n))
                        } else {
                            LocalizedText(R.string.activity_reviewed_pr_plain)
                        }
                    }
                    "ReleaseEvent" -> LocalizedText(
                        R.string.activity_published_release,
                        listOf(payload?.optJSONObject("release")?.optNonNullString("tag_name").orEmpty()),
                    )
                    "PublicEvent" -> LocalizedText(R.string.activity_made_public)
                    "IssuesEvent" -> {
                        val n = payload?.optJSONObject("issue")?.optInt("number") ?: 0
                        val action = eventActionText(payload?.optNonNullString("action").orEmpty())
                        if (n > 0) {
                            LocalizedText(R.string.activity_issue_action, listOf(action, n))
                        } else {
                            LocalizedText(R.string.activity_issue_action_plain, listOf(action))
                        }
                    }
                    "MemberEvent" -> LocalizedText(R.string.activity_added_collaborator)
                    "GollumEvent" -> LocalizedText(R.string.activity_updated_wiki)
                    // 认不出的事件类型原样透出（后端新增时不是把整行吞掉）
                    else -> LocalizedText(raw = type.removeSuffix("Event"))
                }
                add(
                    ActivityEvent(
                        type = type,
                        repo = repo,
                        detail = detail,
                        createdAt = parseIsoTime(o.optNonNullString("created_at")),
                        actor = actor?.optNonNullString("login").orEmpty(),
                        actorAvatar = actor?.optNonNullString("avatar_url")?.takeIf { it.isNotBlank() },
                        title = eventTitle(type, payload),
                        branch = branch,
                        head = head,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
        // 接口顺序**不可信**：`created_at` 才是时间真值，而 events 接口返回的是「按事件 id 倒序」——
        // 实测同一页里出现 06:38 / 06:31 / 06:43 这样的顺序（真机截图的前三行就是
        // 77d563e / e00b6a6 / 85dc7f9，与实测一致）。乱序的后果都在显示层：
        //   ① 相对时间忽大忽小（「4 小时前」下面跟着「1 天前」，再跟回「4 小时前」）——
        //      看起来就不像真实数据；
        //   ② [collapsePushes] 按**相邻**条目折叠，乱序时会把同一天的推送拆成好几段。
        // 所以在解析出口统一按时间倒序排一次（稳定排序：同一时间保持接口原序）；
        // 调用方拿到的一定是有序列表，不需要再排。
        .sortedByDescending { it.createdAt }
}

/**
 * 「创建 / 删除」共用一份拼法（只差动作词），参数是 `(动作, 类型, 名字)`。
 *
 * `name` 为空时退到不带名字的短句 —— 两种情况各占一条资源，因为英文里
 * 「Created branch main」与「Created a branch」不是同一个句子。
 */
private fun createdOrDeleted(
    @StringRes res: Int,
    @StringRes plainRes: Int,
    @StringRes kindRes: Int,
    name: String,
): LocalizedText {
    val kind = LocalizedText(kindRes)
    return if (name.isNotBlank()) {
        LocalizedText(res, listOf(kind, name))
    } else {
        LocalizedText(plainRes, listOf(kind))
    }
}

/**
 * 事件动作的文案（原先直接把 `opened` / `closed` 原样拼进句子）。
 *
 * 认不出来的动作**原样透出**（[LocalizedText.raw]）：GitHub 以后新增动作时
 * 至少还看得到接口给的原词，而不是整句变成空白。
 */
private fun eventActionText(action: String): LocalizedText = when (action) {
    "opened" -> LocalizedText(R.string.event_action_opened)
    "closed" -> LocalizedText(R.string.event_action_closed)
    "reopened" -> LocalizedText(R.string.event_action_reopened)
    "merged" -> LocalizedText(R.string.event_action_merged)
    "labeled" -> LocalizedText(R.string.event_action_labeled)
    "assigned" -> LocalizedText(R.string.event_action_assigned)
    "" -> LocalizedText(raw = "")
    else -> LocalizedText(raw = action)
}

/**
 * 真实对象标题（拿不到就返回 null —— 行里不空占一行）。
 *
 * 这些字段都在 payload 里真实存在（见 `ActivityEvent` 的说明），
 * 原先被解析层丢掉了，所以行里只剩一句通用文案。
 */
private fun eventTitle(type: String, payload: JSONObject?): String? {
    val raw = when (type) {
        "IssueCommentEvent", "IssuesEvent" -> payload?.optJSONObject("issue")?.optNonNullString("title")
        "PullRequestEvent", "PullRequestReviewEvent" ->
            payload?.optJSONObject("pull_request")?.optNonNullString("title")
        "ReleaseEvent" -> payload?.optJSONObject("release")?.optNonNullString("name")
            ?.takeIf { it.isNotBlank() }
            ?: payload?.optJSONObject("release")?.optNonNullString("tag_name")
        "ForkEvent" -> payload?.optJSONObject("forkee")?.optNonNullString("full_name")
        "MemberEvent" -> payload?.optJSONObject("member")?.optNonNullString("login")
        "GollumEvent" -> payload?.optJSONArray("pages")?.optJSONObject(0)?.optNonNullString("page_name")
        else -> null
    }
    return raw?.trim()?.takeIf { it.isNotBlank() }
}

/**
 * 折叠连续推送：**同仓库 + 同分支 + 同一天（本地时区）**的相邻 `PushEvent` 合并成一行。
 *
 * 为什么必须折叠：events 接口按时间倒序返回，而日常几乎全是推送 ——
 * 真机上最近 30 条里 28 条是 `PushEvent`，且同仓库同分支（`refs/heads/main`）。
 * 逐条渲染就是一屏「推送到 main · <sha>」的重复行：读不出「今天做了多少事」，
 * 也不像活动流（GitHub 自己的 feed 同样合并：「pushed 3 commits to main」）。
 *
 * 只在**相邻**条目之间折叠，不跨其它事件、不跨天：跨天合并会把
 * 「今天 3 次 + 昨天 5 次」写成「8 次」，那是在编造事实。组内保留**最新一次**的 sha ——
 * 它是这一组里唯一有定位价值的东西（按时间倒序，所以是组内首条）。
 *
 * 纯函数，钉子见 `ActivityFeedTest`。
 */
internal fun collapsePushes(events: List<ActivityEvent>): List<ActivityEvent> {
    val out = ArrayList<ActivityEvent>(events.size)
    events.forEach { e ->
        val last = out.lastOrNull()
        val sameRun = last != null &&
            last.type == "PushEvent" && e.type == "PushEvent" &&
            last.repo == e.repo && last.branch == e.branch &&
            localDay(last.createdAt) == localDay(e.createdAt)
        if (sameRun) {
            val count = last.pushCount + 1
            out[out.lastIndex] = last.copy(
                pushCount = count,
                detail = pushDetail(last.branch, count, last.head),
            )
        } else {
            out += e
        }
    }
    return out
}

/** 推送行文案（单条与折叠后共用一处，避免两处拼法分家）。 */
private fun pushDetail(branch: String?, count: Int, head: String?): LocalizedText = when {
    branch.isNullOrBlank() ->
        if (count > 1) {
            LocalizedText(R.string.activity_push_times, listOf(count))
        } else {
            LocalizedText(R.string.activity_push_plain)
        }
    count > 1 && head != null ->
        LocalizedText(R.string.activity_push_branch_count_head, listOf(branch, count, head))
    count > 1 -> LocalizedText(R.string.activity_push_branch_count, listOf(branch, count))
    head != null -> LocalizedText(R.string.activity_push_branch_head, listOf(branch, head))
    else -> LocalizedText(R.string.activity_push_branch, listOf(branch))
}

/** 本地时区的「日」键（判定「同一天的连续推送」用；跨时区不会把两天误判成一天）。 */
private fun localDay(ms: Long): Long {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = ms
    return c.get(java.util.Calendar.YEAR) * 1000L + c.get(java.util.Calendar.DAY_OF_YEAR)
}

private fun parseIsoTime(s: String): Long = runCatching {
    java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }.parse(s)?.time ?: 0L
}.getOrDefault(0L)

/**
 * 一次事件源抓取的结论。
 *
 * **为什么要把「失败」与「成功但空」分开**：调用方据此决定要不要把这条腿记进
 * [EventSourceMemory]（记了就 5 分钟不再试）。旧实现只看 `isEmpty()` ——
 * 一次网络抖动、或用户这段时间真的没有公开活动，都会被记成「这个源坏了」；
 * 而「坏了」这个结论在日志里又没有依据（失败原因当时是静默的）。
 */
internal data class EventFetchResult(val events: List<ActivityEvent>, val failed: Boolean)

/**
 * 切回「动态」时**要不要**重新拉事件流（纯函数，便于单测）。
 *
 * 三条判据，缺一不可：
 * - 手里没有数据（`existing == 0`）→ 必须拉（冷启动 / 上次失败）；
 * - 上一次成功距今不到 [EVENTS_TTL_MS] → **不拉**（切 Tab 零请求、零解析）；
 * - 超时 / 从没成功过（`lastSuccessAt == 0`）→ 拉。
 *
 * 为什么事件流值得一个自己的 TTL，而贡献日历不用：后者走 `PageCache`（10 分钟 TTL + 直出），
 * 前者是「3 页 REST + 300 条解析」，在真机上每次切回要 296ms 主线程等待（见
 * `review/log-2026-11-29-perf.md`）。TTL 取 2 分钟：活动流的时效性接近通知（通知页也是 2 分钟），
 * 而「拉一次的成本」比「晚 2 分钟看到一条活动」贵得多。
 */
internal fun shouldReloadEvents(now: Long, lastSuccessAt: Long, existing: Int): Boolean {
    if (existing <= 0) return true
    if (lastSuccessAt <= 0L) return true
    return now - lastSuccessAt >= EVENTS_TTL_MS
}

/** 事件流的进程内 TTL（2 分钟，理由见 [shouldReloadEvents]）。 */
internal const val EVENTS_TTL_MS = 2 * 60 * 1000L

/**
 * 「最近活动」最多显示多少条（沿用重绘前 `take(30)` 的口径，不改变用户能看到的信息量）。
 *
 * ## 为什么不再手工「首屏 8 条 + 加载更多」（真机 2026-11-30）
 *
 * 377 的复测里，300 条事件到达那一帧是 **592.6ms（动画 238.7 / 绘制 321.2）**，下一帧
 * **610.9ms（等待 594.8）**；第二次进同一页（数据从进程内记忆直出）仍有 **535.1 + 537.8ms**。
 * 378 第一版把首屏活动行压到 8 条后，同一路径降到 **298.5ms（动画 136.0 / 绘制 149.9）** ——
 * 降了一半，但**只降了一半**：8 条与 30 条仍是同一量级，说明剩下的成本是
 * 「屏幕外的分区被一起组合 / 一起绘制」，不是「活动条数」。
 *
 * 于是这一版把根容器换成 `BranchbaseLazyColumn`：首屏只组合可见分区（概览卡 + 贡献墙），
 * 类型分布 / 热力 / 最近活动在屏幕外，数据到达时不再触发首屏组合与绘制；活动行逐行 `items`，
 * 滚动到才组合 —— 所以不再需要「加载更多」这个手工分页，[ACTIVITY_FEED_MAX] 只负责条数封顶。
 *
 * 本机 60Hz debug 包上的稳定态绘制约 20–40ms/帧，说明分区本身不贵，贵的是首屏一次铺开。
 */
internal const val ACTIVITY_FEED_MAX = 30

/** 「最近活动」实际参与 lazy items 的条数（总条数与旧口径上限取小）。 */
internal fun activityFeedRows(total: Int): Int = total.coerceIn(0, ACTIVITY_FEED_MAX)

/**
 * 事件源抓取失败时写进日志的正文（纯函数，便于单测）。
 *
 * 三种失败在日志里必须能分开，否则「这条腿为什么总是不走」还是只能靠猜：
 * - 没拿到任何响应（[RustBridge.getJson] 返回 null：断网、被代理挡下、请求没发出去）；
 * - 拿到空响应（`refresh` 会把它也归成 null）；
 * - 拿到 `ERROR:` 串（HTTP 4xx/5xx —— **401/404 的区别就在这里**）。
 */
internal fun eventFetchFailure(raw: String?): String = when {
    raw == null -> "无响应（未联网 / 请求未发出）"
    raw.isBlank() -> "空响应"
    else -> raw.take(140)
}

/**
 * 相对时间（「刚刚」/「5 分钟前」…）。
 *
 * 是 `@Composable` 因为量词要按语言选形：中文只有一种写法，英文得区分
 * `1 minute ago` / `2 minutes ago`，而倍数词只有 `pluralStringResource` 拿得到。
 * `ms <= 0` 返回空串（时间解析失败时行里不占位）。
 */
@Composable
private fun relativeTime(ms: Long): String {
    if (ms <= 0) return ""
    val min = (System.currentTimeMillis() - ms) / 60000
    return when {
        min < 1 -> stringResource(R.string.relative_just_now)
        min < 60 -> pluralStringResource(R.plurals.relative_minutes, min.toInt(), min)
        min < 1440 -> pluralStringResource(R.plurals.relative_hours, (min / 60).toInt(), min / 60)
        min < 43200 -> pluralStringResource(R.plurals.relative_days, (min / 1440).toInt(), min / 1440)
        else -> pluralStringResource(R.plurals.relative_months, (min / 43200).toInt(), min / 43200)
    }
}

@Composable
private fun ProfileActivity(
    host: String,
    token: String,
    login: String,
    // 「最近活动」整行可点 → 进对应仓库（这一页此前只读不跳，「看得到去不了」）
    onOpenRepo: (String) -> Unit,
    /** 顶栏让出的顶部留白（宿主是 `PageHeaderScaffold` 时给）：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    // 动态页专属缓存管理器（活动的每页 + 贡献日历，TTL 10 分钟）
    val cacheManager = remember(context) {
        SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())
    }
    // 初值从进程内记忆**同帧直出**（重进个人页不再先空一屏、再打 3 次请求）。
    // 见 ActivityMemory 的「只有时间戳不够」一节。
    var events by remember(login) {
        mutableStateOf(activityMemory.events(login) ?: emptyList())
    }
    /**
     * **无筛选时**的折叠结果（`collapsePushes` 的产物）。
     *
     * 以前它在组合期的 `remember(rangedEvents)` 里算 —— 300 条走一遍 `localDay` 就压在首帧上；
     * 第二次进动态页（数据从 [activityMemory] 直出、不需要网络）仍出现 535ms 的帧，其中就有它。
     *
     * 现在两条路都**不占主线程**：
     * - 新拉到的数据：在 effect 里的 `withContext(Dispatchers.Default)` 折叠好，与 `events`
     *   同一次主线程写回；
     * - 重进页面：跟着 `events` 一起从 [activityMemory] 取（[ActivityMemory.putEvents] 两样都记）。
     *
     * 只有用户**改筛选**时才在主线程现算：那是用户动作、一次 300 条，且没有再拆线程的必要。
     */
    var collapsedDefault by remember(login) {
        mutableStateOf(
            activityMemory.collapsed(login)
                ?: activityMemory.events(login)?.let { collapsePushes(it) }
                ?: emptyList(),
        )
    }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    // 贡献墙（GraphQL 52 周；失败降级为事件近似并标注范围）
    var calendar by remember { mutableStateOf<ContributionCalendar?>(null) }
    var calLoading by remember { mutableStateOf(true) }
    var calDegraded by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf<ContributionDay?>(null) }
    // 2026-11-29 动态页重绘：范围卡 / 类型筛选 / 贡献墙半年视图 / 筛选抽屉
    var rangeDays by remember { mutableStateOf<Int?>(null) }
    var typeFilter by remember { mutableStateOf<Set<String>>(emptySet()) }
    var wallHalf by remember { mutableStateOf(false) }
    var filterDrawerOpen by remember { mutableStateOf(false) }

    /**
     * 拉取事件流（最多 3 页 = 300 条，GitHub events 的硬上限）。
     *
     * 缓存按页各存一份，key 里带上事件源（`/user/events` 与 `/users/{login}/events`
     * 权限不同、结果不同，不能共用一份缓存），类型 TYPE_PROFILE（TTL 10 分钟）；
     * 未加载过的页没有缓存 → 照旧回源，不做预取。
     */
    suspend fun fetchEventPages(path: String): EventFetchResult {
        val all = mutableListOf<ActivityEvent>()
        for (page in 1..3) {
            val key = PageCache.profileKey(login, "events:$path:$page")
            // 失败原因要留痕。**别指望 refresh 把 `ERROR:` 串交回来**：它按契约把错误响应
            // 吞成 null（见 [PageCache.refresh]），所以「`?: break` + 事后判 `ERROR:` 前缀」
            // 是一段**永远到不了的死代码**，失败全程静默 —— 真机日志里 3 次
            // 「跳过刚失败过的事件源 /user/events」、0 次失败原因，就是这么来的。
            // 现在把原始响应截下来，null 时补记一行（2026-09-22 修）。
            var raw: String? = null
            val pageJson = PageCache.refresh(cacheManager, key, PageCache.TYPE_PROFILE) {
                RustBridge.getJson(host, token, "$path?per_page=100&page=$page").also { raw = it }
            }
            if (pageJson == null) {
                Logger.net("事件源 $path 第 $page 页失败：${eventFetchFailure(raw)}", "GitHubAPI")
                return withContext(Dispatchers.Default) {
                    EventFetchResult(all.sortedByDescending { it.createdAt }, failed = true)
                }
            }
            // 解析下移后台：300 条 JSON（含每条一次 SimpleDateFormat）原先跑在主线程 ——
            // 真机 00:24:02.845 那一帧「等待 338.4ms」就是它。`parseEvents` 是纯函数，
            // 放 `Dispatchers.Default` 不影响语义（通知页的 `parseAndApply` 同一套做法）。
            val batch = withContext(Dispatchers.Default) { parseEvents(pageJson) }
            if (batch.isEmpty()) break
            all += batch
            if (batch.size < 100) break
        }
        // 分页拼接后**整体再排一次**：单页排序盖不住分页边界上的乱序
        // （接口本身不按时间返回，见 [parseEvents] 的说明），
        // 而 [collapsePushes] 的口径是「相邻条目」——顺序错了，折叠就会把同一天切成好几段。
        // 排序同样放在后台（300 条 + 时间戳比较，没必要占主线程）。
        return withContext(Dispatchers.Default) {
            EventFetchResult(all.sortedByDescending { it.createdAt }, failed = false)
        }
    }

    // Tab 保活 ⇒ 这两个 effect 不会因为「切回动态页」重跑；挂上「重新可见」的 effect 做重新校验。
    // 注意两个 loading 标志都加了「已有数据就别再置加载态」的条件：重新校验时数据就在手上
    // （L1 同帧命中），再示意一次加载会让分区骨架闪一下。

    /**
     * 事件流的「上次成功拉取时间」在**进程内记忆**里（[activityMemory]），不是页面里的 `remember`。
     *
     * ## 为什么（真机日志 2026-11-29）
     *
     * 「重新可见就重新校验」这条规矩对**渲染**是对的，但事件流这条腿**没有缓存**：
     * 每次切回「动态」都会重打 `/users/{login}/events`（3 页、300 条）并重新解析 ——
     * 374 那一程 34 秒里切 3 次动态就打 3 次，对应帧是 **等待 296.4ms** + 动画 148.7ms。
     * 同页的贡献日历走 `PageCache`（10 分钟 TTL + 直出），只有事件流在空转。
     *
     * 375 第一版把时间戳放进页面 `remember`：只在「不离开个人页」时有效 —— 一离开（进设置 /
     * 项目 / 星标 / 任务），子树被移出组合树，记忆清零，回来又是「从没拉过」。
     * 所以记到 [activityMemory]（按 login 分桶），跨「离开再回来」仍然生效。
     * 判据见 [shouldReloadEvents]。
     */
    PageResumeEffect(login) {
        // TTL 内 + 已有数据：不重发（切 Tab 零请求、零解析）
        if (!shouldReloadEvents(System.currentTimeMillis(), activityMemory.lastEventsFetchAt(login), events.size)) {
            return@PageResumeEffect
        }
        if (events.isEmpty()) loading = true
        error = null
        if (login.isBlank()) {
            error = context.getString(R.string.error_login_name_missing)
            loading = false
            return@PageResumeEffect
        }
        // 数据源**只有一条腿**：`/users/{login}/events`。
        //
        // 这里原来先试 `/user/events`（注释写着「认证用户自己的活动（含私有仓库）」），空了再回退，
        // 而回退方向在「看别人的主页」时还写反了（会去取**你自己**的活动）。
        // 1.0.65 把失败留痕修好之后（`?: break` 静默 → 记原始响应），真机日志立刻给出了答案：
        //
        //     23:21:43.053 事件源 /user/events 第 1 页失败：ERROR:未知错误: HTTP 404 Not Found
        //
        // **GitHub 没有这个端点** —— 文档里「List events for the authenticated user」指的
        // 就是 `/users/{username}/events`（认证成该用户时返回里才含私有活动，
        // 见 https://docs.github.com/en/rest/activity/events ）。所以那条腿不但注定失败，
        // 每次进动态页都要先白等一次往返；而正确答案本来就在回退的那条腿上。
        // 注意不要用 received_events —— 那是「你关注的人的活动」feed，通常为空。
        val source = "/users/$login/events"
        // 失败的源 5 分钟内不再重试（见 [EventSourceMemory]）：网络抖动时别每次都先白等一次。
        // **判据是「一条都没拿到 + 抓取失败」**，不是单独的 `isEmpty()`：
        // 源是好的、只是这段时间没数据，不该被拉黑 5 分钟；翻到第 2 页才断也一样
        // （拿到部分数据说明源是通的）。旧实现只看 `isEmpty()`，把这两种都算成了「源坏了」。
        val sourceKey = "$login|$source"
        val fetched = if (eventSourceMemory.isDead(sourceKey)) {
            Logger.debug(LogCategory.NETWORK, "动态", "跳过刚失败过的事件源 $source")
            EventFetchResult(emptyList(), failed = false)
        } else {
            fetchEventPages(source)
        }
        if (fetched.failed && fetched.events.isEmpty()) eventSourceMemory.markDead(sourceKey)
        val parsed = fetched.events
        if (parsed.isNotEmpty()) eventSourceMemory.clear(sourceKey)
        if (parsed.isEmpty()) {
            error = context.getString(R.string.error_activity_unavailable)
        } else {
            // 折叠也在后台算好，再和 `events` 一起写回：主线程这一步只剩两次赋值。
            // 两样必须**同一次**写回（中间不重入组合），否则会渲染出「新事件 + 旧折叠」的错位一帧。
            val folded = withContext(Dispatchers.Default) { collapsePushes(parsed) }
            events = parsed
            collapsedDefault = folded
            activityMemory.putEvents(login, parsed, folded)
            Logger.net("GET $source → ${events.size} 条", "GitHubAPI")
        }
        loading = false
    }

    // 贡献日历：GraphQL contributionsCollection（REST 拿不到 52 周）
    PageResumeEffect(login) {
        if (calendar == null) calLoading = true
        val range = contributionRange()
        // key 按查询区间分段（profileKey(login, "calendar:$from:$to")），类型 TYPE_PROFILE
        val key = PageCache.profileKey(login, "calendar:${range.first}:${range.second}")
        // ① 先直出缓存（含过期数据）
        val cachedJson = PageCache.cachedFirst(cacheManager, key, PageCache.TYPE_PROFILE)
        if (cachedJson != null) {
            // 52 周 = 371 天的 JSON，解析原先在主线程 —— 真机 00:55:28.321 那一帧
            // 「等待 183.1ms」就是它。与事件流同一套做法：纯函数，放 `Dispatchers.Default`。
            withContext(Dispatchers.Default) { parseContributionCalendar(cachedJson) }?.let { calendar = it }
        }
        // ② 回源：TTL（10 分钟）内 refresh 直接返回缓存、不发请求；GraphQL 失败时 Rust 侧返回 `ERROR:` 串，
        // refresh 会挡掉且不覆盖旧缓存（返回 null）→ 此时回退到刚才直出的内容。
        //
        // `wentToNetwork` 只在**真的**进到 fetch lambda 时置位 —— 之前这里的日志不管有没有发请求都写
        // 「POST /graphql …」，读日志的人（包括 2026-11-29 那次慢帧分析）会以为每次切 Tab 都在打 GraphQL。
        var wentToNetwork = false
        val freshJson = PageCache.refresh(cacheManager, key, PageCache.TYPE_PROFILE) {
            wentToNetwork = true
            RustBridge.contributionCalendar(host, token, login, range.first, range.second)
        }
        val parsed = withContext(Dispatchers.Default) { parseContributionCalendar(freshJson ?: cachedJson) }
        if (parsed != null) {
            calendar = parsed
            if (wentToNetwork) {
                Logger.net("POST /graphql contributionsCollection($login) → ${parsed.total} 次贡献", "GraphQL")
            } else {
                Logger.debug(LogCategory.NETWORK, "动态", "贡献日历命中缓存（TTL 内不重复请求）")
            }
        } else {
            Logger.net("POST /graphql 不可用，降级为 received_events 近似", "GraphQL")
        }
        calLoading = false
    }

    // 降级：GraphQL 无权限/失败时，用已加载的公开事件近似（仅近 13 周）
    LaunchedEffect(calendar, events, loading, calLoading) {
        if (calendar == null && !calLoading && !loading && events.isNotEmpty()) {
            calendar = fallbackCalendarFromEvents(events, 13)
            calDegraded = context.getString(R.string.label_activity_90_days)
        }
    }

    // ── 渲染：**没有整页 loading 门** ──
    //
    // 原先 `loading -> ProfileActivitySkeleton()` 是「整页骨架 →（事件到齐）→ 整页内容」。
    // 问题是两块数据不是一起到的：贡献日历走 GraphQL，比事件流慢，于是整页骨架刚让位，
    // ContributionWall 又渲染一次「加载中…」——用户看到的是
    // 「骨架 → 还有一层加载文字 → 内容」，两层加载态叠着，这就是「闪」。
    // 现在每一区按**自己的**数据就绪度在原地由骨架淡入内容，全屏只有一层加载态。
    //
    // ProvideShimmer 仍然只包一层：整页所有骨架区块共用一条微光动画
    // （每个区块各挂一条无限动画是 Motion.kt 点名的坑）。
    // 但**只在还有骨架在场时**才起这条动画（工单 413 / review #4 P0-6）：本页的三处骨架
    // 分别由 `loading && events.isEmpty()`（类型 / 热力 / 活动行）与 `calLoading`（贡献墙）
    // 驱动，两处都到齐之后页面上没有任何 `skeletonBlock`，此时若还挂着
    // `rememberInfiniteTransition`，就是一条与界面无关的空转动画时钟。
    //（`ProfileActivity` 的贡献墙骨架在 `PlaceholderSwap` 里，见 `ContributionWall`。）
    // ── 派生数据（2026-11-29 重绘）──
    val stats = remember(calendar) { contributionStats(calendar) }
    val sortedTypes = remember(events) {
        events.groupingBy { it.type.removeSuffix("Event") }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
    val topTypes = remember(sortedTypes) { sortedTypes.take(5) }
    val otherTypes = remember(sortedTypes) { sortedTypes.drop(5) }
    val filteredEvents = remember(events, typeFilter) {
        if (typeFilter.isEmpty()) events else events.filter { it.type.removeSuffix("Event") in typeFilter }
    }
    // 范围只在选中时切一次时间戳：每次重组重新取 now 会让 filteredEvents 白算一遍
    val rangeCutoff = remember(rangeDays) { rangeDays?.let { System.currentTimeMillis() - it * ACTIVITY_DAY_MS } }
    val rangedEvents = remember(filteredEvents, rangeCutoff) {
        if (rangeCutoff == null) filteredEvents else filteredEvents.filter { it.createdAt >= rangeCutoff }
    }
    // 无筛选时 `rangedEvents` 与 `events` 是**同一个列表引用**（两处 `remember` 都走直通分支），
    // 这时直接用后台算好的 [collapsedDefault]，组合期一次 `collapsePushes` 都不跑。
    // 用引用比较而不是「筛选条件为空」判断：条件为空但 `collapsedDefault` 还没跟上时（理论上只有
    // 跨版本残留的记忆会这样），退回现场计算，宁可多算一次也不显示错位的列表。
    val collapsed = remember(rangedEvents, collapsedDefault) {
        if (rangedEvents === events && collapsedDefault.isNotEmpty()) collapsedDefault
        else collapsePushes(rangedEvents)
    }
    val spark7 = remember(calendar) { contributionSpark(calendar, 7) }
    val spark30 = remember(calendar) { contributionSpark(calendar, 30) }
    val spark365 = remember(calendar) { contributionSpark(calendar, 365) }

    ProvideShimmer(active = loading || calLoading) {
        val activeFilterCount = (if (rangeDays != null) 1 else 0) + typeFilter.size
        // 动态页是「内容量随数据增长」的长页：300 条事件到达时，`Column(verticalScroll)`
        // 会把屏幕外的类型分布 / 热力 / 最近活动**一起组合、一起绘制**。
        //
        // 真机 2026-11-30 00:55:31 的这一帧是 298.5ms（动画 136.0 / 绘制 149.9），而首屏只建
        // 8 条活动行时仍在同一量级 —— 说明成本在「整页铺开」，不在「条数」（详见
        // `ACTIVITY_FEED_MAX` 的 KDoc）。改 `LazyColumn` 后，首屏只组合**可见**的分区
        // （概览卡 + 贡献墙），屏幕外的分区在数据到达时不再参与首屏组合/绘制。
        //
        // 换来两处行为差异，都是有意的：
        // ① 活动行逐行 `items`（滚动到才组合），因此不再需要手工「首屏 8 条 + 加载更多」；
        //    总条数仍由 [ACTIVITY_FEED_MAX] 封顶，与重绘前的可见信息量一致；
        // ② 「空态 ↔ 有数据」不再整块 `Crossfade`（它会把整块活动区包成一个 item，
        //    白白把 30 行重新绑回同一帧）；数据到达发生在屏幕外，本来也看不见这次淡入。
        BranchbaseLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp).plusTop(contentPadding.calculateTopPadding()),
        ) {
            // ── ① 概览：三张语义图标卡 + 范围开关 ──
            item(key = "overview-title") {
                SectionTitle(
                    stringResource(R.string.label_activity_overview),
                    if (stats != null) stringResource(R.string.label_by_contribution_calendar) else null,
                )
            }
            item(key = "overview-cards") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RangeStatCard(
                        label = stringResource(R.string.label_last_7_days),
                        value = stats?.week?.toString() ?: "—",
                        role = TintRole.ACCENT,
                        icon = BranchbaseIcons.Filled.Timeline,
                        spark = spark7,
                        selected = rangeDays == 7,
                        enabled = stats != null,
                        onClick = { rangeDays = if (rangeDays == 7) null else 7 },
                        modifier = Modifier.weight(1f),
                    )
                    RangeStatCard(
                        label = stringResource(R.string.label_last_30_days),
                        value = stats?.month?.toString() ?: "—",
                        role = TintRole.DONE,
                        icon = BranchbaseIcons.Filled.Dashboard,
                        spark = spark30,
                        selected = rangeDays == 30,
                        enabled = stats != null,
                        onClick = { rangeDays = if (rangeDays == 30) null else 30 },
                        modifier = Modifier.weight(1f),
                    )
                    RangeStatCard(
                        label = stringResource(R.string.label_last_year),
                        value = stats?.year?.toString() ?: "—",
                        role = TintRole.SUCCESS,
                        icon = BranchbaseIcons.Filled.History,
                        spark = spark365,
                        selected = rangeDays == 365,
                        enabled = stats != null,
                        onClick = { rangeDays = if (rangeDays == 365) null else 365 },
                        modifier = Modifier.weight(1f),
                    )
                }
                val selectedDays = rangeDays
                if (selectedDays == null) {
                    RangeHintCard(text = stringResource(R.string.note_activity_range_hint))
                } else {
                    RangeSummaryTiles(
                        days = selectedDays,
                        contributions = when (selectedDays) {
                            7 -> stats?.week
                            30 -> stats?.month
                            else -> stats?.year
                        }?.toString() ?: "—",
                        peak = when (selectedDays) {
                            7 -> stats?.weekPeak
                            30 -> stats?.monthPeak
                            else -> stats?.yearPeak
                        }?.toString() ?: "—",
                    )
                }
            }

            // ── ② 贡献墙：浮层卡 + 一年 / 半年 ──
            item(key = "wall-title") {
                SectionTitle(stringResource(R.string.label_contribution_wall))
            }
            item(key = "wall") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .cardSurface(shape = RoundedCornerShape(12.dp), level = CardElevation)
                        .padding(bottom = 8.dp),
                ) {
                    ContributionWall(
                        calendar = calendar,
                        loading = calLoading,
                        error = if (calendar == null && !calLoading) stringResource(R.string.error_contributions_unavailable) else null,
                        degradedNote = calDegraded,
                        selectedDate = selectedDay?.date,
                        onDaySelected = { selectedDay = it },
                        half = wallHalf,
                        onToggleHalf = { wallHalf = it },
                        highlightDays = rangeDays,
                    )
                }
            }
            selectedDay?.let { day ->
                item(key = "wall-day-${day.date}") { ContributionDayDetail(day) }
            }

            // ── ③ 类型分布：堆叠条 + 行内条 ──
            item(key = "types-title") {
                SectionTitle(
                    stringResource(R.string.label_activity_by_type),
                    if (topTypes.isNotEmpty()) stringResource(R.string.label_past_90_days) else null,
                )
            }
            item(key = "types") {
                if (loading && events.isEmpty()) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        repeat(3) { TypeBarSkeleton() }
                    }
                } else if (topTypes.isNotEmpty()) {
                    ActivityTypeCard(
                        types = topTypes,
                        other = otherTypes,
                        selected = typeFilter,
                        onToggle = { t ->
                            typeFilter = if (t in typeFilter) typeFilter - t else typeFilter + t
                        },
                        onOpenAll = { filterDrawerOpen = true },
                    )
                }
            }

            // ── ④ 活动热力：受类型筛选联动 ──
            item(key = "heatmap-title") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.label_activity_heatmap),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                    )
                    Spacer(Modifier.weight(1f))
                    if (typeFilter.isEmpty()) {
                        Text(stringResource(R.string.label_past_90_days), fontSize = 12.sp, color = Primer.Blue500)
                    } else {
                        val label = if (typeFilter.size == 1) {
                            typeFilter.first()
                        } else {
                            "${typeFilter.first()} +${typeFilter.size - 1}"
                        }
                        ActiveFilterChip(label = label, role = TintRole.ACCENT) { typeFilter = emptySet() }
                    }
                }
            }
            item(key = "heatmap") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (loading && events.isEmpty()) {
                        HeatmapSkeleton()
                    } else {
                        ActivityHeatmap(filteredEvents)
                    }
                }
            }

            // ── ⑤ 最近活动：筛选片 + 可展开行（逐行 lazy）──
            item(key = "feed-title") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.label_recent_activity),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Primer.Gray150)
                            .clickable { filterDrawerOpen = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            BranchbaseIcons.Filled.FilterList,
                            contentDescription = null,
                            tint = Primer.TextSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.label_filter),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Primer.TextSecondary,
                        )
                        if (activeFilterCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                activeFilterCount.toString(),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Primer.TextSecondary,
                            )
                        }
                    }
                }
            }
            if (rangeDays != null || typeFilter.isNotEmpty()) {
                item(key = "feed-chips") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rangeDays?.let { d ->
                            ActiveFilterChip(label = rangeLabelFor(d), role = TintRole.ACCENT) { rangeDays = null }
                        }
                        typeFilter.forEach { t ->
                            ActiveFilterChip(label = t, role = roleOfType(t)) { typeFilter = typeFilter - t }
                        }
                        Text(
                            stringResource(R.string.action_clear_filters),
                            modifier = Modifier
                                .clickable { rangeDays = null; typeFilter = emptySet() }
                                .padding(4.dp),
                            fontSize = 10.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                }
            }
            if (loading && events.isEmpty()) {
                item(key = "feed-skeleton") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        repeat(4) { EventRowSkeleton() }
                    }
                }
            } else if (collapsed.isEmpty()) {
                item(key = "feed-empty") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                stringResource(R.string.state_no_activity_in_filter),
                                fontSize = 12.sp,
                                color = Primer.TextTertiary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.action_clear_filters),
                                modifier = Modifier
                                    .clickable { rangeDays = null; typeFilter = emptySet() }
                                    .padding(4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Primer.Blue500,
                            )
                        }
                    }
                }
            } else {
                items(
                    count = activityFeedRows(collapsed.size),
                    key = { i ->
                        val e = collapsed[i]
                        "feed:${e.type}:${e.createdAt}:${e.repo}:$i"
                    },
                ) { i ->
                    val e = collapsed[i]
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        EventRow(
                            e,
                            onClick = { if (e.repo.isNotBlank()) onOpenRepo(e.repo) },
                        )
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (filterDrawerOpen) {
        ActivityFilterDrawer(
            rangeDays = rangeDays,
            types = sortedTypes,
            selectedTypes = typeFilter,
            onSelectRange = { d -> rangeDays = if (rangeDays == d) null else d },
            onToggleType = { t ->
                typeFilter = if (t in typeFilter) typeFilter - t else typeFilter + t
            },
            onReset = { rangeDays = null; typeFilter = emptySet() },
            onDismiss = { filterDrawerOpen = false },
        )
    }
}


// ───────────────────────── 动态页重绘：语义卡片 / 类型筛选 / 筛选抽屉 ─────────────────────────

/** 类型短名 → 语义角色（沿用 [EVENT_VISUALS] 的唯一一份映射）。 */
private fun roleOfType(type: String): TintRole =
    (EVENT_VISUALS["${type}Event"] ?: EVENT_VISUAL_FALLBACK).tint

@Composable
private fun rangeLabelFor(days: Int): String = stringResource(
    when (days) {
        7 -> R.string.label_last_7_days
        30 -> R.string.label_last_30_days
        365 -> R.string.label_last_year
        else -> R.string.label_last_7_days
    },
)

/** 近 [days] 天的每日贡献（sparkline 用；按本地日聚合，越靠右越近）。 */
private fun contributionSpark(calendar: ContributionCalendar?, days: Int): List<Int> {
    val list = calendar?.days ?: return emptyList()
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val today = System.currentTimeMillis()
    val out = IntArray(days)
    list.forEach { d ->
        val t = runCatching { fmt.parse(d.date)?.time ?: 0L }.getOrDefault(0L)
        if (t <= 0L) return@forEach
        val age = ((today - t) / ACTIVITY_DAY_MS).toInt()
        if (age in 0 until days) out[days - 1 - age] += d.count
    }
    return out.toList()
}

@Composable
private fun RangeStatCard(
    label: String,
    value: String,
    role: TintRole,
    icon: ImageVector,
    spark: List<Int>,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val tint = role.color()
    Column(
        modifier
            .cardShadow(level = if (selected) CardShadowLevel.Flat else CardShadowLevel.Card, shape = shape)
            .clip(shape)
            .background(if (selected) tint.copy(alpha = 0.10f) else Primer.BackgroundSecondary)
            .border(1.dp, if (selected) tint else Primer.Border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TintChip(icon, role, size = 18.dp, corner = 6.dp, iconSize = 11.dp)
            Spacer(Modifier.weight(1f))
            if (selected) {
                Icon(BranchbaseIcons.Filled.Check, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Primer.TextPrimary,
            maxLines = 1,
        )
        Text(label, fontSize = 10.5.sp, color = Primer.TextTertiary, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        MiniSparkline(
            counts = spark,
            color = tint,
            modifier = Modifier.fillMaxWidth().height(22.dp),
        )
    }
}

@Composable
private fun RangeHintCard(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Primer.Gray150)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(BranchbaseIcons.Filled.FilterList, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            modifier = Modifier.weight(1f),
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            color = Primer.TextSecondary,
        )
    }
}

@Composable
private fun RangeSummaryTiles(days: Int, contributions: String, peak: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RangeTile(
            value = days.toString(),
            label = stringResource(R.string.label_days_highlighted),
            role = TintRole.ACCENT,
            modifier = Modifier.weight(1f),
        )
        RangeTile(
            value = contributions,
            label = stringResource(R.string.label_contributions_short),
            role = TintRole.SUCCESS,
            modifier = Modifier.weight(1f),
        )
        RangeTile(
            value = peak,
            label = stringResource(R.string.label_peak_per_day),
            role = TintRole.DONE,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RangeTile(
    value: String,
    label: String,
    role: TintRole,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val tint = role.color()
    Column(
        modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.24f), shape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = role.textColor(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 9.5.sp,
            color = role.textColor().copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniSparkline(counts: List<Int>, color: Color, modifier: Modifier = Modifier) {
    // 365 根逐日柱在手机上每根不到 1px，几乎看不见；超过 60 天按周聚合成 46~52 根。
    val bars = remember(counts) {
        if (counts.size <= 60) {
            counts
        } else {
            val bucket = (counts.size + 51) / 52
            counts.chunked(bucket).map { it.sum() }
        }
    }
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val max = bars.maxOrNull()?.coerceAtLeast(1) ?: 1
        val gap = 1.dp.toPx()
        val bar = ((size.width - gap * (bars.size - 1)) / bars.size).coerceAtLeast(0.5f)
        val radius = CornerRadius(0.5.dp.toPx())
        bars.forEachIndexed { i, c ->
            val h = (c.toFloat() / max * size.height).coerceAtLeast(0.8f)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (bar + gap), size.height - h),
                size = Size(bar, h),
                cornerRadius = radius,
            )
        }
    }
}
@Composable
private fun ActivityTypeCard(
    types: List<Pair<String, Int>>,
    other: List<Pair<String, Int>>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onOpenAll: () -> Unit,
) {
    val max = (types.firstOrNull()?.second ?: 1).coerceAtLeast(1)
    val otherCount = other.sumOf { it.second }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .cardSurface(shape = RoundedCornerShape(12.dp), level = CardElevation)
            .padding(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            types.forEach { (label, count) ->
                Box(
                    Modifier
                        .weight(count.toFloat().coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(roleOfType(label).color())
                        .clickable { onToggle(label) },
                )
            }
            if (otherCount > 0) {
                Box(
                    Modifier
                        .weight(otherCount.toFloat())
                        .fillMaxHeight()
                        .background(Primer.Gray500)
                        .clickable(onClick = onOpenAll),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        types.forEach { (label, count) ->
            TypeFilterRow(
                label = label,
                count = count,
                max = max,
                selected = label in selected,
                dimmed = selected.isNotEmpty() && label !in selected,
                onToggle = { onToggle(label) },
            )
        }
        if (otherCount > 0) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            R.string.label_activity_other_types,
                            other.size.toString(),
                            otherCount.toString(),
                        ),
                        fontSize = 10.sp,
                        color = Primer.TextTertiary,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        other.forEach { (label, _) ->
                            TintTag(text = label, role = roleOfType(label))
                        }
                    }
                }
                Text(
                    stringResource(R.string.label_all_activity_types),
                    modifier = Modifier.clickable(onClick = onOpenAll).padding(4.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                )
            }
        }
    }
}

@Composable
private fun TypeFilterRow(
    label: String,
    count: Int,
    max: Int,
    selected: Boolean,
    dimmed: Boolean,
    onToggle: () -> Unit,
) {
    val visual = EVENT_VISUALS["${label}Event"] ?: EVENT_VISUAL_FALLBACK
    val tint = visual.tint.color()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) tint.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .alpha(if (dimmed) 0.55f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(visual.icon, visual.tint, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) visual.tint.textColor() else Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.width(64.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Primer.Gray150),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(count.toFloat() / max)
                    .fillMaxHeight()
                    .background(tint),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.label_times_count, count),
            modifier = Modifier.width(46.dp),
            fontSize = 10.5.sp,
            color = if (selected) visual.tint.textColor() else Primer.TextTertiary,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun ActiveFilterChip(label: String, role: TintRole, onClear: () -> Unit) {
    val tint = role.color()
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.12f))
            .clickable(onClick = onClear)
            .widthIn(max = 180.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = role.textColor(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            BranchbaseIcons.Filled.Close,
            contentDescription = null,
            tint = role.textColor(),
            modifier = Modifier.size(10.dp),
        )
    }
}

@Composable
private fun ActivityFilterDrawer(
    rangeDays: Int?,
    types: List<Pair<String, Int>>,
    selectedTypes: Set<String>,
    onSelectRange: (Int) -> Unit,
    onToggleType: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    CardDrawer(
        title = stringResource(R.string.label_activity_filter),
        onDismiss = onDismiss,
        trailing = { close ->
            Text(
                stringResource(R.string.action_reset),
                modifier = Modifier.clickable(onClick = onReset).padding(6.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Blue500,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.action_done),
                modifier = Modifier.clickable(onClick = close).padding(6.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Link,
            )
        },
    ) { _ ->
        Column(
            Modifier
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(R.string.label_activity_range),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextTertiary,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(7, 30, 365).forEach { d ->
                    val on = rangeDays == d
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) Primer.InfoSurface else Primer.Gray150)
                            .border(1.dp, if (on) Primer.Blue500 else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable { onSelectRange(d) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            rangeLabelFor(d),
                            fontSize = 10.5.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) Primer.Blue500 else Primer.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.label_activity_by_type),
                modifier = Modifier.padding(top = 14.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextTertiary,
            )
            types.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { (label, count) ->
                        DrawerTypeChip(
                            label = label,
                            count = count,
                            selected = label in selectedTypes,
                            modifier = Modifier.weight(1f),
                            onClick = { onToggleType(label) },
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DrawerTypeChip(
    label: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val visual = EVENT_VISUALS["${label}Event"] ?: EVENT_VISUAL_FALLBACK
    val tint = visual.tint.color()
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) tint.copy(alpha = 0.12f) else Primer.Gray150)
            .border(1.dp, if (selected) tint else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(visual.icon, visual.tint, size = 18.dp, corner = 6.dp, iconSize = 11.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) visual.tint.textColor() else Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(count.toString(), fontSize = 9.sp, color = Primer.TextTertiary, maxLines = 1)
    }
}

@Composable
private fun EventMeta(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, fontSize = 8.5.sp, color = Primer.TextTertiary, maxLines = 1)
        Text(
            value,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventPushBadges(e: ActivityEvent) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val branch = e.branch
        if (!branch.isNullOrBlank()) {
            EventBadge(text = branch, role = TintRole.NEUTRAL_SUBTLE)
        }
        if (e.pushCount > 1) {
            EventBadge(
                text = stringResource(R.string.label_push_times_badge, e.pushCount.toString()),
                role = TintRole.ACCENT,
            )
        }
        e.head?.let { EventBadge(text = it, role = TintRole.DONE, mono = true) }
    }
}

@Composable
private fun EventBadge(text: String, role: TintRole, mono: Boolean = false) {
    val tint = role.color()
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        color = role.textColor(),
        fontFamily = if (mono) FontFamily.Monospace else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * 「最近活动」空态 / 失败态。
 *
 * 原先是**整页**居中提示（`loading` 之外的两个分支），但那时概览与贡献墙也一起让位了 ——
 * 日历明明已经拿到，却因为事件流为空而整屏报错。现在它只占活动区那三块的位置。
 */
@Composable
private fun ActivityEmptyState(error: String?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (error != null) stringResource(R.string.error_activity_load_failed) else stringResource(R.string.state_no_public_activity),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            error ?: stringResource(R.string.note_activity_hint),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )
    }
}

// ───────────────────────── 骨架屏 ─────────────────────────
//
// 「骨架 → 内容」的分区替换统一走元素级的 [PlaceholderSwap]（`ui/theme/Motion.kt`）：
// 延迟现身（缓存秒回时不闪灰块）+ 骨架先退 / 内容再进（中段不糊）+ 尺寸动画（下方不被顶下去）。
// 这里曾经有一份本地实现 `RegionSwap`（`Crossfade(220ms)`），它有两个固有毛病 ——
// 容器尺寸当帧取两态最大值、两态同时半透明 —— 真机上就是「内容落地那一刻跳一下 + 糊一下」。

/**
 * 三张概览统计卡之一的骨架，尺寸对齐 [StatCard]
 * （8dp 圆角 + 1dp 边框 + 上下 12dp 内边距；数值 20sp、标签 11sp）。
 */
@Composable
private fun StatCardSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Primer.BorderEmphasis, RoundedCornerShape(8.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(44.dp).height(24.dp).skeletonBlock())
        Spacer(Modifier.height(2.dp))
        Box(Modifier.width(56.dp).height(14.dp).skeletonBlock())
    }
}

/**
 * 骨架网格：7 行 × [cols] 列的小方块（贡献墙 10dp 格 / 活动热力 14dp 行高）。
 *
 * 真实网格的列宽是「按可用宽度自适应」的，这里同样用 `weight(1f)` 均分，
 * 所以换屏宽 / 换字体缩放时骨架与内容的列数、行高都对得上。
 *
 * `internal` 而非 `private`：贡献墙骨架（`ContributionWall.kt`）用的是同一份网格 ——
 * 两处各写一份的话，改格子尺寸只会改到其中一处。
 */
@Composable
internal fun SkeletonGrid(cols: Int, cellHeight: Dp) {
    Column(Modifier.fillMaxWidth()) {
        repeat(7) { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = if (row < 6) 2.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(cols) {
                    Box(Modifier.weight(1f).height(cellHeight).skeletonBlock(cornerRadius = 2.dp))
                }
            }
        }
    }
}

/** 给骨架网格套一层与 [ActivityHeatmap] 相同的面板（10dp 圆角 + 1dp 边框 + 10dp 内边距）。 */
@Composable
private fun SkeletonPanel(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .cardSurface(shape = RoundedCornerShape(12.dp), level = CardElevation)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) { content() }
}

/** 活动热力骨架：与 [ActivityHeatmap] 同构（带边框面板 + 7×13 网格 + 汇总条）。 */
@Composable
private fun HeatmapSkeleton() {
    SkeletonPanel {
        SkeletonGrid(cols = 13, cellHeight = 14.dp)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(0.6f).height(12.dp).skeletonBlock())
    }
}

/** 类型分布骨架：对齐 [TypeBar]（标签行 12.5sp + 4dp 间隔 + 7dp 进度条 + 10dp 底距）。 */
@Composable
private fun TypeBarSkeleton() {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.width(64.dp).height(14.dp).skeletonBlock())
            Box(Modifier.width(32.dp).height(13.dp).skeletonBlock())
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth(0.6f).height(7.dp).skeletonBlock(cornerRadius = 4.dp))
    }
}

/**
 * 动态事件行骨架：对齐 [EventRow]（26dp 圆形头像 + 10dp 间隔 + 两行：仓库名 17dp / 描述 17dp）。
 *
 * 刻意**不给真实对象标题留第三行**：标题只有 PR / issue / 发布等类型才有，
 * 而常见的是推送（没有标题）—— 留了就是「骨架比内容高一截」。
 */
@Composable
private fun EventRowSkeleton() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).skeletonBlock(cornerRadius = 13.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxWidth(0.55f).height(17.dp).skeletonBlock())
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(40.dp).height(14.dp).skeletonBlock())
            }
            Spacer(Modifier.height(3.dp))
            Box(Modifier.fillMaxWidth(0.7f).height(17.dp).skeletonBlock())
        }
    }
}

/** 贡献日历统计（近 7 天 / 30 天 / 全年），数据来自 GraphQL，精确到天。 */
private data class ContributionStats(
    val week: Int,
    val month: Int,
    val year: Int,
    val weekPeak: Int,
    val monthPeak: Int,
    val yearPeak: Int,
)

private fun contributionStats(calendar: ContributionCalendar?): ContributionStats? {
    val days = calendar?.days ?: return null
    if (days.isEmpty()) return null
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val today = System.currentTimeMillis()
    var week = 0
    var month = 0
    var weekPeak = 0
    var monthPeak = 0
    days.forEach { d ->
        val t = runCatching { fmt.parse(d.date)?.time ?: 0L }.getOrDefault(0L)
        if (t <= 0L) return@forEach
        val ageDays = (today - t) / ACTIVITY_DAY_MS
        if (ageDays < 7) {
            week += d.count
            if (d.count > weekPeak) weekPeak = d.count
        }
        if (ageDays < 30) {
            month += d.count
            if (d.count > monthPeak) monthPeak = d.count
        }
    }
    return ContributionStats(week, month, calendar.total, weekPeak, monthPeak, days.maxOfOrNull { it.count } ?: 0)
}

/**
 * 贡献日历查询区间（近一年，ISO8601 UTC）。
 *
 * ## 必须按 **UTC 天**取整（1.0.58 修的真实 bug）
 *
 * 原实现是 `[now - 364 天, now]`，`now` 精确到秒 —— 而这个区间**同时是缓存键的一部分**
 * （`profileKey(login, "calendar:$from:$to")`），于是键每次都不同、缓存**永远不可能命中**：
 * 每进一次动态页都要打一遍 GraphQL，贡献墙只能等网络，回来再画一遍（真机 77ms 的绘制帧）。
 * 真机日志里三次进页面拿到的键分别是 `…07:04:22Z` / `…07:04:24Z` / `…07:04:29Z`。
 *
 * 取整到天之后：同一天内键稳定 → L1/L2 都能命中（TTL 10 分钟）→ 过期才回源；
 * 跨 UTC 零点换上一天的键，自然滚动。**结束点取「明天 00:00Z」**（不是今天 00:00Z）——
 * 否则今天那一格会被排除在区间外，墙上的「今天」永远是空的。
 *
 * 区间同时是缓存键与查询参数：查询本身能接受任意时刻，取整只是为了键稳定，
 * 所以这里不需要动 GraphQL 那边。
 */
internal fun contributionRange(nowMs: Long = System.currentTimeMillis()): Pair<String, String> {
    val day = 24L * 60 * 60 * 1000
    val endMs = (nowMs / day + 1) * day
    val startMs = endMs - 365 * day
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
    fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
    return fmt.format(java.util.Date(startMs)) to fmt.format(java.util.Date(endMs))
}

/** 贡献墙点选后的当天明细卡。 */
@Composable
private fun ContributionDayDetail(day: ContributionDay) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp)).background(Primer.Gray150)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(day.date, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                if (day.count > 0) pluralStringResource(R.plurals.label_contribution_count, day.count, day.count) else stringResource(R.string.state_no_contributions),
                fontSize = 11.5.sp,
                color = if (day.count > 0) Primer.Green500 else Primer.TextTertiary,
            )
        }
        if (day.count == 0) {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.note_no_contributions_day), fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Primer.BorderEmphasis, RoundedCornerShape(8.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = Primer.TextTertiary)
    }
}

@Composable
private fun TypeBar(label: String, count: Int, percent: Int) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
            Text(stringResource(R.string.label_times_count, count), fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth(percent / 100f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Primer.Blue500))
    }
}

/** 活动热力：按天聚合过去 13 周（91 天，events API 上限约 90 天）。 */
@Composable
private fun ActivityHeatmap(events: List<ActivityEvent>) {
    val weeks = 13
    val days = weeks * 7
    val levels = listOf(
        ProfileColors.ContributionL0, ProfileColors.ContributionL1,
        ProfileColors.ContributionL2, ProfileColors.ContributionL3, ProfileColors.ContributionL4,
    )
    val dayCounts = remember(events) {
        val dayMs = 24L * 60 * 60 * 1000
        val today = System.currentTimeMillis() / dayMs * dayMs
        val counts = IntArray(days)
        events.forEach { e ->
            if (e.createdAt > 0) {
                val idx = ((today - (e.createdAt / dayMs * dayMs)) / dayMs).toInt()
                if (idx in 0 until days) counts[days - 1 - idx]++
            }
        }
        counts
    }
    val max = (dayCounts.maxOrNull() ?: 0).coerceAtLeast(1)

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Primer.BorderEmphasis, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 2.dp
            // 格子宽度自适应：13 周正好铺满一行（此前固定 9dp，只占约 40% 宽度）
            val cellW = (maxWidth - gap * (weeks - 1)) / weeks
            val cellH = 14.dp
            Canvas(Modifier.fillMaxWidth().height(cellH * 7 + gap * 6)) {
                val w = cellW.toPx()
                val h = cellH.toPx()
                val g = gap.toPx()
                val radius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                dayCounts.forEachIndexed { idx, c ->
                    val col = idx / 7
                    val row = idx % 7
                    val lv = when {
                        c == 0 -> 0
                        c * 4 < max -> 1
                        c * 2 < max -> 2
                        c * 4 < max * 3 -> 3
                        else -> 4
                    }
                    drawRoundRect(
                        color = levels[lv],
                        topLeft = androidx.compose.ui.geometry.Offset(col * (w + g), row * (h + g)),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintTag(
                    stringResource(R.string.label_activity_total_value, dayCounts.sum()),
                    TintRole.ACCENT,
                )
                TintTag(
                    stringResource(R.string.label_max_per_day_value, max),
                    TintRole.DONE,
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.label_less), fontSize = 9.5.sp, color = Primer.TextTertiary)
            levels.forEach { c ->
                Spacer(Modifier.width(3.dp))
                Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
            }
            Spacer(Modifier.width(3.dp))
            Text(stringResource(R.string.label_more), fontSize = 9.5.sp, color = Primer.TextTertiary)
        }
    }
}

/**
 * 事件类型 → 图标 + 语义色。
 *
 * 常量表存**角色**而不是 `Color`（主题色只能在 composable 里读，表要能留在顶层常量区），
 * 颜色在渲染点 `.color()` 解析 —— 这套约定见 `ui/theme/TintRole.kt`。
 * 换掉原先的 emoji 字形（`⇧ ＋ − ★ ⑂ ◉ ⇄ ◆`）：那些字形在不同字体下粗细、基线都不一致，
 * 且全是灰的 —— 一屏「推送到 main」看不出类型差别，「谁做了什么」只能靠读文字。
 */
private data class EventVisual(val icon: ImageVector, val tint: TintRole)

private val EVENT_VISUALS: Map<String, EventVisual> = mapOf(
    "PushEvent" to EventVisual(BranchbaseIcons.Filled.Commit, TintRole.ACCENT),
    "CreateEvent" to EventVisual(BranchbaseIcons.Filled.Add, TintRole.SUCCESS),
    "DeleteEvent" to EventVisual(BranchbaseIcons.Filled.Delete, TintRole.DANGER),
    "WatchEvent" to EventVisual(BranchbaseIcons.Filled.Star, TintRole.WARNING),
    "ForkEvent" to EventVisual(BranchbaseIcons.AutoMirrored.Filled.CallSplit, TintRole.DONE),
    "IssueCommentEvent" to EventVisual(BranchbaseIcons.AutoMirrored.Filled.Comment, TintRole.NEUTRAL_SUBTLE),
    "IssuesEvent" to EventVisual(BranchbaseIcons.Filled.ErrorOutline, TintRole.WARNING),
    "PullRequestEvent" to EventVisual(BranchbaseIcons.AutoMirrored.Filled.CallMerge, TintRole.DONE),
    "PullRequestReviewEvent" to EventVisual(BranchbaseIcons.Filled.RateReview, TintRole.DONE),
    "PullRequestReviewCommentEvent" to EventVisual(BranchbaseIcons.AutoMirrored.Filled.Comment, TintRole.DONE),
    "ReleaseEvent" to EventVisual(BranchbaseIcons.Filled.LocalOffer, TintRole.WARNING),
    "PublicEvent" to EventVisual(BranchbaseIcons.Filled.Public, TintRole.ACCENT),
    "MemberEvent" to EventVisual(BranchbaseIcons.Filled.PersonAdd, TintRole.SUCCESS),
    "GollumEvent" to EventVisual(BranchbaseIcons.AutoMirrored.Filled.Article, TintRole.NEUTRAL_SUBTLE),
)

/** 表里没有的类型（GitHub 会新增事件类型）用中性图标兜底，不显示成「未知」。 */
private val EVENT_VISUAL_FALLBACK = EventVisual(BranchbaseIcons.Filled.History, TintRole.NEUTRAL_SUBTLE)

/**
 * 动态事件行（**浮层卡 + 语义图标牌 + 可展开**）。
 *
 * 2026-11-29 重绘：头像 + 右下角角标 → 26dp `TintChip`。看自己的动态时头像不提供信息，
 * 类型才是；展开后给分支 / 提交数 / 最新 sha 与「在 Branchbase 中打开」，
 * 不再「只能点一下跳仓库」。
 */
@Composable
private fun EventRow(e: ActivityEvent, onClick: () -> Unit) {
    val context = LocalContext.current
    val visual = EVENT_VISUALS[e.type] ?: EVENT_VISUAL_FALLBACK
    var expanded by remember(e) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable { expanded = !expanded }
            .padding(horizontal = 9.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            TintChip(visual.icon, visual.tint, size = 26.dp, corner = 8.dp, iconSize = 15.dp)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        e.repo.ifBlank { stringResource(R.string.label_unknown_repo) },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(relativeTime(e.createdAt), fontSize = 10.5.sp, color = Primer.TextTertiary)
                }
                Spacer(Modifier.height(3.dp))
                if (e.type == "PushEvent" && e.branch != null) {
                    EventPushBadges(e)
                } else {
                    EventBadge(
                        text = e.detail.resolve(context),
                        role = (EVENT_VISUALS[e.type] ?: EVENT_VISUAL_FALLBACK).tint,
                    )
                }
                if (e.title != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        e.title,
                        fontSize = 11.5.sp,
                        color = Primer.TextTertiary,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                BranchbaseIcons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = Primer.TextTertiary,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(if (expanded) 180f else 0f),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Primer.Gray150)
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EventMeta(
                        label = stringResource(R.string.label_branch),
                        value = e.branch ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    EventMeta(
                        label = stringResource(R.string.label_commit),
                        value = stringResource(R.string.label_times_count, e.pushCount),
                        modifier = Modifier.weight(1f),
                    )
                    EventMeta(
                        label = stringResource(R.string.label_head),
                        value = e.head ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    stringResource(R.string.action_open_in_branchbase),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clickable {
                            if (e.repo.isNotBlank()) onClick()
                        }
                        .padding(2.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                )
            }
        }
    }
}

// ───────────────────────── 顶栏图标卡 & 底栏 ─────────────────────────

/**
 * 个人主页右上角的「项目」浮层图标卡。
 *
 * 与登出卡是**同一套卡面**（[FloatCardRowHeight] 32dp 正方形 / [FloatCardShape] 9dp /
 * [CardShadowLevel.Subtle]），图标沿用 More 面板里的紫色 `Dashboard`（[TintRole.DONE]）——
 * 换了位置不该换脸，用户在面板里认的是这枚紫色图标。
 *
 * 长按出提示气泡「项目」：图标没有文字，光看一枚紫色图标不一定知道它开的是哪一页；
 * 按住只出提示、不触发动作（`FloatingCardButton` 的 `hint` 语义）。
 */
@Composable
private fun ProfileProjectsButton(onClick: () -> Unit) {
    ProfileTopIconCard(
        icon = BranchbaseIcons.Filled.Dashboard,
        tint = TintRole.DONE,
        labelRes = R.string.nav_projects,
        onClick = onClick,
    )
}

/**
 * 个人主页右上角的「任务」浮层图标卡。
 *
 * 与项目卡、登出卡是**同一套卡面**，图标沿用 More 面板里的蓝色 `Timeline`（[TintRole.ACCENT]）。
 * 长按出提示气泡「任务」：按住只出提示、不触发动作。
 */
@Composable
private fun ProfileTasksButton(onClick: () -> Unit) {
    ProfileTopIconCard(
        icon = BranchbaseIcons.Filled.Timeline,
        tint = TintRole.ACCENT,
        labelRes = R.string.nav_tasks,
        onClick = onClick,
    )
}

/**
 * 顶栏右侧的图标卡（与返回卡同一套卡面）：同色图标 + 长按提示。
 *
 * 抽出这一份是为了让「项目」「任务」两枚卡不会各抄一遍 `FloatingCardButton` 的参数 ——
 * 卡面尺寸 / 圆角 / 阴影 / 图标边长只有一处，改一处两枚卡一起变。
 */
@Composable
private fun ProfileTopIconCard(
    icon: ImageVector,
    tint: TintRole,
    @StringRes labelRes: Int,
    onClick: () -> Unit,
) {
    val label = stringResource(labelRes)
    FloatingCardButton(
        onClick = onClick,
        modifier = Modifier.size(FloatCardRowHeight),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(0.dp),
        hint = label,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint.color(),
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 个人主页右上角的「登出」浮层图标卡。
 *
 * 与左上角的返回卡是**同一套卡面**（[FloatCardRowHeight] 32dp 正方形 / [FloatCardShape] 9dp /
 * [CardShadowLevel.Subtle]），只是图标换成危险色的登出图标 —— 它是破坏性动作，用红色标出来，
 * 不跟「编辑资料」那种中性动作混成同一个颜色。
 *
 * 点一下**只开确认框**（[ProfileLogoutDialog]），不直接执行 —— 破坏性动作必须过确认。
 * 「设置」页底部的登出行仍保留它自己的确认框（规范 §7.2），两处互不影响。
 *
 * 长按出提示气泡「退出当前登录账号」：图标没有文字，光看一枚红色「出门」图标不一定知道它动的是哪个账号；
 * 按住只出提示、不触发动作（`FloatingCardButton` 的 `hint` 语义）。
 */
@Composable
private fun ProfileLogoutButton(onClick: () -> Unit) {
    FloatingCardButton(
        onClick = {
            Logger.ui("打开登出确认框", "Compose")
            onClick()
        },
        modifier = Modifier.size(FloatCardRowHeight),
        shape = FloatCardShape,
        level = CardShadowLevel.Subtle,
        contentPadding = PaddingValues(0.dp),
        hint = stringResource(R.string.hint_sign_out_current_account),
    ) {
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.Logout,
            contentDescription = stringResource(R.string.action_sign_out_alt),
            tint = Primer.Red500,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 登出卡的二级确认框：两条出路 —— 直接退出当前账号，或去账号页切换账号。
 *
 * 标题 = 动词 + 对象名、正文三条（会发生什么 / 影响范围 / 能否撤销）与设置页那一只**同一份文案**
 * （`confirm_sign_out_title` / `confirm_sign_out_body`，规范 §7.2 / §7.3）。
 * 确认按钮写动词「退出当前账号」并用危险色；另一枚不是「取消」而是「切换账号」——
 * 不少人点登出其实是想换一个账号，直接退出去得重新授权一次。取消仍是点框外 / 返回键（[onDismiss]）。
 */
@Composable
private fun ProfileLogoutDialog(
    login: String,
    onDismiss: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchAccount: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (login.isNotBlank()) stringResource(R.string.confirm_sign_out_title, login) else stringResource(R.string.action_sign_out),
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
            TextButton(onClick = onSignOut) {
                Text(stringResource(R.string.action_sign_out_current), color = Primer.DangerText)
            }
        },
        dismissButton = {
            TextButton(onClick = onSwitchAccount) { Text(stringResource(R.string.action_switch_account)) }
        },
    )
}

/**
 * Profile 页底部导航：主项（概览 / 仓库 / 动态 / 设置；列表搬去主 Tab 时少一格「仓库」）。
 *
 * 两种材质共用同一份槽位，只在最后一步分叉：
 * - `glass = true`（设置 → 外观开了「悬浮玻璃导航栏」）：[GlassBar] —— 液态玻璃 + 折射滑块；
 * - `glass = false`（默认）：[FloatingBar] —— 实心悬浮胶囊 + 凸起滑块包裹选中项。
 *
 * 栏高 48dp、栏宽/格宽/图标尺寸都由布局判定引擎给（4 个槽位收成约 294dp 后居中）；
 * 主项**不画文字**（读屏名仍是 `tab.labelRes`）。
 *
 * ⋮ 手柄与 More 面板原先也在这里：项目、任务搬去顶栏图标卡、设置变成 Tab 之后，
 * 一个要先把 ⋮ 点开的面板里已经没有任何东西可放 —— 个人页不再有 More 入口。
 * （手柄与面板本身也在 691 随仓库页一起移除。）
 */
@Composable
private fun ProfileNavigationBar(
    selected: ProfileTab,
    onSelect: (ProfileTab) -> Unit,
    glass: Boolean = false,
    /** 这次渲染哪几格：列表搬去主 Tab 时调用方把「仓库」那一格去掉。 */
    tabs: List<ProfileTab> = ProfileTab.entries,
) {
    val items = tabs.map { t ->
        GlassBarItem(
            icon = t.icon,
            labelRes = t.labelRes,
            selected = t == selected,
            onClick = { onSelect(t) },
        )
    }

    if (glass) {
        GlassBar(items = items)
    } else {
        FloatingBar(items = items)
    }
}

// ───────────────────────── 通用仓库卡片 & 数据模型 ─────────────────────────

/**
 * 骨架屏占位卡数量。
 *
 * 取 3 而不是「按屏高铺满」：热门仓库区最多 4 张卡，仓库页首屏也远不到 5 张 ——
 * 占位数量多于内容会出现「骨架比内容还长，数据回来页面缩短」的反向跳动。
 */
private const val PROFILE_REPO_SKELETON_COUNT = 3

/**
 * 仓库卡骨架：**结构与尺寸都与 [RepoCard] 一一对应**
 * （同 12dp 圆角 / 同白面 + 阴影 / 同 h14·v8 内边距 / 同 6dp 底距；
 * 名称行 14dp + 描述行 12dp + 语言行 12dp，行间 2dp / 6dp）。
 *
 * 热门仓库区与「仓库」页共用这一份：两处的真实卡片本来就是同一个 [RepoCard]，
 * 骨架各写一份的话，改卡片尺寸时只会改到其中一处，另一处就开始「数据到达时跳一下」。
 */
@Composable
private fun RepoCardSkeleton() {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).cardSurface()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // 名称行整行留给仓库名 —— 星数已搬进元信息行（见 RepoCard）
        Box(Modifier.fillMaxWidth(0.45f).height(14.dp).skeletonBlock())
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth(0.85f).height(12.dp).skeletonBlock())
        Spacer(Modifier.height(6.dp))
        // 元信息行：语言点 + 语言名 + ★ + 数字，与 RepoCard 的三个占位一一对应
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).skeletonBlock(cornerRadius = 5.dp))
            Spacer(Modifier.width(4.dp))
            Box(Modifier.width(48.dp).height(12.dp).skeletonBlock())
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(14.dp).skeletonBlock(cornerRadius = 7.dp))
            Spacer(Modifier.width(2.dp))
            Box(Modifier.width(24.dp).height(12.dp).skeletonBlock())
        }
    }
}

/**
 * 仓库卡（热门仓库区 / 仓库页共用）。
 *
 * 尺寸与配色对齐首页「常用仓库」卡（见 c77e8fc 与 [com.branchbase.ui.home.HomeScreen] 的 RepoCard）：
 * 白面 + 4dp 阴影、12dp 圆角（`ui/CardSurface.kt`），内边距 h14·v8，卡距 6dp，名字 14sp，
 * 描述 12sp / 行高 15sp / 最多 2 行，名字↔描述 2dp，描述↔元信息 6dp。
 *
 * 描边（原 1dp [Primer.BorderEmphasis]）在这套压缩参数下已经多余：浅色板上它是**一圈黑线**，
 * 卡距一收到 6dp，边框反而成了相邻两张卡之间最响的东西。
 *
 * 元信息行**无条件渲染**，且星数在这一行而不是名称行右侧：语言是可空的
 * （`/user/repos` 里大量仓库的 `language` 是 null），元信息行若只装语言，
 * 没有语言的仓库就整行消失、卡片比邻居矮约 22dp，读起来像被截断；
 * 留一条等高空行又会被误读成「还在加载」（与空描述的处理相反 —— 那里用的是占位文字，
 * 但语言不能编造「未知语言」）。星数必然有值，把它放进这一行，
 * 行就永远不会空 —— 首页 / 常用仓库页 / 星标页都是这套写法。
 */
@Composable
private fun RepoCard(repo: RepoItem, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 6.dp)
            // 与首页仓库卡同一套（ui/CardSurface.kt）：白面 + 4dp 阴影、圆角 12dp。
            // 1.4.64：Gray100 下线 —— 灰底在浅色下靠 5% 明度差硬造分组，深色下又等于 canvasSubtle。
            .cardSurface()
            .clickable { onClick() }
            // 竖向比横向收得更狠：留白是这张卡最高的成本项，横向再收会让文字贴边
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            repo.name,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.Blue500,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        if (repo.description != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                repo.description,
                fontSize = 12.sp,
                // 显式写行高：12sp 走默认（≈16.2sp）会让两行描述多出 2dp；15sp 是 1.25 倍
                lineHeight = 15.sp,
                color = Primer.TextSecondary,
                // 描述只做提示，不值得为第 3 行撑高整张卡；点进去看全
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            // 没有描述也是信息：留一行居中的灰字占位，卡片节奏不断档。
            // GitHub 的 description 大量为 null（parseRepos 已归一成 null），这不是理论情况。
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.state_no_repo_description),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = Primer.TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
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
                    contentDescription = stringResource(R.string.label_stars),
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text("${repo.stars}", fontSize = 12.sp, color = Primer.TextSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                    contentDescription = stringResource(R.string.action_fork),
                    tint = Primer.IconSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text("${repo.forks}", fontSize = 12.sp, color = Primer.TextSecondary)
            }
        }
    }
}

internal data class RepoItem(
    val name: String,
    val fullName: String,
    val description: String? = null,
    val language: String? = null,
    val stars: Long = 0,
    val forks: Long = 0,
    /** 与当前账号的关系（账号仓库 / 协作仓库 / 非账号仓库 / 非协作仓库）。 */
    val relation: RepoRelation? = null,
    /** 持有者类型（"User" / "Organization"）—— 区分「协助者」与「团队」。 */
    val ownerType: String = "",
    /** 是不是复刻（fork）—— 私有无复刻的来源问题要靠它 + 权限一起解释。 */
    val isFork: Boolean = false,
    /** 更细的访问身份（账号持有 / 协助者 / 团队 / 只读）。 */
    val access: com.branchbase.ui.repository.RepoAccessKind? = null,
    /** 最近推送时间（ISO-8601）；列表按它排序。 */
    val pushedAt: String = "",
    val isPrivate: Boolean = false,
)

/**
 * 解析仓库列表（`/user/repos` 等）。
 *
 * [me] 是当前登录账号：列表接口会返回 `permissions` 与 `private`，据此把每个仓库判成
 * 账号仓库 / 协作仓库 / 非账号仓库 / 非协作仓库（判定规则见 [repoRelationOf]）——
 * 「我的仓库」列表里其实混着协作仓库，不区分的话用户会以为都是自己的。
 */
internal fun parseRepos(json: String, me: String = ""): List<RepoItem> {
    return runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val it = arr.getJSONObject(i)
            RepoItem(
                name = it.optNonNullString("name"),
                fullName = it.optNonNullString("full_name"),
                description = it.optNonNullString("description").takeIf { d -> d.isNotBlank() },
                language = it.optNonNullString("language").takeIf { l -> l.isNotBlank() },
                stars = it.optLong("stargazers_count"),
                forks = it.optLong("forks_count"),
                pushedAt = it.optNonNullString("pushed_at").ifBlank { it.optNonNullString("updated_at") },
                isPrivate = it.optBoolean("private", false),
                relation = repoRelationOf(
                    ownerLogin = it.optJSONObject("owner")?.optNonNullString("login"),
                    me = me,
                    canPush = it.optJSONObject("permissions")?.optBoolean("push", false) ?: false,
                    canPull = it.optJSONObject("permissions")?.optBoolean("pull", true) ?: true,
                    isPrivate = it.optBoolean("private", false),
                ),
                ownerType = it.optJSONObject("owner")?.optNonNullString("type").orEmpty(),
                isFork = it.optBoolean("fork", false),
                access = com.branchbase.ui.repository.repoAccessKindOf(
                    ownerLogin = it.optJSONObject("owner")?.optNonNullString("login"),
                    ownerType = it.optJSONObject("owner")?.optNonNullString("type"),
                    me = me,
                    canPush = it.optJSONObject("permissions")?.optBoolean("push", false) ?: false,
                ),
            )
        }
    }.getOrDefault(emptyList())
}
