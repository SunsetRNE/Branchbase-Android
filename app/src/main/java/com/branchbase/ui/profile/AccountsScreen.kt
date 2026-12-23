package com.branchbase.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.Account
import com.branchbase.core.AccountStatus
import com.branchbase.core.AccountStore
import com.branchbase.core.AuthKind
import com.branchbase.core.LocalRepos
import com.branchbase.core.SessionRepository
import com.branchbase.uikit.CardDrawer
import com.branchbase.uikit.TintChip
import com.branchbase.ui.auth.AccountScopesScreen
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageLevel
import com.branchbase.ui.navigation.PageSwitcher
import com.branchbase.ui.theme.Avatar
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.theme.color
import com.branchbase.theme.textColor
import kotlinx.coroutines.launch

/**
 * 账号管理页（属设置页规范里的「账户」组，见 `docs/specs/settings-design.md` §三）。
 *
 * 支持：新增（外层跳登录流程）、切换、删除、检查（`GET /user` 判定封禁/失效）。
 *
 * 删除语义：只移除账号记录，该账号的本地仓库与任务记录保留 ——
 * 重新添加同 login 的账号后自动重新可见，其他账号始终看不到。
 *
 * ## 2026-11-29 改版：表面压密 + 三语义底色 + 动作进抽屉
 *
 * 这一轮把「设置二级页」统一到 1.4.99 / 2.0.0 的浮层语言（与消息页、提交模式页同一套）：
 *
 * 1. **表面只留身份与结论**：每行一张 `cardSurface(10dp, 2dp)` 浮层卡（卡距 4dp、
 *    内边距 h10·v7、头像 26dp、单行 13sp（企业域名才多一行 10.5sp）），仓库数 / 检查时间 / 认证方式全部下沉。
 *    原来那一排四枚徽标在本页是「第二屏才读得到的信息」，却天天占着一行高度。
 * 2. **三语义底色兜住内容**：卡底色直接取状态语义面（`SuccessSurface` / `WarningSurface` /
 *    `DangerSurface`），文字用对应的文字角色（`SuccessTextStrong` / `WarningTextStrong` /
 *    `DangerText` —— 见 `TintRole.textColor` 与 `ThemeContrastTest`）。健康、要留意、已失效
 *    三种结论扫一眼就分得开，不需要读字。未检查保持中性面：没有结论就不该染色。
 * 3. **关键设置进抽屉**：卡片不再挂 `⋮` 菜单，点卡片 = 打开该账号的 `CardDrawer`
 *    （检查 / 切换 / 删除 + 完整信息 + 隔离说明）；页头那枚计数徽标开汇总抽屉
 *    （全部检查 + 隔离说明）。抽屉是项目里唯一那份自绘浮层（`ui/CardDrawer.kt`），
 *    与搜索选项、消息页筛选、分支选择、个人页动态筛选抽屉同源。
 *
 * 密度口径（411dp 宽）：旧卡片 ≈ 44 头像 + 10 徽标行 + 24 内边距 + 10 卡距 ≈ 88dp/账号；
 * 现在 26 头像 / 单行文字 ≈ 40dp + 4 卡距 ≈ 44dp/账号，一屏能多看见 2~3 个账号。
 *
 * ## 2026-12-05：账号抽屉里多一行「已授予的权限」
 *
 * 那一行开一个子页（`ui/auth/ScopeScreens.kt` 的 `AccountScopesScreen`）：进页现查一次
 * `x-oauth-scopes`，逐项画已授予 / 缺失 / 无法核对，底部给「重新授权 / 更换密钥」。
 * 子页由本页自己用 [PageSwitcher] 推入（列表 ⇄ 子页），不占个人页的 `SubPage` 枚举：
 * 路由要带「哪个账号」，而 `ProfileRoute.Sub` 只有页面身份。
 */
@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
) {
    val context = LocalContext.current
    // Activity 作用域：与列表里拿到的是**同一个**实例（见 AccountsListScreen 的说明）
    val loginViewModel: com.branchbase.ui.auth.LoginViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var route by remember { mutableStateOf<AccountsRoute>(AccountsRoute.List) }

    // 切换器外面垫一层随主题走的画布底色（淡入淡出那一档中间会留一段空白，别露出窗口底色）。
    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        PageSwitcher(
            state = route,
            // 子页这一格按系统返回 = 弹回列表；列表那一格不抢（事件继续交给外层个人页的返回栈）
            onBack = { route = AccountsRoute.List },
            isSubPage = { it is AccountsRoute.Scopes },
            modifier = Modifier.fillMaxSize(),
            label = "accounts",
            // 返回缓存：权限子页的上一页就是账号列表
            backCache = { if (it is AccountsRoute.Scopes) listOf(AccountsRoute.List) else emptyList() },
        ) { r ->
            when (r) {
                AccountsRoute.List -> AccountsListScreen(
                    onBack = onBack,
                    onAdd = onAdd,
                    onOpenScopes = { route = AccountsRoute.Scopes(it.id) },
                )
                is AccountsRoute.Scopes -> {
                    val account = remember(r.accountId) {
                        AccountStore.accounts(context).firstOrNull { it.id == r.accountId }
                    }
                    if (account == null) {
                        // 账号已不存在（抽屉关掉才能删，理论上到不了这里）：兜底弹回列表
                        LaunchedEffect(r.accountId) { route = AccountsRoute.List }
                    } else {
                        AccountScopesScreen(
                            sessionJson = account.session,
                            onBack = { route = AccountsRoute.List },
                            viaKey = account.auth == AuthKind.PAT,
                            onReauthorize = {
                                // 与「添加账号」同一条通道：整屏接管 + 寄存「我在哪」，返回时回到本页。
                                rememberAccountsHere()
                                loginViewModel.addAccount()
                                // 直接进该账号原来那种登录方式的介绍页（重新授权 / 更换密钥），少绕一次欢迎页；
                                // 从介绍页按返回会回到「新增欢迎页」，再按一次才放弃这一轮。
                                if (account.auth == AuthKind.PAT) loginViewModel.showKeyIntro() else loginViewModel.showOAuthIntro()
                                onAdd()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 本页内部的路由：账号列表 ⇄ 某个账号的「已授予的权限」。 */
private sealed interface AccountsRoute : PageLevel {
    /** 账号列表（depth 0：这一格不抢返回键）。 */
    data object List : AccountsRoute {
        override val depth: Int get() = 0
    }

    /** 某个账号的「已授予的权限」子页（depth 1：返回 = 弹回列表）。 */
    data class Scopes(val accountId: String) : AccountsRoute {
        override val depth: Int get() = 1
    }
}

/**
 * 寄存「我在哪」：新增登录流程会整屏接管，返回时靠这份寄存回到本页
 * （否则落在个人页主页，而不是这里）。「添加账号」与「重新授权 / 更换密钥」共用。
 */
private fun rememberAccountsHere() {
    com.branchbase.ui.main.MainNavMemory.remember(
        com.branchbase.ui.main.MainNavMemory.Route(
            tab = com.branchbase.ui.main.MainNavMemory.MainTab.HOME,
            onProfile = true,
            profileSubPage = SubPage.Accounts.name,
        ),
    )
}

@Composable
private fun AccountsListScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    /** 打开该账号的「已授予的权限」子页。 */
    onOpenScopes: (Account) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Activity 作用域：与根 [com.branchbase.ui.auth.LoginFlow] 拿到的是**同一个**实例，
    // 所以这里触发的新增流程，根布局那条流也会收到（见 LoginViewModel.addAccount）
    val loginViewModel: com.branchbase.ui.auth.LoginViewModel = androidx.lifecycle.viewmodel.compose.viewModel()

    var accounts by remember { mutableStateOf(AccountStore.accounts(context)) }
    var currentId by remember { mutableStateOf(AccountStore.current(context)?.id) }
    var checking by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteTarget by remember { mutableStateOf<Account?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    /** 当前打开的账号抽屉（存 id 而不是 [Account]：检查完状态要跟着刷新）。 */
    var drawerId by remember { mutableStateOf<String?>(null) }
    /** 页头汇总抽屉（全部检查 + 隔离说明）。 */
    var summaryOpen by remember { mutableStateOf(false) }

    fun reload() {
        accounts = AccountStore.accounts(context)
        currentId = AccountStore.current(context)?.id
    }

    // 本地仓库数要读目录（[LocalRepos.count] 是 File.listFiles）。放进 remember 按账号列表缓存，
    // 不要留在每帧的组合里 —— 旧版在卡片参数上裸调，滚动时每帧都在数文件。
    val repoCounts = remember(accounts) {
        accounts.associate { it.login to LocalRepos.count(context, it.login) }
    }

    /** 检查单个账号（委托给 [com.branchbase.core.AccountChecks]，与启动检查同一套判定）。 */
    suspend fun check(a: Account) {
        checking = checking + a.id
        com.branchbase.core.AccountChecks.check(context, a)
        checking = checking - a.id
        reload()
    }

    // 新增流程结束（登录成功）后刷新列表：新账号应当立刻出现在这里。
    // 这一步不能省 —— 本页在 Tab 保活的树里，不会因为「离开过」而自动重建。
    val addingAccount by com.branchbase.ui.auth.AddAccountFlow.activeState
    LaunchedEffect(addingAccount) {
        if (!addingAccount) reload()
    }

    // ⚠️ 这里**不能**用 `DisposableEffect { onDispose { finish() } }` 顺手清理 ——
    // 第一版就是这么写的，结果「添加账号」完全没反应：登录界面接管整屏时本页会被
    // dispose，那个 onDispose 恰好把刚置上的标记清掉（等于自己取消自己）。
    // 残留改用「进入时丢弃过期标记」兜底，见 AddAccountFlow.begin 的踩坑记录。

    LaunchedEffect(Unit) {
        Logger.ui("进入账号管理页", "Compose")
        // 上一次「进了新增流程又中途离开」的残留标记在这里丢掉（见 add 的说明）
        if (com.branchbase.ui.auth.AddAccountFlow.dropIfStale()) {
            Logger.ui("丢弃过期的「新增账号」标记（上次进入后未完成）", "Compose")
            loginViewModel.endAddAccount()   // 两条通道一起收，避免不一致
        }
        reload()
        // 进入即探测，但**只探结论陈旧的**（见 AccountChecks.isStale）。
        //
        // 两处改动的理由（1.0.77，真机日志）：
        // ① 原来只跳过「已检查过」的账号，结论一旦是「令牌已失效」，用户每次进设置都会被再报
        //    一次同样的事 —— 同一件事反复说，主观上就成了「老是报失效」；
        // ② 更要紧的是**启动检查的结果原本不生效**：`AccountStore.add` 每次登录都把
        //    `lastCheck` 重置为 0 / `status` 重置为 UNKNOWN，于是启动时那次检查（`MainActivity`
        //    后台线程写在同一个 store 里）刚到设置页就被当成「没查过」，必然重探一遍。
        //    根因已在那侧修掉（见 `AccountStore.add` 的注释），这里靠 isStale 的时间窗口兜住。
        val stale = accounts.filter {
            com.branchbase.core.AccountChecks.isStale(it.status, it.lastCheck)
        }
        stale.forEach { check(it) }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageScaffold(
            title = stringResource(R.string.nav_account),
            onBack = onBack,
            trailing = {
                SummaryBadge(
                    count = accounts.size,
                    status = summarize(accounts),
                    checking = checking.isNotEmpty(),
                    onClick = { summaryOpen = true },
                )
            },
        ) { pv ->
            // 反馈文字并入列表首位（2026-12-17 裁决）；没有账号时没有列表可滚，留在顶栏下面
            if (accounts.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(pv)) {
                    feedback?.let {
                        Text(
                            it,
                            fontSize = 11.5.sp,
                            color = Primer.TextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.state_no_accounts), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.note_sign_in_to_manage), fontSize = 12.sp, color = Primer.TextTertiary)
                        }
                    }
                }
            } else {
                BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) {
                    feedback?.let {
                        item {
                            Text(
                                it,
                                fontSize = 11.5.sp,
                                color = Primer.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(accounts, key = { it.id }) { a ->
                        AccountRow(
                            account = a,
                            isCurrent = a.id == currentId,
                            isChecking = checking.contains(a.id),
                            onClick = {
                                Logger.ui("打开账号抽屉 @${a.login}", "Compose")
                                drawerId = a.id
                            },
                        )
                    }
                    item {
                        AddAccountCard {
                            // 记一行：这个功能出过一次「点了没反应」，当时日志里查不到任何线索
                            Logger.ui("点「添加账号」→ 进入新增登录流程", "Compose")
                            // 先寄存「我在哪」：新增登录页会整屏接管，本页与整个主界面子树都会被销毁，
                            // 返回时靠这份寄存恢复回来（否则落在个人页主页，而不是这里）
                            rememberAccountsHere()
                            // 两条都发：loginViewModel 那条是给根布局的（已验证会重组的通道），
                            // AddAccountFlow 是真源；onAdd 保留给宿主做别的钩子
                            loginViewModel.addAccount()
                            onAdd()
                            Logger.ui(
                                "新增流程标记 = ${com.branchbase.ui.auth.AddAccountFlow.active}",
                                "Compose",
                            )
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }

    // ── 汇总抽屉：全部检查 + 隔离说明（原来常驻页尾的那段话） ────────────────
    if (summaryOpen) {
        CardDrawer(
            title = stringResource(R.string.nav_account),
            onDismiss = { summaryOpen = false },
            trailing = { close ->
                TextButton(onClick = close) {
                    Text(stringResource(R.string.action_done), fontSize = 13.sp, color = Primer.Link)
                }
            },
        ) { close ->
            DrawerActionRow(
                icon = BranchbaseIcons.Filled.Refresh,
                role = TintRole.ACCENT,
                label = stringResource(R.string.action_check_all),
                value = if (checking.isEmpty()) {
                    pluralStringResource(R.plurals.label_account_count, accounts.size, accounts.size)
                } else {
                    stringResource(R.string.state_checking_ellipsis)
                },
                enabled = checking.isEmpty(),
                onClick = {
                    close()
                    scope.launch { accounts.forEach { check(it) } }
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.note_account_isolation),
                fontSize = 11.5.sp,
                color = Primer.TextTertiary,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(6.dp))
        }
    }

    // ── 账号抽屉：检查 / 切换 / 删除 + 完整信息 ────────────────────────────
    val drawerAccount = accounts.firstOrNull { it.id == drawerId }
    if (drawerAccount != null) {
        AccountDrawer(
            account = drawerAccount,
            isCurrent = drawerAccount.id == currentId,
            isChecking = checking.contains(drawerAccount.id),
            repoCount = repoCounts[drawerAccount.login] ?: 0,
            onDismiss = { drawerId = null },
            onCheck = {
                drawerId = null
                scope.launch { check(drawerAccount) }
            },
            onOpenScopes = {
                drawerId = null
                onOpenScopes(drawerAccount)
            },
            onSwitch = {
                drawerId = null
                // 切号 = 写 current_account → SessionRepository 发布新活动会话 →
                // LoginFlow 的 key(accountId) 按新账号重建 UI 树（不再 Activity.recreate()）。
                // 通知快照 / L1 缓存 / 网页 Cookie 由 SessionRepository 一并失效。
                if (SessionRepository.switchTo(context, drawerAccount.id)) {
                    reload()
                    feedback = context.getString(R.string.state_switched_account, drawerAccount.login)
                }
            },
            onDelete = {
                drawerId = null
                deleteTarget = drawerAccount
            },
        )
    }

    deleteTarget?.let { target ->
        // 同一账号可能同时存在两种登录方式（OAuth + 密钥，见 AccountStore.indexOfSameIdentity），
        // 所以标题与说明都必须点名**哪一种** —— 只说「删除账号 @X」会让人以为两条一起没了
        val sameLoginOthers = accounts.count { it.login.equals(target.login, ignoreCase = true) } - 1
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    stringResource(R.string.confirm_delete_account_title, target.login, stringResource(target.auth.labelRes)),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Column {
                    Text("@${target.login} · ${stringResource(target.auth.labelRes)}", fontSize = 12.5.sp, color = Primer.TextSecondary)
                    if (sameLoginOthers > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.note_delete_account_only_this, sameLoginOthers),
                            fontSize = 12.sp,
                            color = Primer.TextSecondary,
                            lineHeight = 18.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.note_delete_account_keeps_data, repoCounts[target.login] ?: 0),
                        fontSize = 12.sp,
                        color = Primer.TextTertiary,
                        lineHeight = 18.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val login = target.login
                    // 走 SessionRepository：删账号表记录 + 清旧单账号键（防冷启复活），
                    // 删的是当前账号时还要清掉它留在进程内的缓存与网页会话
                    SessionRepository.removeAccount(context, target.id)
                    reload()
                    feedback = context.getString(R.string.state_account_deleted, login, context.getString(target.auth.labelRes))
                    deleteTarget = null
                }) { Text(stringResource(R.string.action_delete), color = Primer.DangerText) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

// ───────────────────────────── 表面：高密度浮层卡 ─────────────────────────────

/**
 * `AccountStore.Account.host` 的默认值（见 `Account` 的构造参数）。
 *
 * 只在「要不要多画一行域名」这一处比较用：默认域名不占位，企业版才占。
 */
private const val DEFAULT_HOST = "github.com"

/**
 * 一行账号：**浮层卡 + 三语义底色**（细则见文件头）。
 *
 * 卡是**整张点击目标**（无内部 `⋮`）：点开抽屉，动作都在里面 ——
 * 一行里塞两枚点击目标在触屏上本来就容易点错，而这三个动作（检查 / 切换 / 删除）
 * 本来也不属于「浏览列表」这件事。
 */
@Composable
private fun AccountRow(
    account: Account,
    isCurrent: Boolean,
    isChecking: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val fill = statusFill(account.status)
    // 当前账号用主色描边；未检查（没有语义面）用中性描边兜出卡边；有语义面时不需要额外描边
    val borderColor = when {
        isCurrent -> Primer.Blue500
        fill == null -> Primer.Border
        else -> Color.Transparent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardShadow(level = CardShadowLevel.Subtle, shape = shape)
            .clip(shape)
            .background(fill ?: Primer.BackgroundSecondary)
            .border(if (isCurrent) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            url = account.avatarUrl,
            login = account.login,
            size = 26.dp,
            // 卡底是语义浅色，头像底下垫一层纸白：首字母占位与浅色头像都还读得清
            background = Primer.BackgroundPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    account.login,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isCurrent) {
                    Spacer(Modifier.width(5.dp))
                    CurrentChip()
                }
            }
            // 副行只在**域名不是 github.com** 时才画（企业版 GitHub 才需要这一行）：
            // 默认域名与登录名都是噪声 —— 上一版是 `@login · github.com`，两段在多数账号上都白占一行。
            // 仓库数 / 检查时间 / 认证方式都在抽屉里，表面只回答「是谁、什么状态」。
            if (!account.host.isBlank() && !account.host.equals(DEFAULT_HOST, ignoreCase = true)) {
                Spacer(Modifier.height(1.dp))
                Text(
                    account.host,
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        if (isChecking) {
            CircularProgressIndicator(modifier = Modifier.size(9.dp), color = statusText(account.status), strokeWidth = 1.5.dp)
            Spacer(Modifier.width(5.dp))
        }
        Text(
            stringResource(account.status.labelRes),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = statusText(account.status),
            maxLines = 1,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Primer.TextTertiary,
            modifier = Modifier.size(15.dp),
        )
    }
}

/** 「当前」：主色文字 + 12% 主色底，比旧的白底徽标小一档，不抢登录名的视觉宽度。 */
@Composable
private fun CurrentChip() {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Primer.Blue500.copy(alpha = 0.12f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            stringResource(R.string.label_current),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.AccentText,
        )
    }
}

/** 「添加账号」：中性浮层卡（它是动作，不是账号，不参与三语义）。 */
@Composable
private fun AddAccountCard(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(BranchbaseIcons.Filled.Add, contentDescription = null, tint = Primer.Blue500, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        // 「添加账号」= 再登一个号（当前账号保持登录、凭据不动）。
        // 它的出口是登录流程里的返回键 → 回到本页，因此这里不再自称「登录」。
        Text(stringResource(R.string.action_add_account), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
    }
}

// ───────────────────────────── 页头：计数徽标 = 汇总抽屉入口 ─────────────────────────────

/**
 * 页头徽标：`N 个账号` + 展开箭头，点开汇总抽屉。
 *
 * 颜色同样走三语义（最坏的结论决定整枚徽标的底色）：用户不进抽屉也能看出
 * 「有没有号出事了」。检查进行中降为中性灰，避免「正在检查」被误读成某个结论。
 */
@Composable
private fun SummaryBadge(
    count: Int,
    status: AccountStatus,
    checking: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (checking) Primer.Gray150 else (statusFill(status) ?: Primer.Gray150)
    val fg = if (checking) Primer.TextSecondary else statusText(status)
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.label_account_count, count, count),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
        Icon(BranchbaseIcons.Filled.ExpandMore, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
    }
}

// ───────────────────────────── 抽屉 ─────────────────────────────

/**
 * 单账号抽屉：完整信息 + 四个动作。
 *
 * 顺序按「会不会毁东西」排：检查（只读）→ 已授予的权限（只读）→ 切换（可逆）→ 删除（不可逆，危险色）。
 * 删除仍然走 `AlertDialog` 二次确认（规范 §6.4：不可逆动作不在抽屉里一步完成）。
 */
@Composable
private fun AccountDrawer(
    account: Account,
    isCurrent: Boolean,
    isChecking: Boolean,
    repoCount: Int,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onOpenScopes: () -> Unit,
    onSwitch: () -> Unit,
    onDelete: () -> Unit,
) {
    val checkText = checkTextOf(account.lastCheck)
    CardDrawer(
        title = account.login,
        onDismiss = onDismiss,
        trailing = { close ->
            TextButton(onClick = close) {
                Text(stringResource(R.string.action_done), fontSize = 13.sp, color = Primer.Link)
            }
        },
    ) { close ->
        // 身份块：头像 + login + host + 状态（这一行是信息，不承载动作）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(
                url = account.avatarUrl,
                login = account.login,
                size = 40.dp,
                background = Primer.BackgroundSecondary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        account.login,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(6.dp))
                        CurrentChip()
                    }
                }
                // 域名单独成徽章：`@login · host` 那句里只有 host 有信息量（多数账号还是默认域名，
                // 但抽屉是「完整信息」的地方，默认域名也照样给出，只是不再混在正文里）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "@${account.login}",
                        fontSize = 11.5.sp,
                        color = Primer.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(5.dp))
                    AccountBadge(account.host, TintRole.NEUTRAL_SUBTLE)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(account.status.labelRes),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusText(account.status),
            )
        }

        Spacer(Modifier.height(8.dp))
        // 明细：认证方式 / 本地仓库数 / 上次检查 —— 三项各用一条语义色的**方角徽章**。
        // 原来是「OAuth 授权 · 1 个本地仓库 · 7 分钟前检查」一整行了事：三件事挤在同一行灰字里，
        // 扫不出哪个是哪类信息。分色之后蓝=登录方式、紫=数据量、绿/橙/红=检查结论，
        // 与卡片的三语义底色同一套口径（[TintRole.color] / [TintRole.textColor]）。
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountBadge(stringResource(account.auth.labelRes), TintRole.ACCENT)
            AccountBadge(stringResource(R.string.label_local_repo_count, repoCount), TintRole.DONE)
            if (checkText != null) AccountBadge(checkText, statusBadgeRole(account.status))
        }

        Spacer(Modifier.height(10.dp))
        DrawerActionRow(
            icon = BranchbaseIcons.Filled.Refresh,
            role = TintRole.ACCENT,
            label = stringResource(R.string.action_check_status),
            value = if (isChecking) stringResource(R.string.state_checking_ellipsis) else null,
            enabled = !isChecking,
            onClick = {
                close()
                onCheck()
            },
        )
        // 「已授予的权限」：只读事实，用中性灰（与日志页三语义图标同一口径：彩色留给「要去做什么」）。
        DrawerActionRow(
            icon = BranchbaseIcons.Filled.VerifiedUser,
            role = TintRole.NEUTRAL_SUBTLE,
            label = stringResource(R.string.login_scopes_title),
            onClick = {
                close()
                onOpenScopes()
            },
        )
        if (!isCurrent) {
            DrawerActionRow(
                icon = BranchbaseIcons.Filled.SwapHoriz,
                role = TintRole.SUCCESS,
                label = stringResource(R.string.action_switch_to_account),
                onClick = {
                    close()
                    onSwitch()
                },
            )
        }
        DrawerActionRow(
            icon = BranchbaseIcons.Filled.Delete,
            role = TintRole.DANGER,
            label = stringResource(R.string.action_delete_account),
            danger = true,
            onClick = {
                close()
                onDelete()
            },
        )

        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.note_account_isolation),
            fontSize = 11.5.sp,
            color = Primer.TextTertiary,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * 语义**方角徽章**：同色 12% 底 + 语义文字色（[TintRole.color] / [TintRole.textColor]）。
 *
 * 与 `ui/TintTag` 的分工：那个是 9sp 的「行内状态标签」，只有一枚字高；
 * 这里是抽屉把「认证方式 / 仓库数 / 检查时间」三件事并排说清，用 6dp 圆角、10.5sp，
 * 读得成三枚独立的块，而不是一句话被拆开。方块（不是胶囊）是有意的：
 * 胶囊在本 App 里代表「可点的筛选」，信息牌不该长成能点的样子。
 */
@Composable
private fun AccountBadge(text: String, role: TintRole) {
    val fill = role.color()
    val ink = role.textColor()
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(fill.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
        )
    }
}

/** 检查时间徽章的语义色：跟着账号结论走（正常=绿 / 要留意=橙 / 已失效·封禁·权限不足=红 / 未查=灰）。 */
private fun statusBadgeRole(s: AccountStatus): TintRole = when (s) {
    AccountStatus.OK -> TintRole.SUCCESS
    AccountStatus.LIMITED, AccountStatus.UNREACHABLE -> TintRole.WARNING
    AccountStatus.INVALID, AccountStatus.SUSPENDED, AccountStatus.FORBIDDEN -> TintRole.DANGER
    else -> TintRole.NEUTRAL_SUBTLE
}

/**
 * 抽屉里的一行：高密度浮层卡（10dp 圆角 / 2dp 阴影 / 3dp 行距）+ 语义图标牌 + 动作名。
 *
 * 尺寸照消息页抽屉的 `DrawerOptionRow`（h10·v7、13sp、24dp 牌）：一屏放得下 6~7 行，
 * 不需要滚动条就能读完一个账号的全部动作。
 */
@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    role: TintRole,
    label: String,
    value: String? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(icon = icon, role = role, size = 24.dp, corner = 7.dp, iconSize = 13.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = when {
                danger -> Primer.DangerText
                !enabled -> Primer.TextTertiary
                else -> Primer.TextPrimary
            },
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value != null) {
            Text(value, fontSize = 11.sp, color = Primer.TextTertiary)
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = if (danger) Primer.DangerText else Primer.TextTertiary,
            modifier = Modifier.size(16.dp),
        )
    }
}

// ───────────────────────────── 语义映射 ─────────────────────────────

/**
 * 状态 → 三语义**底色**（`SuccessSurface` / `WarningSurface` / `DangerSurface`）。
 *
 * 三档就够：健康 / 要留意 / 已失效。`UNKNOWN` 返回 `null`（不染色）——
 * 「还没查过」不是一个结论，给它上色等于替用户下判断。
 */
@Composable
private fun statusFill(s: AccountStatus): Color? = when (s) {
    AccountStatus.OK -> Primer.SuccessSurface
    AccountStatus.LIMITED, AccountStatus.UNREACHABLE -> Primer.WarningSurface
    AccountStatus.INVALID, AccountStatus.SUSPENDED, AccountStatus.FORBIDDEN -> Primer.DangerSurface
    else -> null
}

/**
 * 状态 → **文字**角色。
 *
 * 必须用文字色而不是填充色（`Green500` / `Red500` / `Orange500`）：填充色压在同色浅底上
 * 只有 2.6~4.4，见 `TintRole.textColor` 的对照表与 `ThemeContrastTest` 的钉子。
 */
@Composable
private fun statusText(s: AccountStatus): Color = when (s) {
    AccountStatus.OK -> Primer.SuccessTextStrong
    AccountStatus.LIMITED, AccountStatus.UNREACHABLE -> Primer.WarningTextStrong
    AccountStatus.INVALID, AccountStatus.SUSPENDED, AccountStatus.FORBIDDEN -> Primer.DangerText
    else -> Primer.TextTertiary
}

/** 多账号时页头徽标的结论：最坏的那个说了算（失效 > 权限不足 > 限流/连不上 > 全正常 > 未知）。 */
private fun summarize(accounts: List<Account>): AccountStatus = when {
    accounts.any { it.status == AccountStatus.INVALID || it.status == AccountStatus.SUSPENDED } -> AccountStatus.INVALID
    accounts.any { it.status == AccountStatus.FORBIDDEN } -> AccountStatus.FORBIDDEN
    accounts.any { it.status == AccountStatus.LIMITED } -> AccountStatus.LIMITED
    accounts.any { it.status == AccountStatus.UNREACHABLE } -> AccountStatus.UNREACHABLE
    accounts.isNotEmpty() && accounts.all { it.status == AccountStatus.OK } -> AccountStatus.OK
    else -> AccountStatus.UNKNOWN
}

/**
 * 「刚刚检查 / 3 分钟前检查 / 2 小时前检查 / 5 天前检查」。
 *
 * 全部走资源：旧版是硬编码中文，英文界面下会突然冒出中文（见 `TintRole` 同类的
 * 文字色教训 —— 文案也一样，宁可多三条资源也不要漏）。
 */
@Composable
private fun checkTextOf(at: Long): String? {
    if (at <= 0L) return null
    val min = ((System.currentTimeMillis() - at).coerceAtLeast(0L)) / 60000
    return when {
        min < 1 -> stringResource(R.string.label_checked_just_now)
        min < 60 -> pluralStringResource(R.plurals.label_checked_minutes_ago, min.toInt(), min.toInt())
        min < 60 * 24 -> {
            val h = (min / 60).toInt()
            pluralStringResource(R.plurals.label_checked_hours_ago, h, h)
        }
        else -> {
            val d = (min / (60 * 24)).toInt()
            pluralStringResource(R.plurals.label_checked_days_ago, d, d)
        }
    }
}
