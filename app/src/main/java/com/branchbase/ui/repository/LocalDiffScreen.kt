package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.theme.Primer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * **本地 diff 页**（全屏）：把「工作区改了什么 / 这次提交改了什么」摊开看。
 *
 * 真源：[`git-mode-design.md`](../../../../../../docs/specs/git-mode-design.md) §3.2（改动清单点开看 diff）、
 * §11.6（1.0.99 拍板：**新开全屏页**，而不是给文件查看器加「本地工作树」来源）。
 *
 * ## 为什么是「新页」而不是复用文件查看器
 *
 * 1.0.96 一度把改动清单接成「点一行 → 打开那个文件」，写完才发现目的地错了：查看器读的是
 * `GET /repos/{o}/{r}/contents/{path}`（**远端**），而清单列的是本地改动 —— 点开看到的是
 * 没改过的那一份。给查看器加「本地工作树」来源当然也能修，但那意味着在一个已经背着
 * 编辑态 / 草稿 / 冲突检测 / 三种提交模式的页面上，再回答一遍「本地来源下这些还成不成立」
 * （缓存键、草稿基准 sha、提交后失效都会跟着变）；而用户点开脏文件想问的是
 * **「我改了什么」**，diff 一句话回答，原文得自己记得远端长什么样才比得出来。
 * 所以这里走一条独立的、**只读**的路：两个数据源（工作区 / 某个提交）输出同一套结构，
 * 共用这一页与同一份渲染。
 *
 * ## 两个入口
 *
 * | 入口 | 数据 | 标题 |
 * |---|---|---|
 * | 工作区档的改动清单（点一行） | `diff_worktree` | 工作区改动（+ 文件路径） |
 * | 提交图档的一条提交（点一行） | `diff_commit` | 提交 <短 sha> |
 *
 * ## 退路：本地打不开这一次提交，就换远端详情（1.1.7）
 *
 * 本地仓库是**浅克隆**时（`clone` 用 `depth(1)` 只拿一条历史），`diff_commit` 要算「这次提交 vs 它的父」
 * —— 而那个父对象**根本不在本地**，引擎只能报错。于是提交图里点任何一条历史提交，看到的都是一句
 * 「读取失败」（真机日志里那五条「本地 diff ▸ 读取失败（2197d5d…）」就是这个根）。
 *
 * 所以：**读不出来 + 知道是哪个仓库的哪次提交** → 这一屏整体换成 `CommitDetailScreen`
 * （GitHub 的提交详情，自带 `PageCache` 直出与重试）。不知道仓库身份（owner/repo 为空）时不换，
 * 照旧如实报错 —— 猜一个仓库去取详情比报错更坏。
 * 本地**读得出来**时一律用本地那一份（含工作区档）：那才是「我设备上的这个副本」。
 *
 * ## 态
 *
 * 加载 / 失败可重试 / 没有改动 / 截断 / 单文件没有可显示的差异（二进制），
 * **每一种都有话说** —— 空白页面在这里是最坏的结果（用户分不清「没有改动」与「没读出来」）。
 */
@Composable
fun LocalDiffScreen(
    repoDir: String,
    onBack: () -> Unit,
    path: String? = null,
    commitSha: String? = null,
    // 本地读不出来时的**退路**（1.1.7）：浅克隆里那次提交的父对象根本不在本地，
    // 本地 diff 注定读不出来 —— 这三样齐了就把同一屏换成 GitHub 的提交详情（见文件头「退路」）
    sessionJson: String = "",
    owner: String = "",
    repo: String = "",
    modifier: Modifier = Modifier,
) {
    var view by remember(commitSha, repoDir) { mutableStateOf<LocalDiffView?>(null) }
    var loading by remember(commitSha, repoDir) { mutableStateOf(true) }
    var failed by remember(commitSha, repoDir) { mutableStateOf(false) }
    // 本地读不出来且知道这是哪个仓库的哪次提交 → 换远端详情（这一屏就不再是「本地 diff 页」）
    var remoteFallback by remember(commitSha, repoDir) { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(repoDir, path, commitSha, reloadKey) {
        loading = true
        failed = false
        val json = withContext(Dispatchers.IO) {
            if (commitSha.isNullOrBlank()) RustBridge.gitDiffWorktree(repoDir)
            else RustBridge.gitDiffCommit(repoDir, commitSha)
        }
        val parsed = parseLocalDiff(json)
        view = parsed
        loading = false
        // 本地读不出来、又是具名提交、也知道仓库身份 → 交给远端详情，别让用户停在「读取失败」上。
        // 不知道仓库身份时**不许猜**：宁可按原来的方式如实报错（见文件头「退路」）
        val fallback = parsed == null && !commitSha.isNullOrBlank() &&
            sessionJson.isNotBlank() && owner.isNotBlank() && repo.isNotBlank()
        remoteFallback = fallback
        failed = parsed == null && !fallback
        // 读失败**必须留一条**：页面上只有一句「读取失败」，事后分不清是引擎不可用、
        // 目录被删还是 sha 传错了（锚点与面板那一族一致）
        if (parsed == null) {
            Logger.warn(
                LogCategory.NETWORK, GIT_WORKBENCH_LOG_TAG,
                "本地 diff ▸ 读取失败（${commitSha ?: "工作区"}）" +
                    if (fallback) "，改从 GitHub 取提交详情" else "",
            )
        } else {
            Logger.net(
                "本地 diff ▸ ${commitSha?.take(7) ?: "工作区"}：${parsed.files.size} 个文件" +
                    if (parsed.truncated) "（已截断）" else "",
                GIT_WORKBENCH_LOG_TAG,
            )
        }
    }

    // 本地这一份注定读不出来（浅克隆里那次提交的父对象不在本地）→ **同一屏换成远端详情**。
    // 远端那一页自带缓存与重试（`CommitDetailScreen`），这也是手机上「点一条提交能看到改了什么」
    // 的唯一出路 —— 停留在这一页只会看到一句「读取失败」。
    if (remoteFallback) {
        CommitDetailScreen(
            sessionJson = sessionJson,
            owner = owner,
            repo = repo,
            sha = commitSha.orEmpty(),
            onBack = onBack,
        )
        return
    }

    val rows = remember(view, path) { view?.let { localDiffRows(it, onlyPath = path) }.orEmpty() }

    DetailScaffold(title = diffTitle(commitSha, path), onBack = onBack) { pv ->
        when {
            loading -> Box(Modifier.fillMaxSize().padding(pv)) { DetailLoading() }
            failed -> Box(Modifier.fillMaxSize().padding(pv)) { DetailErrorRetry(onRetry = { reloadKey++ }) }
            view == null || view!!.isEmpty || rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(pv)) {
                DetailEmptyText(
                    stringResource(
                        if (path.isNullOrBlank()) R.string.state_local_diff_empty
                        else R.string.state_local_diff_file_empty,
                    ),
                )
            }
            else -> DiffBody(rows = rows, truncated = view!!.truncated, modifier = modifier, contentPadding = pv)
        }
    }
}

/** 标题：工作区改动（带文件名）/ 提交 <短 sha>。 */
@Composable
private fun diffTitle(commitSha: String?, path: String?): String = when {
    !commitSha.isNullOrBlank() -> stringResource(R.string.label_local_diff_commit, commitSha.take(7))
    !path.isNullOrBlank() -> stringResource(R.string.label_local_diff_file, path)
    else -> stringResource(R.string.label_worktree_changes)
}

@Composable
private fun DiffBody(
    rows: List<LocalDiffRow>,
    truncated: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Column(modifier.fillMaxSize()) {
        if (truncated) {
            // 引擎按 200 KB 截断：**不许悄悄少画几行**（那会让人以为「改动就这么点」）。
            // 截断条在时它压在顶栏下面、列表从它下沿开始；不在时列表铺满、从顶栏小卡底下穿过去。
            Spacer(Modifier.height(contentPadding.calculateTopPadding()))
            Text(
                stringResource(R.string.note_local_diff_truncated),
                fontSize = 11.5.sp,
                color = Primer.WarningText,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Primer.WarningSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        BranchbaseLazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = if (truncated) PaddingValues(0.dp) else contentPadding,
        ) {
            items(
                items = rows,
                // key 的唯一性由纯函数钉住（见 [localDiffRowKey] 与 LocalDiffModelsTest）
                key = { row -> localDiffRowKey(row) },
            ) { row ->
                when (row) {
                    is LocalDiffRow.Header -> FileHeader(row.file)
                    is LocalDiffRow.NoPatch -> NoPatchNote()
                    is LocalDiffRow.Line -> DiffLineRow(row.line)
                }
            }
        }
    }
}

/** 一个文件的抬头：路径 + 状态字母 + `+n −m`。 */
@Composable
private fun FileHeader(file: LocalDiffFile) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Primer.Gray100)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            file.status,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Primer.Orange500,
            modifier = Modifier.width(14.dp),
        )
        Text(
            file.path,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            color = Primer.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text("+${file.additions}", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.Green500)
        Spacer(Modifier.width(6.dp))
        Text("−${file.deletions}", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.Red500)
    }
}

/** 二进制 / 只有模式变化的文件：如实说明，而不是画一行假的行号。 */
@Composable
private fun NoPatchNote() {
    Text(
        stringResource(R.string.note_local_diff_no_patch),
        fontSize = 11.5.sp,
        color = Primer.TextTertiary,
        lineHeight = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

