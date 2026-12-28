package com.branchbase.ui.repository

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.ui.decision.FeedbackLine
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.FloatingCardButton
import com.branchbase.uikit.icons.BranchbaseIcons
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 代码页「在当前目录新建」——**落在本地工作树里**，不是直接写远端。
 *
 * ## 为什么是本地
 *
 * 远端（contents API）只能建文件：git 不纳管「一个文件都没有」的目录，所以「新建文件夹」在远端
 * 无从谈起。本地工作树则两样都能建，之后走既有的「提交 → 推送」链路（提交落在**当前分支**）。
 *
 * 由此带来一条必须如实说清的规则：**空文件夹不会上传**。提交前由
 * [CommitPrepScreens 的 StageCommitScreen][com.branchbase.ui.decision.StageCommitScreen]
 * 扫一遍 [emptyFoldersIn] 并提示 —— 往文件夹里放了内容再提交，那条路径才会跟着上去。
 *
 * ## 入口与门控
 *
 * 入口是文件列表页右下角的悬浮球（682 起；此前在右上角，679 之前是仓库页顶栏的 `actions` 槽）。
 *
 * ## 任何提交模式都在
 *
 * 有本地克隆时两样都能建（文件 / 文件夹，落在工作树里，之后走既有的「提交 → 推送」）。
 * 没有本地克隆（网页单次提交 / 缓存提交）时**只建文件**：名字规整后交给文件页开成新文件，
 * 走既有的网页提交流程 —— 与路径条零命中时的「创建」同一条路。git 不纳管空目录，远端建不了文件夹。
 * 判定只看 `.git` 在不在（一次 stat），不读 `repo_status`：侧栏与合并页各自已经在读它，这里再读一遍就是白多一次引擎调用。
 */

// ── 模型与纯逻辑（单测直接测这一层） ──

/** 在本地工作树里新建的条目类型。 */
internal enum class LocalEntryKind { FILE, FOLDER }

/** 新建失败的原因（文案在渲染层按枚举取资源）。 */
internal enum class CreateEntryFailure {
    /** 名字为空 / `.` / `..` / 含路径分隔符，或目录跑出了仓库根。 */
    INVALID_NAME,

    /** 目标已经存在（文件或文件夹都算）。 */
    ALREADY_EXISTS,

    /** 本地工作树里没有「当前目录」（本地副本落后于远端，或停在别的分支）。 */
    PARENT_MISSING,

    /** 还没有本地克隆。 */
    NO_LOCAL_REPO,

    /** 文件系统拒绝（权限 / 空间）。 */
    IO_FAILED,
}

internal sealed interface CreateEntryResult {
    /** [path] 是仓库内相对路径（`/` 分隔）。 */
    data class Created(val path: String) : CreateEntryResult

    data class Failed(val failure: CreateEntryFailure) : CreateEntryResult
}

/**
 * 名字规整：去掉首尾空白后，拒掉空串、`.`、`..` 以及含 `/` `\` 或 NUL 的名字。
 *
 * 返回 `null` = 不可用。名字只占一层：带分隔符的输入是「路径」而不是「名字」，
 * 在当前目录下新建时不该悄悄建出一串层级。
 */
internal fun normalizeEntryName(raw: String): String? {
    val name = raw.trim()
    if (name.isEmpty() || name == "." || name == "..") return null
    if (name.any { it == '/' || it == '\\' || it == '\u0000' }) return null
    return name
}

/**
 * 在本地工作树的 [dir]（仓库内相对路径，空 = 仓库根）下新建一个文件或文件夹。
 *
 * **阻塞 IO**：调用方在 IO 上跑（[createLocalEntry]）。不做任何 git 动作 —— 建完的东西
 * 由既有的提交链路收走。返回的失败原因都是「如实说清」的，不吞异常。
 */
internal fun createLocalEntryIn(
    repoDir: String,
    dir: String,
    name: String,
    kind: LocalEntryKind,
): CreateEntryResult {
    val root = File(repoDir)
    if (!File(root, ".git").exists()) return CreateEntryResult.Failed(CreateEntryFailure.NO_LOCAL_REPO)
    val valid = normalizeEntryName(name) ?: return CreateEntryResult.Failed(CreateEntryFailure.INVALID_NAME)
    val parent = if (dir.isBlank()) root else File(root, dir)
    val rootPath = runCatching { root.canonicalPath }.getOrNull()
    val parentPath = runCatching { parent.canonicalPath }.getOrNull()
        ?: return CreateEntryResult.Failed(CreateEntryFailure.PARENT_MISSING)
    // 目录不许跑出仓库根（`..` 段 / 指向外面的软链接）：跑到外面去建，提交链路看不见，用户也找不到
    if (rootPath != null && parentPath != rootPath && !parentPath.startsWith(rootPath + File.separator)) {
        return CreateEntryResult.Failed(CreateEntryFailure.INVALID_NAME)
    }
    if (!parent.isDirectory) return CreateEntryResult.Failed(CreateEntryFailure.PARENT_MISSING)
    val target = File(parent, valid)
    if (target.exists()) return CreateEntryResult.Failed(CreateEntryFailure.ALREADY_EXISTS)
    val ok = runCatching {
        when (kind) {
            LocalEntryKind.FILE -> target.createNewFile()
            LocalEntryKind.FOLDER -> target.mkdir()
        }
    }.getOrDefault(false)
    if (!ok) return CreateEntryResult.Failed(CreateEntryFailure.IO_FAILED)
    return CreateEntryResult.Created(joinPath(dir.trim('/'), valid))
}

/** [createLocalEntryIn] 的挂起版（切到 IO）。 */
internal suspend fun createLocalEntry(
    repoDir: String,
    dir: String,
    name: String,
    kind: LocalEntryKind,
): CreateEntryResult = withContext(Dispatchers.IO) { createLocalEntryIn(repoDir, dir, name, kind) }

/**
 * 工作树里**一个文件都没有**的文件夹（仓库内相对路径，已排序）。
 *
 * git 不纳管这样的目录，提交与推送都不会带上它们 —— 提交页据此提示「往里放内容再提交」。
 *
 * 只报**最外层**那一批：`a/b` 都是空的时候报 `a` 就够了 —— 在它里面任何一处放一个文件，
 * 整条路径都会跟着上传，报两层只会让人以为要改两处。
 *
 * - `.git` 不参与判定（它不是工作树）。
 * - 读不了的目录（`listFiles()` 返回 null）按「有内容」处理：不把「读不到」猜成「空」。
 * - 软链接指回上级会绕圈：认过一遍的目录按「有内容」处理，不再进去。
 *
 * **阻塞 IO**：整树遍历，调用方在 IO 上跑。
 */
internal fun emptyFoldersIn(repoDir: String): List<String> {
    val root = File(repoDir)
    if (!File(root, ".git").exists()) return emptyList()
    val all = mutableListOf<String>()
    val seen = HashSet<String>()
    seen.add(runCatching { root.canonicalPath }.getOrNull() ?: root.absolutePath)

    fun hasFile(dir: File): Boolean {
        val children = dir.listFiles() ?: return true
        var any = false
        for (child in children) {
            if (child.name == ".git") continue
            if (!child.isDirectory) {
                any = true
                continue
            }
            val canonical = runCatching { child.canonicalPath }.getOrNull()
            if (canonical == null || !seen.add(canonical)) {
                any = true
                continue
            }
            if (hasFile(child)) any = true else all += child.relativeTo(root).path
        }
        return any
    }

    hasFile(root)
    // 只留最外层：祖先已经是空文件夹的，那条路径已经报过了
    val every = all.toSet()
    return all
        .filter { rel -> rel.split('/').dropLast(1).none { it in every } }
        .sorted()
}

/** 提示里最多列几个名字（更多的用省略号收掉，条数照实说）。 */
internal const val EMPTY_FOLDER_NAMES_SHOWN = 5

/** 空文件夹提示里的名字清单（提交页与「没有可提交内容」时的反馈共用一份）。 */
internal fun emptyFolderNames(folders: List<String>): String =
    folders.take(EMPTY_FOLDER_NAMES_SHOWN).joinToString(", ") +
        if (folders.size > EMPTY_FOLDER_NAMES_SHOWN) "…" else ""

/** 空文件夹提示文案（反馈条 / Toast 里没有 Compose 作用域时用；提交页走 `pluralStringResource`）。 */
internal fun emptyFoldersNote(context: Context, folders: List<String>): String =
    context.resources.getQuantityString(
        R.plurals.note_empty_folders_not_committed,
        folders.size,
        folders.size,
        emptyFolderNames(folders),
    )

// ── 界面 ──

/** 悬浮球直径（用户要「大圆」）。 */
internal val CodeCreateFabSize = 64.dp

/** 悬浮球离右边缘的距离：与列表卡的 16dp 外距对齐。 */
internal val CodeCreateFabEndInset = 16.dp

/**
 * 悬浮球离内容区底边的距离（内容区已经让开了手势条）。
 *
 * 不贴底：单手握持时拇指的自然落点在屏幕下半截，贴底的控件要够到得换手
 * （用户裁决「离屏幕底部有一段距离」，理由是适配单手模式）。
 */
internal val CodeCreateFabBottomInset = 72.dp

/**
 * 文件列表页右下角的「新建」悬浮球。
 *
 * 64dp 圆形按钮（无阴影 / 28dp 图标），**不占布局位置**：列表照常铺满，滚动时从球底下穿过。
 *
 * @param path 文件列表页当前目录（仓库内相对路径，空 = 仓库根）。
 * @param onCreated 本地工作树里建好了一个条目（带仓库内相对路径）：宿主据此刷新并给结果反馈。
 * @param onCreateFile 没有本地工作树：把「当前目录下的这个名字」交给文件页开成新文件。
 */
@Composable
internal fun CodeCreateFab(
    owner: String,
    repo: String,
    path: String,
    refreshTick: Int,
    onCreated: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repoDir = remember(owner, repo) { localRepoDir(context, owner, repo) }
    // null = 还没读到；首帧不能当「没有克隆」
    val cloned by produceState<Boolean?>(null, repoDir, refreshTick) {
        value = withContext(Dispatchers.IO) { File(repoDir, ".git").exists() }
    }
    var show by remember { mutableStateOf(false) }
    FloatingCardButton(
        onClick = { show = true },
        modifier = modifier.size(CodeCreateFabSize),
        shape = CircleShape,
        // 对齐 GitHub 网页端（2026-12-21 用户裁决）：悬浮球去掉阴影、球本身保留
        level = null,
        containerColor = Primer.FabSurface,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(
            BranchbaseIcons.Filled.Add,
            contentDescription = stringResource(R.string.action_create),
            tint = Primer.IconPrimary,
            modifier = Modifier.size(28.dp),
        )
    }
    if (show) {
        CreateEntryDialog(
            repoDir = repoDir,
            path = path,
            allowFolder = cloned == true,
            onDismiss = { show = false },
            onCreated = { created ->
                show = false
                if (cloned == true) onCreated(created) else onCreateFile(created)
            },
        )
    }
}

/**
 * 新建弹窗：**一个名字 + 底部两枚动作**（文件 / 文件夹）—— 选哪种就点哪枚。
 *
 * 为什么不再放一排分段：名字与「建什么」是同一件事的两半，分段控件先让人选类型、再让人填名字，
 * 填完还要去找「创建」；把类型放到按钮上，填完名字顺手点的那一枚就是结果。
 * 键盘的「完成」只收键盘（两枚动作没有默认的那一枚，不替用户猜）。
 * 失败原因走反馈行，不静默。
 */
@Composable
private fun CreateEntryDialog(
    repoDir: String,
    path: String,
    /** 有没有本地工作树：没有就只给「文件」（远端建不了空文件夹），名字交给文件页走网页提交。 */
    allowFolder: Boolean,
    onDismiss: () -> Unit,
    onCreated: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var name by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit(kind: LocalEntryKind) {
        if (busy) return
        if (!allowFolder) {
            // 没有本地工作树：不在盘上建，名字规整后交给文件页开成新文件（走既有的网页提交流程）
            val valid = normalizeEntryName(name)
            if (valid == null) {
                feedback = createFailureText(context, CreateEntryFailure.INVALID_NAME, name)
                return
            }
            onCreated(joinPath(path.trim('/'), valid))
            return
        }
        busy = true
        feedback = null
        scope.launch {
            when (val result = createLocalEntry(repoDir, path, name, kind)) {
                is CreateEntryResult.Created -> onCreated(result.path)
                is CreateEntryResult.Failed -> {
                    busy = false
                    feedback = createFailureText(context, result.failure, name)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                stringResource(R.string.title_new_entry),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = themedTextStyle(fontSize = 14.sp, color = Primer.TextPrimary),
                    cursorBrush = SolidColor(Primer.Blue500),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                    decorationBox = { inner ->
                        Column(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 36.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) { inner() }
                            // 一条底线就是输入框：聚焦时变蓝（与光标同色），失焦回到装饰描边
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(if (focused) Primer.Blue500 else Primer.Border),
                            )
                        }
                    },
                )
                feedback?.let { FeedbackLine(it, error = true) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            // 两枚动作并排钉在右侧：文件 / 文件夹（建哪种点哪种）
            Row {
                TextButton(onClick = { submit(LocalEntryKind.FILE) }, enabled = !busy) {
                    Text(stringResource(R.string.label_entry_kind_file), color = Primer.Blue500)
                }
                if (allowFolder) {
                    TextButton(onClick = { submit(LocalEntryKind.FOLDER) }, enabled = !busy) {
                        Text(stringResource(R.string.label_entry_kind_folder), color = Primer.Blue500)
                    }
                }
            }
        },
    )
}

/** 失败原因 → 文案（弹窗里没有 Compose 作用域可拿资源，用 Context 取）。 */
private fun createFailureText(context: Context, failure: CreateEntryFailure, name: String): String = when (failure) {
    CreateEntryFailure.INVALID_NAME -> context.getString(R.string.error_invalid_entry_name)
    CreateEntryFailure.ALREADY_EXISTS -> context.getString(R.string.error_entry_already_exists, name.trim())
    CreateEntryFailure.PARENT_MISSING -> context.getString(R.string.error_local_dir_missing)
    CreateEntryFailure.NO_LOCAL_REPO -> context.getString(R.string.error_local_repo_missing_clone)
    CreateEntryFailure.IO_FAILED -> context.getString(R.string.error_write_worktree_failed)
}
