package com.branchbase.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.branchbase.ui.search.SearchType
import com.branchbase.ui.home.FrequentReposScreen
import com.branchbase.ui.home.HomeScreen
import com.branchbase.ui.navigation.BACK_LOG_TAG
import com.branchbase.ui.navigation.BackStackController
import com.branchbase.ui.navigation.FloatingNavigationBar
import com.branchbase.ui.navigation.GlassNavigationBar
import com.branchbase.ui.navigation.BackDisposition
import com.branchbase.ui.navigation.backDisposition
import com.branchbase.ui.navigation.NavDestination
import com.branchbase.ui.navigation.NavigationShell
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.navigation.layeredBelow
import com.branchbase.ui.navigation.SpringCoverSwitcher
import com.branchbase.ui.navigation.rememberTopLevelBackAction
import com.branchbase.ui.notification.NotificationScreen
import com.branchbase.ui.notification.NotifSnapshot
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.NotifTarget
import com.branchbase.messages.ui.NotifListRequest
import com.branchbase.ui.notification.SecurityAlertScreen
import com.branchbase.ui.profile.LocalRepoScreen
import com.branchbase.ui.profile.ProfileScreen
import com.branchbase.ui.profile.ProfileTab
import com.branchbase.ui.profile.MyReposTab
import com.branchbase.ui.profile.SubPage
import com.branchbase.ui.repository.RepoDeepLink
import com.branchbase.ui.repository.RepoDeepLinkSaver
import com.branchbase.ui.repository.RepoPage
import com.branchbase.ui.repository.RepositoryScreen
import com.branchbase.ui.search.SearchScreen
import com.branchbase.ui.log.Logger
import com.branchbase.ui.settings.GlassNavigationRuntime
import com.branchbase.ui.settings.ReposTabRuntime
import androidx.compose.ui.platform.LocalContext

/**
 * 主界面骨架：底部导航（2 Tab：首页 / 消息）+ 内容区。
 *
 * 个人页不作为 Tab，改为点击首页头像进入（返回键回首页）；
 * 原先的「探索」Tab 只有占位页，已随占位页一并移除。
 *
 * ## 页面切换为什么改成「路由 + PageSwitcher」
 *
 * 原来是 5 个「提前 return」的 if 依次判断（仓库详情 → 安全警报 → 个人页 → 搜索 → Tab 骨架）：
 * 状态一变整棵内容树直接换掉，**没有任何过渡**，观感是硬切。
 * 现在先算出唯一路由 [MainRoute]，交给 [PageSwitcher] 按层级做位移动画：
 * 进子页从右滑入、返回向右滑出。Tab 之间不走这一层 —— 它们由 [SpringCoverSwitcher] 做
 * 「弹簧覆盖」（见 `ui/navigation/SpringCover.kt`），导航栏一动不动。
 *
 * 路由 `when` 的顺序 = 原来的 return 顺序（前者优先），语义完全等价；
 * 返回键也从「每个页面各挂一个 BackHandler」收敛成**按当前路由分派的一个**，
 * 避免动画期间新旧两个页面的 BackHandler 同时存在、抢同一个返回事件。
 *
 * ## 底部导航为什么在 [NavigationShell] 里、而不在 [PageSwitcher] 里
 *
 * 骨架原来是 `PageSwitcher { ... Scaffold(bottomBar = 导航栏) ... }`：栏长在切换器**里面**，
 * 于是切 Tab（`MainRoute.Tabs` 带上 selected 时）会被同级动效连栏一起播位移 + 交叉淡入 ——
 * 用户看到的就是「切页面时导航栏上下跳」。现在栏归 [NavigationShell]（在切换器外面），
 * Tab 也不进外层路由（Tab 是内容区自己的维度，由内层 [SpringCoverSwitcher] 渲染）：
 * **页面切换只动页面，外壳一动不动**。
 */
@Composable
fun MainScreen(
    sessionJson: String,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(NavDestination.Home) }
    var showProfile by remember { mutableStateOf(false) }
    val glassNavigation by GlassNavigationRuntime.enabled.collectAsState()
    // 「主 Tab 显示仓库列表」（设置 → 默认行为管理）：开 = 主底栏多一枚「仓库」Tab、列表从个人页搬过来；
    // 关 = 恢复原状（两枚 Tab，列表回个人页）。两处栏都读这一份运行时状态。
    val reposOnMainTab by ReposTabRuntime.enabled.collectAsState()
    val navDestinations = if (reposOnMainTab) {
        NavDestination.entries
    } else {
        NavDestination.entries.filter { it != NavDestination.Repositories }
    }
    // 在设置里把这枚 Tab 关掉时别停在已经不存在的那一格上 —— 落回首页
    LaunchedEffect(reposOnMainTab) {
        if (!reposOnMainTab && selected == NavDestination.Repositories) selected = NavDestination.Home
    }

    // 「添加账号」的登录页整屏接管时，state 一变这棵子树会被销毁；返回时重建，
    // 导航状态全丢 —— 用户从「设置 → 账号管理」进去的，回来却落在别处。
    // 落点寄存在 MainNavMemory（进程内，不受销毁影响），这里**消费一次**即恢复：
    // 读走就清空，否则用户下次正常启动还会被拽回「账号管理」。
    var pendingSubPage by remember { mutableStateOf<SubPage?>(null) }
    // 「首页 → 我的工作 · 我的仓库」：进个人页时直接落在仓库列表（消费后清空）。
    var pendingProfileTab by remember { mutableStateOf<ProfileTab?>(null) }
    LaunchedEffect(Unit) {
        MainNavMemory.consume()?.let { route ->
            selected = when (route.tab) {
                MainNavMemory.MainTab.MESSAGES -> NavDestination.Notifications
                MainNavMemory.MainTab.HOME -> NavDestination.Home
            }
            if (route.onProfile) {
                showProfile = true
                // 子页名认不出来就停在个人页主页，总比落错页好
                pendingSubPage = route.profileSubPage?.let { name ->
                    SubPage.entries.firstOrNull { it.name == name }
                }
            }
            Logger.ui("恢复上次落点：tab=${route.tab} 个人页=${route.onProfile} 子页=${route.profileSubPage}", "Compose")
        }
    }
    var showSearch by remember { mutableStateOf(false) }
    // 搜索页的预填（«待我审查 / 分配给我» 用）；null = 空搜索页
    var searchQuery by remember { mutableStateOf<String?>(null) }
    var searchType by remember { mutableStateOf<SearchType?>(null) }
    // 这次进搜索页是不是「新开的一页」：搜索条 / 预填入口进来都算，搜索页处理完就收回去。
    // 不带它的话，ViewModel 里上一次的词、类型和结果会跟着进「空搜索页」（475 真机）。
    var searchFresh by remember { mutableStateOf(false) }
    // 「常用仓库」置顶管理页（首页长按标题 / 点管理图标进入；见 FrequentReposScreen）
    var showFrequent by remember { mutableStateOf(false) }
    // 「本地仓库」独立页（2026-12-24）：原先是个人页的子页（`SubPage.LocalRepo`），只能从个人页那条线进 ——
    // 首页「本机 · 本地仓库」要先开个人页再压子页（两跳），设置里的入口也把个人页主页压在底下。
    // 现在它是主界面的一层路由、排在所有页面之上：哪一页打开它，返回就回哪一页。
    var showLocalRepos by remember { mutableStateOf(false) }
    // 仓库页的返回栈（不是单个 `showRepo`）：仓库 A 里点开仓库 B（README 链接 / 复刻结果）
    // 时 B 压栈，返回先回 A；从首页 / 搜索 / 通知这类外部入口打开时用 `resetTo` 换根，
    // 不会把上一个仓库当成「上一层」。`rememberSaveable` 让进程被回收后仍能回到原处。
    val repoStack = rememberSaveable(saver = BackStackController.saver(RepoDeepLinkSaver)) {
        BackStackController<RepoDeepLink>()
    }

    /** 从外部入口打开仓库：替换掉之前的历史（返回直接回宿主，而不是上一个仓库）。 */
    fun openRepo(link: RepoDeepLink) {
        repoStack.resetTo(link)
    }

    /** 在仓库页内部打开另一个仓库（链接 / 复刻）：压栈，返回时回到当前仓库。 */
    fun openRepoFromRepo(link: RepoDeepLink) {
        repoStack.push(link)
    }

    /** 关掉栈顶仓库页；只有一层时回到宿主（Tab 骨架）。 */
    fun closeRepo() {
        repoStack.pop()
    }
    var showSecurity by remember { mutableStateOf<NotifTarget.Security?>(null) }
    // 未读徽标与首页「待处理」卡片同源：订阅快照的未读数。
    // 原来只有「消息页组合时上报」这一个来源 —— 冷启动停在下 Tab 时徽标恒为 0，
    // 而首页卡片已经有数字（首页预取已填过快照），两处自相矛盾。
    val snapshotUnread by NotifSnapshot.unreadFlow.collectAsState()
    var notifUnread by remember { mutableStateOf(snapshotUnread) }
    LaunchedEffect(snapshotUnread) { notifUnread = snapshotUnread }
    // 首页「我的工作」跳进消息页某个轨道列表的请求：每次都换一个 `seq`，同一个列表连点两次也能重新应用。
    var notifListRequest by remember { mutableStateOf<NotifListRequest?>(null) }
    var notifListSeq by remember { mutableStateOf(0L) }
    fun openNotifList(list: NotifList) {
        notifListSeq += 1L
        notifListRequest = NotifListRequest(list, notifListSeq)
        selected = NavDestination.Notifications
    }

    // 唯一路由（条件顺序与原「提前 return」一致，前者优先）。
    // 「本地仓库」排在最前面：它可能从任何一层打开（仓库 Tab / 首页 / 设置页 / 仓库详情），
    // 压在谁上面谁就留在返回链里，返回时原样回到那一页（见 backCache）。
    val currentRepo = repoStack.current
    val currentSecurity = showSecurity
    val route: MainRoute = when {
        showLocalRepos -> MainRoute.LocalRepos
        currentRepo != null -> MainRoute.Repo(currentRepo)
        currentSecurity != null -> MainRoute.Security(currentSecurity)
        showProfile -> MainRoute.Profile
        showSearch -> MainRoute.Search
        showFrequent -> MainRoute.FrequentRepos
        else -> MainRoute.Tabs
    }

    // 返回键按路由分派：顶层 Tab → **再按一次退出应用**（不再回登录页，见 TopLevelBack.kt）；
    // 更深的路由 → 关掉当前页。
    //
    // 两个坑都踩过，一起焊死：
    // 1. 早先写的是 `enabled = route.depth > 0`（顶层整个关掉），把「顶层按返回」让给了外层
    //    LoginFlow 的兜底 handler —— 中间多一层门（如提交模式引导页）就漏成「直接退出 App」；
    // 2. 改成 `enabled = true` 之后，退场动画期间（外层 PageSwitcher 已切走）这个
    //    handler 仍然启用，会把用户紧接着的第二次返回键吃掉 —— 「再按一次退出」失灵。
    //    现在由 PageBackHandler 叠加 LocalPageActive：**只有当前页能抢返回键**。
    val confirmExit = rememberTopLevelBackAction()
    // 这一层只管**顶层**（Tab 骨架）：退回上一层由下面 PageSwitcher 的 `onBack` 兜底
    // （那条规则是穷尽 `when`，新增路由漏不掉）。两层各管一段，不再互相抄一份路由判断。
    PageBackHandler { confirmExit() }

    /**
     * 子页的**默认返回**：一条规则（穷尽 `when` ⇒ 新增路由必须在这里表态）。
     *
     * 老写法是「每个页面自己在 `onBack` 回调里清自己的状态」，主界面这四条路由还算好找，
     * 仓库页那边十几个子页就漏了一个（见 [RepositoryScreen]）。
     */
    fun leavePage() {
        when (route) {
            MainRoute.Tabs -> Unit
            MainRoute.LocalRepos -> showLocalRepos = false
            MainRoute.Profile -> showProfile = false
            MainRoute.Search -> {
                showSearch = false
                searchQuery = null
                searchType = null
                searchFresh = false
            }
            MainRoute.FrequentRepos -> showFrequent = false
            is MainRoute.Repo -> closeRepo()
            is MainRoute.Security -> showSecurity = null
        }
    }

    /**
     * 返回缓存：当前页按返回会依次落到的页（近的在前）。
     *
     * 路由是「一串条件谁先成立谁赢」：关掉当前页那一层，下一条成立的就是返回落点（[layeredBelow]）；
     * 仓库页里再点开别的仓库时返回栈里还有上一层仓库（`repoStack`），它们排在更前面。
     */
    val backCache: (MainRoute) -> List<MainRoute> = { current ->
        val under = layeredBelow(
            listOf(
                MainRoute.LocalRepos.takeIf { showLocalRepos },
                currentRepo?.let { MainRoute.Repo(it) },
                currentSecurity?.let { MainRoute.Security(it) },
                MainRoute.Profile.takeIf { showProfile },
                MainRoute.Search.takeIf { showSearch },
                MainRoute.FrequentRepos.takeIf { showFrequent },
            ),
            current,
            MainRoute.Tabs,
        )
        val deeper = if (current is MainRoute.Repo) {
            repoStack.snapshot().dropLast(1).asReversed().map { MainRoute.Repo(it) }
        } else {
            emptyList()
        }
        deeper + under
    }

    // 底部导航栏由 [NavigationShell] 持有（**不在**下面的 PageSwitcher 里）。
    // 放进切换器里的话，切 Tab 会被同级动效连着整条栏一起播（2026-09 之前那 2% 垂直位移就是这样
    // 把「切页面时导航栏上下跳」带出来的：旧栏上移、新栏上浮、两栏错位叠着）；
    // 现在同级已是纯淡化，这条规则仍不变 —— 页面切换只动页面。
    // 栏只在「该出现」时进出（进子页自己收起）。
    NavigationShell(
        bar = {
            // 同一个版式的两种材质：玻璃开 = 液态玻璃胶囊，关 = 实心悬浮胶囊（凸起滑块包裹选中项）。
            if (glassNavigation) {
                GlassNavigationBar(
                    selected = selected,
                    onSelect = { selected = it },
                    // 与下面实心栏同一个来源（`NotifSnapshot.unreadFlow`），两种栏都显示未读数
                    badgeCounts = mapOf(NavDestination.Notifications to notifUnread),
                    destinations = navDestinations,
                )
            } else {
                FloatingNavigationBar(
                    selected = selected,
                    onSelect = { selected = it },
                    badgeCounts = mapOf(NavDestination.Notifications to notifUnread),
                    destinations = navDestinations,
                )
            }
        },
        // 只有 Tab 骨架有底部导航；仓库详情 / 个人页 / 搜索都是全屏页。
        barVisible = route is MainRoute.Tabs,
        // 侧滑返回时跟着露出来的栏：按返回会落到的上一页是 Tab 骨架才露
        barVisibleBelow = backCache(route).firstOrNull() == MainRoute.Tabs,
        modifier = Modifier.fillMaxSize(),
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            PageSwitcher(
                state = route,
                onBack = ::leavePage,
                modifier = Modifier.fillMaxSize(),
                label = "main-page",
                // 返回缓存（708）：关闭个人页 / 搜索页 / 常用仓库页时，Tab 骨架（首页 + 消息）原地变当前页，
                // 不再从零重组（见 PageBackCache.kt）。2026-12-18 真机日志：关闭个人页 46 次里 40 次 500ms 内有
                // ≥100ms 的慢帧、28 次绘制 ≥80ms，就是这一层重建首页那一帧。
                backCache = backCache,
            ) { r ->
                when (r) {
                    // 本地仓库（独立页）：列表 + 它自己的决策页群都在这一层里，返回回调用它的那个页面
                    MainRoute.LocalRepos -> LocalRepoScreen(sessionJson, onBack = { showLocalRepos = false })

                    // 仓库详情页（点击仓库进入；通知深链接可直达详情子页）
                    is MainRoute.Repo -> RepositoryScreen(
                        sessionJson = sessionJson,
                        owner = r.link.owner,
                        repo = r.link.repo,
                        onBack = { closeRepo() },
                        onOpenRepo = { o, r2 -> openRepoFromRepo(RepoDeepLink(o, r2)) },
                        initial = r.link,
                        // 仓库对比页的 0 文件入口：带着目标子页进个人页。
                        // 复用 `pendingSubPage`，与冷启动恢复走同一条 `initialSubPage` 通道。
                        onOpenProfileSubPage = { sub ->
                            pendingSubPage = sub
                            repoStack.clear()
                            showProfile = true
                        },
                        // 仓库对比页的 0 文件入口（本地仓库那一档）：独立页压在仓库详情之上，
                        // 仓库页留在返回链里 —— 返回回到对比页，而不是绕道个人页。
                        onOpenLocalRepo = { showLocalRepos = true },
                    )

                    // 安全警报落地页（通知 Security 类型直达；提供「查看仓库」入口）
                    is MainRoute.Security -> SecurityAlertScreen(
                        sessionJson = sessionJson,
                        owner = r.target.owner,
                        repo = r.target.repo,
                        title = r.target.title,
                        subjectUrl = r.target.subjectUrl,
                        onBack = { showSecurity = null },
                        onOpenRepo = {
                            showSecurity = null
                            openRepo(RepoDeepLink(r.target.owner, r.target.repo))
                        },
                    )

                    // 个人页（头像进入）
                    MainRoute.Profile -> ProfileScreen(
                        sessionJson = sessionJson,
                        // 从寄存点恢复个人页里的子页（例如「设置 → 账号管理」）。
                        // 用户自己按返回时清空它，否则下次进个人页会被拽回旧子页。
                        initialSubPage = pendingSubPage,
                        initialSubPageConsumed = { pendingSubPage = null },
                        initialTab = pendingProfileTab,
                        initialTabConsumed = { pendingProfileTab = null },
                        // 列表在主 Tab 时：概览页的「仓库」统计卡退出个人页、落到主界面的「仓库」Tab
                        onOpenReposTab = {
                            showProfile = false
                            selected = NavDestination.Repositories
                        },
                        onBack = {
                            // 670：返回操作自己留痕（见 ProfileScreen.backSubPage 的同一条注）
                            Logger.ui("返回 · 关闭个人页", BACK_LOG_TAG)
                            showProfile = false
                        },
                        onLogout = onLogout,
                        onOpenRepo = { fullName ->
                            val parts = fullName.split("/")
                            if (parts.size >= 2) openRepo(RepoDeepLink(parts[0], parts[1]))
                        },
                        // 子页里的深链接（设置 → 本地仓库 的「进入」）：目标由子页决定，
                        // 主界面只负责把它挂到仓库路由上（与搜索页的 onOpenInApp 同一条路）
                        onOpenRepoDeepLink = { openRepo(it) },
                        // 设置 → 存储 / 提交模式里的「本地仓库」：独立页压在个人页之上，返回回到那一页
                        onOpenLocalRepo = { showLocalRepos = true },
                    )

                    // 搜索页（搜索框进入）
                    MainRoute.Search -> SearchScreen(
                        sessionJson = sessionJson,
                        initialQuery = searchQuery,
                        initialType = searchType,
                        freshEntry = searchFresh,
                        onFreshEntryHandled = { searchFresh = false },
                        onBack = {
                            showSearch = false
                            searchQuery = null
                            searchType = null
                            searchFresh = false
                        },
                        // 结果点进仓库/issue/PR/提交/文件：与通知深链接同一条路由，
                        // 返回时回到搜索页（搜索词与结果由 SearchViewModel + 缓存保留）
                        onOpenInApp = { openRepo(it) },
                    )

                    // 常用仓库置顶管理页（首页长按标题进入）
                    MainRoute.FrequentRepos -> FrequentReposScreen(
                        sessionJson = sessionJson,
                        onBack = { showFrequent = false },
                    )

                    // Tab 骨架（首页 / 消息：弹簧覆盖切换，见 ui/navigation/SpringCover.kt）
                    //
                    // 顶部内边距原来由 Scaffold 的 innerPadding 给（HomeScreen / NotificationScreen
                    // 自己不带状态栏内边距）；骨架换成 NavigationShell 后，壳子只管底部导航栏那一块，
                    // 顶部在这里补 —— 只取「非底部」的系统栏内边距，底部由导航栏自己负责（M3 NavigationBar
                    // 自带 windowInsets），两处都取会叠成两层。
                    MainRoute.Tabs -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.systemBars.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                                ),
                            ),
                    ) {
                        // Tab 是内容区自己的维度（不进外层路由）：这里做弹簧覆盖，导航栏一动不动。
                        //
                        // 为什么是覆盖而不是原来的 fade-through（`TabSwitcher` 那套保活淡化）：这两枚 Tab 是
                        // **左右并列的两个世界**，用户要的是「新的一页从侧面盖上来」，而 fade-through
                        // 的中段会有一瞬空白 —— 那是「内容被换掉了」，不是「换了个世界」。
                        // 方向由 [NavDestination] 的声明次序给出（首页在左、消息在右），
                        // 页面自己不需要写任何「我是往前还是往后」的判断。
                        SpringCoverSwitcher(
                            state = selected,
                            order = { it.ordinal },
                            modifier = Modifier.fillMaxSize(),
                            label = "main-tab",
                        ) { dest ->
                            when (dest) {
                                NavDestination.Home -> HomeScreen(
                                    sessionJson = sessionJson,
                                    onProfileClick = { showProfile = true },
                                    onSearchClick = {
                                        searchQuery = null
                                        searchType = null
                                        searchFresh = true
                                        showSearch = true
                                    },
                                    onOpenSearch = { query, type ->
                                        searchQuery = query
                                        searchType = type
                                        searchFresh = true
                                        showSearch = true
                                    },
                                    onRepoClick = { fullName ->
                                        val parts = fullName.split("/")
                                        if (parts.size >= 2) openRepo(RepoDeepLink(parts[0], parts[1]))
                                    },
                                    onOpenNotifications = { selected = NavDestination.Notifications },
                                    onOpenNotifList = { openNotifList(it) },
                                    onEditFrequent = { showFrequent = true },
                                    // 待处理条目（PR / issue）：与搜索结果、通知深链接同一条仓库路由
                                    onOpenRepoDeepLink = { openRepo(it) },
                                    // 本机 · 本地仓库：独立页（原先要先开个人页再压子页）
                                    onOpenLocalRepos = { showLocalRepos = true },
                                    // 我的工作 · 我的仓库：列表在主 Tab 时就地切过去，否则进个人页的仓库列表
                                    onOpenMyRepos = {
                                        if (reposOnMainTab) {
                                            selected = NavDestination.Repositories
                                        } else {
                                            showProfile = true
                                            pendingProfileTab = ProfileTab.Repositories
                                        }
                                    },
                                )

                                // 「仓库」Tab：当前登录账号的仓库列表（与个人页那一格同一份 UI / 同一份缓存）。
                                // 开关关掉时这一格不会被渲染（栏里没有它、选中态也会被上面的 effect 拉回首页）。
                                NavDestination.Repositories -> MyReposTab(
                                    sessionJson = sessionJson,
                                    onOpenRepo = { fullName ->
                                        val parts = fullName.split("/")
                                        if (parts.size >= 2) openRepo(RepoDeepLink(parts[0], parts[1]))
                                    },
                                    // 顶栏右上角的图标入口（本地仓库模式下出现）：直接跳本地仓库独立页
                                    onOpenLocalRepos = { showLocalRepos = true },
                                )

                                NavDestination.Notifications -> NotificationScreen(
                                    sessionJson = sessionJson,
                                    onOpenTarget = { target ->
                                        when (target) {
                                            is NotifTarget.Security -> showSecurity = target
                                            else -> openRepo(toDeepLink(target))
                                        }
                                    },
                                    onUnreadCountChange = { notifUnread = it },
                                    requestedList = notifListRequest,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 主界面顶层路由。
 *
 * 层级（[PageLevel.depth]）决定切换方向：Tab 骨架在最外层（0），个人页 / 搜索是第二层（1），
 * 仓库详情与安全警报可能从任意一层打开、也可能互相跳转，因此放第三层（2）——
 * 这样「首页 → 仓库详情」是推进（从右进），「仓库详情 → 个人页」是返回（向右出）。
 * 「本地仓库」独立页（3）压在所有页面之上：它从哪一层打开都是推进，返回回调用它的那一页。
 */
private sealed interface MainRoute : PageLevel {

    /**
     * Tab 骨架（首页 / 消息）。
     *
     * **刻意不带「当前 Tab」**：Tab 是内容区自己的维度（由 [SpringCoverSwitcher] 渲染），不是「换页」。
     * 把 selected 塞进路由的话，切 Tab 就等于换了路由 —— 外层 [PageSwitcher] 会当成同级换页，
     * 把整块内容连导航栏一起播位移 + 交叉淡入（而且内层切换器还会再播一次），
     * 这正是「切页面时导航栏上下跳」的来源。外层路由只描述「在哪一层」。
     */
    data object Tabs : MainRoute {
        override val depth: Int get() = 0
    }

    /**
     * 「本地仓库」独立页（2026-12-24 由个人页子页拆出来）。
     *
     * 层级取 3（比仓库详情 / 安全警报还深一层）：它可能从任何一层打开 —— 仓库 Tab 与首页（0）、
     * 个人页的设置（1）、仓库详情的对比页（2）。层级只决定动画方向（推进 = 从右进），取最大才能保证
     * 不管从哪一层打开都是「推进」；返回时按返回链回到调用它的那一页。
     */
    data object LocalRepos : MainRoute {
        override val depth: Int get() = 3
    }

    data object Profile : MainRoute {
        override val depth: Int get() = 1
    }

    data object Search : MainRoute {
        override val depth: Int get() = 1
    }

    /** 「常用仓库」置顶管理页：从首页打开，与搜索页同一层（首页 → 它 = 推进） */
    data object FrequentRepos : MainRoute {
        override val depth: Int get() = 1
    }

    data class Repo(val link: RepoDeepLink) : MainRoute {
        override val depth: Int get() = 2

        /**
         * 首帧重页：进仓库详情那一帧真机测到 **244ms**，其中 181.8ms 在「动画」段（= 这一帧的重组）。
         * 标上它 = 放弃方向位移、只做短淡化（判据见 [PageLevel.heavyFirstFrame]）。
         */
        override val heavyFirstFrame: Boolean get() = true
    }

    data class Security(val target: NotifTarget.Security) : MainRoute {
        override val depth: Int get() = 2
    }
}

/** 通知跳转目标 → 仓库深链接（WorkflowRun 可直达 Run 详情；CheckSuite/CheckRun 只能落到工作流 tab） */
private fun toDeepLink(t: NotifTarget): RepoDeepLink = when (t) {
    is NotifTarget.Issue -> RepoDeepLink(t.owner, t.repo, issueNumber = t.number)
    is NotifTarget.Pull -> RepoDeepLink(t.owner, t.repo, pullNumber = t.number)
    is NotifTarget.Commit -> RepoDeepLink(t.owner, t.repo, commitSha = t.sha)
    is NotifTarget.Run -> if (t.runId > 0) RepoDeepLink(t.owner, t.repo, runId = t.runId) else RepoDeepLink(t.owner, t.repo, page = RepoPage.Workflows)
    is NotifTarget.Workflows -> RepoDeepLink(t.owner, t.repo, page = RepoPage.Workflows)
    is NotifTarget.Security -> RepoDeepLink(t.owner, t.repo)
    is NotifTarget.Repo -> RepoDeepLink(t.owner, t.repo)
}
