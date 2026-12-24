package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.cache.PageCache
import com.branchbase.cache.SearchCacheDatabase
import com.branchbase.cache.SearchCacheManager
import com.branchbase.core.RustBridge
import com.branchbase.core.AccountStore
import com.branchbase.core.encodePath
import com.branchbase.core.encodeRef
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.core.optNonNullString
import com.branchbase.editor.BranchbaseCodeEditor
import com.branchbase.editor.BranchbaseSymbolBar
import com.branchbase.editor.EditorAppearance
import com.branchbase.editor.EditorScrollAnchor
import com.branchbase.editor.LineOp
import com.branchbase.editor.rememberEditorController
import com.branchbase.ui.decision.AuthorIdentityScreen
import com.branchbase.ui.decision.DeleteRepoWarningScreen
import com.branchbase.ui.decision.DraftInfo
import com.branchbase.ui.decision.DraftRecoverScreen
import com.branchbase.ui.decision.ForkDecisionScreen
import com.branchbase.ui.decision.OfflineConflictScreen
import com.branchbase.ui.decision.SensitiveWarningScreen
import com.branchbase.ui.decision.StageCommitScreen
import com.branchbase.ui.decision.StageFile
import com.branchbase.ui.decision.UndoCommitScreen
import com.branchbase.ui.decision.UnpushedCommit
import com.branchbase.ui.decision.UpstreamSetupScreen
import com.branchbase.ui.decision.parseGitStatus
import com.branchbase.ui.decision.parseSensitiveHits
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.LocalPageActive
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.barAwareBottomPadding
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.CommitModePickerDialog
import com.branchbase.ui.profile.CommitModeStore
import com.branchbase.ui.profile.commitMode
import com.branchbase.ui.profile.saveCommitMode
import com.branchbase.uikit.resolve
import com.branchbase.theme.CodeSyntax
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.theme.Primer
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * 文件查看器（blob）：拉取 `contents/{path}` 的 base64 内容，解码后按行号展示。
 *
 * 文件查看（blob + 高亮 + 行号）。
 * 语法高亮当前为「等宽 + 行号」基础形态，全语言高亮后续接 syntect。
 */
@Composable
fun FileViewerScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    path: String,
    highlightLines: String? = null,
    defaultBranch: String = "main",
    branches: List<String> = emptyList(),
    /**
     * 当前账号与这个仓库的关系 —— 侧栏「写动作给不给提示」的输入（判定见 [showGitRail]）。
     * **不再决定侧栏出不出现**（§5.3）；**没有默认值**：宿主忘了传就编不过，
     * 不会出现「代码页有门控、文件页没有」这种一半生效。
     */
    gitBallRelation: RepoRelation,
    onOpenBranchManage: () -> Unit = {},
    onOpenLocalSync: () -> Unit = {},
    /** 无写权限提示里的「打开我的复刻」：跳到自己的复刻仓库页（导航出口，不改远端）。 */
    onOpenRepo: (String, String) -> Unit,
    /** 无写权限提示里的「复刻到自己的仓库」：打开宿主既有的复刻弹窗（它自己会判重名与改名）。 */
    onForkToMyAccount: () -> Unit,
    /**
     * 这条路径**还不存在**（代码页路径条零命中后点「创建」）：直接进编辑态，不去远端取。
     *
     * 「文件即路径」：点「创建」只是决定「要它」，此刻它不在远端、不在草稿区、不在工作树里；
     * 保存 / 存草稿之后才按提交模式落到该去的地方，不留就什么都没有。
     */
    newFile: Boolean = false,
    /** 新文件真正落定（提交成功）之后回调宿主：代码页据此刷新，多出来的这一条要出现在列表里。 */
    onCreated: (String) -> Unit = {},
    /**
     * Markdown 预览里点了仓库里的另一个文件（路径 + 行号锚点）：宿主把本页换成那个文件。
     * 后两个参数是**离开时**的落点（看哪一段、最上面是第几行），宿主存进后退栈，返回时经 [visit] 传回。
     */
    onOpenFile: (String, String?, FileViewMode, Int) -> Unit = { _, _, _, _ -> },
    /** 这次打开的落点（返回上一个文件时由宿主给出）；`null` = 按文件类型给默认段、从头看。 */
    visit: FileVisit? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val host = remember(sessionJson) { runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com") }
    val token = remember(sessionJson) { runCatching { JSONObject(sessionJson).optJSONObject("token")?.optNonNullString("access_token").orEmpty() }.getOrDefault("") }
    /**
     * 这次查看/编辑的是**哪个 ref**（分支 / tag / sha）。
     *
     * 以前这个参数只出现在签名里、页面内一次都没用过：读内容不带 `?ref=`（拿到的是仓库默认分支），
     * 写回又硬编码 `"main"` —— 在非 main 仓库里「打开的是这个分支、提交到的是另一个分支」，
     * 甚至直接 404（目标分支没有这个文件）。现在读、写、缓存键三处共用这一个值。
     */
    val ref = remember(defaultBranch) { defaultBranch.ifBlank { "main" } }

    /** 读文件内容时带的 ref 参数（[ref] 已保证非空）。 */
    fun refQuery(): String = "?ref=${encodeRef(ref)}"

    /** 这条路径是不是「尚未存在的新文件」（提交成功后翻成 false，页面随即按普通文件对待）。 */
    var isNew by remember(path) { mutableStateOf(newFile) }

    var content by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(!newFile) }
    var error by remember { mutableStateOf<String?>(null) }

    // 只读的代码 / 纯文本视图交给编辑器的判据：带行锚点打开、或正文太大时仍走原来的列表。
    // 位置对齐（currentAnchorLine）与正文分支都要读它，所以放在两者之前。
    val canUseEditorReadOnly = highlightLines == null && content.length <= EDITOR_READONLY_MAX_CHARS

    var editing by remember { mutableStateOf(newFile) }
    /**
     * 视图轨道（Markdown / 代码 / 纯文本）选中的那一段。
     *
     * 两条轴互不干扰（方案 A）：轨道只管「怎么看」，[editing] 只管「能不能改」。
     * 新文件直接进编辑态、还没有原文可预览，默认落在代码；其余按扩展名给默认段。
     */
    val viewModes = remember(path) { fileViewModes(path) }
    var viewMode by remember(path) {
        mutableStateOf(
            visit?.viewMode?.takeIf { it in viewModes }
                ?: if (newFile) FileViewMode.CODE else viewModes.first(),
        )
    }
    // 新文件：缓存提交模式下这里可能已经有草稿（点「创建」时直接打开它）；没有就是空文件。
    // 一次小文件读，和「编辑」按钮里读草稿是同一条路。
    var draft by remember {
        mutableStateOf(
            if (newFile) runCatching { draftFileOf(context, owner, repo, path).takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()
            else "",
        )
    }

    // Markdown 预览的渲染结果（GitHub /markdown）：按内容记一份，切走再切回来不必重新请求
    var previewHtml by remember { mutableStateOf<String?>(null) }
    var previewFor by remember { mutableStateOf<String?>(null) }
    val previewSource = if (editing) draft else content
    val login = remember { AccountStore.currentLogin(context) }
    // ── 三段视图的位置对齐（606）────────────────────────────────────────────
    //
    // 三段各有各的滚动容器：预览是外层 Column 的滚动，代码与纯文本是编辑器自己的滚动。
    // 位置都由页面持有（切走不丢），切换时再按「最上面是第几行」对齐一次：
    // 代码 ↔ 纯文本按行号精确对齐；预览没有行坐标，按滚动比例经 FileViewAnchor 折算。
    val previewScroll = rememberScrollState()
    val plainListState = rememberLazyListState()
    val viewAnchor = remember { EditorScrollAnchor() }
    val editAnchor = remember { EditorScrollAnchor() }
    // 编辑器的句柄：顶栏的撤销 / 重做经它驱动编辑栈（729）
    val editorController = rememberEditorController()
    // 自动换行（732）：用户没拨过就跟着排版走（代码不换行、纯文本换行），拨过就按用户的，跨视图段保留
    var wrapOverride by remember(path) { mutableStateOf<Boolean?>(null) }
    val wordWrap = wrapOverride ?: (viewMode == FileViewMode.PLAIN)
    // WebView 的持有者跟着页面活：切到别的视图时它只是被摘下来，切回来不必重新加载
    val previewHolder = remember { ReadmeViewHolder() }
    DisposableEffect(Unit) { onDispose { previewHolder.release() } }
    var anchorLine by remember(path) { mutableIntStateOf(visit?.line ?: 0) }
    // 每次对齐 +1：进入的那一段据此把自己摆到 anchorLine；0 = 没有要对齐的
    var syncTick by remember(path) { mutableIntStateOf(if (visit != null) 1 else 0) }

    /** 当前这一段最上面是第几行（切换 / 跳走时读一次）。 */
    fun currentAnchorLine(): Int = when (viewMode) {
        FileViewMode.CODE -> if (editing) editAnchor.firstVisibleLine else viewAnchor.firstVisibleLine
        FileViewMode.PLAIN ->
            if (editing) editAnchor.firstVisibleLine else if (canUseEditorReadOnly) viewAnchor.firstVisibleLine else plainListState.firstVisibleItemIndex
        FileViewMode.MARKDOWN ->
            if (previewScroll.maxValue > 0) {
                FileViewAnchor.of(previewSource).lineAtFraction(previewScroll.value.toFloat() / previewScroll.maxValue)
            } else {
                0
            }
    }

    fun selectView(next: FileViewMode) {
        if (next == viewMode) return
        anchorLine = currentAnchorLine()
        syncTick++
        viewMode = next
    }

    // ── 预览的目录（608）────────────────────────────────────────────────────
    //
    // 小标题由预览在文档就绪后读出；点目录里的一条只是把「跳到哪」交给预览去执行。
    // 换文件时清空：上一个文件的小标题不该出现在新文件上。
    var outline by remember(path) { mutableStateOf<List<OutlineHeading>>(emptyList()) }
    var showOutline by remember { mutableStateOf(false) }
    var outlineJump by remember { mutableStateOf<OutlineHeading?>(null) }

    val openMarkdownLink: (Destination) -> Unit = { dest ->
        when (dest.type) {
            // 查看态点仓库里的文件：就地换成本页的另一个文件；编辑态有草稿，走了会丢 —— 改开浏览器
            "blob" -> dest.path?.let { target ->
                if (editing) openInBrowser(context, "https://$host/$owner/$repo/blob/$ref/$target")
                else onOpenFile(target, dest.lines, viewMode, currentAnchorLine())
            }
            "repo" -> dest.owner?.let { o -> dest.repo?.let { r -> onOpenRepo(o, r) } }
            "tree" -> openInBrowser(context, "https://$host/$owner/$repo/tree/${dest.branch ?: ref}/${dest.path.orEmpty()}")
            "issue" -> dest.number?.let { openInBrowser(context, "https://$host/$owner/$repo/issues/$it") }
            "pull" -> dest.number?.let { openInBrowser(context, "https://$host/$owner/$repo/pull/$it") }
            "commit" -> dest.sha?.let { openInBrowser(context, "https://$host/$owner/$repo/commit/$it") }
            "user" -> dest.login?.let { openInBrowser(context, "https://$host/$it") }
            "external" -> dest.url.takeIf { it.isNotBlank() }?.let { openInBrowser(context, it) }
            else -> Unit // 页内锚点与认不出来的链接：不做任何事
        }
    }
    val markdownPreview: @Composable (Modifier) -> Unit = { previewModifier ->
        FileViewerMarkdownPreview(
            source = previewSource,
            host = host,
            token = token,
            owner = owner,
            repo = repo,
            branch = ref,
            login = login,
            onLinkClick = openMarkdownLink,
            cachedHtml = previewHtml.takeIf { previewFor == previewSource },
            onRendered = { previewHtml = it; previewFor = previewSource },
            modifier = previewModifier,
            bottomInset = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current),
            scrollState = previewScroll,
            holder = previewHolder,
            onOutline = { outline = it },
            jumpTo = outlineJump,
            onJumped = { outlineJump = null },
        )
        // 切回预览：把锚点那一行换算成滚动比例。WebView 的高度要等正文量完才有，没量完时 maxValue 是 0
        LaunchedEffect(syncTick) {
            if (syncTick == 0) return@LaunchedEffect
            withTimeoutOrNull(PREVIEW_SYNC_TIMEOUT_MS) { snapshotFlow { previewScroll.maxValue }.first { it > 0 } }
            val fraction = FileViewAnchor.of(previewSource).fractionOfLine(anchorLine)
            previewScroll.scrollTo((fraction * previewScroll.maxValue).roundToInt())
        }
    }
    /**
     * 外部替换草稿的版本号（编辑器只在这个值变化时回灌文本）。
     *
     * 用户输入**不**自增 —— 否则就退化成「文本不一致就 setText」：输入法合成 / 快速连打时
     * `draft` 会暂时落后，任何一次无关重组都会把刚打进去的字符抹掉。只有「恢复草稿」
     * 与「放弃草稿回到原文」这两处是真正的外部替换。
     */
    var draftRevision by remember { mutableIntStateOf(0) }
    var showModePicker by remember { mutableStateOf(false) }
    // 返回守卫：编辑态有改动时先问「保存草稿？」（D-v）
    var showDraftGuard by remember { mutableStateOf(false) }
    // true = 选完模式后继续提交（未配置时）；false = 只切换模式（面板就地改）
    var modePickerForCommit by remember { mutableStateOf(true) }
    // 本次编辑的提交模式覆盖（气泡面板就地切换，不必再进设置）
    var modeOverride by remember { mutableStateOf<CommitMode?>(null) }
    // 567：别处改了模式（设置页 / 提交准备页）→ 作废本页的就地覆盖，回落到落盘的那一份
    LaunchedEffect(CommitModeStore.revision) {
        modeOverride = null
    }
    val effectiveMode = modeOverride ?: commitMode(context)
    /**
     * 本地管理模式下读**本地工作树**里的文件（代码页的列表在本地管理下也读工作树，两边必须同一棵树）。
     * 工作树里没有这个文件（远端才有）时回落远端。
     */
    val repoDir = remember(owner, repo) { localRepoDir(context, owner, repo) }
    val localSource = remember(effectiveMode, repoDir) {
        effectiveMode == CommitMode.LOCAL_REPO && File(repoDir, ".git").exists()
    }
    var submitting by remember { mutableStateOf(false) }
    // 最近一次「保存」用的提交信息：离线冲突绕一圈回来后接着用它
    var pendingMessage by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<Feedback?>(null) }

    // ── 决策页状态机 ──
    var page by remember { mutableStateOf<FilePage>(FilePage.None) }
    // 合并（阶段 5 的 UI 那半）：这一页与代码页各持一份流程状态（页面作用域）
    val mergeFlow = rememberMergeFlowState()

    /**
     * 本地 git 状态的刷新计数器。
     *
     * 两个来源：① 本页**本地提交成功后**自增（工作区刚变，徽标必须立刻反映）；
     * ② 从子页（分支同步 / 决策页）回来时重读 —— 那些页面会改分支与领先落后
     *    （由 [rememberLocalRepoGitState] 在 effect 里观察页面可见性触发）。
     * 此前 `rememberLocalRepoGitState(owner, repo)` 的 tick 恒为 0：提交完徽标还是「待推送 0」，
     * 用户看到的是「点了没反应」。
     */
    var gitTick by remember { mutableIntStateOf(0) }

    // 「加深历史」（提交图档底部的出口）：与代码页**同一份运行器**，长任务走任务中心 + 进度弹窗。
    // 成功后 gitTick++ → 提交图重读一遍（含重新判定浅克隆）→ 换回本地来源
    val deepen = rememberLocalDeepenRunner(
        repo = repo,
        repoDir = localRepoDir(context, owner, repo),
        token = token,
        onDone = { gitTick++ },
    )

    // 草稿（D3 隔离目录 files/edit/single/{owner}/{repo}/{path}）
    fun draftFile() = draftFileOf(context, owner, repo, path)

    /** 该仓库的草稿根目录（`edit/single/{owner}/{repo}`，D3 隔离）。 */
    fun draftRoot() = draftFileOf(context, owner, repo, "")

    /** 草稿的基准 sha 记录（离线冲突检测：提交前与远端当前 sha 比对）。 */
    fun draftBaseFile() = draftFile().sidecar(DRAFT_BASE_SUFFIX)

    fun saveDraft() = runCatching {
        draftFile().parentFile?.mkdirs()
        draftFile().writeText(draft)
        if (sha.isNotBlank()) draftBaseFile().writeText(sha)
    }.isSuccess

    /**
     * 清掉这个文件的草稿（含旁挂文件），并把草稿区里因此空掉的目录一并收掉。
     *
     * 新文件「不留」时必须连路径一起收干净：`a/b/c.txt` 的草稿删掉后，`a/b` 不能留在草稿区里
     * 冒充一条已创建的路径。
     */
    fun clearDraft() = runCatching {
        draftFile().delete()
        draftBaseFile().delete()
        pruneEmptyDirs(draftFile().parentFile, draftRoot())
    }.isSuccess

    fun loadDraft(): String? = runCatching { draftFile().takeIf { it.exists() }?.readText() }.getOrNull()

    fun loadDraftBaseSha(): String? =
        runCatching { draftBaseFile().takeIf { it.exists() }?.readText()?.trim() }.getOrNull()

    /**
     * 把草稿基准 sha 改写成远端当前 sha。
     *
     * 离线冲突「保留本地」之后必须调用：那条路的语义是「以远端最新版本为基准，把我的改动提交上去」，
     * 而冲突检测 ([detectRemoteChange]) 读的是这个文件。只改内存里的 `sha` 不改这里的话，
     * 紧接着的 `doCommitSingle` 会**立刻再判一次冲突** —— 用户点了「保留本地」又被弹回同一页，
     * 无限循环（issue #2 P0-4 D 组第 6 项）。
     */
    fun saveDraftBaseSha(value: String): Boolean =
        runCatching { draftBaseFile().parentFile?.mkdirs(); draftBaseFile().writeText(value) }.isSuccess

    /**
     * 草稿的「远端已变化」判定 —— 喂给 P2-1 草稿恢复页的 `DraftInfo.remoteChanged`。
     *
     * 依据是**已有的**草稿基准 sha（`draftBaseFile`，P2-4 离线冲突检测也在用它）与当前远端 sha：
     * 两者不同 = 保存草稿之后别人改过这个文件。此前这条提示恒为 false（`DraftInfo` 的默认值没人传），
     * 多端编辑提醒从来没亮过。没有基准（首次编辑）或 sha 未知时不误报。
     */
    fun draftRemoteChanged(): Boolean {
        val base = loadDraftBaseSha() ?: return false
        val changed = base.isNotBlank() && sha.isNotBlank() && base != sha
        // 锚点：`草稿` —— 「远端已变化」这张卡以前恒为 false（默认值没人传），
        // 现在真判定了，就把判定结果留痕，方便回答「为什么这次提示了」。
        if (changed) {
            Logger.local("远端已变化（$owner/$repo $path）：草稿基准 ${base.take(7)} ≠ 当前 ${sha.take(7)}", "草稿")
        }
        return changed
    }

    /**
     * 离线冲突检测（P2-4）。
     *
     * 草稿保存时记录了当时的远端 sha；提交前重新拉一次远端：
     * sha 变了说明离线期间别人改过同一文件 → 返回远端内容，交给冲突决策页。
     * 没有草稿基准（首次编辑）或网络失败时不拦截。
     *
     * 这里**刻意不走 PageCache**：冲突检测必须看远端当前状态，读缓存（最长 10 分钟前的）
     * 会漏判冲突。
     */
    suspend fun detectRemoteChange(): String? {
        val base = loadDraftBaseSha()?.takeIf { it.isNotBlank() } ?: return null
        val json = RustBridge.getJson(host, token, "/repos/$owner/$repo/contents/${encodePath(path)}${refQuery()}")
            ?: return null
        if (json.startsWith("ERROR:")) return null
        val remoteSha = runCatching { JSONObject(json).optNonNullString("sha") }.getOrNull() ?: return null
        if (remoteSha == base) return null
        return parseFileContent(json)
    }

    /**
     * 文件内容缓存键（[p] 默认当前文件）。
     *
     * ref 就是这次请求实际带的 [`ref`]：同一路径在不同分支上内容不同，
     * 键里写空串会让「dev 分支的文件」与「main 分支的文件」互相覆盖。
     */
    fun fileCacheKey(p: String = path) = PageCache.fileKey(owner, repo, p, ref)

    /** 缓存管理器：读路径（直出 / 回源）与写路径（提交后失效）共用。 */
    fun cacheManager() = SearchCacheManager(SearchCacheDatabase.getInstance(context).searchCacheDao())

    LaunchedEffect(owner, repo, path, localSource) {
        loading = true
        error = null
        // 新文件：哪都还没有它，不去远端白取一次 404
        if (isNew) {
            loading = false
            return@LaunchedEffect
        }
        // 本地管理：读工作树（编辑后写回的也是这里）。没有这个文件才回落远端。
        if (localSource) {
            val local = readLocalFileText(repoDir, path)
            if (local != null) {
                content = local
                // 工作树里的文件没有远端 blob sha；本地提交用不到它
                sha = ""
                loading = false
                return@LaunchedEffect
            }
        }
        // 本页没有手动刷新/重试入口（refreshTick/retryTick 留在仓库页），force 恒为 false；
        // 「提交后必须看到新内容」靠写操作成功后的 delete 失效来实现，而不是靠 force。
        val manager = cacheManager()
        val key = fileCacheKey()
        val encoded = encodePath(path)
        // 本次是否确实直出了缓存：空文件的内容也是 ""，所以用「解析成功」判定
        // （缓存里的值只会是回源成功的响应体，parseFileContent 失败才返回 ""）
        var shown = false
        var appliedJson: String? = null

        // ① 先直出缓存（含过期数据）：同一文件反复查看立即有内容
        PageCache.cachedFirst(manager, key, PageCache.TYPE_FILE)?.let { cached ->
            runCatching { parseFileContent(cached) }.getOrNull()?.let { text ->
                content = text
                sha = runCatching { JSONObject(cached).optNonNullString("sha") }.getOrDefault("")
                appliedJson = cached
                shown = true
                loading = false
            }
        }

        // ② 回源并写回（命中未过期缓存时 refresh 直接返回，不再联网）
        val json = PageCache.refresh(manager, key, PageCache.TYPE_FILE) {
            RustBridge.getJson(host, token, "/repos/$owner/$repo/contents/$encoded${refQuery()}")
        }
        if (json == null) {
            // 只有「本次确实直出过缓存」才静默保留旧内容；否则保持原有错误提示
            if (!shown) error = context.getString(R.string.error_file_unreadable)
        } else if (json != appliedJson) {
            content = parseFileContent(json)
            sha = runCatching { JSONObject(json).optNonNullString("sha") }.getOrDefault("")
        }
        loading = false
    }

    /**
     * 提交前敏感扫描（P0-4）：命中 → 警告页；否则执行动作。
     *
     * **扫描不可用时不放行**：`scanSensitive` 返回 null 表示引擎没就绪（`.so` 未重编译、
     * 引擎调用抛错等）。此前这里把 null 折叠成「没有命中」直接放行 —— 等于敏感信息警告
     * 在最需要它的场景里正好不存在，而用户以为扫过了。现在拦下并说清原因与出路。
     */
    fun proceedWithScan(action: () -> Unit) {
        val raw = RustBridge.scanSensitive(draft)
        if (raw == null) {
            // 锚点：`敏感扫描` —— 「以为扫过了」是最危险的状态，拦下这件事必须留痕
            Logger.warn(LogCategory.LOCAL_TASK, "敏感扫描", "扫描不可用，已拦下提交（$owner/$repo $path）")
            feedback = Feedback(
                context.getString(R.string.error_scan_unavailable_blocked),
                ok = false,
            )
            return
        }
        val hits = parseSensitiveHits(raw)
        if (hits.isNotEmpty()) {
            Logger.warn(
                LogCategory.LOCAL_TASK,
                "敏感扫描",
                "命中 ${hits.size} 处（$owner/$repo $path）：" + hits.joinToString("、") { "#${it.line} ${it.kind}" },
            )
            page = FilePage.Sensitive(hits)
        } else {
            Logger.local("未命中，继续提交（$owner/$repo $path）", "敏感扫描")
            action()
        }
    }

    /**
     * 收集该仓库下所有待提交草稿（多文件模式的数据来源）。
     *
     * 含当前正在编辑的文件 —— 它的内容可能还只在内存里（未落盘为草稿）。
     *
     * 419：`walkTopDown()` 走 FUSE 目录，调用点（「保存」/ 敏感确认后进提交页）都在主线程，
     * 草稿多时这一段就是一次可感知的卡顿。改成挂起函数并在 IO 上遍历；调用方用
     * `scope.launch` 等结果再切页。
     */
    suspend fun collectStagedFiles(): List<StageFile> = withContext(Dispatchers.IO) {
        val root = draftRoot()
        val out = LinkedHashMap<String, StageFile>()
        if (root.exists()) {
            // `.base`（草稿基准 sha）与 `.remote`（冲突时另存的远端版本）是**旁挂文件**，
            // 不是用户的草稿。以前整目录 walk 一遍、把它们也列进待提交清单：多文件模式下
            // 会尝试把一段 sha 文本当成仓库文件提交上去（路径变成 `Foo.kt.base`）。
            val byRel = root.walkTopDown().filter { it.isFile }
                .associateBy { it.relativeTo(root).path }
            val shaLike = byRel.filterKeys { it.endsWith(DRAFT_BASE_SUFFIX) }
                .filterValues { f ->
                    runCatching { SHA1_RE.matches(f.readText().trim()) }.getOrDefault(false)
                }
                .keys
            val drafts = stagedDraftPaths(byRel.keys.toList(), currentPath = path, shaLike = shaLike)
            drafts.forEach { rel ->
                val f = byRel.getValue(rel)
                out[rel] = StageFile(rel, "M", size = "${f.length()} B", checked = true)
            }
        }
        // 新文件即使一个字都没写也算一条待提交内容（空文件也是文件）；它此刻只在内存里
        if ((draft.isNotBlank() || isNew) && !out.containsKey(path)) {
            out[path] = StageFile(path, if (isNew) "A" else "M", checked = true)
        }
        out.values.sortedBy { it.path }
    }

    /**
     * 按**当前 ref** 重读一次这个文件的 blob sha，回写内存态（必要时连草稿基准一起改写）。
     *
     * 提交成功后必须刷新：`putContents` 的 `sha` 参数是「我改的是哪个版本」，
     * 拿旧 sha 再 PUT 一次，GitHub 回 409（sha 不匹配）—— 表现就是「第一次能保存、第二次必失败」。
     * 单文件那条路能从 PUT 响应里直接拿到新 `content.sha`；批量提交只回 commit sha，
     * 所以这里补一次按 ref 的 GET。刻意不走 [PageCache]：要的就是远端**当前**状态。
     */
    suspend fun refreshBlobSha() {
        val json = runCatching {
            RustBridge.getJson(host, token, "/repos/$owner/$repo/contents/${encodePath(path)}${refQuery()}")
        }.getOrNull()
        val fresh = contentSha(json) ?: return
        sha = fresh
        if (loadDraftBaseSha() != null) saveDraftBaseSha(fresh)
    }

    /**
     * 多文件模式：一次提交多个文件（Git Data API，只产生一个 commit）。
     *
     * 与单文件模式（[doCommitSingle] 逐个 PUT /contents）的区别就在这里。
     */
    fun doBatchCommit(message: String, selectedPaths: List<String>) {
        if (message.isBlank()) { feedback = Feedback(context.getString(R.string.error_commit_message_required), ok = false); return }
        if (selectedPaths.isEmpty()) { feedback = Feedback(context.getString(R.string.error_tick_at_least_one), ok = false); return }
        scope.launch {
            // 离线冲突检测：当前编辑文件若被他人改过 → 冲突决策页（P2-4）
            detectRemoteChange()?.let { remote ->
                page = FilePage.Conflict(local = draft, remote = remote)
                return@launch
            }
            submitting = true
            feedback = null
            val root = draftRoot()
            val files = selectedPaths.mapNotNull { rel ->
                // 新文件以内存里的草稿为准（空文件也照收），不等防抖落盘
                val text = if (rel == path && (draft.isNotBlank() || isNew)) {
                    draft
                } else {
                    runCatching { File(root, rel).takeIf { it.exists() }?.readText() }.getOrNull()
                }
                text?.let { rel to it }
            }
            if (files.isEmpty()) {
                feedback = Feedback(context.getString(R.string.error_nothing_to_commit_content), ok = false)
                submitting = false
                return@launch
            }

            val taskId = com.branchbase.ui.task.TaskStore.start(
                context,
                com.branchbase.ui.task.TaskKind.COMMIT,
                context.getString(R.string.label_commit_files_to, files.size, owner, repo),
            )
            val result = RustBridge.commitFiles(host, token, owner, repo, ref, message, files)
            if (result != null && !result.startsWith("ERROR:")) {
                com.branchbase.ui.task.TaskStore.success(
                    context, taskId, context.getString(R.string.state_committed_files_sha, files.size, result.take(7)),
                )
                // 提交成功的草稿清理掉（含旁挂的 `.base` / `.remote`，见 [stagedDraftPaths]）
                files.forEach { (rel, _) ->
                    val f = File(root, rel)
                    runCatching {
                        f.delete()
                        f.sidecar(DRAFT_BASE_SUFFIX).delete()
                        f.sidecar(DRAFT_REMOTE_SUFFIX).delete()
                    }
                }
                // 远端内容已变：本次提交涉及的每个文件都失效缓存（当前文件也在 files 里），
                // 否则提交后返回再进来还是旧内容（TTL 10 分钟）
                val manager = cacheManager()
                files.forEach { (rel, _) -> manager.delete(fileCacheKey(rel)) }
                if (files.any { it.first == path }) {
                    content = draft
                    editing = false
                    // 批量提交只回一个 commit sha（没有单个文件的 blob sha）：本次动到了当前文件，
                    // 就按新 ref 重读一次 blob sha。不刷新的话，提交后再点「编辑」保存会拿旧 sha
                    // 去 PUT，GitHub 直接 409（「sha 不匹配」）—— 与单文件那条路同一个坑。
                    refreshBlobSha()
                    if (isNew) {
                        isNew = false
                        onCreated(path)
                    }
                }
                feedback = Feedback(context.getString(R.string.state_committed_files_only, files.size), ok = true)
            } else {
                val reason = result?.removePrefix("ERROR:") ?: context.getString(R.string.error_commit_failed)
                val localized = context.engineErrorOrRaw(reason)
                com.branchbase.ui.task.TaskStore.fail(context, taskId, localized)
                feedback = Feedback(context.getString(R.string.error_commit_failed_reason, localized), ok = false)
            }
            submitting = false
        }
    }

    // 提交（①单文件提交 PUT contents）
    fun doCommitSingle(message: String) {
        pendingMessage = message
        if (message.isBlank()) { feedback = Feedback(context.getString(R.string.error_commit_message_required), ok = false); return }
        scope.launch {
            // 离线冲突检测：远端已变 → 冲突决策页（P2-4）
            detectRemoteChange()?.let { remote ->
                page = FilePage.Conflict(local = draft, remote = remote)
                return@launch
            }
            submitting = true
            feedback = null
            val taskId = com.branchbase.ui.task.TaskStore.start(context, com.branchbase.ui.task.TaskKind.COMMIT, context.getString(R.string.label_commit_path, path))
            val result = RustBridge.putContents(host, token, owner, repo, path, message, draft, sha, ref)
            if (result != null && !result.startsWith("ERROR:")) {
                com.branchbase.ui.task.TaskStore.success(context, taskId, context.getString(R.string.state_put_contents_ok))
            } else {
                com.branchbase.ui.task.TaskStore.fail(
                    context,
                    taskId,
                    context.engineErrorOrRaw(result?.removePrefix("ERROR:") ?: context.getString(R.string.error_commit_failed)),
                )
            }
            submitting = false
            if (result != null && !result.startsWith("ERROR:")) {
                // 回写新 blob sha：PUT 的响应里就带着它。不回写的话，「编辑 → 保存 → 再编辑 → 保存」
                // 第二次会拿**提交前**的 sha 去 PUT，GitHub 回 409（sha 不匹配），用户看到的是
                // 「第二次编辑保存永远失败」。解析不出来时退回一次 GET，不把旧 sha 留在手里。
                val newSha = putContentSha(result)
                if (newSha != null) sha = newSha else refreshBlobSha()
                content = draft
                editing = false
                clearDraft()
                // 远端内容已变：失效文件内容缓存（TTL 10 分钟），否则提交后返回再进来还是旧内容
                cacheManager().delete(fileCacheKey())
                if (isNew) {
                    isNew = false
                    onCreated(path)
                }
                feedback = Feedback(context.getString(R.string.state_committed), ok = true)
            } else {
                feedback = Feedback(context.getString(R.string.error_commit_failed), ok = false)
            }
        }
    }

    // 执行本地 git commit（identity 已就绪）
    fun doGitCommit(message: String) {
        scope.launch {
            val taskId = com.branchbase.ui.task.TaskStore.start(context, com.branchbase.ui.task.TaskKind.COMMIT, context.getString(R.string.label_commit_local_path, path))
            val prefs = com.branchbase.core.AppPrefs.get(context)
            // 按账号隔离、按 `owner/repo` 分目录：只有仓库名时上游与 fork 会指向同一个目录
            val repoDir = localRepoDir(context, owner, repo)
            val result = RustBridge.gitCommit(
                repoDir, message,
                prefs.getString("commit.author.name", "Branchbase") ?: "Branchbase",
                prefs.getString("commit.author.email", "branchbase@users.noreply.github.com") ?: "branchbase@users.noreply.github.com",
            )
            val sha = result.sha
            if (sha != null) {
                com.branchbase.ui.task.TaskStore.success(context, taskId, context.getString(R.string.toast_committed, sha))
                clearDraft()
                editing = false
                // 本地提交后文件已变：失效内容缓存。本地提交的两条入口（doLocalCommit 直接提交 /
                // Identity 页补完身份后提交）最终都汇入这里，所以落点放在这个成功分支。
                cacheManager().delete(fileCacheKey())
                // 本地提交改了工作区与领先数：让气泡徽标/标题立刻重读一次状态
                gitTick++
                if (isNew) {
                    isNew = false
                    onCreated(path)
                }
                feedback = Feedback(context.getString(R.string.state_committed_local_sha, sha), ok = true)
            } else {
                val reason = result.error?.let { context.engineErrorOrRaw(it) }
                    ?: context.getString(R.string.error_commit_failed_engine)
                com.branchbase.ui.task.TaskStore.fail(context, taskId, reason)
                feedback = Feedback(reason, ok = false)
                Logger.warn(
                    LogCategory.LOCAL_TASK, "本地提交",
                    "文件页提交失败 ← ${result.error ?: "（引擎未返回原因）"}",
                )
            }
        }
    }

    // 提交（③本地 git：写入工作树 + 身份检查 + commit）
    fun doLocalCommit(message: String) {
        pendingMessage = message
        // 与单文件/多文件路径保持一致：提交信息必填。
        // （此前缺校验，libgit2 允许空 message，会推出一个 subject 为空的提交）
        if (message.isBlank()) { feedback = Feedback(context.getString(R.string.error_commit_message_required), ok = false); return }
        scope.launch {
            // 按账号隔离、按 `owner/repo` 分目录（此前硬编码 repos/{owner}/{repo}，
            // 只在 owner == login 时恰好成立，换别人的仓库会找不到；后来是 repos/{login}/{repo}，
            // 上游与 fork 同名时又会撞在一起）
            val repoDir = File(localRepoDir(context, owner, repo))
            if (!File(repoDir, ".git").exists()) {
                feedback = Feedback(context.getString(R.string.error_local_repo_missing_clone), ok = false)
                return@launch
            }
            val target = File(repoDir, path)
            val wrote = withContext(Dispatchers.IO) {
                runCatching { target.parentFile?.mkdirs(); target.writeText(draft); true }.getOrDefault(false)
            }
            if (!wrote) { feedback = Feedback(context.getString(R.string.error_write_worktree_failed), ok = false); return@launch }
            val prefs = com.branchbase.core.AppPrefs.get(context)
            if (prefs.getString("commit.author.name", null) == null || prefs.getString("commit.author.email", null) == null) {
                page = FilePage.Identity(message)
            } else {
                doGitCommit(message)
            }
        }
    }

    // 「保存」（D-v）：不再就地提交 —— 一律进提交页，提交信息在那一页填。
    // 敏感扫描仍然先跑（它管的是「这次改动能不能推出去」，与提交页无关）。
    fun openCommitPage() {
        val mode = modeOverride ?: commitMode(context)
        fun openStage() {
            when (mode) {
                null -> { modePickerForCommit = true; showModePicker = true }
                CommitMode.SINGLE_FILE -> page = FilePage.Stage(
                    files = emptyList(),
                    mode = CommitMode.SINGLE_FILE,
                    fromEditor = true,
                )
                // 419：多文件 / 本地仓库要先遍历草稿目录，放到 IO 上做完再切页
                CommitMode.MULTI_FILE, CommitMode.LOCAL_REPO -> scope.launch {
                    val files = collectStagedFiles()
                    page = FilePage.Stage(files = files, mode = mode, fromEditor = true)
                }
            }
        }
        // 未设置模式时先问模式，再扫描（扫描要按当前模式判敏感）
        if (mode == null) {
            modePickerForCommit = true
            showModePicker = true
        } else {
            proceedWithScan { openStage() }
        }
    }

    // tick 的两个来源见 gitTick 的注释：本地提交（本页自增）+ 从子页回来。
    // 后者的可见性由 [rememberLocalRepoGitState] 自己在 effect 里观察（不在组合期读），
    // 所以这里不再有 resumeTick —— 从子页回来时整页不会重组一次。
    val localGit = rememberLocalRepoGitState(owner, repo, gitTick)

    // ── 四个写出口：后果弹窗 + 目的地（`git-mode-design.md` §3.6） ──
    // 与代码页同一套：面板只画胶囊，**宿主**负责「先说清后果，再送进决策页」。
    // 两页各接一次是有意的 —— 面板不知道自己在谁里面，弹窗与动作都得由宿主收口。
    val outletFlow = rememberGitOutletFlowState()

    /**
     * 上游关系（1.1.5，与代码页同一套判定）。
     *
     * 文件页手里没有仓库详情，所以这一次由 [RepoActions.loadUpstream] 自己读一遍
     * `/repos/{owner}/{repo}` —— 一次请求换掉一枚「点进去只能说没有上游」的胶囊，值。
     *
     * 读不到时结论文案是「未知」，那枚出口照旧画着：**探测不到不等于没有上游** ——
     * 藏掉功能比多说一句话坏得多。
     */
    var upstreamRel by remember(owner, repo) { mutableStateOf<UpstreamRelation?>(null) }
    LaunchedEffect(owner, repo, gitTick, token) {
        upstreamRel = RepoActions.loadUpstream(
            host = host,
            token = token,
            owner = owner,
            repo = repo,
        )
    }

    /** 送进目的地（与代码页同形；这里只有一条 `page` 状态机，所以直接改它）。 */
    fun openOutletDestination(outlet: GitOutlet) {
        when (outlet) {
            GitOutlet.Commit -> scope.launch {
                val dir = localRepoDir(context, owner, repo)
                val status = withContext(Dispatchers.IO) {
                    RustBridge.gitStatus(dir)?.let { parseGitStatus(it) }
                }
                val files = status?.dirty.orEmpty().map { StageFile(it.path, it.status) }
                if (files.isEmpty()) {
                    // 只建了空文件夹时工作区是「干净」的：说清为什么什么都没有（与代码页同一条口径）
                    val empties = withContext(Dispatchers.IO) { emptyFoldersIn(dir) }
                    feedback = Feedback(
                        if (empties.isEmpty()) {
                            context.getString(R.string.error_nothing_to_commit)
                        } else {
                            emptyFoldersNote(context, empties)
                        },
                        false,
                    )
                } else {
                    // 清单只作展示（本地仓库档不勾选）：真正提交的是整个工作区
                    page = FilePage.Stage(files, CommitMode.LOCAL_REPO)
                }
            }
            GitOutlet.Undo -> page = FilePage.OutletUndo
            GitOutlet.Upstream -> page = FilePage.OutletUpstream
        }
    }

    // 返回键先消费本页自己的三层覆盖（从内到外）：
    // 1. 决策页（敏感内容 / 暂存提交 / 身份 / 草稿恢复 / 离线冲突）—— 叠在正文之上的全屏层，
    //    它们的返回箭头都是「回编辑态」；
    // 2. Git 悬浮球（工作台）—— 铺了全屏透明遮罩；面板本身还有两档（动作列表 ⇄ 视图），
    //    （侧栏那一层由根层宿主按 railBack 逐档退：子页 → 组件页 → 展开 → 收起。）
    // 3. 编辑态 —— 底部有「取消」，返回键同样应该是取消编辑。
    // 以前这一页没有 handler：决策页按系统返回会把**整个文件页**一起关掉，
    // 与页面内的返回箭头不是同一条路径（用户刚做的选择随页面一起消失）。
    // 退出编辑：有改动才拦一次，没改动直接退（取消 = 返回，D-v）
    fun requestExitEdit() {
        when {
            // 新文件的「原文」是「不存在」：一个字都没写就离开 → 不留任何路径与文件，直接回代码页
            //（防抖落盘可能已经写过一版，clearDraft 连同空掉的目录一起收掉）
            isNew && draft == content -> scope.launch {
                withContext(Dispatchers.IO) { clearDraft() }
                onBack()
            }
            draft != content -> showDraftGuard = true
            else -> editing = false
        }
    }

    // 侧栏的返回键由**根层宿主**消费（`railBack`：子页 → 组件页 → 展开 → 收起）；
    // 本页只消费自己的两层：决策页（覆盖在正文之上）与编辑态。
    if (showOutline) {
        FileViewerOutlineSheet(
            headings = outline,
            onPick = { heading ->
                showOutline = false
                outlineJump = heading
            },
            onDismiss = { showOutline = false },
        )
    }

    PageBackHandler(page != FilePage.None || editing) {
        if (page != FilePage.None) page = FilePage.None else requestExitEdit()
    }

    // ── 草稿 500ms 防抖落盘 ────────────────────────────────────────────────
    //
    // 以前只有「离开时在守卫框里点保存草稿」才写盘：用户切走 / 进程被系统回收，
    // 最后一段输入就没了。现在编辑期间每次输入后等 500ms 写一次（新输入会取消上一次等待，
    // 即防抖），写盘在 IO 线程 —— 组合期不做文件 IO（`draftRoot().walkTopDown()` 那类
    // 目录遍历已经是已知的主线程成本，不能再往里加写）。
    //
    // 413 契约不变：这里**不碰** `draftRevision`，编辑器回灌仍然只由「恢复草稿 / 放弃草稿」
    // 两处显式触发；用户输入永远不 +1，输入法合成与连打不会被吞。
    //
    // 提交页叠上来之后停止自动写：提交成功会 clearDraft()，迟到的写会把刚清掉的草稿
    // 又建出来（下次进来弹「恢复草稿」）。
    LaunchedEffect(editing, draft, content, submitting, page) {
        if (page != FilePage.None || submitting || !shouldAutosaveDraft(editing, draft, content)) {
            return@LaunchedEffect
        }
        delay(DRAFT_AUTOSAVE_MS)
        withContext(Dispatchers.IO) { saveDraft() }
    }

    // 反馈条自动收起：这是全屏文件页，一条常驻的提示会一直压在正文上。
    // 失败也停在屏上 6 秒 —— 比「一闪而过」更容易看清原因。
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(FEEDBACK_DWELL_MS)
            feedback = null
        }
    }

    // 底色跟着选项走：代码是灰面（CodeSyntax.CodeBg），Markdown 与纯文本是白面（602）
    val codeSurface = CodeSyntax.CodeBg
    val ready = !loading && error == null
    val pageSurface = if (ready && viewMode != FileViewMode.CODE) Primer.BackgroundPrimary else codeSurface
    val editorSurface = if (viewMode == FileViewMode.PLAIN) Primer.BackgroundPrimary else codeSurface
    val bottomInset = PaddingValues(bottom = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current))

    Box(Modifier.fillMaxSize()) {

    Box(
        Modifier
            .fillMaxSize()
            .background(pageSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 头部（返回 + 文件名 + 编辑）—— 只读形态搬进了 :feature-browse 的 FileViewerReadOnly.kt；
        // 编辑态的「保存」经 actions 插槽放回去，草稿恢复检测那几步留在壳的 onEdit 回调里。
        FileViewerScaffold(
            title = path.substringAfterLast('/'),
            onBack = { if (editing) requestExitEdit() else onBack() },
            onEdit = if (!editing && error == null && !loading) ({
                editing = true
                draft = content
                // 轨道只管「怎么看」，但 Markdown 预览里没有能打字的地方：进了编辑态就落到代码
                if (viewMode == FileViewMode.MARKDOWN) viewMode = FileViewMode.CODE
                // 草稿恢复检测（P2-1）：存在未提交草稿且与远端不同 → 决策页
                val saved = loadDraft()
                if (saved != null && saved != content) {
                    page = FilePage.Draft(listOf(DraftInfo(path, context.getString(R.string.label_local_draft), saved.lines().size, draftRemoteChanged())))
                }
            }) else {
                null
            },
            actions = {
                // 预览的目录入口（608）：至少两个小标题才给 —— 只有标题、没有目录的短文不值得多一个按钮
                if (viewMode == FileViewMode.MARKDOWN && outline.size >= 2) {
                    Icon(
                        imageVector = BranchbaseIcons.Filled.Menu,
                        contentDescription = stringResource(R.string.markdown_outline),
                        tint = Primer.TextSecondary,
                        modifier = Modifier.size(22.dp).clickable { showOutline = true },
                    )
                    Spacer(Modifier.width(14.dp))
                }
                if (editing) {
                    // 撤销 / 重做（729）：文件没改过（没有可撤销的）时置灰
                    Icon(
                        imageVector = BranchbaseIcons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (editorController.canUndo) Primer.TextSecondary else Primer.TextTertiary,
                        modifier = Modifier.size(22.dp).clickable(enabled = editorController.canUndo) { editorController.undo() },
                    )
                    Spacer(Modifier.width(14.dp))
                    Icon(
                        imageVector = BranchbaseIcons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.action_redo),
                        tint = if (editorController.canRedo) Primer.TextSecondary else Primer.TextTertiary,
                        modifier = Modifier.size(22.dp).clickable(enabled = editorController.canRedo) { editorController.redo() },
                    )
                    Spacer(Modifier.width(14.dp))
                    // 工具弹窗（733）：铅笔图标弹出，贴着顶栏右缘往下
                    EditorToolMenu(onRun = { editorController.runLineOp(it) })
                    Spacer(Modifier.width(14.dp))
                    // D-v：编辑态只有「保存」一个出口（顶栏右上），底部整块下线
                    Text(
                        stringResource(R.string.action_save),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (submitting) Primer.TextTertiary else Primer.Blue500,
                        modifier = Modifier.clickable(enabled = !submitting) { openCommitPage() },
                    )
                }
            },
        ) { pv ->
            Column(Modifier.fillMaxSize().padding(pv)) {

            // 视图轨道：加载中 / 出错时没有可切换的正文，不画
            if (ready) {
                FileViewModeTrack(
                    modes = viewModes,
                    selected = viewMode,
                    onSelect = { selectView(it) },
                )
            }

            if (editing) {
                // 副栏（731）：左文件名，右「行」「列」与编码；每个事实一个单元，不拼成一句
                FileEditorStatusBar(
                    fileName = path.substringAfterLast('/'),
                    line = editorController.cursorLine,
                    column = editorController.cursorColumn,
                    surface = editorSurface,
                    wrap = wordWrap,
                    onToggleWrap = { wrapOverride = !wordWrap },
                )
            }

            if (editing) {
                // 编辑模式
                // 正文区用 :editor 模块的代码编辑器（无边框；代码排版等宽 + 行号，纯文本排版比例字体 + 换行），
                // 底色与同一段的只读正文同一块面 —— 切换「查看 ↔ 编辑」时不会闪出一块异色区域。
                // 以前这里是一个 OutlinedTextField：四周一圈方框、没有行号，比只读预览还难看。
                //
                // 编辑器**始终留在组合里**：切到 Markdown 预览时只是被盖住（alpha 0、只读），
                // 切回来光标与撤销历史还在（方案 A）。预览期间收起键盘。
                // weight(1f)：根 Column 里已有头部 Row 作为兄弟节点
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    BranchbaseCodeEditor(
                        text = draft,
                        onTextChange = { draft = it },
                        modifier = Modifier.fillMaxSize().alpha(if (viewMode == FileViewMode.MARKDOWN) 0f else 1f),
                        appearance = if (viewMode == FileViewMode.PLAIN) EditorAppearance.PLAIN else EditorAppearance.CODE,
                        wordWrap = wordWrap,
                        // 预览期间不让它接输入法：不可编辑的编辑器不建输入连接，键盘就不会自己弹回来
                        readOnly = viewMode == FileViewMode.MARKDOWN,
                        // 三档主题（跟随系统 / 浅色 / 深色）的生效值在这里，不能用 isSystemInDarkTheme()
                        darkTheme = LocalIsDarkTheme.current,
                        backgroundColor = editorSurface.toArgb(),
                        // 只有「恢复草稿 / 放弃草稿回到原文」会 +1（见 draftRevision 的注释）
                        textRevision = draftRevision,
                        scrollAnchor = editAnchor,
                        controller = editorController,
                    )
                    // 编辑器始终在组合里：切到代码 / 纯文本时把它摆到锚点那一行
                    LaunchedEffect(syncTick) {
                        if (syncTick > 0) editAnchor.scrollToLine(anchorLine)
                    }
                    if (viewMode == FileViewMode.MARKDOWN) {
                        // 预览的是**草稿**（所见即所得的预览）
                        markdownPreview(Modifier.fillMaxSize())
                    }
                }
                // 符号栏（734）：贴着键盘上沿的一栏符号键，只在能打字的两种视图里出现；
                // Markdown 预览里没有输入框（编辑器被盖住、只读），不画。
                if (viewMode != FileViewMode.MARKDOWN) {
                    BranchbaseSymbolBar(
                        controller = editorController,
                        tabLabel = stringResource(R.string.label_default),
                        darkTheme = LocalIsDarkTheme.current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(viewMode) {
                    if (viewMode == FileViewMode.MARKDOWN) keyboard?.hide()
                }
            } else if (ready && viewMode == FileViewMode.MARKDOWN) {
                markdownPreview(Modifier.weight(1f).fillMaxWidth())
            } else if (ready && viewMode == FileViewMode.PLAIN && !canUseEditorReadOnly) {
                FileViewerPlainBody(
                    content = content,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = bottomInset,
                    state = plainListState,
                )
                LaunchedEffect(syncTick) {
                    if (syncTick > 0) plainListState.scrollToItem(anchorLine)
                }
            } else if (ready && (viewMode == FileViewMode.CODE || viewMode == FileViewMode.PLAIN) && canUseEditorReadOnly) {
                // 只读代码视图与纯文本视图都用编辑器（决策 i；纯文本 633 起）：查看与编辑同一套渲染。
                // 带行锚点打开或正文太大（整篇进模型）时仍走下面的列表。
                BranchbaseCodeEditor(
                    text = content,
                    // 纯文本只留左右 16dp 的正文边距，**底部不留白**（634）：
                    // 底部留白等于把编辑器压短，露出来的那一截是页面底色 —— 看着就是一块白块，
                    // 压在最后一行上还会把字切掉半截。代码视图一直是铺到底的，这里跟它一致。
                    modifier = Modifier.weight(1f).fillMaxWidth().then(
                        if (viewMode == FileViewMode.PLAIN) Modifier.padding(horizontal = 16.dp) else Modifier,
                    ),
                    readOnly = true,
                    darkTheme = LocalIsDarkTheme.current,
                    backgroundColor = editorSurface.toArgb(),
                    // 只读没有输入，文本变了就该整段回灌：拿内容的哈希当版本号（内容变了哈希就变）
                    textRevision = content.hashCode(),
                    appearance = if (viewMode == FileViewMode.PLAIN) EditorAppearance.PLAIN else EditorAppearance.CODE,
                    wordWrap = wordWrap,
                    scrollAnchor = viewAnchor,
                )
                LaunchedEffect(syncTick) {
                    if (syncTick > 0) viewAnchor.scrollToLine(anchorLine)
                }
            } else {
                // 只读正文（转圈 / 失败文案 / 代码行列表）在 :feature-browse 的 FileViewerReadOnly.kt。
                // 模块用裸 LazyColumn —— 「给悬浮底栏留白」由壳算好传进去（口径同 BranchbaseLazyColumn 的默认值）。
                FileViewerReadOnlyBody(
                    content = content,
                    loading = loading,
                    error = error,
                    highlightLines = highlightLines,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = bottomInset,
                )
            }
            }
        }
    }

        // ── 反馈条（本页的 28 处 `feedback = Feedback(...)` 唯一的读取点）──
        // 此前这些写入没有任何界面承接：提交成功/失败、草稿保存、提交模式切换、冲突另存、
        // 工作台各动作的结果全都静默消失 —— 用户只能靠列表有没有变来猜。
        feedback?.let { fb ->
            FeedbackBar(
                text = fb.text,
                ok = fb.ok,
                onDismiss = { feedback = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
            )
        }
    }

    // 加深的进度弹窗：与 clone 同一只（同一套进度与终态），标题是「加深历史」
    LocalDeepenDialog(runner = deepen, repoFullName = "$owner/$repo")

    // 合并冲突弹窗（D-h：合并一返回冲突就出现）—— 渲染在外层的原因同代码页：
    // 发起合并在全屏决策页上，那时面板并没有被组合
    mergeFlow.conflict?.let { notice ->
        MergeConflictDialog(
            notice = notice,
            onOpenDetail = {
                mergeFlow.conflict = null
                page = FilePage.MergeConflict
            },
            onLater = { mergeFlow.conflict = null },
        )
    }

    // 四个写出口的「后果弹窗」（§3.6）：与代码页同一个位置、同一个理由 ——
    // 它是在工作台里点出来的，而那一档随时可能因为换页而不在组合里；
    // 弹窗只负责说清后果，真正的动作交给 openOutletDestination 送去的决策页
    // ── Git 侧栏宿主上报（§6.2.1 ⑦）：页面 → 根层 ────────────────────────────────
    //
    // 文件页是唯一有**文件上下文**的页面（「文件历史」组件只在有 `filePath` 时声明），
    // 所以它自己向根层报上下文。编辑态与决策页覆盖时**不在场**（侧栏会盖住编辑面 / 决策页）。
    val gitRailHost = LocalGitRailHost.current
    // 身份**必须含仓库**：否则换仓库时新旧两页的 token 相同，旧页的 `onDispose` 会把新页清掉
    val railToken = "$owner/$repo|file:$path"
    val railPresent = page == FilePage.None && !editing
    val railActive = LocalPageActive.current
    val railPage = if (railPresent) {
        GitRailPage(
            pageToken = railToken,
            owner = owner,
            repo = repo,
            host = host,
            token = token,
            login = com.branchbase.core.AccountStore.currentLogin(context),
            mode = effectiveMode,
            relation = gitBallRelation,
            filePath = path,
            active = railActive,
            refreshTick = gitTick,
            upstream = upstreamRel,
            defaultBranch = defaultBranch,
            onRefresh = { gitTick++ },
            // 动作段「刷新」：文件页没有顶栏那颗按钮，强制刷新就是重载一次
            onForceRefresh = { gitTick++ },
            onPickMode = {
                modePickerForCommit = false
                showModePicker = true
            },
            onOpenBranchManage = onOpenBranchManage,
            // 文件页没有分支对比的落点（不给这一枚：`otherBranch` 留空，「更多」里就不画）
            onOpenCompare = { _, _ -> },
            onOpenLocalSync = onOpenLocalSync,
            onCommit = { outletFlow.pending = GitOutlet.Commit },
            onOpenForkDecision = { page = FilePage.ForkDecision },
            onOpenUpstreamSetup = { page = FilePage.OutletUpstream },
            onOpenRepo = onOpenRepo,
            onForkToMyAccount = onForkToMyAccount,
            onOpenDiff = { p -> page = FilePage.LocalDiff(path = p) },
            onOpenCommitDiff = { sha -> page = FilePage.LocalDiff(sha = sha) },
            onMerge = { page = FilePage.Merge },
            onResumeMerge = { page = FilePage.MergeConflict },
            onAbortMerge = {
                scope.launch {
                    runMergeAbort(
                        context = context,
                        flow = mergeFlow,
                        repoDir = localRepoDir(context, owner, repo),
                        repoName = repo,
                        onFeedback = { text, ok -> feedback = Feedback(text, ok) },
                        onChanged = { gitTick++ },
                    )
                }
            },
            onUndo = { outletFlow.pending = GitOutlet.Undo },
            // 自持仓库没有「上游」这件事：传 null 整枚不画（判定见 upstreamRel）
            onUpstream = if (upstreamRel?.showsEntry == false) {
                null
            } else {
                ({ outletFlow.pending = GitOutlet.Upstream })
            },
            onDeepen = deepen::start,
            // 「编辑」出口（原动作条第一枚）：草稿恢复检测与原来一字不差
            onEditFile = if (!loading && error == null) {
                {
                    editing = true
                    draft = content
                    val saved = loadDraft()
                    if (saved != null && saved != content) {
                        page = FilePage.Draft(
                            listOf(
                                DraftInfo(
                                    path,
                                    context.getString(R.string.label_local_draft),
                                    saved.lines().size,
                                    draftRemoteChanged(),
                                ),
                            ),
                        )
                    }
                }
            } else {
                null
            },
        )
    } else {
        null
    }
    // 每次重组都重报（回调闭包保持最新）；决策页 / 编辑态时按这一页的身份退场
    SideEffect {
        val railHost = gitRailHost ?: return@SideEffect
        if (railPage != null) railHost.report(railPage) else railHost.absent(railToken)
    }
    // 文件页的 token 在这一页里不变：离开组合时连深链接武装状态 / 提示 / 在途流程一起清
    DisposableEffect(gitRailHost) {
        onDispose { gitRailHost?.clear(railToken) }
    }

    outletFlow.pending?.let { outlet ->
        GitOutletDialog(
            outlet = outlet,
            onConfirm = {
                openOutletDestination(outlet)
                outletFlow.settle()
            },
            onDismiss = { outletFlow.settle() },
            upstream = upstreamRel,
        )
    }

    // 返回守卫：有改动 → 问「保存草稿？」（文案随提交模式变）
    if (showDraftGuard) {
        val body = when (effectiveMode) {
            CommitMode.LOCAL_REPO -> R.string.editor_unsaved_local
            CommitMode.MULTI_FILE -> R.string.editor_unsaved_multi
            else -> R.string.editor_unsaved_single
        }
        AlertDialog(
            onDismissRequest = { showDraftGuard = false },
            title = {
                Text(
                    stringResource(R.string.editor_unsaved_guard_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(body),
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDraftGuard = false
                    editing = false
                    // 写盘在 IO：这个文件可能不小，主线程上同步写完会让返回动画顿一下。
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { saveDraft() }
                        feedback = if (ok) {
                            Feedback(context.getString(R.string.toast_draft_saved), ok = true)
                        } else {
                            Feedback(context.getString(R.string.error_draft_save_failed), ok = false)
                        }
                        // 新文件没有可回看的原文：草稿留下，页面直接离开
                        if (isNew) onBack()
                    }
                }) { Text(stringResource(R.string.action_save_draft)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDraftGuard = false
                    editing = false
                    // 防抖落盘可能已经写过一版：用户选「放弃」就要把它清掉，
                    // 否则下次进来会弹「恢复草稿」，与刚才的选择相反。
                    draft = content
                    scope.launch {
                        withContext(Dispatchers.IO) { clearDraft() }
                        // 新文件「不留」：路径与文件都不创建，直接回代码页
                        if (isNew) onBack()
                    }
                }) { Text(stringResource(R.string.action_discard)) }
            },
        )
    }

    // ── 决策页分发（覆盖主界面，处理完回主流程） ──
    when (val p = page) {
        // 分叉决策页（动作段「拉取 / 推送」的 `nff` 出路）：与代码页 / 设置那条路同一屏
        FilePage.ForkDecision -> {
            ForkDecisionScreen(
                repoName = repo,
                repoDir = localRepoDir(context, owner, repo),
                token = token,
                onBack = { page = FilePage.None },
                onResolved = { msg ->
                    msg?.takeIf { it.isNotBlank() }?.let { feedback = Feedback(it, true) }
                    gitTick++
                    page = FilePage.None
                },
                onMergeRemote = { target ->
                    scope.runMerge(
                        context = context,
                        flow = mergeFlow,
                        repoDir = localRepoDir(context, owner, repo),
                        repoName = repo,
                        target = target,
                        token = token,
                        onFeedback = { text, ok -> feedback = Feedback(text, ok) },
                        onChanged = { gitTick++ },
                    )
                },
                mergeRunning = mergeFlow.running,
                reloadKey = gitTick,
            )
            return
        }
        // 本地 diff 页（只读）：与本页的编辑 / 草稿 / 提交完全无关，看完就回
        is FilePage.LocalDiff -> {
            LocalDiffScreen(
                repoDir = localRepoDir(context, owner, repo),
                path = p.path,
                commitSha = p.sha,
                // 本地读不出来时换远端提交详情（1.1.7）：浅克隆里这次提交的父对象不在本地
                sessionJson = sessionJson,
                owner = owner,
                repo = repo,
                onBack = { page = FilePage.None },
            )
            return
        }
        FilePage.Merge -> {
            val git = rememberLocalRepoGitState(owner, repo, gitTick)
            MergeDecisionScreen(
                repoDir = localRepoDir(context, owner, repo),
                repoName = repo,
                git = git,
                token = token,
                flow = mergeFlow,
                onBack = { page = FilePage.None },
                onFeedback = { text, ok -> feedback = Feedback(text, ok) },
                onChanged = { gitTick++ },
            )
            return
        }
        FilePage.MergeConflict -> {
            MergeConflictScreen(
                repoDir = localRepoDir(context, owner, repo),
                repoName = repo,
                startedWith = mergeFlow.startedWith,
                flow = mergeFlow,
                onBack = { page = FilePage.None },
                onFeedback = { text, ok -> feedback = Feedback(text, ok) },
                onChanged = { gitTick++ },
            )
            return
        }
        is FilePage.Sensitive -> {
            SensitiveWarningScreen(
                hits = p.hits,
                onBack = { page = FilePage.None },
                onProceed = {
                    // 已确认内容可公开：跳过扫描，直接进提交页（提交信息在那一页填）
                    val mode = modeOverride ?: commitMode(context)
                    when (mode) {
                        CommitMode.SINGLE_FILE -> page = FilePage.Stage(emptyList(), CommitMode.SINGLE_FILE, fromEditor = true)
                        // 419：草稿目录遍历在 IO 上做，完成后再切页
                        CommitMode.MULTI_FILE, CommitMode.LOCAL_REPO -> scope.launch {
                            page = FilePage.Stage(collectStagedFiles(), mode, fromEditor = true)
                        }
                        null -> page = FilePage.None
                    }
                },
            )
            return
        }
        is FilePage.Stage -> {
            StageCommitScreen(
                repoName = "$owner/$repo",
                files = p.files,
                mode = p.mode,
                // 本地仓库档：提交前扫一遍「没有内容的文件夹」并提示（git 不会带上它们）
                repoDir = localRepoDir(context, owner, repo),
                onBack = { page = FilePage.None },
                onPickMode = { /* 已固化 */ },
                onCommit = { message, selected ->
                    if (p.fromEditor) {
                        // 编辑 → 保存：三条路各归各的提交器；LOCAL 要先把草稿写进工作树
                        page = FilePage.None
                        when (p.mode) {
                            CommitMode.SINGLE_FILE -> doCommitSingle(message)
                            CommitMode.MULTI_FILE -> doBatchCommit(message, selected)
                            CommitMode.LOCAL_REPO -> doLocalCommit(message)
                        }
                    } else if (p.mode == CommitMode.LOCAL_REPO) {
                        // 工作台「提交」出口：整个工作区一起提交（引擎 add_all(".")，勾选无意义）
                        if (commitIdentityReady(context)) {
                            page = FilePage.None
                            scope.runLocalRepoCommit(
                                context = context,
                                repoDir = localRepoDir(context, owner, repo),
                                repoName = repo,
                                message = message,
                                onFeedback = { text, ok -> feedback = Feedback(text, ok = ok) },
                                onChanged = { gitTick++ },
                            )
                        } else {
                            // 第一次提交：补完身份再回来（信息带过去，不必重写）
                            page = FilePage.Identity(message, localRepo = true)
                        }
                    } else {
                        page = FilePage.None
                        doBatchCommit(message, selected)
                    }
                },
            )
            return
        }
        is FilePage.Identity -> {
            AuthorIdentityScreen(
                suggestedName = owner,
                suggestedEmail = "$owner@users.noreply.github.com",
                onBack = { page = FilePage.None },
                onConfirm = { name, email, save ->
                    if (save) {
                        com.branchbase.core.AppPrefs.get(context)
                            .edit().putString("commit.author.name", name).putString("commit.author.email", email).apply()
                    }
                    page = FilePage.None
                    if (p.localRepo) {
                        // 工作台「提交」出口那条路：整个工作区一起提交；
                        // 选了「仅本次使用」时 prefs 里没有这两个值，那就这一次用它
                        scope.runLocalRepoCommit(
                            context = context,
                            repoDir = localRepoDir(context, owner, repo),
                            repoName = repo,
                            message = p.message,
                            onFeedback = { text, ok -> feedback = Feedback(text, ok = ok) },
                            onChanged = { gitTick++ },
                            authorName = name,
                            authorEmail = email,
                        )
                    } else {
                        doGitCommit(p.message)
                    }
                },
            )
            return
        }
        // ── 四个写出口的目的地（§3.6）：与代码页同一批页面、同一份口径 ──
        FilePage.OutletUndo -> {
            UndoCommitScreen(
                repoName = repo,
                repoDir = localRepoDir(context, owner, repo),
                onBack = { page = FilePage.None },
                onResolved = { msg ->
                    msg?.takeIf { it.isNotBlank() }?.let { feedback = Feedback(it, ok = true) }
                    gitTick++
                    page = FilePage.None
                },
            )
            return
        }
        FilePage.OutletUpstream -> {
            UpstreamSetupScreen(
                repoName = repo,
                repoDir = localRepoDir(context, owner, repo),
                token = token,
                upstream = upstreamRel,
                repoFullName = "$owner/$repo",
                onBack = { page = FilePage.None },
                onResolved = { msg, fork ->
                    // fork 那一步有自己的页面（在设置 → 本地仓库里）：本页没有这一页，
                    // 那就如实说去哪，而不是在这里假装上游设好了
                    if (fork) feedback = Feedback(context.getString(R.string.note_fork_entry_settings), ok = true)
                    else msg?.takeIf { it.isNotBlank() }?.let { feedback = Feedback(it, ok = true) }
                    gitTick++
                    page = FilePage.None
                },
            )
            return
        }
        is FilePage.OutletDeleteWarn -> {
            DeleteRepoWarningScreen(
                repoName = repo,
                unpushed = p.unpushed,
                // stats 留 null：它要一次额外的网络请求。少了它，这一页该列的「会丢什么」一条不少
                stats = null,
                onBack = { page = FilePage.None },
                // 「先推送」：这是「本地分支同步」的活 —— 关掉这一页，让用户从面板去那边
                onPushFirst = { page = FilePage.None },
                onDelete = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            com.branchbase.core.LocalRepos.delete(
                                context,
                                com.branchbase.core.AccountStore.currentLogin(context),
                                com.branchbase.core.LocalRepos.key(owner, repo),
                            )
                        }
                        feedback = Feedback(context.getString(R.string.toast_deleted, repo), ok = true)
                        gitTick++
                        page = FilePage.None
                    }
                },
            )
            return
        }
        is FilePage.Draft -> {
            DraftRecoverScreen(
                drafts = p.drafts,
                onBack = { page = FilePage.None },
                onRecover = {
                    page = FilePage.None
                    loadDraft()?.let {
                        draft = it
                        // 外部替换整段文本：必须显式告诉编辑器（只靠 text 比较会打断输入）
                        draftRevision++
                    }
                },
                onDiscard = {
                    page = FilePage.None
                    clearDraft()
                    draft = content
                    draftRevision++
                },
                onViewRemote = {
                    page = FilePage.None
                    clearDraft()
                    editing = false
                    draft = ""
                },
            )
            return
        }
        is FilePage.Conflict -> {
            OfflineConflictScreen(
                fileName = path.substringAfterLast('/'),
                localContent = p.local,
                remoteContent = p.remote,
                onBack = { page = FilePage.None },
                onChoose = { choice ->
                    page = FilePage.None
                    when (choice) {
                        // 保留本地：重新以远端最新 sha 为基准继续提交
                        "keep" -> scope.launch {
                            // 远端已变 → 缓存里的旧内容已不可信：先失效（即使紧随的提交失败也不会
                            // 让用户回来看到冲突前的旧内容），提交成功后新内容会在下次进入时写回
                            cacheManager().delete(fileCacheKey())
                            val fresh = contentSha(
                                RustBridge.getJson(host, token, "/repos/$owner/$repo/contents/${encodePath(path)}${refQuery()}"),
                            )
                            if (fresh != null) {
                                sha = fresh
                                // 只改内存 sha 不够：紧接着的 doCommitSingle 会再跑一次
                                // detectRemoteChange()，它读的是**草稿基准文件**。基准还是旧 sha
                                // 就会立刻再判冲突 → 同一个弹窗原地复活，点多少次都出不去。
                                saveDraftBaseSha(fresh)
                            }
                            doCommitSingle(pendingMessage)
                        }
                        // 放弃本地，载入远端
                        "remote" -> {
                            // 采用远端版本：旧缓存（冲突前的版本）已失效，否则返回再进来会直出旧内容
                            scope.launch { cacheManager().delete(fileCacheKey()) }
                            draft = p.remote
                            content = p.remote
                            clearDraft()
                            editing = false
                            feedback = Feedback(context.getString(R.string.state_loaded_remote_draft_cleared), ok = true)
                        }
                        // 复制远端为新文件：本地草稿保留，远端另存一份
                        else -> {
                            val side = draftFile().sidecar(DRAFT_REMOTE_SUFFIX)
                            runCatching {
                                side.parentFile?.mkdirs()
                                side.writeText(p.remote)
                            }
                            feedback = Feedback(context.getString(R.string.state_remote_saved_as, side.name), ok = true)
                        }
                    }
                },
            )
            return
        }
        FilePage.None -> Unit
    }

    // 提交模式选择弹窗（未配置时选完即提交；面板里改模式则只切换）
    if (showModePicker) {
        CommitModePickerDialog(
            onDismiss = { showModePicker = false },
            onConfirm = { mode ->
                saveCommitMode(context, mode)
                modeOverride = mode
                showModePicker = false
                if (modePickerForCommit) {
                    openCommitPage()
                } else {
                    feedback = Feedback(context.getString(R.string.state_commit_mode_changed, context.getString(mode.labelRes)), ok = true)
                }
            },
        )
    }
}

/** 反馈条在屏幕上停留的时长（全屏代码页，常驻提示会一直压着正文）。 */
private const val FEEDBACK_DWELL_MS = 6000L

/** 输入后多久把草稿写盘（防抖窗口；输入会重置计时）。 */
internal const val DRAFT_AUTOSAVE_MS = 500L

/**
 * 这一次重组要不要自动落盘草稿（纯函数，便于单测）。
 *
 * 不是编辑态不写；草稿与正文相同（刚进入编辑还没改、或用户改回原样）也不写 ——
 * 否则每个文件一进编辑态就多一份无意义的草稿文件。
 */
internal fun shouldAutosaveDraft(editing: Boolean, draft: String, content: String): Boolean =
    editing && draft != content

/** 文件查看器页内决策状态机。 */
private sealed interface FilePage {
    data object None : FilePage
    data class Sensitive(val hits: List<com.branchbase.ui.decision.SensitiveHit>) : FilePage
    data class Stage(
        val files: List<StageFile>,
        /**
         * 提交口径。
         *
         * 同一页要服务两条完全不同的路：本页「编辑 → 草稿 → 提交」走 `MULTI_FILE`（按文件勾选），
         * 而工作台四个写出口里的「提交」走 `LOCAL_REPO`（整个工作区一起提交，不勾选）——
         * 见 `StageCommitScreen` 里的 `localRepo` 分支。
         */
        val mode: CommitMode = CommitMode.MULTI_FILE,
        /**
         * 是否来自「编辑 → 保存」（D-v：编辑态底部整块下线，保存进提交页）。
         * 只有这条路的 LOCAL 档要先**把草稿写进工作树**再提交；工作台「提交」出口的工作树本来就脏。
         */
        val fromEditor: Boolean = false,
    ) : FilePage

    /**
     * 提交身份页。
     *
     * `localRepo` 区分**这是哪条路的身份页**：本页草稿提交（false，确认后 `doGitCommit`）
     * 还是工作台「提交」出口（true，确认后跑 `runLocalRepoCommit`，整个工作区一起提交）。
     * 两者共用同一页是有意的 —— 身份就一份（`commit.author.*`），不该有两页问同一个问题。
     */
    data class Identity(val message: String, val localRepo: Boolean = false) : FilePage
    data class Draft(val drafts: List<DraftInfo>) : FilePage
    /** 离线冲突：本地草稿基于的远端 sha 已变化 */
    data class Conflict(val local: String, val remote: String) : FilePage

    /**
     * 本地 diff（`LocalDiffScreen`）：`path` = 工作区某个改动文件，`sha` = 提交图里某条提交。
     *
     * 与代码页同一个页面、同一条路由语义（`RepoRoute.LocalDiff`）—— 两边行为一致，
     * 不会出现「从代码页点开是这个、从文件页点开是那个」。
     */
    data class LocalDiff(val path: String? = null, val sha: String? = null) : FilePage

    /**
     * 合并决策页（本地合并：选分支 → 看事实 → 合并）。
     *
     * 与代码页同一屏、同一份渲染（`MergeDecisionScreen`）—— 两个宿主各自实现一遍的话，
     * 迟早出现「从代码页进去是这个、从文件页进去是那个」。
     */
    data object Merge : FilePage

    /** 冲突详情对比页（逐文件解决 → 提交合并 / 放弃合并）。 */
    data object MergeConflict : FilePage

    // ── 四个写出口的目的地（`git-mode-design.md` §3.6）：与代码页一一对应 ──
    // 「提交」复用上面的 [Stage]（`mode = LOCAL_REPO`）；身份复用 [Identity]（`localRepo = true`）。

    /** 撤销最近一次提交（未推送 amend / soft / hard · 已推送 revert）。 */
    data object OutletUndo : FilePage

    /** 上游设置（首次 push）。 */
    data object OutletUpstream : FilePage

    /**
     * 分叉决策页（动作段「拉取 / 推送」被远端拒推后进这里）：与代码页 / 设置那条路同一个页面。
     */
    data object ForkDecision : FilePage

    /** 「删除整个仓库」的收尾页（回退的选项 ②）；带上没推送的提交。 */
    data class OutletDeleteWarn(val unpushed: List<UnpushedCommit>) : FilePage
}

/** 草稿旁挂文件后缀：草稿基准 sha（离线冲突检测用）与冲突时另存的远端版本。 */
internal const val DRAFT_BASE_SUFFIX = ".base"
internal const val DRAFT_REMOTE_SUFFIX = ".remote"

/** 草稿文件的旁挂文件（`<draft>.base` / `<draft>.remote`）。 */
internal fun File.sidecar(suffix: String): File = File(absolutePath + suffix)

/** 草稿文件（`files/edit/single/{owner}/{repo}/{path}`，D3 隔离）。 */
internal fun draftFileOf(context: android.content.Context, owner: String, repo: String, path: String): File =
    File(context.getExternalFilesDir(null), "edit/single/$owner/$repo/$path")

/**
 * 从 [from] 起向上删掉**空目录**，停在 [root] 之前（[root] 自己不动）。
 *
 * 新文件「不留」时要把路径一起收干净：`a/b/c.txt` 的草稿删掉后，草稿区里的 `a/b` 不能留着
 * 冒充一条已创建的路径。遇到非空目录、读不了的目录或删不掉就停 —— 只收确定空掉的那些。
 */
internal fun pruneEmptyDirs(from: File?, root: File) {
    val stop = root.absolutePath
    var dir = from
    while (dir != null && dir.isDirectory && dir.absolutePath.startsWith(stop + File.separator)) {
        val children = dir.list() ?: return
        if (children.isNotEmpty()) return
        if (!dir.delete()) return
        dir = dir.parentFile
    }
}

private val SHA1_RE = Regex("^[0-9a-f]{40}$")

/**
 * 草稿目录里的全部文件 → 真正属于「待提交草稿」的那些（纯函数，有单测）。
 *
 * `.base` / `.remote` 是紧挨着草稿的**旁挂文件**，不是仓库里的文件。判据是「成对出现」，
 * 而不是后缀一刀切：仓库里真有一个 `Foo.base` 时，它的草稿也叫 `Foo.base`，
 * 旁挂文件是 `Foo.base.base` —— 只看后缀会把前者一起误杀。
 * `.base` 再兜一层内容判据（里面只有一条 40 位 hex 的 sha），这样连「旧版本批量提交留下的
 * 孤儿 `.base`（原草稿已删）」也能识别出来。
 *
 * @param all 草稿目录内的全部相对路径
 * @param currentPath 当前正在编辑、可能还没落盘的文件相对路径
 * @param shaLike 内容确实是 40 位 hex 的 `.base` 相对路径（读盘在调用方做，这里保持纯函数）
 */
internal fun stagedDraftPaths(
    all: List<String>,
    currentPath: String = "",
    shaLike: Set<String> = emptySet(),
): List<String> {
    if (all.isEmpty()) return all
    val known = all.toSet()
    return all.filterNot { rel ->
        when {
            rel.endsWith(DRAFT_BASE_SUFFIX) -> {
                val draft = rel.removeSuffix(DRAFT_BASE_SUFFIX)
                draft in known || draft == currentPath || rel in shaLike
            }
            rel.endsWith(DRAFT_REMOTE_SUFFIX) -> {
                val draft = rel.removeSuffix(DRAFT_REMOTE_SUFFIX)
                draft in known || draft == currentPath
            }
            else -> false
        }
    }
}

/**
 * `GET /repos/{o}/{r}/contents/{path}` 响应里的 blob sha（顶层 `sha`）。
 * 失败 / `ERROR:` / JSON null 都返回 null —— 调用方据此决定「保持现状」还是「重读一次」。
 */
internal fun contentSha(json: String?): String? {
    if (json == null || json.startsWith("ERROR:")) return null
    return runCatching { JSONObject(json).optNonNullString("sha") }.getOrNull()?.takeIf { it.isNotBlank() }
}

/**
 * `PUT /repos/{o}/{r}/contents/{path}` 响应里的**新 blob sha**（`content.sha`）。
 *
 * 注意不是顶层的 `commit.sha`：下一次编辑要带给 PUT 的是文件 blob 的 sha，
 * 拿提交 sha 去当 `sha` 参数会直接 409。
 */
internal fun putContentSha(json: String?): String? {
    if (json == null || json.startsWith("ERROR:")) return null
    return runCatching {
        JSONObject(json).optJSONObject("content")?.optNonNullString("sha")
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

/**
 * 工具弹窗（versionCode 733）：顶栏铅笔图标弹出的菜单，列出 9 项行操作。
 *
 * 「自定义」那一项（固定垫底、打开「编辑工具菜单」页）是 M3 的事，这一批不出现。
 * 菜单项先只有文字，图标随 M3 的功能注册表一起补。
 */
@Composable
private fun EditorToolMenu(onRun: (LineOp) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Icon(
            imageVector = BranchbaseIcons.Filled.Edit,
            contentDescription = stringResource(R.string.editor_tool_menu),
            tint = Primer.TextSecondary,
            modifier = Modifier.size(22.dp).clickable { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            EditorToolMenuItems.forEach { (op, labelRes) ->
                DropdownMenuItem(
                    text = { Text(stringResource(labelRes)) },
                    onClick = {
                        open = false
                        onRun(op)
                    },
                )
            }
        }
    }
}

/** 工具弹窗里的条目：行操作 → 文案键。顺序对齐清单 §3.4。 */
private val EditorToolMenuItems: List<Pair<LineOp, Int>> = listOf(
    LineOp.COPY_LINE to R.string.editor_op_copy_line,
    LineOp.CUT_LINE to R.string.editor_op_cut_line,
    LineOp.DELETE_LINE to R.string.editor_op_delete_line,
    LineOp.CLEAR_LINE to R.string.editor_op_clear_line,
    LineOp.DUPLICATE_LINE to R.string.editor_op_duplicate_line,
    LineOp.UPPERCASE to R.string.editor_op_uppercase,
    LineOp.LOWERCASE to R.string.editor_op_lowercase,
    LineOp.INDENT to R.string.editor_op_indent,
    LineOp.OUTDENT to R.string.editor_op_outdent,
)

/**
 * 编辑态副栏（versionCode 731）：左侧文件名，右侧光标的「行」「列」、编码与自动换行开关。
 *
 * 行列都从 1 起，数值来自编辑器句柄（光标每动一下就更新）。编码这一批固定显示 UTF-8：
 * 正文从接口来时已经是字符串，选编码重读与转码保存是 M2 的事。
 * 自动换行开关（732）：开着是蓝色、关着是灰的，点一下切换。
 * 底色与下面的编辑器同一块面，不加分隔线。
 */
@Composable
private fun FileEditorStatusBar(
    fileName: String,
    line: Int,
    column: Int,
    surface: Color,
    wrap: Boolean,
    onToggleWrap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().background(surface).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            fileName,
            fontSize = 12.sp,
            color = Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(stringResource(R.string.editor_status_line, line), fontSize = 12.sp, color = Primer.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.editor_status_column, column), fontSize = 12.sp, color = Primer.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(EDITOR_ENCODING_LABEL, fontSize = 12.sp, color = Primer.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.editor_status_wrap),
            fontSize = 12.sp,
            color = if (wrap) Primer.Blue500 else Primer.TextTertiary,
            modifier = Modifier.clickable { onToggleWrap() },
        )
    }
}

/** 副栏里的编码：这一批固定 UTF-8（见 [FileEditorStatusBar]）。 */
private const val EDITOR_ENCODING_LABEL = "UTF-8"

/**
 * 只读代码视图交给编辑器的正文上限（字符数）。
 *
 * 编辑器把整篇正文放进一个 EditText（列表是按行虚拟化的），超长的文件仍走原来的行列表。
 */
private const val EDITOR_READONLY_MAX_CHARS = 400_000

/** 切回预览时等正文量出高度（滚动范围 > 0）的上限；到点还没量出来就不对齐。 */
private const val PREVIEW_SYNC_TIMEOUT_MS = 1_500L
