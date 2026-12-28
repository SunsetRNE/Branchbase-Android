package com.branchbase.ui.decision

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.core.encodePath
import com.branchbase.core.encodeRef
import com.branchbase.core.engineErrorOrRaw
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.navigation.PageResumeEffect
import com.branchbase.ui.repository.PullListContent
import com.branchbase.ui.repository.parseBranches
import com.branchbase.ui.repository.parseCompareResult
import com.branchbase.ui.repository.pendingDraftPaths
import com.branchbase.ui.repository.sessionInfo
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.CardDrawer
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.LocalizedText
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.TintChip
import com.branchbase.uikit.TintTag
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.icons.CustomIcons
import com.branchbase.uikit.resolve
import com.branchbase.uikit.theme.CardShadowLevel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ═══════════════════════════════════════════════════════════════════
// PR 行为流程 · 功能面板与独立功能页（697「兜底冗余」）
//
// 这一页原先只有一个功能「新建分支 + 开 PR」（三步向导）。向导把三件事捆在一起：
// 任一步失败或用户中途退出，剩下的事就没有别的入口了 —— 最典型的是第②步已经把分支和提交
// 落到远端、第③步开 PR 失败后退出向导：分支在、提交在、PR 不在，而向导第①步又因为
// 「分支已存在」拒绝重走，用户被困住。
//
// 697 起每个环节都有**两条路**：向导一次做完（主路径），或单独进任意一步（兜底）。
//
// | 环节     | 主路径           | 独立入口（本文件）                         |
// |----------|------------------|--------------------------------------------|
// | 改动来源 | 向导第②步自动读   | [PrDraftsScreen] 草稿箱：逐个看、继续编辑   |
// | 建分支   | 向导第①②步      | [PrNewBranchScreen] 只建分支                |
// | 提交     | 向导第②步        | [PrCommitToBranchScreen] 提交到已有分支     |
// | 核对     | —                | 分支对比页（宿主接现成的 BranchCompareScreen）|
// | 开 PR    | 向导第③步        | [PrOpenPrScreen] 为已有分支开 PR            |
// | 结果核验 | 向导的「PR 已创建」| PR 列表（宿主接现成的 PullListContent）      |
//
// 版式沿用 695 的仓库页那一套（浮层行卡 + TintChip + TintTag + 区块头，见 CollabScreens.kt）。
// ═══════════════════════════════════════════════════════════════════

/** 「PR 行为流程」面板上的一个独立功能（向导不在其中：它是主路径，单独一条路由）。 */
enum class PrFlowFunction { DRAFTS, NEW_BRANCH, COMMIT, COMPARE, OPEN_PR, PULLS }

/**
 * ① 功能面板：七个功能平铺成七行，按流程顺序排（一条龙 → 改动来源 → 分支 → 拉取请求）。
 *
 * 行尾标签只写**拿得到的事实**：草稿数来自本地目录；分支对比的那一对来自宿主给的分支清单。
 * [branches] 为空（进仓库页时没读到）时，需要分支的功能照常能进 —— 各页会自己回源一次。
 *
 * [lastBranch] 是本次会话里刚建 / 刚提交过的分支：分支对比默认拿它当对比分支。
 * [onDrafts] 把扫到的待提交草稿交给宿主：三步向导在更深一层，由宿主转给它。
 */
@Composable
fun PrFlowScreen(
    owner: String,
    repo: String,
    baseBranch: String,
    branches: List<String>,
    lastBranch: String?,
    onBack: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenFunction: (PrFlowFunction) -> Unit,
    onDrafts: (List<String>) -> Unit,
    /** 功能页带回来的结果（如「PR 已创建 · x → y」）；显示在面板顶部。 */
    feedback: String? = null,
) {
    val context = LocalContext.current
    var drafts by remember(owner, repo) { mutableStateOf<List<String>>(emptyList()) }
    // 重新可见时重扫（文件页存完草稿回到这里要看到新清单）。初值不在组合期算：那是主线程上的一次目录遍历
    PageResumeEffect(owner, repo) {
        val list = pendingDraftPaths(context, owner, repo)
        drafts = list
        onDrafts(list)
    }
    val compareHead = remember(branches, baseBranch, lastBranch) { prFlowCompareHead(branches, baseBranch, lastBranch) }
    val draftTag = if (drafts.isEmpty()) {
        stringResource(R.string.label_pr_flow_no_drafts)
    } else {
        stringResource(R.string.label_pr_flow_with_drafts, drafts.size)
    }
    val draftRole = if (drafts.isEmpty()) TintRole.NEUTRAL_SUBTLE else TintRole.ACCENT

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.nav_pr_flow),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) {
                feedback?.let { msg ->
                    item {
                        Text(msg, fontSize = 12.sp, color = Primer.Green500, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                }
                item { FlowSectionHead(stringResource(R.string.label_pr_flow_functions)) }
                item {
                    PrFlowFunctionRow(
                        icon = CustomIcons.PrFlow,
                        role = TintRole.DONE,
                        title = stringResource(R.string.label_pr_flow_function),
                        tag = draftTag,
                        tagRole = draftRole,
                        description = stringResource(R.string.pr_flow_intro, baseBranch, baseBranch),
                        onClick = onOpenWizard,
                    )
                }
                item {
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.Filled.Description,
                        role = TintRole.ACCENT,
                        title = stringResource(R.string.label_pr_flow_drafts),
                        tag = draftTag,
                        tagRole = draftRole,
                        description = stringResource(R.string.pr_flow_drafts_desc),
                        onClick = { onOpenFunction(PrFlowFunction.DRAFTS) },
                    )
                }
                item {
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                        role = TintRole.SUCCESS,
                        title = stringResource(R.string.action_new_branch),
                        description = stringResource(R.string.pr_flow_new_branch_desc),
                        onClick = { onOpenFunction(PrFlowFunction.NEW_BRANCH) },
                    )
                }
                item {
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.Filled.Upload,
                        role = TintRole.ACCENT,
                        title = stringResource(R.string.label_pr_flow_commit_existing),
                        tag = draftTag,
                        tagRole = draftRole,
                        description = stringResource(R.string.pr_flow_commit_existing_desc),
                        onClick = { onOpenFunction(PrFlowFunction.COMMIT) },
                    )
                }
                item {
                    // 没有别的分支可比时这一行不响应：进去只会看到「请选择两个不同的分支」
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.Filled.CompareArrows,
                        role = TintRole.NEUTRAL,
                        title = stringResource(R.string.label_branch_compare),
                        tag = if (compareHead != null) {
                            stringResource(R.string.label_pr_flow_compare_pair, baseBranch, shortBranchName(compareHead))
                        } else {
                            stringResource(R.string.label_pr_flow_no_other_branch)
                        },
                        description = stringResource(R.string.pr_flow_compare_desc),
                        enabled = compareHead != null,
                        onClick = { onOpenFunction(PrFlowFunction.COMPARE) },
                    )
                }
                item {
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.Filled.RateReview,
                        role = TintRole.DONE,
                        title = stringResource(R.string.label_pr_flow_open_pr_existing),
                        description = stringResource(R.string.pr_flow_open_pr_existing_desc, baseBranch),
                        onClick = { onOpenFunction(PrFlowFunction.OPEN_PR) },
                    )
                }
                item {
                    PrFlowFunctionRow(
                        icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                        role = TintRole.DONE,
                        title = stringResource(R.string.label_pull_requests),
                        description = stringResource(R.string.pr_flow_pulls_desc),
                        onClick = { onOpenFunction(PrFlowFunction.PULLS) },
                    )
                }
                item { FlowNote(stringResource(R.string.note_pr_flow_redundancy)) }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/** 面板上的一行功能：图标 + 名称 + 状态标签 + 一句说明 + 箭头。 */
@Composable
private fun PrFlowFunctionRow(
    icon: ImageVector,
    role: TintRole,
    title: String,
    description: String,
    onClick: () -> Unit,
    tag: String? = null,
    tagRole: TintRole = TintRole.NEUTRAL_SUBTLE,
    enabled: Boolean = true,
) {
    FloatingCardButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TintChip(icon, role)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (tag != null) {
                        Spacer(Modifier.width(5.dp))
                        TintTag(tag, tagRole)
                    }
                }
                Spacer(Modifier.height(1.dp))
                Text(description, fontSize = 10.5.sp, color = Primer.TextTertiary, lineHeight = 15.sp)
            }
            Icon(BranchbaseIcons.Filled.ChevronRight, null, tint = Primer.TextTertiary, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * ② 草稿箱：逐条列出待提交的草稿，点一条进文件页继续编辑。
 *
 * 清单与向导用的是**同一个** [pendingDraftPaths] —— 这里列出的就是「一条龙」与
 * 「提交到已有分支」会提交的那些文件，不会两边不一样。
 *
 * 远端还没有的新文件（[DraftEntry.isNew]）点开后直接进编辑态；已存在的文件进文件页后点「编辑」，
 * 由文件页自己的草稿恢复页接手。区分办法是按基准分支真查一次该路径在不在（查过的路径不再查）；
 * 查不准（网络 / 权限 / 老引擎）就按「已存在」处理，交给文件页自己报错，不猜。
 */
@Composable
fun PrDraftsScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    baseBranch: String,
    onBack: () -> Unit,
    /** @param isNew 远端基准分支上还没有这个路径（文件页据此直接进编辑态） */
    onOpenFile: (path: String, isNew: Boolean) -> Unit,
    onOpenFileList: () -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = remember(sessionJson) { sessionInfo(sessionJson) }
    var entries by remember(owner, repo) { mutableStateOf<List<DraftEntry>>(emptyList()) }
    var scanned by remember(owner, repo) { mutableStateOf(false) }
    // 路径 → 远端是否存在。只记查准了的；没查准的不记，下次重新可见时再查
    var remoteKnown by remember(owner, repo) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    PageResumeEffect(owner, repo) {
        entries = draftEntries(context, owner, repo, remoteKnown)
        scanned = true
        val unknown = entries.map { it.path }.filterNot { it in remoteKnown }
        if (unknown.isEmpty()) return@PageResumeEffect
        val fresh = LinkedHashMap<String, Boolean>()
        for (path in unknown) {
            val exists = draftExistsRemotely(host, token, owner, repo, baseBranch, path) ?: continue
            fresh[path] = exists
        }
        if (fresh.isEmpty()) return@PageResumeEffect
        remoteKnown = remoteKnown + fresh
        entries = draftEntries(context, owner, repo, remoteKnown)
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.label_pr_flow_drafts),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            BranchbaseLazyColumn(Modifier.fillMaxSize(), contentPadding = pv) {
                item { FlowSectionHead(stringResource(R.string.label_pr_flow_drafts), count = entries.size.takeIf { scanned }) }
                if (entries.isEmpty()) {
                    item { FlowNote(stringResource(R.string.note_pr_flow_drafts_empty)) }
                    item {
                        FlowRowCard(
                            icon = BranchbaseIcons.Filled.Folder,
                            role = TintRole.ACCENT,
                            onClick = onOpenFileList,
                        ) {
                            Text(stringResource(R.string.action_open_file_list), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                        }
                    }
                } else {
                    items(entries, key = { it.path }) { e ->
                        FlowRowCard(
                            icon = BranchbaseIcons.Filled.Description,
                            role = TintRole.NEUTRAL_SUBTLE,
                            onClick = { onOpenFile(e.path, e.isNew) },
                            trailing = {
                                Text(draftMeta(e), fontSize = 10.5.sp, color = Primer.TextTertiary, maxLines = 1)
                            },
                        ) {
                            Text(
                                e.path,
                                fontSize = 12.sp,
                                color = Primer.TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (e.isNew) {
                                Spacer(Modifier.width(5.dp))
                                TintTag(stringResource(R.string.label_new_file), TintRole.SUCCESS)
                            }
                        }
                    }
                    item { FlowNote(stringResource(R.string.note_pr_flow_drafts)) }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/**
 * ③ 新建分支：只建分支，不提交、不开 PR（向导第①②步里「建分支」那一步的独立入口）。
 *
 * 命名与校验和向导第①步是同一套（[branchNameError] + [BranchNameField] 的推荐），
 * 差别只在做完就停：分支建好回到面板，结果显示在面板顶部。
 */
@Composable
fun PrNewBranchScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    baseBranch: String,
    branches: List<String>,
    onBack: () -> Unit,
    onCreated: (branch: String) -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = remember(sessionJson) { sessionInfo(sessionJson) }
    val scope = rememberCoroutineScope()
    val known = rememberBranchNames(sessionJson, owner, repo, branches)
    var branchName by remember { mutableStateOf(TextFieldValue("")) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val today = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
    // 组合推荐里没有「fix/<改动文件>」：这一页不提交文件，没有改动文件可取
    val suggestions = remember(known, today) { branchNameSuggestions(known, emptyList(), today) }
    var busy by remember { mutableStateOf(false) }
    var busyText by remember { mutableStateOf(context.getString(R.string.state_running)) }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun create() {
        val name = branchName.text
        val err = branchNameError(name, known)
        if (err != null) { feedback = err.resolve(context); return }
        scope.launch {
            busy = true
            feedback = null
            busyText = context.getString(R.string.state_reading_base_commits, baseBranch)
            val baseSha = RustBridge.getRefSha(host, token, owner, repo, baseBranch)
            if (baseSha == null) {
                busy = false
                Logger.warn(LogCategory.LOCAL_TASK, "PR一条龙", "建分支中止：读不到基准分支 $baseBranch 的 sha")
                feedback = context.getString(R.string.error_cannot_read_base_commits, baseBranch)
                return@launch
            }
            busyText = context.getString(R.string.state_creating_branch, name)
            val branchErr = RustBridge.createBranch(host, token, owner, repo, name, baseSha)
            busy = false
            if (branchErr != null) {
                Logger.warn(LogCategory.LOCAL_TASK, "PR一条龙", "建分支失败：$name ← $branchErr")
                feedback = context.getString(R.string.error_create_branch_failed, context.engineErrorOrRaw(branchErr))
                return@launch
            }
            Logger.local("已创建分支：$name（base=$baseBranch）", "PR一条龙")
            onCreated(name)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.action_new_branch),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(pv),
                ) {
                    FlowSectionHead(stringResource(R.string.label_branch_naming))
                    FlowFormCard {
                        BranchNameField(
                            value = branchName,
                            onValueChange = { branchName = it },
                            focusRequester = focus,
                            suggestions = suggestions,
                            onPick = { picked ->
                                branchName = TextFieldValue(picked, selection = TextRange(picked.length))
                                focus.requestFocus()
                                keyboard?.show()
                            },
                            enabled = !busy,
                        )
                        Text(stringResource(R.string.label_based_on), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary, modifier = Modifier.padding(top = 10.dp))
                        OutlinedTextField(
                            value = baseBranch,
                            onValueChange = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            singleLine = true,
                        )
                    }
                    // 文案只说这里**真的**校验了什么；保护规则本地拿不到，就说清楚是谁在什么时候校验
                    FlowNote(
                        if (known.isEmpty()) {
                            stringResource(R.string.note_branch_name_rules_no_list)
                        } else {
                            stringResource(R.string.note_branch_name_rules_with_list, owner, repo, known.size)
                        },
                    )
                }
                feedback?.let { FeedbackLine(it, error = true) }
                if (busy) FeedbackLine(busyText)
                FlowBottomBar {
                    TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(onClick = { create() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_create_branch)) }
                }
            }
        }
    }
}

/**
 * ④ 提交到已有分支：把草稿合成一个提交，落到**已经存在**的分支上（向导第②步的独立入口）。
 *
 * 兜底的是向导第①步撞名那条路：分支已存在且含别的提交时，向导只能换名重来；这里直接往那条分支上提交。
 * 目标分支**不含** [baseBranch] —— 这一页的承诺是「不直接推送到默认分支」，要直接推就用文件页自己的提交。
 *
 * 提交逻辑与向导第②步同源（[resolveCommitFiles] → `commitFiles`）：草稿优先，没有草稿的路径取它在该分支上的当前内容；
 * 任一文件读不到就整体不提交。提交成功后同样清掉这些草稿（699，与向导同一套 [clearCommittedDrafts]）——
 * 本页提交成功即回到面板，没有「留在本页再提交」的状态，所以不需要向导那两道闸。
 */
@Composable
fun PrCommitToBranchScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    baseBranch: String,
    branches: List<String>,
    lastBranch: String?,
    changedFiles: List<String>,
    commitMessage: String,
    onBack: () -> Unit,
    onCommitted: (branch: String) -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = remember(sessionJson) { sessionInfo(sessionJson) }
    val scope = rememberCoroutineScope()
    val known = rememberBranchNames(sessionJson, owner, repo, branches)
    // [changedFiles] 是宿主从面板带过来的初值；进页面后再自己扫一次盘 —— 面板若已被回收（进程恢复），
    // 宿主那份可能是空的，不能因此把「没有改动」当成事实
    var files by remember(owner, repo) { mutableStateOf(changedFiles) }
    PageResumeEffect(owner, repo) { files = pendingDraftPaths(context, owner, repo) }
    val candidates = remember(known, baseBranch, lastBranch) { prFlowBranchCandidates(known, baseBranch, lastBranch) }
    // 只预选「本次会话刚用过的那条」（它只要不是基准分支就一定在候选里）；不替用户预选一条他没碰过的分支
    // —— 提交到哪条分支是有后果的选择
    var target by remember { mutableStateOf(lastBranch?.takeIf { it != baseBranch }) }
    var pickerOpen by remember { mutableStateOf(false) }
    var message by remember(commitMessage) { mutableStateOf(commitMessage) }
    var busy by remember { mutableStateOf(false) }
    var busyText by remember { mutableStateOf(context.getString(R.string.state_running)) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val blockReason = commitBlockReason(files, message)

    fun submit() {
        val branch = target ?: return
        val msg = message.trim()
        scope.launch {
            busy = true
            feedback = null
            val taskId = com.branchbase.ui.task.TaskStore.start(
                context,
                com.branchbase.ui.task.TaskKind.COMMIT,
                context.getString(R.string.pr_commit_files_to_branch, files.size, branch),
            )
            Logger.local("提交开始（已有分支）：$owner/$repo ${files.size} 个文件 → 分支 $branch", "PR一条龙")
            busyText = context.getString(R.string.state_reading_commit_files)
            val resolution = resolveCommitFiles(context, host, token, owner, repo, branch, files)
            if (resolution is ContentResolution.Missing) {
                busy = false
                val reason = context.getString(R.string.error_cannot_read_files, resolution.paths.joinToString("、"))
                Logger.warn(LogCategory.LOCAL_TASK, "PR一条龙", "提交中止：$reason")
                com.branchbase.ui.task.TaskStore.fail(context, taskId, reason)
                feedback = context.getString(R.string.error_commit_reason_hint, reason)
                return@launch
            }
            val files = (resolution as ContentResolution.Ready).files
            busyText = context.getString(R.string.state_committing_files, files.size)
            val sha = RustBridge.commitFiles(host, token, owner, repo, branch, msg, files)
            busy = false
            if (sha == null || sha.startsWith("ERROR:")) {
                val reason = sha?.removePrefix("ERROR:")?.take(300) ?: context.getString(R.string.error_engine_no_result_commit)
                Logger.warn(LogCategory.LOCAL_TASK, "PR一条龙", "提交失败（已有分支）：$branch ← $reason")
                com.branchbase.ui.task.TaskStore.fail(context, taskId, context.engineErrorOrRaw(reason))
                feedback = context.getString(R.string.error_commit_failed_reason, context.engineErrorOrRaw(reason))
                return@launch
            }
            // 提交成功即清草稿（699）：内容已经在这次提交里。删不删得掉都不影响「已提交」这个事实，
            // 删不掉的只记日志（那种情况草稿会留在草稿箱里，下次进面板时看得到）
            val cleared = withContext(Dispatchers.IO) { clearCommittedDrafts(draftRootOf(context, owner, repo), files.map { it.first }) }
            Logger.local("提交成功（已有分支）：$branch @ ${sha.take(7)} · ${files.size} 个文件 · 清掉草稿 $cleared 个", "PR一条龙")
            com.branchbase.ui.task.TaskStore.success(context, taskId, context.getString(R.string.state_committed_files, files.size, sha.take(7)))
            onCommitted(branch)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.label_pr_flow_commit_existing),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            Column(Modifier.fillMaxSize()) {
                BranchbaseLazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = pv) {
                    item { FlowSectionHead(stringResource(R.string.label_target_branch_name)) }
                    item {
                        FlowRowCard(
                            icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                            role = if (target != null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                            onClick = { if (!busy) pickerOpen = true },
                            trailing = {
                                Text(stringResource(R.string.action_pick_branch), fontSize = 11.sp, color = Primer.Blue500)
                            },
                        ) {
                            Text(
                                target ?: stringResource(R.string.action_pick_branch),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (target != null) Primer.TextPrimary else Primer.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    if (candidates.isEmpty()) {
                        item { FlowNote(stringResource(R.string.note_pr_flow_no_branch_candidates, baseBranch)) }
                    }

                    item {
                        FlowSectionHead(
                            if (files.isEmpty()) {
                                stringResource(R.string.label_changed_files_zero)
                            } else {
                                stringResource(R.string.label_changed_files_count, files.size)
                            },
                        )
                    }
                    if (files.isEmpty()) {
                        item {
                            FlowRowCard(BranchbaseIcons.Filled.Info, TintRole.DANGER) {
                                Text(stringResource(R.string.hint_no_changes), fontSize = 12.sp, color = Primer.DangerText, lineHeight = 18.sp)
                            }
                        }
                    } else {
                        items(files, key = { it }) { f ->
                            FlowRowCard(BranchbaseIcons.Filled.Description, TintRole.NEUTRAL_SUBTLE) {
                                Text(
                                    f,
                                    fontSize = 12.sp,
                                    color = Primer.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    item { FlowSectionHead(stringResource(R.string.label_commit_message)) }
                    item {
                        FlowFormCard {
                            OutlinedTextField(
                                value = message,
                                onValueChange = { message = it },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = themedTextStyle(fontSize = 13.sp),
                            )
                        }
                    }
                    item { FlowNote(stringResource(R.string.note_pr_flow_commit_existing)) }
                    item { Spacer(Modifier.height(24.dp)) }
                }
                feedback?.let { FeedbackLine(it, error = true) }
                if (busy) FeedbackLine(busyText)
                FlowBottomBar {
                    TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = { submit() },
                        enabled = !busy && blockReason == null && target != null,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.action_commit)) }
                }
            }
        }
    }

    if (pickerOpen) {
        PrBranchPickerDrawer(
            title = stringResource(R.string.label_target_branch_name),
            branches = candidates,
            selected = target,
            onPick = { target = it },
            onDismiss = { pickerOpen = false },
        )
    }
}

/**
 * ⑤ 为已有分支开 PR：选一条已经存在的分支，向 [baseBranch] 开 PR（向导第③步的独立入口）。
 *
 * 兜底的是向导第③步失败 / 中途退出那条路：分支和提交都已经在远端，只差 PR。
 * 与向导第③步的差别只有一处 —— 这里**先核验**来源分支相对基准分支有没有独有提交：
 * 没有就拦住（不开空 PR）。核验失败（网络 / 权限）不拦：远端自己会判，如实写「没读到差异」。
 */
@Composable
fun PrOpenPrScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    baseBranch: String,
    branches: List<String>,
    lastBranch: String?,
    onBack: () -> Unit,
    onCreated: (message: String) -> Unit,
) {
    val context = LocalContext.current
    val (host, token, _) = remember(sessionJson) { sessionInfo(sessionJson) }
    val scope = rememberCoroutineScope()
    val known = rememberBranchNames(sessionJson, owner, repo, branches)
    val candidates = remember(known, baseBranch, lastBranch) { prFlowBranchCandidates(known, baseBranch, lastBranch) }
    var head by remember { mutableStateOf(lastBranch?.takeIf { it != baseBranch }) }
    var pickerOpen by remember { mutableStateOf(false) }
    // 核验：null = 还没查 / 没查到；查到才有 ahead / behind
    var ahead by remember { mutableStateOf<Int?>(null) }
    var behind by remember { mutableStateOf<Int?>(null) }
    var checked by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf(context.getString(R.string.pr_template_default)) }
    var draftPr by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var busyText by remember { mutableStateOf(context.getString(R.string.state_running)) }
    var feedback by remember { mutableStateOf<String?>(null) }

    // 按仓库记忆：上次用过的描述模板自动预填（与向导第③步同一份）
    val repoKey = "$owner/$repo"
    LaunchedEffect(repoKey) {
        PrMemoryStore.get(context, repoKey)?.template?.takeIf { it.isNotBlank() }?.let { description = it }
    }

    // 选了来源分支就核验一次它相对基准分支的差异
    LaunchedEffect(head, baseBranch) {
        val branch = head ?: return@LaunchedEffect
        checking = true
        checked = false
        val json = withContext(Dispatchers.IO) { RustBridge.compareBranches(host, token, owner, repo, baseBranch, branch) }
        val result = parseCompareResult(json)
        ahead = result?.aheadBy
        behind = result?.behindBy
        checked = true
        checking = false
        // 锚点：`PR一条龙` —— 「能不能开」是算出来的（ahead_by），把结论记下来便于复核
        Logger.local(
            "开 PR 前核验（$branch 相对 $baseBranch）：" + if (result != null) "领先 ${result.aheadBy} · 落后 ${result.behindBy}" else "没读到差异",
            "PR一条龙",
        )
    }

    val blockReason = openPrBlockReason(head, title, ahead, baseBranch)

    fun createPr() {
        val branch = head ?: return
        if (blockReason != null) { feedback = blockReason.resolve(context); return }
        scope.launch {
            busy = true
            busyText = context.getString(R.string.state_creating_pr)
            feedback = null
            val taskId = com.branchbase.ui.task.TaskStore.start(context, com.branchbase.ui.task.TaskKind.PR, context.getString(R.string.state_creating_pr_detail, branch, baseBranch))
            val prErr = withContext(Dispatchers.IO) {
                RustBridge.createPullRequest(host, token, owner, repo, title, description, branch, baseBranch, draftPr)
            }
            busy = false
            if (prErr == null) {
                Logger.local("PR 已创建（已有分支）：$branch → $baseBranch${if (draftPr) "（草稿）" else ""}", "PR一条龙")
                com.branchbase.ui.task.TaskStore.success(context, taskId, context.getString(R.string.state_pr_created))
                PrMemoryStore.save(context, repoKey, template = description)
                onCreated(context.getString(R.string.state_pr_created_detail, branch, baseBranch))
            } else {
                Logger.warn(LogCategory.LOCAL_TASK, "PR一条龙", "创建 PR 失败（已有分支）：$branch → $baseBranch ← $prErr")
                com.branchbase.ui.task.TaskStore.fail(context, taskId, context.engineErrorOrRaw(prErr))
                feedback = context.getString(R.string.error_create_pr_failed, context.engineErrorOrRaw(prErr))
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.label_pr_flow_open_pr_existing),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            Column(Modifier.fillMaxSize()) {
                BranchbaseLazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = pv) {
                    item { FlowSectionHead(stringResource(R.string.label_target)) }
                    item {
                        FlowRowCard(
                            icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                            role = if (head != null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                            onClick = { if (!busy) pickerOpen = true },
                            trailing = {
                                Text(stringResource(R.string.action_pick_branch), fontSize = 11.sp, color = Primer.Blue500)
                            },
                        ) {
                            Text(
                                head ?: stringResource(R.string.action_pick_branch),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (head != null) Primer.TextPrimary else Primer.TextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    item { FlowFactRow("base", stringResource(R.string.label_target_base, baseBranch), mono = true) }
                    if (candidates.isEmpty()) {
                        item { FlowNote(stringResource(R.string.note_pr_flow_no_branch_candidates, baseBranch)) }
                    }

                    item { FlowSectionHead(stringResource(R.string.label_pr_flow_pr_check)) }
                    when {
                        head == null -> item { FlowNote(stringResource(R.string.error_pr_flow_pick_head)) }
                        checking -> item { FlowNote(stringResource(R.string.state_checking_ellipsis)) }
                        checked && ahead == 0 -> item {
                            FlowRowCard(BranchbaseIcons.Filled.Info, TintRole.DANGER) {
                                Text(
                                    stringResource(R.string.error_pr_flow_branch_no_commits, head!!, baseBranch),
                                    fontSize = 12.sp,
                                    color = Primer.DangerText,
                                    lineHeight = 18.sp,
                                )
                            }
                        }
                        checked -> item {
                            FlowNote(stringResource(R.string.label_pr_flow_ahead_behind, ahead ?: 0, behind ?: 0))
                        }
                        else -> item { FlowNote(stringResource(R.string.note_pr_flow_check_failed)) }
                    }

                    item { FlowSectionHead(stringResource(R.string.label_pr_info)) }
                    item {
                        FlowFormCard {
                            Text(stringResource(R.string.label_title), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                textStyle = themedTextStyle(fontSize = 13.sp),
                                singleLine = true,
                            )
                            Text(stringResource(R.string.label_description_prefilled), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary, modifier = Modifier.padding(top = 10.dp))
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                textStyle = themedTextStyle(fontSize = 12.sp),
                            )
                        }
                    }
                    if (head != null && title.isBlank()) {
                        item { FlowNote(stringResource(R.string.error_pr_title_required)) }
                    }
                    item { FlowSectionHead(stringResource(R.string.label_options)) }
                    item {
                        FlowRowCard(
                            icon = BranchbaseIcons.Filled.Checklist,
                            role = TintRole.NEUTRAL_SUBTLE,
                            onClick = { draftPr = !draftPr },
                            trailing = {
                                Switch(checked = draftPr, onCheckedChange = { draftPr = it }, colors = SwitchDefaults.colors(checkedTrackColor = Primer.Green500))
                            },
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.label_draft_pr), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextPrimary)
                                Text(stringResource(R.string.note_draft_pr), fontSize = 10.5.sp, color = Primer.TextTertiary)
                            }
                        }
                    }
                    item { FlowNote(stringResource(R.string.note_pr_flow_open_pr_existing)) }
                    item { Spacer(Modifier.height(24.dp)) }
                }
                feedback?.let { FeedbackLine(it, error = true) }
                if (busy) FeedbackLine(busyText)
                FlowBottomBar {
                    TextButton(onClick = onBack, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = { createPr() },
                        enabled = !busy && blockReason == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (draftPr) stringResource(R.string.action_create_draft_pr) else stringResource(R.string.action_create_pr))
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        PrBranchPickerDrawer(
            title = stringResource(R.string.label_source_branch_name),
            branches = candidates,
            selected = head,
            onPick = { head = it },
            onDismiss = { pickerOpen = false },
        )
    }
}

/**
 * ⑥ PR 列表：现成的 [PullListContent] 套一层全屏顶栏，从 PR 行为流程进。
 *
 * 兜底的是「PR 到底开出来没有」这一步：向导说「PR 已创建」时来这里核验，点一条进 PR 详情（宿主盖在本页之上）。
 */
@Composable
fun PrPullsScreen(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String?,
    refreshTick: Int,
    onBack: () -> Unit,
    onOpenPull: (number: Long) -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        PageHeaderScaffold(
            title = stringResource(R.string.label_pull_requests),
            onBack = onBack,
            backLabel = stringResource(R.string.action_back),
            subtitle = "$owner/$repo",
        ) { pv ->
            PullListContent(
                sessionJson = sessionJson,
                owner = owner,
                repo = repo,
                branch = branch,
                refreshTick = refreshTick,
                onItemClick = { onOpenPull(it.number) },
                contentPadding = pv,
            )
        }
    }
}

// ── 共用小件 ──────────────────────────────────────────────────────────────

/**
 * 新分支名输入框 + 推荐（向导第①步与「新建分支」页共用，696 的行为一字不动）：
 * 输入框空着时下面给两组推荐 —— 格式是前缀（点了自己补完），组合是完整的名字。
 */
@Composable
internal fun BranchNameField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    suggestions: BranchNameSuggestions,
    onPick: (String) -> Unit,
    enabled: Boolean = true,
) {
    Text(stringResource(R.string.label_new_branch_name), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).focusRequester(focusRequester),
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
        placeholder = { Text(stringResource(R.string.hint_branch_name), fontSize = 12.sp, color = Primer.TextTertiary) },
        singleLine = true,
        enabled = enabled,
    )
    // 只推荐、不预填：输入框空着时才出现
    if (value.text.isBlank()) {
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.label_branch_name_formats), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            suggestions.formats.forEach { BranchNameChip(it) { onPick(it) } }
        }
        if (suggestions.combos.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.label_branch_name_combos), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                suggestions.combos.forEach { BranchNameChip(it) { onPick(it) } }
            }
        }
    }
}

/**
 * 分支名清单：宿主给了就用；宿主没给（进仓库页时没读到）才自己回源一次。
 * 宿主那份后来到了就以宿主的为准。
 */
@Composable
private fun rememberBranchNames(sessionJson: String, owner: String, repo: String, fromHost: List<String>): List<String> {
    val (host, token, _) = remember(sessionJson) { sessionInfo(sessionJson) }
    var names by remember(owner, repo) { mutableStateOf(fromHost) }
    LaunchedEffect(fromHost) { if (fromHost.isNotEmpty()) names = fromHost }
    LaunchedEffect(owner, repo) {
        if (names.isEmpty()) {
            names = withContext(Dispatchers.IO) {
                RustBridge.listBranches(host, token, owner, repo)
                    ?.takeIf { !it.startsWith("ERROR:") }
                    ?.let { parseBranches(it).map { b -> b.name } }
                    .orEmpty()
            }
        }
    }
    return names
}

/** 选分支的抽屉：与分支对比页的抽屉同一版式（选中行蓝字 + 勾），只选一条、不分两侧。 */
@Composable
private fun PrBranchPickerDrawer(
    title: String,
    branches: List<String>,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    CardDrawer(title = title, onDismiss = onDismiss) { close ->
        if (branches.isEmpty()) {
            Text(stringResource(R.string.state_no_branches_or_failed), fontSize = 12.sp, color = Primer.TextTertiary, modifier = Modifier.padding(vertical = 12.dp))
            return@CardDrawer
        }
        // 分支可能上百条：只组合可见行。高度按「一行 42dp / 两行长名 52dp」取个上限
        val listHeight = (branches.size.coerceIn(1, 10) * 52).coerceAtMost(420).dp
        LazyColumn(Modifier.fillMaxWidth().height(listHeight)) {
            items(branches, key = { it }) { b ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
                        .clickable { onPick(b); close() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TintChip(
                        BranchbaseIcons.AutoMirrored.Filled.CallSplit,
                        role = if (b == selected) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                        size = 22.dp,
                        corner = 7.dp,
                        iconSize = 13.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        b,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (b == selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (b == selected) Primer.Blue500 else Primer.TextPrimary,
                        maxLines = 2,
                        lineHeight = 16.sp,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (b == selected) {
                        Icon(BranchbaseIcons.Filled.Check, contentDescription = null, tint = Primer.Blue500, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** 草稿箱里的一条草稿。 */
internal data class DraftEntry(
    val path: String,
    val bytes: Long,
    val modifiedAt: Long,
    /** 远端基准分支上还没有这个路径（查准了才是 true）。 */
    val isNew: Boolean,
)

/** 草稿清单：路径与向导一致（[pendingDraftPaths]），大小与修改时间从盘上读。 */
private suspend fun draftEntries(
    context: Context,
    owner: String,
    repo: String,
    remoteKnown: Map<String, Boolean>,
): List<DraftEntry> = withContext(Dispatchers.IO) {
    val root = File(context.getExternalFilesDir(null), "edit/single/$owner/$repo")
    pendingDraftPaths(context, owner, repo).map { rel ->
        val file = File(root, rel)
        DraftEntry(
            path = rel,
            bytes = runCatching { file.length() }.getOrDefault(0L),
            modifiedAt = runCatching { file.lastModified() }.getOrDefault(0L),
            isNew = remoteKnown[rel] == false,
        )
    }
}

/**
 * 该路径在 [ref] 上存不存在：`true` / `false`；拿不准（老引擎没有这个符号、网络、权限、其它状态码）返回 `null`。
 * 只认状态码，不看响应体。
 */
private suspend fun draftExistsRemotely(
    host: String,
    token: String,
    owner: String,
    repo: String,
    ref: String,
    path: String,
): Boolean? {
    val meta = RustBridge.getJsonWithMeta(host, token, "/repos/$owner/$repo/contents/${encodePath(path)}?ref=${encodeRef(ref)}") ?: return null
    return when {
        meta.status == 404 -> false
        meta.isSuccess -> true
        else -> null
    }
}

/** 草稿行尾的「大小 · 修改时间」。时间用固定格式（跟语言无关），分隔符是中性符号。 */
private fun draftMeta(entry: DraftEntry): String {
    val time = if (entry.modifiedAt > 0L) SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(entry.modifiedAt)) else "—"
    return "${formatDraftSize(entry.bytes)} · $time"
}

// ═══════════════════════════════════════════════════════════════════
// 纯逻辑（单测见 app/src/test/java/com/branchbase/ui/decision/CollabDecisionRulesTest.kt）
// ═══════════════════════════════════════════════════════════════════

/**
 * 分支对比默认比哪一对：基准固定是 [base]，对比分支优先取本次会话刚用过的 [last]，否则取清单里第一条别的分支。
 * 没有别的分支可比的返回 `null`（面板据此把这一行置灰）。
 */
internal fun prFlowCompareHead(branches: List<String>, base: String, last: String?): String? {
    val others = branches.filter { it != base }
    return last?.takeIf { it in others } ?: others.firstOrNull()
}

/**
 * 「提交到已有分支」/「为已有分支开 PR」可选的分支：不含 [base]（这一页不直接推送到默认分支）。
 * [last] 是本次会话里刚建的分支，宿主清单里可能还没有它，补进来。
 */
internal fun prFlowBranchCandidates(branches: List<String>, base: String, last: String?): List<String> =
    (branches + listOfNotNull(last)).distinct().filter { it != base }

/**
 * 「为已有分支开 PR」的准入条件：null = 可以开，否则是给用户看的原因。
 *
 * [ahead] 是来源分支相对基准分支的独有提交数（`ahead_by`）：**0 刻意拦住** ——
 * 那正是向导第②步空清单时不肯放行的同一个假象（开出一个 diff 为空的 PR）。
 * `null`（还没查 / 没查到）不拦：远端自己会判，界面如实写「没读到差异」。
 */
internal fun openPrBlockReason(head: String?, title: String, ahead: Int?, base: String): LocalizedText? = when {
    head.isNullOrBlank() -> LocalizedText(R.string.error_pr_flow_pick_head)
    title.isBlank() -> LocalizedText(R.string.error_pr_title_required)
    ahead == 0 -> LocalizedText(R.string.error_pr_flow_branch_no_commits, listOf(head, base))
    else -> null
}

/** 草稿大小：字节 → `B` / `KB` / `MB`。 */
internal fun formatDraftSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/** 标签里放不下的长分支名：超过 [max] 个字符就截断加省略号（标签只有一行）。 */
internal fun shortBranchName(name: String, max: Int = 18): String =
    if (name.length <= max) name else name.take(max - 1) + "…"
