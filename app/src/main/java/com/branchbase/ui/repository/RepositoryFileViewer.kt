package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.branchbase.editor.EditorEncoding
import com.branchbase.editor.EditorEncodingDetector
import com.branchbase.editor.EditorEol
import com.branchbase.editor.EditorHighlightColors
import com.branchbase.editor.EditorHighlightFailure
import com.branchbase.editor.CommentToggle
import com.branchbase.editor.EditorLanguage
import com.branchbase.editor.EditorSearchOptions
import com.branchbase.editor.EditorScrollAnchor
import com.branchbase.editor.EditorStats
import com.branchbase.editor.LineOp
import com.branchbase.editor.rememberEditorController
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.ui.settings.HighlightCrashWatch
import com.branchbase.ui.settings.HighlightPrefs
import com.branchbase.ui.decision.AuthorIdentityScreen
import com.branchbase.ui.decision.DraftInfo
import com.branchbase.ui.decision.DraftRecoverScreen
import com.branchbase.ui.decision.OfflineConflictScreen
import com.branchbase.ui.decision.SensitiveWarningScreen
import com.branchbase.ui.decision.StageCommitScreen
import com.branchbase.ui.decision.StageFile
import com.branchbase.ui.decision.parseSensitiveHits
import com.branchbase.ui.theme.androidTypeface
import com.branchbase.ui.theme.themedTextStyle
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.GuardedPredictiveBackHandler
import com.branchbase.ui.navigation.LocalFloatingBarReservedHeight
import com.branchbase.ui.navigation.LocalPredictiveBackPreview
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.navigation.barAwareBottomPadding
import com.branchbase.ui.profile.CommitMode
import com.branchbase.ui.profile.CommitModePickerDialog
import com.branchbase.ui.profile.CommitModeStore
import com.branchbase.ui.profile.commitMode
import com.branchbase.ui.profile.saveCommitMode
import com.branchbase.uikit.resolve
import com.branchbase.theme.CodeSyntax
import com.branchbase.theme.LanguageColors
import com.branchbase.uikit.theme.LocalIsDarkTheme
import com.branchbase.theme.Primer
import android.util.Base64
import android.widget.Toast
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
    defaultBranch: String = "main",
    branches: List<String> = emptyList(),
    /** Markdown 预览里点了另一个仓库：跳到那个仓库页（导航出口，不改远端）。 */
    onOpenRepo: (String, String) -> Unit,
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
     * Markdown 预览里点了仓库里的另一个文件：宿主把本页换成那个文件。
     * 后两个参数是**离开时**的落点（看哪一段、最上面是第几行），宿主存进后退栈，返回时经 [visit] 传回。
     */
    onOpenFile: (String, FileViewMode, Int) -> Unit = { _, _, _ -> },
    /** 这次打开的落点（返回上一个文件时由宿主给出）；`null` = 按文件类型给默认段、从头看。 */
    visit: FileVisit? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    // 编辑器正文跟着 App 的字体档位走（809）：文楷 / 导入字体按文件加载，系统档不设（编辑器用系统默认）
    val fontPick by FontRuntime.pick.collectAsState()
    val bodyTypeface = remember(fontPick, context) { fontPick.androidTypeface(context) }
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

    /**
     * 「更多」列表里选中的那一段（815 起两组）：预览 —— Markdown 预览 / 纯文本预览；编辑 —— Markdown 编辑 / 代码行编辑。
     *
     * 740 起页面**打开即编辑**（用户裁决）：没有单独的只读查看态，也没有「编辑」按钮；
     * 这一段只管「怎么看、怎么改」—— 预览两段只读，编辑两段能打字。编辑器始终在组合里，切段不丢光标与撤销历史。
     * 打开时落在哪一段由 [defaultViewMode] 定：新文件落代码行编辑；`.md` 落 Markdown 编辑（Markdown 高亮关着时落 Markdown 预览）。
     */
    val viewModes = remember(path) { fileViewModes(path) }
    var viewMode by remember(path) {
        mutableStateOf(
            visit?.viewMode?.takeIf { it in viewModes }
                ?: defaultViewMode(viewModes, newFile, HighlightPrefs.languageFor(context, path) != null),
        )
    }
    // 预览里哪一种是 WebView 画的（编辑器被盖住、不参与显示）：Markdown 预览与 HTML 预览
    val webPreview = viewMode == FileViewMode.MARKDOWN_PREVIEW || viewMode == FileViewMode.HTML_PREVIEW
    // 新文件：缓存提交模式下这里可能已经有草稿（点「创建」时直接打开它）；没有就是空文件。
    // 已有文件：正文到位后由下面那个 effect 把草稿跟上去（打开即编辑，没有「点一下编辑」那一步了）。
    var draft by remember {
        mutableStateOf(
            if (newFile) runCatching { draftFileOf(context, owner, repo, path).takeIf { it.exists() }?.readText() }.getOrNull()
                ?.let { EditorEol.normalize(it) }.orEmpty()
            else "",
        )
    }
    // 草稿是从哪一版正文来的：正文到位 / 刷新时，只要用户还没动过草稿（草稿仍等于这一版），就让它跟上去。
    var draftBase by remember { mutableStateOf("") }
    // 正文到位后草稿已经跟上（下面那个 effect 跑过一次）：编辑器这时才组合，不拿空文本建编辑器。
    // 新文件没有「正文到位」这回事，一开始就是 true。
    var draftReady by remember { mutableStateOf(newFile) }

    // Markdown 预览的渲染结果（GitHub /markdown）：按内容记一份，切走再切回来不必重新请求
    var previewHtml by remember { mutableStateOf<String?>(null) }
    var previewFor by remember { mutableStateOf<String?>(null) }
    val previewSource = draft
    val login = remember { AccountStore.currentLogin(context) }
    // ── 三段视图的位置对齐（606）────────────────────────────────────────────
    //
    // 三段各有各的滚动容器：预览是外层 Column 的滚动，代码与纯文本是编辑器自己的滚动。
    // 位置都由页面持有（切走不丢），切换时再按「最上面是第几行」对齐一次：
    // 代码 ↔ 纯文本按行号精确对齐；预览没有行坐标，按滚动比例经 FileViewAnchor 折算。
    val previewScroll = rememberScrollState()
    val editAnchor = remember { EditorScrollAnchor() }
    // 编辑器的句柄：顶栏的撤销 / 重做经它驱动编辑栈（729）
    val editorController = rememberEditorController()
    // 自动换行（732）：用户没拨过就跟着排版走（代码行编辑不换行，其余换行），拨过就按用户的，跨视图段保留
    var wrapOverride by remember(path) { mutableStateOf<Boolean?>(null) }
    val wordWrap = wrapOverride ?: (viewMode != FileViewMode.CODE_EDIT)
    // 只读模式（830）：「更多」列表里的开关；开着时编辑器不可输入（预览两段本来就只读，不受影响）。换文件复位。
    var readOnlyLock by remember(path) { mutableStateOf(false) }
    // 这一段现在能不能改：编辑两段、且没上只读锁
    val editable = viewMode.group == FileViewGroup.EDIT && !readOnlyLock
    // WebView 的持有者跟着页面活：切到别的视图时它只是被摘下来，切回来不必重新加载
    val previewHolder = remember { ReadmeViewHolder() }
    DisposableEffect(Unit) { onDispose { previewHolder.release() } }
    // HTML 预览的 WebView 持有者（816）：跟着页面活，切到别的视图时只是被摘下来；页面离开时销毁
    val htmlHolder = remember { HtmlPreviewHolder() }
    DisposableEffect(Unit) { onDispose { htmlHolder.release() } }
    // 页面里的相对地址（图片、样式）按这个文件所在目录的 raw 路径解析
    val htmlBaseUrl = remember(host, owner, repo, ref, path) { htmlPreviewBaseUrl(host, owner, repo, ref, path) }
    var anchorLine by remember(path) { mutableIntStateOf(visit?.line ?: 0) }
    // 每次对齐 +1：进入的那一段据此把自己摆到 anchorLine；0 = 没有要对齐的
    var syncTick by remember(path) { mutableIntStateOf(if (visit != null) 1 else 0) }

    /** 当前这一段最上面是第几行（切换 / 跳走时读一次）。 */
    fun currentAnchorLine(): Int = when (viewMode) {
        FileViewMode.MARKDOWN_EDIT, FileViewMode.CODE_EDIT, FileViewMode.PLAIN_PREVIEW -> editAnchor.firstVisibleLine
        FileViewMode.MARKDOWN_PREVIEW ->
            if (previewScroll.maxValue > 0) {
                FileViewAnchor.of(previewSource).lineAtFraction(previewScroll.value.toFloat() / previewScroll.maxValue)
            } else {
                0
            }
        // HTML 预览没有行坐标：按 WebView 自己滚到整篇的哪儿折算（与 Markdown 预览同一套估法）
        FileViewMode.HTML_PREVIEW -> FileViewAnchor.of(previewSource).lineAtFraction(htmlHolder.scrollFraction())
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
    // 「更多」列表（741）：三段视图；工具顶栏上那枚入口点开。751 起下面挂着动作行（统计…）
    var showModeSheet by remember { mutableStateOf(false) }
    // 统计弹窗（751）
    var showStats by remember { mutableStateOf(false) }
    // 转到指定行弹窗（752）
    var showGoToLine by remember { mutableStateOf(false) }
    // 换行符（757）：读入时认一种、正文统一成 \n，保存时按这一种写回
    var eol by remember(path) { mutableStateOf(EditorEol.LF) }
    /** 用户手动选过换行符（选过就以用户的为准，读入 / 重读 / 冲突检测都不再改）。 */
    var eolTouched by remember(path) { mutableStateOf(false) }
    var showEolPicker by remember { mutableStateOf(false) }

    /** 读进来的原始正文 → 编辑器里的正文：认换行符（用户没选过才认）并统一成 `\n`。 */
    fun adopt(raw: String): String {
        if (!eolTouched) eol = EditorEol.detect(raw)
        return EditorEol.normalize(raw)
    }

    // 编码（758）：读入时按字节猜一种；用户手动选过（759）就以用户的为准
    var encoding by remember(path) { mutableStateOf("UTF-8") }
    var encodingTouched by remember(path) { mutableStateOf(false) }
    var showEncodingPicker by remember { mutableStateOf(false) }
    // 语法选择（783）：自动 / 指定一个语种 / 纯文本；只对当前文件生效，换文件回到自动
    var syntaxChoice by remember(path) { mutableStateOf<SyntaxChoice>(SyntaxChoice.Auto) }
    var showSyntaxPicker by remember { mutableStateOf(false) }
    /** 源文件开头带不带 BOM（760）：存回去时还带。 */
    var hadBom by remember(path) { mutableStateOf(false) }
    /** 有字符在所选编码里存不下：先问一句，用户点了「仍然保存」才继续（760）。 */
    var lossySave by remember { mutableStateOf<LossySave?>(null) }
    /** 选好编码、还没确认丢掉改动的那个："" = 没有，[ENCODING_AUTO] = 自动识别，别的就是编码名。 */
    var pendingEncoding by remember(path) { mutableStateOf("") }

    /** 读进来的字节 → 编辑器里的正文：按编码解码（用户没选过就先猜），再认换行符。 */
    fun adoptBytes(bytes: ByteArray): String {
        hadBom = EditorEncoding.bomCharset(bytes) != null
        if (!encodingTouched) encoding = EditorEncoding.guess(bytes, EditorEncodingDetector.detect(bytes))
        val charset = EditorEncoding.charsetOrNull(encoding) ?: Charsets.UTF_8
        return adopt(EditorEncoding.decode(bytes, charset))
    }

    // 编辑器设置（761 起）：别处改了设置（修订号变了）就重读一遍
    val editorSettings = remember(EditorSettingsStore.revision) { EditorSettingsStore.load(context) }
    // 符号栏的标签页与键位（837）：在「编辑快捷功能栏」页里改了，这里按修订号重读
    val symbolBarLayout = remember(EditorSymbolBarStore.revision) { EditorSymbolBarStore.load(context) }
    var symbolBarTab by remember { mutableIntStateOf(0) }

    // 搜索条（754）：换文件（path 变了）就清掉
    var searchOpen by remember(path) { mutableStateOf(false) }
    var searchQuery by remember(path) { mutableStateOf("") }
    var searchOptions by remember(path) { mutableStateOf(EditorSearchOptions()) }
    // 替换行（755）：选项菜单里「替换」开着才出现
    var replaceOpen by remember(path) { mutableStateOf(false) }
    var replaceText by remember(path) { mutableStateOf("") }
    val closeSearch: () -> Unit = {
        searchOpen = false
        editorController.clearSearch()
        keyboard?.hide()
    }
    // 重新加载（756）
    var reloading by remember { mutableStateOf(false) }
    var showReloadConfirm by remember { mutableStateOf(false) }
    /** 重新加载后要回到的最上面那一行（整段换文本会把编辑器滚回开头）；-1 = 没有。 */
    var reloadAnchor by remember { mutableIntStateOf(-1) }
    // 查询或开关一变就重找一遍；查询为空就是「没有查找」（编辑器那边摘掉命中底色）
    LaunchedEffect(searchOpen, searchQuery, searchOptions) {
        if (searchOpen) editorController.search(searchQuery, searchOptions)
    }
    var outlineJump by remember { mutableStateOf<OutlineHeading?>(null) }

    val openMarkdownLink: (Destination) -> Unit = { dest ->
        when (dest.type) {
            // 点仓库里的文件：没有未提交的改动就就地换成本页的另一个文件（后退栈记着落点）；
            // 有改动时跳走会丢草稿 —— 改开浏览器
            "blob" -> dest.path?.let { target ->
                if (draft != content) openInBrowser(context, "https://$host/$owner/$repo/blob/$ref/$target")
                else onOpenFile(target, viewMode, currentAnchorLine())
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
    // 本次编辑的提交模式覆盖（模式弹窗里就地切换，不必再进设置）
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

    // 整屏页（决策页、预览）盖住编辑器时把选区收起来（840）：选中的浮动工具条与手柄是框架另开的弹窗，
    // 编辑器只是被盖在下面，它们不会跟着消失，会漏到上面那一页。
    val editorCovered = page !is FilePage.None || webPreview
    LaunchedEffect(editorCovered) {
        if (editorCovered) editorController.dismissSelectionUi()
    }

    // 草稿（D3 隔离目录 files/edit/single/{owner}/{repo}/{path}）
    fun draftFile() = draftFileOf(context, owner, repo, path)

    /** 该仓库的草稿根目录（`edit/single/{owner}/{repo}`，D3 隔离）。 */
    fun draftRoot() = draftFileOf(context, owner, repo, "")

    /** 草稿的基准 sha 记录（离线冲突检测：提交前与远端当前 sha 比对）。 */
    fun draftBaseFile() = draftFile().sidecar(DRAFT_BASE_SUFFIX)

    /** 草稿旁挂的换行符（757）：只有用户手动选过换行符才会写。 */
    fun draftEolFile() = draftFile().sidecar(DRAFT_EOL_SUFFIX)

    /** 草稿旁挂的编码（759）：只有用户手动选过编码才会写。 */
    fun draftEncFile() = draftFile().sidecar(DRAFT_ENC_SUFFIX)

    fun saveDraft() = runCatching {
        draftFile().parentFile?.mkdirs()
        draftFile().writeText(draft)
        if (sha.isNotBlank()) draftBaseFile().writeText(sha)
        // 用户手动选过换行符：跟着草稿留一份，下次恢复草稿时接着用
        if (eolTouched) draftEolFile().writeText(eol.name)
        // 用户手动选过编码：跟着草稿留一份，下次恢复草稿时接着用
        if (encodingTouched) draftEncFile().writeText(encoding)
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
        draftEolFile().delete()
        draftEncFile().delete()
        pruneEmptyDirs(draftFile().parentFile, draftRoot())
    }.isSuccess

    fun loadDraft(): String? =
        runCatching { draftFile().takeIf { it.exists() }?.readText() }.getOrNull()?.let { EditorEol.normalize(it) }

    /** 草稿旁挂的换行符；没有或认不出来返回 null（调用方据此判断要不要「以用户的为准」）。 */
    fun loadDraftEol(): EditorEol? =
        runCatching { draftEolFile().takeIf { it.exists() }?.readText()?.trim() }.getOrNull()?.let { EditorEol.ofName(it) }

    /** 草稿旁挂的编码；没有、或本机不认这个名字返回 null（调用方据此判断要不要「以用户的为准」）。 */
    fun loadDraftEnc(): String? =
        runCatching { draftEncFile().takeIf { it.exists() }?.readText()?.trim() }.getOrNull()
            ?.takeIf { EditorEncoding.isSupported(it) }

    /** 某一份草稿写回时该用的编码：旁挂文件里记着的；没有（或本机不认）返回 null，调用方按 UTF-8 存。 */
    fun loadEncOf(draft: File): String? =
        runCatching { draft.sidecar(DRAFT_ENC_SUFFIX).takeIf { it.exists() }?.readText()?.trim() }.getOrNull()
            ?.takeIf { EditorEncoding.isSupported(it) }

    /** 某一份草稿写回时该用的换行符：旁挂文件里记着的；没有就是 LF。 */
    fun loadEolOf(draft: File): EditorEol =
        runCatching { draft.sidecar(DRAFT_EOL_SUFFIX).takeIf { it.exists() }?.readText()?.trim() }.getOrNull()
            ?.let { EditorEol.ofName(it) } ?: EditorEol.LF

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
        return parseFileBytes(json)?.let { adoptBytes(it) }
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

    /**
     * 重新加载（versionCode 756）：丢掉内存里的改动，从来源重读。
     *
     * 本地仓库模式读工作树；其余模式**绕过缓存**回源（`force = true`），并把新的 blob sha 带上 ——
     * 不更新的话，接着保存会拿旧 sha 去 PUT，GitHub 回 409。
     * 读不到（工作树里没了 / 太大 / 请求失败）就什么都不动，只报一句。
     */
    fun reload() {
        if (reloading) return
        reloading = true
        scope.launch {
            try {
                val fresh: String?
                if (localSource) {
                    fresh = readLocalFileBytes(repoDir, path)?.let { adoptBytes(it) }
                } else {
                    val json = PageCache.refresh(cacheManager(), fileCacheKey(), PageCache.TYPE_FILE, force = true) {
                        RustBridge.getJson(host, token, "/repos/$owner/$repo/contents/${encodePath(path)}${refQuery()}")
                    }
                    // 响应里连 content 字段都没有（被限流、被网关截断）：当作没读到，别把正文清成空
                    val looksLikeFile = json != null && runCatching { JSONObject(json).has("content") }.getOrDefault(false)
                    fresh = if (looksLikeFile) parseFileBytes(json!!)?.let { adoptBytes(it) } else null
                    if (looksLikeFile) {
                        sha = runCatching { JSONObject(json!!).optNonNullString("sha") }.getOrDefault(sha)
                    }
                }
                if (fresh == null) {
                    feedback = Feedback(context.getString(R.string.error_file_unreadable), ok = false)
                    return@launch
                }
                withContext(Dispatchers.IO) { clearDraft() }
                reloadAnchor = currentAnchorLine()
                if (fresh != content) {
                    // 让「正文到位」那个 effect 把草稿跟上去（它会换草稿并通知编辑器）
                    draftBase = draft
                    content = fresh
                } else {
                    // 远端 / 工作树里的正文没变、但草稿改过：content 不变那个 effect 不会跑，自己换
                    draft = fresh
                    draftBase = fresh
                    draftRevision++
                }
                feedback = Feedback(context.getString(R.string.editor_reload_done), ok = true)
            } finally {
                reloading = false
            }
        }
    }

    /** 确认丢掉改动（或本来就没改动）之后才真正换编码并重读。 */
    fun applyEncoding(name: String) {
        pendingEncoding = ""
        if (name == ENCODING_AUTO) {
            encodingTouched = false
        } else {
            encoding = name
            encodingTouched = true
        }
        reload()
    }

    /**
     * 手动选一种编码（versionCode 759）。
     *
     * 内存里的正文已经是按旧编码解过的，换编码只能**从来源重读**（走 [reload]：本地读工作树、
     * 远端绕过缓存回源）。有没保存的改动先问一句；点的就是当前那一种就只关弹窗，不重读。
     */
    fun pickEncoding(name: String) {
        showEncodingPicker = false
        val unchanged = if (name == ENCODING_AUTO) !encodingTouched else encodingTouched && name == encoding
        if (unchanged) return
        if (draft != content) {
            pendingEncoding = name
            showReloadConfirm = true
        } else {
            applyEncoding(name)
        }
    }

    /** 重新加载后回到原来最上面那一行（见 [reloadAnchor]）。 */
    LaunchedEffect(draftRevision) {
        if (reloadAnchor >= 0) {
            editAnchor.scrollToLine(reloadAnchor)
            reloadAnchor = -1
        }
    }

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
            val local = readLocalFileBytes(repoDir, path)
            if (local != null) {
                content = adoptBytes(local)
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
        // 本次是否确实直出了缓存：空文件的内容也是空数组，所以用「解析成功」判定
        // （缓存里的值只会是回源成功的响应体，parseFileBytes 解析不了才返回 null）
        var shown = false
        var appliedJson: String? = null

        // ① 先直出缓存（含过期数据）：同一文件反复查看立即有内容
        PageCache.cachedFirst(manager, key, PageCache.TYPE_FILE)?.let { cached ->
            parseFileBytes(cached)?.let { bytes ->
                content = adoptBytes(bytes)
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
            // 响应里没有可解的正文（大文件接口只给 download_url、字段缺失）：有缓存就留着缓存，没有就按读不到处理
            val bytes = parseFileBytes(json)
            if (bytes != null) {
                content = adoptBytes(bytes)
                sha = runCatching { JSONObject(json).optNonNullString("sha") }.getOrDefault("")
            } else if (!shown) {
                error = context.getString(R.string.error_file_unreadable)
            }
        }
        loading = false
    }

    // ── 打开即编辑：正文到位后把草稿跟上去，并看一眼有没有落盘的草稿要问（740）──────────
    //
    // 以前这两步在点「编辑」时做（draft = content，再查草稿）。现在没有那一下点击了，改成跟着正文走：
    // 缓存直出、回源刷新各会让正文变一次，每次都按同一套规矩办 ——
    // 用户还没动过草稿（草稿仍等于它来的那一版）就让它跟上，并显式告诉编辑器换文本（draftRevision +1）；
    // 草稿与正文一致时再查落盘的草稿：存在且与正文不同 → 草稿恢复决策页。
    // 正文还没到位（加载中 / 出错）时什么都不做：拿空正文去比，落盘的草稿会被误判成「与正文不同」。
    LaunchedEffect(content) {
        if (loading || error != null) return@LaunchedEffect
        if (draft == draftBase) {
            draft = content
            draftRevision++
        }
        draftBase = content
        draftReady = true
        if (draft == content) {
            val saved = loadDraft()
            if (saved != null && saved != content) {
                page = FilePage.Draft(listOf(DraftInfo(path, context.getString(R.string.label_local_draft), saved.lines().size, draftRemoteChanged())))
            }
        }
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
            // 孤儿 `.eol`（原草稿已删）靠内容认：里面只有 LF / CRLF / CR 三个名字之一
            val eolLike = byRel.filterKeys { it.endsWith(DRAFT_EOL_SUFFIX) }
                .filterValues { f ->
                    runCatching { EditorEol.ofName(f.readText().trim()) != null }.getOrDefault(false)
                }
                .keys
            // 孤儿 `.enc`（原草稿已删）靠内容认：里面只有一个本机认得的编码名
            val encLike = byRel.filterKeys { it.endsWith(DRAFT_ENC_SUFFIX) }
                .filterValues { f ->
                    runCatching { EditorEncoding.isSupported(f.readText().trim()) }.getOrDefault(false)
                }
                .keys
            val drafts = stagedDraftPaths(
                byRel.keys.toList(),
                currentPath = path,
                shaLike = shaLike,
                eolLike = eolLike,
                encLike = encLike,
            )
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

    /** 这个文件保存时出的字节：换行符按所选写回，编码按 [name]、带不带 BOM 按 [bom]（760）。 */
    fun encodeForSave(text: String, name: String, bom: Boolean): EditorEncoding.Encoded {
        val charset = EditorEncoding.charsetOrNull(name) ?: Charsets.UTF_8
        return EditorEncoding.encode(EditorEol.apply(text, eol), charset, bom)
    }

    /** 有字符在 [encodingName] 里存不下：弹确认框，用户点了「仍然保存」才 [proceed]。 */
    fun confirmLossy(count: Int, encodingName: String, proceed: () -> Unit) {
        lossySave = LossySave(count, encodingName, proceed)
    }

    /** [doBatchCommit] 出了字节、确认过存不下的字符之后的那一段。 */
    fun commitBatch(message: String, encoded: List<Pair<String, EditorEncoding.Encoded>>) {
        scope.launch {
            submitting = true
            feedback = null
            val root = draftRoot()
            val taskId = com.branchbase.ui.task.TaskStore.start(
                context,
                com.branchbase.ui.task.TaskKind.COMMIT,
                context.getString(R.string.label_commit_files_to, encoded.size, owner, repo),
            )
            // 全是纯 UTF-8 就走老路（字符串）；带 BOM 或有别的编码就走 base64（760）
            val result = if (encoded.all { it.second.plainUtf8 }) {
                val files = encoded.map { (rel, bytes) -> rel to String(bytes.bytes, Charsets.UTF_8) }
                RustBridge.commitFiles(host, token, owner, repo, ref, message, files)
            } else {
                val b64 = encoded.map { (rel, bytes) -> rel to Base64.encodeToString(bytes.bytes, Base64.NO_WRAP) }
                RustBridge.commitFilesB64(host, token, owner, repo, ref, message, b64)
            }
            if (result == RustBridge.NATIVE_MISSING) {
                val reason = context.getString(R.string.editor_encoding_need_new_core)
                com.branchbase.ui.task.TaskStore.fail(context, taskId, reason)
                feedback = Feedback(reason, ok = false)
            } else if (result != null && !result.startsWith("ERROR:")) {
                com.branchbase.ui.task.TaskStore.success(
                    context, taskId, context.getString(R.string.state_committed_files_sha, encoded.size, result.take(7)),
                )
                // 提交成功的草稿清理掉（含旁挂的 `.base` / `.remote`，见 [stagedDraftPaths]）
                encoded.forEach { (rel, _) ->
                    val f = File(root, rel)
                    runCatching {
                        f.delete()
                        f.sidecar(DRAFT_BASE_SUFFIX).delete()
                        f.sidecar(DRAFT_REMOTE_SUFFIX).delete()
                        f.sidecar(DRAFT_EOL_SUFFIX).delete()
                        f.sidecar(DRAFT_ENC_SUFFIX).delete()
                    }
                }
                // 远端内容已变：本次提交涉及的每个文件都失效缓存（当前文件也在 files 里），
                // 否则提交后返回再进来还是旧内容（TTL 10 分钟）
                val manager = cacheManager()
                encoded.forEach { (rel, _) -> manager.delete(fileCacheKey(rel)) }
                if (encoded.any { it.first == path }) {
                    content = draft
                    // 批量提交只回一个 commit sha（没有单个文件的 blob sha）：本次动到了当前文件，
                    // 就按新 ref 重读一次 blob sha。不刷新的话，提交后再点「编辑」保存会拿旧 sha
                    // 去 PUT，GitHub 直接 409（「sha 不匹配」）—— 与单文件那条路同一个坑。
                    refreshBlobSha()
                    if (isNew) {
                        isNew = false
                        onCreated(path)
                    }
                }
                feedback = Feedback(context.getString(R.string.state_committed_files_only, encoded.size), ok = true)
            } else {
                val reason = result?.removePrefix("ERROR:") ?: context.getString(R.string.error_commit_failed)
                val localized = context.engineErrorOrRaw(reason)
                com.branchbase.ui.task.TaskStore.fail(context, taskId, localized)
                feedback = Feedback(context.getString(R.string.error_commit_failed_reason, localized), ok = false)
            }
            submitting = false
        }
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
            val root = draftRoot()
            // 出字节要扫全文：放到 Default 上，别压在主线程（760）
            val encoded = withContext(Dispatchers.Default) {
                selectedPaths.mapNotNull { rel ->
                    val draftOnDisk = File(root, rel)
                    if (rel == path && (draft.isNotBlank() || isNew)) {
                        // 新文件以内存里的草稿为准（空文件也照收），不等防抖落盘
                        rel to encodeForSave(draft, encoding, hadBom)
                    } else {
                        runCatching { draftOnDisk.takeIf { it.exists() }?.readText() }.getOrNull()
                            ?.let { rel to encodeForSave(it, loadEncOf(draftOnDisk) ?: "UTF-8", bom = false) }
                    }
                }
            }
            if (encoded.isEmpty()) {
                feedback = Feedback(context.getString(R.string.error_nothing_to_commit_content), ok = false)
                return@launch
            }
            // 有字符在所选编码里存不下：先问一句，别悄悄把字改掉
            encoded.firstOrNull { it.second.unmappable > 0 }?.let { (rel, bytes) ->
                val name = if (rel == path) encoding else loadEncOf(File(root, rel)) ?: "UTF-8"
                confirmLossy(bytes.unmappable, name) { commitBatch(message, encoded) }
                return@launch
            }
            commitBatch(message, encoded)
        }
    }

    /** [doCommitSingle] 过了冲突检测、出了字节之后的那一段（存不下的字符确认后也走这里）。 */
    fun commitSingle(message: String, encoded: EditorEncoding.Encoded) {
        scope.launch {
            submitting = true
            feedback = null
            val taskId = com.branchbase.ui.task.TaskStore.start(context, com.branchbase.ui.task.TaskKind.COMMIT, context.getString(R.string.label_commit_path, path))
            val result = if (encoded.plainUtf8) {
                val text = String(encoded.bytes, Charsets.UTF_8)
                RustBridge.putContents(host, token, owner, repo, path, message, text, sha, ref)
            } else {
                RustBridge.putContentsB64(host, token, owner, repo, path, message, Base64.encodeToString(encoded.bytes, Base64.NO_WRAP), sha, ref)
            }
            if (result == RustBridge.NATIVE_MISSING) {
                val reason = context.getString(R.string.editor_encoding_need_new_core)
                com.branchbase.ui.task.TaskStore.fail(context, taskId, reason)
                feedback = Feedback(reason, ok = false)
            } else if (result != null && !result.startsWith("ERROR:")) {
                com.branchbase.ui.task.TaskStore.success(context, taskId, context.getString(R.string.state_put_contents_ok))
            } else {
                com.branchbase.ui.task.TaskStore.fail(
                    context,
                    taskId,
                    context.engineErrorOrRaw(result?.removePrefix("ERROR:") ?: context.getString(R.string.error_commit_failed)),
                )
            }
            submitting = false
            if (result == RustBridge.NATIVE_MISSING) {
                // 上面已经给过原因（旧内核存不了所选编码），别用通用的「提交失败」盖掉
            } else if (result != null && !result.startsWith("ERROR:")) {
                // 回写新 blob sha：PUT 的响应里就带着它。不回写的话，「编辑 → 保存 → 再编辑 → 保存」
                // 第二次会拿**提交前**的 sha 去 PUT，GitHub 回 409（sha 不匹配），用户看到的是
                // 「第二次编辑保存永远失败」。解析不出来时退回一次 GET，不把旧 sha 留在手里。
                val newSha = putContentSha(result)
                if (newSha != null) sha = newSha else refreshBlobSha()
                content = draft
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
            // 按这个文件的编码出字节（760）：带 BOM 或不是 UTF-8 就得走 base64 那条路
            val encoded = withContext(Dispatchers.Default) { encodeForSave(draft, encoding, hadBom) }
            if (encoded.unmappable > 0) {
                confirmLossy(encoded.unmappable, encoding) { commitSingle(message, encoded) }
                return@launch
            }
            commitSingle(message, encoded)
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
                // 提交的就是这份草稿：正文跟上去，否则「草稿 ≠ 正文」会被当成没保存的改动（防抖落盘又会写出一份草稿）
                content = draft
                // 本地提交后文件已变：失效内容缓存。本地提交的两条入口（doLocalCommit 直接提交 /
                // Identity 页补完身份后提交）最终都汇入这里，所以落点放在这个成功分支。
                cacheManager().delete(fileCacheKey())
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

    /** [doLocalCommit] 出了字节之后的那一段：写工作树 + 身份检查 + commit。 */
    fun commitLocal(message: String, encoded: EditorEncoding.Encoded) {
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
                runCatching { target.parentFile?.mkdirs(); target.writeBytes(encoded.bytes); true }.getOrDefault(false)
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

    // 提交（③本地 git：写入工作树 + 身份检查 + commit）
    fun doLocalCommit(message: String) {
        pendingMessage = message
        // 与单文件/多文件路径保持一致：提交信息必填。
        // （此前缺校验，libgit2 允许空 message，会推出一个 subject 为空的提交）
        if (message.isBlank()) { feedback = Feedback(context.getString(R.string.error_commit_message_required), ok = false); return }
        scope.launch {
            val encoded = withContext(Dispatchers.Default) { encodeForSave(draft, encoding, hadBom) }
            if (encoded.unmappable > 0) {
                confirmLossy(encoded.unmappable, encoding) { commitLocal(message, encoded) }
                return@launch
            }
            commitLocal(message, encoded)
        }
    }

    // 「保存」（D-v）：不再就地提交 —— 一律进提交页，提交信息在那一页填。
    // 敏感扫描仍然先跑（它管的是「这次改动能不能推出去」，与提交页无关）。
    fun openCommitPage() {
        val mode = modeOverride ?: commitMode(context)
        fun openStage() {
            when (mode) {
                null -> showModePicker = true
                CommitMode.SINGLE_FILE -> page = FilePage.Stage(
                    files = emptyList(),
                    mode = CommitMode.SINGLE_FILE,
                )
                // 419：多文件 / 本地仓库要先遍历草稿目录，放到 IO 上做完再切页
                CommitMode.MULTI_FILE, CommitMode.LOCAL_REPO -> scope.launch {
                    val files = collectStagedFiles()
                    page = FilePage.Stage(files = files, mode = mode)
                }
            }
        }
        // 未设置模式时先问模式，再扫描（扫描要按当前模式判敏感）
        if (mode == null) {
            showModePicker = true
        } else {
            proceedWithScan { openStage() }
        }
    }

    // 返回键先消费本页自己的两层覆盖（从内到外）：
    // 1. 决策页（敏感内容 / 暂存提交 / 身份 / 草稿恢复 / 离线冲突）—— 叠在正文之上的全屏层，
    //    它们的返回箭头都是「回编辑态」；
    // 2. 本页自己 —— 离开文件页；有改动才拦一次，没改动直接走。
    // 以前这一页没有 handler：决策页按系统返回会把**整个文件页**一起关掉，
    // 与页面内的返回箭头不是同一条路径（用户刚做的选择随页面一起消失）。
    // 离开本页：有改动才拦一次，没改动直接退（D-v）
    fun requestLeave() {
        when {
            // 新文件的「原文」是「不存在」：一个字都没写就离开 → 不留任何路径与文件，直接回代码页
            //（防抖落盘可能已经写过一版，clearDraft 连同空掉的目录一起收掉）
            isNew && draft == content -> scope.launch {
                withContext(Dispatchers.IO) { clearDraft() }
                onBack()
            }
            draft != content -> showDraftGuard = true
            else -> onBack()
        }
    }

    // 本页只消费自己的两层：决策页（覆盖在正文之上）与「离开本页」。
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
    if (showModeSheet) {
        FileViewerModeSheet(
            modes = viewModes,
            current = viewMode,
            onSelect = {
                selectView(it)
                showModeSheet = false
            },
            onDismiss = { showModeSheet = false },
            actions = listOf(
                // 统计的是屏幕上这份草稿；正文还没到位时没有对象（与「保存」同一把闸）
                FileViewerAction(
                    labelRes = R.string.editor_stats_title,
                    icon = BranchbaseIcons.Filled.Info,
                    enabled = !loading && error == null && draftReady,
                ) { showStats = true },
                FileViewerAction(
                    labelRes = R.string.editor_go_to_line,
                    icon = BranchbaseIcons.Filled.ArrowDownward,
                    enabled = !loading && error == null && draftReady,
                ) { showGoToLine = true },
                // 位置历史（831）：转到行、搜索跳走之后回退 / 前进；没有历史时置灰。
                // 图标用上 / 下尖角：返回箭头只许出现在统一顶栏里（PageHeaderUnificationTest）
                // 预览里跳的是源码位置：先切到代码段（同搜索）
                FileViewerAction(
                    labelRes = R.string.editor_position_back,
                    icon = BranchbaseIcons.Filled.KeyboardArrowUp,
                    enabled = !loading && error == null && draftReady && editorController.canGoBack,
                ) {
                    if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)
                    editorController.goBack()
                },
                FileViewerAction(
                    labelRes = R.string.editor_position_forward,
                    icon = BranchbaseIcons.Filled.KeyboardArrowDown,
                    enabled = !loading && error == null && draftReady && editorController.canGoForward,
                ) {
                    if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)
                    editorController.goForward()
                },
                FileViewerAction(
                    labelRes = R.string.action_search,
                    icon = BranchbaseIcons.Filled.Search,
                    enabled = !loading && error == null && draftReady,
                ) {
                    // 预览里搜的是源码：先切到代码段
                    if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)
                    searchOpen = true
                },
                FileViewerAction(
                    labelRes = R.string.editor_reload,
                    icon = BranchbaseIcons.Filled.Refresh,
                    // 新文件哪都还没有它，没处可重读
                    enabled = !isNew && !loading && error == null && draftReady && !reloading,
                ) {
                    // 有没保存的改动：先问一句
                    if (draft != content) showReloadConfirm = true else reload()
                },
                FileViewerAction(
                    labelRes = R.string.editor_eol,
                    icon = BranchbaseIcons.Filled.SwapHoriz,
                    enabled = !loading && error == null && draftReady,
                ) { showEolPicker = true },
                FileViewerAction(
                    labelRes = R.string.editor_encoding,
                    icon = BranchbaseIcons.Filled.Language,
                    // 换编码要从来源重读：新文件没处可重读，重读进行中不接
                    enabled = !isNew && !loading && error == null && draftReady && !reloading,
                ) { showEncodingPicker = true },
                FileViewerAction(
                    labelRes = R.string.editor_syntax,
                    icon = BranchbaseIcons.Filled.Code,
                ) { showSyntaxPicker = true },
                // 只读模式（830）：开关；开着时这一行行尾是勾
                FileViewerAction(
                    labelRes = R.string.editor_read_only,
                    icon = BranchbaseIcons.Filled.Lock,
                    enabled = !loading && error == null && draftReady,
                    checked = readOnlyLock,
                ) { readOnlyLock = !readOnlyLock },
                FileViewerAction(
                    labelRes = R.string.editor_settings,
                    icon = BranchbaseIcons.Filled.Settings,
                ) { page = FilePage.EditorSettings },
            ),
        )
    }
    if (showStats) {
        FileEditorStatsDialog(text = draft, encoding = encoding, onDismiss = { showStats = false })
    }
    if (showReloadConfirm) {
        AlertDialog(
            onDismissRequest = {
                showReloadConfirm = false
                pendingEncoding = ""
            },
            title = {
                Text(
                    stringResource(R.string.editor_reload_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.editor_reload_discard),
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReloadConfirm = false
                    // 759：为了换编码才弹的（pendingEncoding 有值）按新编码重读，否则是普通重新加载
                    if (pendingEncoding.isNotEmpty()) applyEncoding(pendingEncoding) else reload()
                }) { Text(stringResource(R.string.editor_reload)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReloadConfirm = false
                    pendingEncoding = ""
                }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    lossySave?.let { prompt ->
        AlertDialog(
            onDismissRequest = { lossySave = null },
            title = {
                Text(
                    stringResource(R.string.editor_encoding_lossy_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.editor_encoding_lossy, prompt.count, prompt.encoding),
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = Primer.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    lossySave = null
                    prompt.proceed()
                }) { Text(stringResource(R.string.editor_encoding_lossy_save)) }
            },
            dismissButton = {
                TextButton(onClick = { lossySave = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (showEolPicker) {
        FileEditorEolDialog(
            current = eol,
            onPick = { picked ->
                eol = picked
                eolTouched = true
                showEolPicker = false
            },
            onDismiss = { showEolPicker = false },
        )
    }
    if (showEncodingPicker) {
        FileEditorEncodingDialog(
            current = encoding,
            auto = !encodingTouched,
            onPick = { picked -> pickEncoding(picked) },
            onDismiss = { showEncodingPicker = false },
        )
    }
    if (showGoToLine) {
        FileEditorGoToLineDialog(
            lineCount = editorController.lineCount,
            onConfirm = { line ->
                showGoToLine = false
                // 预览里没有行号可看：先切到源码段再跳（跳的只是光标与滚动位置，不改文本）
                if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)
                editorController.goToLine(line)
            },
            onDismiss = { showGoToLine = false },
        )
    }

    // 返回（740，用户裁决「返回改成预测性返回，返回卡片移除」）：
    // 决策页盖着时关掉那一层（那一层不是一次页面切换，不做手势预览）；
    // 否则是「离开文件页」—— 侧滑时整页跟手、露出上一页（切换器的返回缓存），
    // 有未保存的改动时先弹草稿守卫、页面弹回原位。
    val predictive = LocalPredictiveBackPreview.current
    if (page != FilePage.None) {
        PageBackHandler(true) { page = FilePage.None }
    } else if (searchOpen) {
        // 搜索条开着时返回先关搜索条（与决策页同一层：不是一次页面切换，不做手势预览）
        PageBackHandler(true) { closeSearch() }
    } else if (predictive != null) {
        GuardedPredictiveBackHandler(
            enabled = true,
            preview = predictive,
            canLeave = { !isNew && draft == content },
            onBlocked = { requestLeave() },
            onBack = onBack,
        )
    } else {
        // 不在切换器的格子里（预览 / 单测）：没有手势预览可言，按普通返回处理
        PageBackHandler(true) { requestLeave() }
    }

    // ── 草稿 500ms 防抖落盘 ────────────────────────────────────────────────
    //
    // 以前只有「离开时在守卫框里点保存草稿」才写盘：用户切走 / 进程被系统回收，
    // 最后一段输入就没了。现在编辑期间每次输入后等 500ms 写一次（新输入会取消上一次等待，
    // 即防抖），写盘在 IO 线程 —— 组合期不做文件 IO（`draftRoot().walkTopDown()` 那类
    // 目录遍历已经是已知的主线程成本，不能再往里加写）。
    //
    // 413 契约不变：这里**不碰** `draftRevision`，编辑器回灌仍然只由「正文到位 / 恢复草稿 / 放弃草稿」
    // 这几处显式触发；用户输入永远不 +1，输入法合成与连打不会被吞。
    //
    // 提交页叠上来之后停止自动写：提交成功会 clearDraft()，迟到的写会把刚清掉的草稿
    // 又建出来（下次进来弹「恢复草稿」）。
    LaunchedEffect(draft, content, submitting, page) {
        if (page != FilePage.None || submitting || !shouldAutosaveDraft(draft, content)) {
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

    // 底色跟着选项走：代码行编辑是灰面（CodeSyntax.CodeBg），其余（Markdown 编辑与两段预览）是白面（602）
    val codeSurface = CodeSyntax.CodeBg
    val ready = !loading && error == null
    val pageSurface = if (ready && viewMode != FileViewMode.CODE_EDIT) Primer.BackgroundPrimary else codeSurface
    val editorSurface = if (viewMode == FileViewMode.CODE_EDIT) codeSurface else Primer.BackgroundPrimary
    // 语法高亮（773）：两段编辑要语法，两段预览不要；
    // 语种按文件后缀定死（799），设置页的勾选只决定开不开；别处改了勾选（修订号变了）就重算；
    // 五种令牌色跟着主题走（明暗两套由 CodeSyntax 给），编辑器那边在后台线程加载语法
    val highlightRevision = HighlightPrefs.revision
    val autoLanguage = remember(path, viewMode, highlightRevision) {
        if (viewMode.group == FileViewGroup.EDIT) HighlightPrefs.languageFor(context, path) else null
    }
    // 「语法选择」（783）：自动就按上面那个；指定了语种以指定的为准；纯文本不高亮。预览照旧不高亮
    val highlightLanguage = remember(viewMode, autoLanguage, syntaxChoice) {
        if (viewMode.group == FileViewGroup.EDIT) syntaxChoice.resolve(autoLanguage) else null
    }
    // 「切换注释」（835）按文件匹配到的语种出现：设置页关掉这个语种的高亮不影响它；「纯文本」那一档没有语种，也就没有这一项
    val commentLanguage = remember(path, viewMode, syntaxChoice) {
        if (viewMode.group == FileViewGroup.EDIT) syntaxChoice.resolve(EditorLanguage.forPath(path)) else null
    }
    val highlightColors = EditorHighlightColors(
        keyword = CodeSyntax.Keyword.toArgb(),
        string = CodeSyntax.StringLit.toArgb(),
        comment = CodeSyntax.Comment.toArgb(),
        function = CodeSyntax.Function.toArgb(),
        number = CodeSyntax.Number.toArgb(),
    )
    // 高亮挂上 / 出错（782）：面包屑记下「这一页正挂着哪个语种」（闪退归因用）、记进「最近打开过」（预缓存用）；
    // 出错就是这一页不再挂着高亮了
    val onHighlightAttached: (EditorLanguage) -> Unit = { language ->
        HighlightCrashWatch.markActive(context, path, language)
        HighlightPrefs.markRecent(context, language)
    }
    val onHighlightFailure: (EditorHighlightFailure) -> Unit = { failure ->
        HighlightCrashWatch.markInactive(context, path)
        HighlightCrashWatch.reportSilent(context, failure)
    }
    DisposableEffect(path, highlightLanguage) {
        onDispose { HighlightCrashWatch.markInactive(context, path) }
    }
    if (showSyntaxPicker) {
        FileEditorSyntaxDialog(
            current = syntaxChoice,
            autoLanguage = autoLanguage,
            onPick = { picked ->
                syntaxChoice = picked
                showSyntaxPicker = false
            },
            onDismiss = { showSyntaxPicker = false },
        )
    }
    val bottomInset = PaddingValues(bottom = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current))

    Box(Modifier.fillMaxSize()) {

    Box(
        Modifier
            .fillMaxSize()
            .background(pageSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {

            // 工具顶栏（741）：页面最上面那一排；「更多」点开是三段视图的列表。
            // 742：与动作那排**平齐**（用户看过 741 的真机截图后改的裁决：「更适合平齐」）——
            // 左「更多」，右 目录 / 撤销 / 重做 / 工具弹窗 / 保存，同一行。
            // 不按「正文就绪」开关 —— 加载完才出现的话，下面那排动作会被顶下去一截。
            FileViewerToolBar(onMore = { showModeSheet = true }) {
                // 预览的目录入口（608）：至少两个小标题才给 —— 只有标题、没有目录的短文不值得多一个按钮
                if (viewMode == FileViewMode.MARKDOWN_PREVIEW && outline.size >= 2) {
                    Icon(
                        imageVector = BranchbaseIcons.Filled.Menu,
                        contentDescription = stringResource(R.string.markdown_outline),
                        tint = Primer.TextSecondary,
                        modifier = Modifier.size(22.dp).clickable { showOutline = true },
                    )
                    Spacer(Modifier.width(14.dp))
                }
                // 撤销 / 重做（729）：文件没改过（没有可撤销的）时置灰；只读模式（830）下也置灰 —— 它们会改正文
                val canUndo = editorController.canUndo && editable
                val canRedo = editorController.canRedo && editable
                Icon(
                    imageVector = BranchbaseIcons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.action_undo),
                    tint = if (canUndo) Primer.TextSecondary else Primer.TextTertiary,
                    modifier = Modifier.size(22.dp).clickable(enabled = canUndo) { editorController.undo() },
                )
                Spacer(Modifier.width(14.dp))
                Icon(
                    imageVector = BranchbaseIcons.AutoMirrored.Filled.Redo,
                    contentDescription = stringResource(R.string.action_redo),
                    tint = if (canRedo) Primer.TextSecondary else Primer.TextTertiary,
                    modifier = Modifier.size(22.dp).clickable(enabled = canRedo) { editorController.redo() },
                )
                Spacer(Modifier.width(14.dp))
                // 正文还没到位（加载中 / 出错）时这两枚不可点：编辑器都还没组合，
                // 「保存」提交上去的会是空文本
                val canAct = ready && draftReady
                // 「切换注释」是按语法条件出现的工具项（835）：这个语种没有注释语法（JSON）或认不出语种时不出现在弹窗里
                val canToggleComment = commentLanguage != null && CommentToggle.supports(commentLanguage)
                // 工具弹窗（733）：铅笔图标弹出，贴着顶栏右缘往下
                EditorToolMenu(
                    onRun = { function ->
                        when (function) {
                            ToolMenuFunction.SEARCH -> searchOpen = true
                            ToolMenuFunction.GO_TO_LINE -> showGoToLine = true
                            else -> function.lineOp?.let { editorController.runLineOp(it) }
                        }
                    },
                    onCustomize = { page = FilePage.ToolMenu },
                    enabled = canAct && editable,
                    commentSupported = canToggleComment,
                )
                Spacer(Modifier.width(14.dp))
                // D-v：编辑态只有「保存」一个出口（顶栏右上），底部整块下线
                Text(
                    stringResource(R.string.action_save),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (submitting || !canAct) Primer.TextTertiary else Primer.Blue500,
                    modifier = Modifier.clickable(enabled = !submitting && canAct) { openCommitPage() },
                )
            }

            if (ready && draftReady) {
                // 副栏（731）：左文件名，右「行」「列」与编码；每个事实一个单元，不拼成一句
                FileEditorStatusBar(
                    fileName = path.substringAfterLast('/'),
                    line = editorController.cursorLine,
                    column = editorController.cursorColumn,
                    surface = editorSurface,
                    wrap = wordWrap,
                    onToggleWrap = { wrapOverride = !wordWrap },
                    eol = eol,
                    onPickEol = { showEolPicker = true },
                    encoding = encoding,
                    // 换编码要从来源重读：新文件没处可重读，重读进行中不接
                    onPickEncoding = {
                        if (!isNew && !loading && error == null && draftReady && !reloading) showEncodingPicker = true
                    },
                )

                // 搜索条（754）：工具顶栏下面、副栏下面、编辑器上面；关掉就摘掉命中底色
                if (searchOpen) {
                    FileEditorSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        options = searchOptions,
                        onOptionsChange = { searchOptions = it },
                        matchCount = editorController.matchCount,
                        currentMatch = editorController.currentMatch,
                        invalid = editorController.searchInvalid,
                        onNext = { editorController.findNext() },
                        onPrevious = { editorController.findPrevious() },
                        onClose = closeSearch,
                        surface = editorSurface,
                        replaceOpen = replaceOpen,
                        replaceText = replaceText,
                        onReplaceTextChange = { replaceText = it },
                        onToggleReplace = { replaceOpen = !replaceOpen },
                        // 预览里、或只读模式（830）下编辑器是只读的：替换改的是正文，不让点
                        canReplace = editable,
                        onReplaceCurrent = { editorController.replaceCurrent(replaceText) },
                        onReplaceAll = {
                            val replaced = editorController.replaceAll(replaceText)
                            if (replaced > 0) {
                                feedback = Feedback(context.getString(R.string.editor_search_replaced_all, replaced), ok = true)
                            }
                        },
                    )
                }

                // 正文区用 :editor 模块的代码编辑器（无边框；代码排版等宽 + 行号，纯文本排版比例字体 + 换行）。
                // 以前这里是一个 OutlinedTextField：四周一圈方框、没有行号，比只读预览还难看。
                //
                // 编辑器**始终留在组合里**：切到 Markdown 预览时只是被盖住（alpha 0、只读），
                // 切回来光标与撤销历史还在（方案 A）。预览期间收起键盘。
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    BranchbaseCodeEditor(
                        text = draft,
                        onTextChange = { draft = it },
                        modifier = Modifier.fillMaxSize().alpha(if (webPreview) 0f else 1f),
                        // Markdown 编辑与纯文本预览用纯文本那套排版：比例字体、自动换行、没有行号 —— 看着像文档，不像代码
                        appearance = if (viewMode == FileViewMode.CODE_EDIT) {
                            EditorAppearance.CODE
                        } else {
                            EditorAppearance.PLAIN
                        },
                        wordWrap = wordWrap,
                        // 字体大小 / 行距 / 行号（762）
                        fontSize = editorSettings.fontSize,
                        lineSpacing = editorSettings.lineSpacing,
                        lineNumbers = editorSettings.showLineNumbers,
                        indentGuides = editorSettings.indentGuides,
                        showWhitespace = editorSettings.showWhitespace,
                        hideSingleSpaces = editorSettings.hideSingleSpaces,
                        showAsciiControls = editorSettings.showAsciiControls,
                        showUnicodeSpecials = editorSettings.showUnicodeSpecials,
                        // 预览期间、或只读模式（830）下不让它接输入法：不可编辑的编辑器不建输入连接，键盘就不会自己弹回来
                        readOnly = !editable,
                        // 三档主题（跟随系统 / 浅色 / 深色）的生效值在这里，不能用 isSystemInDarkTheme()
                        darkTheme = LocalIsDarkTheme.current,
                        backgroundColor = editorSurface.toArgb(),
                        highlightLanguage = highlightLanguage,
                        highlightColors = highlightColors,
                        commentLanguage = commentLanguage,
                        // 正文字体（809）：纯文本 / 实时预览排版跟着 App 的字体档位走
                        bodyTypeface = bodyTypeface,
                        // Markdown 编辑（806 起叫实时预览）：这一段是「Markdown 编辑」且语法是 Markdown 才收标记；只加样式，不改正文
                        livePreview = viewMode == FileViewMode.MARKDOWN_EDIT && highlightLanguage == EditorLanguage.MARKDOWN,
                        onHighlightAttached = onHighlightAttached,
                        onHighlightFailure = onHighlightFailure,
                        // 正文到位 / 恢复草稿 / 放弃草稿回到原文会 +1（见 draftRevision 的注释）
                        textRevision = draftRevision,
                        scrollAnchor = editAnchor,
                        controller = editorController,
                    )
                    // 编辑器始终在组合里：切到代码 / 纯文本时把它摆到锚点那一行
                    LaunchedEffect(syncTick) {
                        if (syncTick > 0) editAnchor.scrollToLine(anchorLine)
                    }
                    // 进入 HTML 预览：把锚点那一行换算成滚动比例（WebView 自己记着位置；正文改过、重装了才用得上）
                    LaunchedEffect(syncTick) {
                        if (syncTick == 0 || viewMode != FileViewMode.HTML_PREVIEW) return@LaunchedEffect
                        htmlHolder.scrollToFraction(FileViewAnchor.of(previewSource).fractionOfLine(anchorLine))
                    }
                    if (viewMode == FileViewMode.MARKDOWN_PREVIEW) {
                        // 预览的是**草稿**（所见即所得的预览）
                        markdownPreview(Modifier.fillMaxSize())
                    }
                    if (viewMode == FileViewMode.HTML_PREVIEW) {
                        // 预览的是**草稿**：脚本不跑，联网的图片与样式照常
                        FileViewerHtmlPreview(
                            source = previewSource,
                            baseUrl = htmlBaseUrl,
                            darkTheme = LocalIsDarkTheme.current,
                            holder = htmlHolder,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                // 符号栏（734）：贴着键盘上沿的一栏符号键，只在两段编辑里出现；
                // 预览里、或只读模式（830）下编辑器只读，不画。
                // 设置页里关掉了（765）就不画
                if (editable && editorSettings.symbolBar) {
                    BranchbaseSymbolBar(
                        controller = editorController,
                        layout = symbolBarLayout,
                        activeTab = symbolBarTab.coerceIn(0, symbolBarLayout.tabs.lastIndex),
                        onTabChange = { symbolBarTab = it },
                        darkTheme = LocalIsDarkTheme.current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LaunchedEffect(editable) {
                    if (!editable) keyboard?.hide()
                }
            } else {
                // 正文还没到位（加载中 / 出错）：没有可编辑的东西，给转圈或原因
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (loading) {
                        CircularProgressIndicator(color = Primer.Blue500)
                    } else {
                        Text(error.orEmpty(), fontSize = 13.sp, color = Primer.TextTertiary)
                    }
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
                    // 写盘在 IO：这个文件可能不小，主线程上同步写完会让返回动画顿一下。
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { saveDraft() }
                        // 页面马上离开，本页的反馈条跟着走 —— 结果用 Toast 说
                        Toast.makeText(
                            context,
                            context.getString(if (ok) R.string.toast_draft_saved else R.string.error_draft_save_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onBack()
                    }
                }) { Text(stringResource(R.string.action_save_draft)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDraftGuard = false
                    // 防抖落盘可能已经写过一版：用户选「放弃」就要把它清掉，
                    // 否则下次进来会弹「恢复草稿」，与刚才的选择相反。
                    draft = content
                    scope.launch {
                        withContext(Dispatchers.IO) { clearDraft() }
                        onBack()
                    }
                }) { Text(stringResource(R.string.action_discard)) }
            },
        )
    }

    // ── 决策页分发（覆盖主界面，处理完回主流程） ──
    when (val p = page) {
        is FilePage.EditorSettings -> {
            EditorSettingsScreen(onBack = { page = FilePage.None })
            return
        }
        is FilePage.ToolMenu -> {
            EditorToolMenuScreen(onBack = { page = FilePage.None })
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
                        CommitMode.SINGLE_FILE -> page = FilePage.Stage(emptyList(), CommitMode.SINGLE_FILE)
                        // 419：草稿目录遍历在 IO 上做，完成后再切页
                        CommitMode.MULTI_FILE, CommitMode.LOCAL_REPO -> scope.launch {
                            page = FilePage.Stage(collectStagedFiles(), mode)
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
                    // 编辑 → 保存：三条路各归各的提交器；LOCAL 要先把草稿写进工作树
                    page = FilePage.None
                    when (p.mode) {
                        CommitMode.SINGLE_FILE -> doCommitSingle(message)
                        CommitMode.MULTI_FILE -> doBatchCommit(message, selected)
                        CommitMode.LOCAL_REPO -> doLocalCommit(message)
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
                    doGitCommit(p.message)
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
                        // 草稿旁挂的换行符（用户手动选过才有）：接着用
                        loadDraftEol()?.let { restored ->
                            eol = restored
                            eolTouched = true
                        }
                        // 草稿旁挂的编码（用户手动选过才有）：接着用
                        loadDraftEnc()?.let { restored ->
                            encoding = restored
                            encodingTouched = true
                        }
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
                    // 打开即编辑：没有「只读看远端」这一态 —— 草稿不留，正文就是远端那一版
                    draft = content
                    draftRevision++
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
                            // 整段文本被外部换掉：显式告诉编辑器回灌（只靠 text 比较会打断输入）
                            draftRevision++
                            feedback = Feedback(context.getString(R.string.state_loaded_remote_draft_cleared), ok = true)
                        }
                        // 复制远端为新文件：本地草稿保留，远端另存一份
                        else -> {
                            val side = draftFile().sidecar(DRAFT_REMOTE_SUFFIX)
                            // 786：写失败不许再报「已另存为」（原来写失败也报成功）
                            val saved = runCatching {
                                side.parentFile?.mkdirs()
                                side.writeText(p.remote)
                            }.onFailure {
                                // 写失败可能留下半截文件，下次提交会把它当成远端副本提上去 —— 删掉。
                                // 删除本身失败（极少见）不再兜一层：提示已经告诉用户另存失败，文件由用户自己处理。
                                runCatching { side.delete() }
                            }.isSuccess
                            feedback = if (saved) {
                                Feedback(context.getString(R.string.state_remote_saved_as, side.name), ok = true)
                            } else {
                                Feedback(context.getString(R.string.state_remote_save_failed), ok = false)
                            }
                        }
                    }
                },
            )
            return
        }
        FilePage.None -> Unit
    }

    // 提交模式选择弹窗（未配置时选完即继续提交）
    if (showModePicker) {
        CommitModePickerDialog(
            onDismiss = { showModePicker = false },
            onConfirm = { mode ->
                saveCommitMode(context, mode)
                modeOverride = mode
                showModePicker = false
                openCommitPage()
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
 * 草稿与正文相同（刚打开还没改、或用户改回原样）不写 —— 否则每个文件一打开就多一份无意义的草稿文件。
 * （740 起页面打开即编辑，没有「进没进编辑态」这一问。）
 */
internal fun shouldAutosaveDraft(draft: String, content: String): Boolean = draft != content

/** 文件查看器页内决策状态机。 */
private sealed interface FilePage {
    data object None : FilePage
    /** 编辑器设置页（「更多」列表里的入口）。 */
    data object EditorSettings : FilePage

    /** 「编辑工具菜单」页（工具弹窗里的「自定义」进来的；编辑器设置页里也有入口）。 */
    data object ToolMenu : FilePage
    data class Sensitive(val hits: List<com.branchbase.ui.decision.SensitiveHit>) : FilePage
    /**
     * 提交页（「编辑 → 保存」进来的，提交信息在那一页填）。
     *
     * `mode` 是提交口径：`SINGLE_FILE` 只提交这一个文件、`MULTI_FILE` 按文件勾选、
     * `LOCAL_REPO` 先把草稿写进工作树再连同工作区一起提交（见 `StageCommitScreen` 里的 `localRepo` 分支）。
     */
    data class Stage(
        val files: List<StageFile>,
        val mode: CommitMode = CommitMode.MULTI_FILE,
    ) : FilePage

    /** 提交身份页（本地提交前补 `commit.author.*`；确认后走 `doGitCommit`）。 */
    data class Identity(val message: String) : FilePage
    data class Draft(val drafts: List<DraftInfo>) : FilePage
    /** 离线冲突：本地草稿基于的远端 sha 已变化 */
    data class Conflict(val local: String, val remote: String) : FilePage
}

/** 有字符在所选编码里存不下：先问一句，用户点了「仍然保存」才继续（760）。 */
private data class LossySave(val count: Int, val encoding: String, val proceed: () -> Unit)

/** 草稿旁挂文件后缀：草稿基准 sha（离线冲突检测用）与冲突时另存的远端版本。 */
internal const val DRAFT_BASE_SUFFIX = ".base"
internal const val DRAFT_REMOTE_SUFFIX = ".remote"
internal const val DRAFT_EOL_SUFFIX = ".eol"
internal const val DRAFT_ENC_SUFFIX = ".enc"

/** 「自动识别」在编码弹窗里的取值（不是编码名）。 */
private const val ENCODING_AUTO = "AUTO"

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
 * 孤儿 `.base`（原草稿已删）」也能识别出来。`.eol`（757，用户选的换行符）同样成对 + 内容判据
 * （里面只有 `LF` / `CRLF` / `CR`）。`.enc`（759，用户选的编码）同样成对 + 内容判据
 * （里面只有一个本机认得的编码名）。
 *
 * @param all 草稿目录内的全部相对路径
 * @param currentPath 当前正在编辑、可能还没落盘的文件相对路径
 * @param shaLike 内容确实是 40 位 hex 的 `.base` 相对路径（读盘在调用方做，这里保持纯函数）
 * @param eolLike 内容确实是换行符名字的 `.eol` 相对路径
 * @param encLike 内容确实是编码名的 `.enc` 相对路径
 */
internal fun stagedDraftPaths(
    all: List<String>,
    currentPath: String = "",
    shaLike: Set<String> = emptySet(),
    eolLike: Set<String> = emptySet(),
    encLike: Set<String> = emptySet(),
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
            rel.endsWith(DRAFT_EOL_SUFFIX) -> {
                val draft = rel.removeSuffix(DRAFT_EOL_SUFFIX)
                draft in known || draft == currentPath || rel in eolLike
            }
            rel.endsWith(DRAFT_ENC_SUFFIX) -> {
                val draft = rel.removeSuffix(DRAFT_ENC_SUFFIX)
                draft in known || draft == currentPath || rel in encLike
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
 * 工具弹窗（versionCode 733；836 起按功能注册表现算）：顶栏铅笔图标弹出的菜单。
 *
 * 每次打开都现算：只画用户放上弹窗的（落盘在 [EditorToolMenuStore]），再过滤掉条件不满足的
 * （条件项按语法能力出现 —— 切换注释要这个语种有注释语法）。「自定义」固定垫底、不参与开关 ——
 * 否则用户会把自己锁在弹窗外面；它打开「编辑工具菜单」页。
 */
@Composable
private fun EditorToolMenu(
    onRun: (ToolMenuFunction) -> Unit,
    onCustomize: () -> Unit,
    enabled: Boolean = true,
    commentSupported: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val revision = EditorToolMenuStore.revision
    val onMenu = remember(revision) { EditorToolMenuStore.load(context) }
    Box {
        Icon(
            imageVector = BranchbaseIcons.Filled.Edit,
            contentDescription = stringResource(R.string.editor_tool_menu),
            tint = if (enabled) Primer.TextSecondary else Primer.TextTertiary,
            modifier = Modifier.size(22.dp).clickable(enabled = enabled) { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ToolMenuFunction.entries
                .filter { onMenu[it] == true }
                .filter { !it.conditional || commentSupported }
                .forEach { function ->
                    DropdownMenuItem(
                        text = { Text(stringResource(function.labelRes)) },
                        leadingIcon = { Icon(function.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = {
                            open = false
                            onRun(function)
                        },
                    )
                }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.editor_tool_menu_customize)) },
                leadingIcon = { Icon(BranchbaseIcons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp)) },
                onClick = {
                    open = false
                    onCustomize()
                },
            )
        }
    }
}

/**
 * 编辑态副栏（versionCode 731）：左侧文件名，右侧光标的「行」「列」、编码与自动换行开关。
 *
 * 行列都从 1 起，数值来自编辑器句柄（光标每动一下就更新）。编码显示读入时猜出来的那一种（758），
 * 换行符显示读入时认出来的那一种（757）；手动换一种编码重读是 759。
 * 自动换行开关（732）：开着是蓝色、关着是灰的，点一下切换。
 * 底色与下面的编辑器同一块面，不加分隔线；高度就是文字的行盒（798：16.sp，是原来的一半）。
 */
@Composable
private fun FileEditorStatusBar(
    fileName: String,
    line: Int,
    column: Int,
    surface: Color,
    wrap: Boolean,
    onToggleWrap: () -> Unit,
    eol: EditorEol,
    onPickEol: () -> Unit,
    encoding: String,
    onPickEncoding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 这一条底色的高度就是文字的行盒。系统字体的自然行盒约 24dp（12.sp 的两倍），原先再加上下各 4.dp
    // 内边距共 32dp —— 用户 2026-12-27 在截图上标注、2026-12-28 说清「这层底」要砍掉一半。
    // 行盒钉成 16.sp、不留上下内边距：16dp，是原来的一半。
    val textStyle = themedTextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    Row(
        modifier.fillMaxWidth().background(surface).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            fileName,
            style = textStyle,
            color = Primer.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(stringResource(R.string.editor_status_line, line), style = textStyle, color = Primer.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.editor_status_column, column), style = textStyle, color = Primer.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            encoding,
            style = textStyle,
            color = Primer.TextSecondary,
            modifier = Modifier.clickable { onPickEncoding() },
        )
        Spacer(Modifier.width(12.dp))
        Text(
            eol.name,
            style = textStyle,
            color = Primer.TextSecondary,
            modifier = Modifier.clickable { onPickEol() },
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.editor_status_wrap),
            style = textStyle,
            color = if (wrap) Primer.Blue500 else Primer.TextTertiary,
            modifier = Modifier.clickable { onToggleWrap() },
        )
    }
}

/**
 * 换行符弹窗（versionCode 757）：三种一行一个，当前那种行尾打勾；底下写明保存时怎么写。
 *
 * 选一种只是定下「保存时用哪种换行符」，正文一个字都不动。
 */
@Composable
private fun FileEditorEolDialog(
    current: EditorEol,
    onPick: (EditorEol) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.editor_eol),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            Column {
                listOf(
                    EditorEol.LF to R.string.editor_eol_lf,
                    EditorEol.CRLF to R.string.editor_eol_crlf,
                    EditorEol.CR to R.string.editor_eol_cr,
                ).forEach { (kind, labelRes) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(kind) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(labelRes),
                            fontSize = 14.sp,
                            color = Primer.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (kind == current) {
                            Icon(
                                BranchbaseIcons.Filled.Check,
                                contentDescription = null,
                                tint = Primer.Blue500,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.editor_eol_note),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = Primer.TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/**
 * 编码弹窗（versionCode 759）：「自动识别」+ 常用编码一行一个，当前行尾打勾；底下写明换编码会从来源重读。
 *
 * 选一种只是定下「按哪种编码重新读」，正文要等重读回来才换（见 `FileViewerScreen` 里的 `pickEncoding`）。
 * 列表比换行符的长得多：限个高、自己滚。
 */
@Composable
private fun FileEditorEncodingDialog(
    current: String,
    auto: Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember { listOf(ENCODING_AUTO) + EditorEncoding.COMMON.filter { EditorEncoding.isSupported(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.editor_encoding),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(options) { name ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(name) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (name == ENCODING_AUTO) {
                                    stringResource(R.string.editor_encoding_auto, current)
                                } else {
                                    name
                                },
                                fontSize = 14.sp,
                                color = Primer.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (if (name == ENCODING_AUTO) auto else name == current) {
                                Icon(
                                    BranchbaseIcons.Filled.Check,
                                    contentDescription = null,
                                    tint = Primer.Blue500,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.editor_encoding_note),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = Primer.TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/**
 * 语法选择弹窗（versionCode 783）：「自动」+ 24 个语种 + 「纯文本」一行一个，当前行尾打勾。
 *
 * 选一种只是定下这一页按哪个语种上色（[SyntaxChoice]），正文一个字都不动；列表限个高、自己滚。
 * 语种那几行名字前面带一颗语言标识球（804）。
 */
@Composable
private fun FileEditorSyntaxDialog(
    current: SyntaxChoice,
    autoLanguage: EditorLanguage?,
    onPick: (SyntaxChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.editor_syntax),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    SyntaxChoiceRow(
                        label = if (autoLanguage != null) {
                            stringResource(R.string.editor_syntax_auto_lang, autoLanguage.label)
                        } else {
                            stringResource(R.string.editor_syntax_auto)
                        },
                        checked = current is SyntaxChoice.Auto,
                        onPick = { onPick(SyntaxChoice.Auto) },
                    )
                }
                items(EditorLanguage.entries) { language ->
                    SyntaxChoiceRow(
                        label = language.label,
                        checked = current == SyntaxChoice.Language(language),
                        onPick = { onPick(SyntaxChoice.Language(language)) },
                        dot = LanguageColors.of(language.label),
                    )
                }
                item {
                    SyntaxChoiceRow(
                        label = stringResource(R.string.view_mode_plain_text),
                        checked = current is SyntaxChoice.Plain,
                        onPick = { onPick(SyntaxChoice.Plain) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/** 语法选择弹窗里的一行：标识球（语种那几行才有）+ 名字 + 当前那一行的勾（与换行符 / 编码弹窗同一套行型）。 */
@Composable
private fun SyntaxChoiceRow(label: String, checked: Boolean, onPick: () -> Unit, dot: Color? = null) {
    Row(
        Modifier.fillMaxWidth().clickable { onPick() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            SyntaxChoiceDot(dot)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            fontSize = 14.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 语言标识球（versionCode 804）：10dp 圆点，颜色是 [LanguageColors] 里的语言品牌色。
 *
 * 深色主题下太暗的几种（亮度低于 0.1：Lua / JSON / Ruby / Markdown / Dockerfile / CSS / C）加一圈 1dp 描边，
 * 不然和深色弹窗底混在一起看不见。
 */
@Composable
private fun SyntaxChoiceDot(color: Color) {
    val outlined = LocalIsDarkTheme.current && color.luminance() < 0.1f
    Box(
        Modifier.size(10.dp)
            .background(color, CircleShape)
            .then(if (outlined) Modifier.border(1.dp, Primer.BorderControl, CircleShape) else Modifier),
    )
}

/**
 * 统计弹窗（versionCode 751）：字节数 / 字符数 / 单词数 / 中文数 / 总行数，一行一个。
 *
 * 统计的是传进来的那份正文（文件页给的是草稿 —— 屏幕上看到的就是它）。五个数要扫全文、
 * 按编码复制一份字节，大文件上别压在主线程：算完了才把行画出来，没算完先转圈。
 */
@Composable
private fun FileEditorStatsDialog(text: String, encoding: String, onDismiss: () -> Unit) {
    val stats by produceState<EditorStats?>(null, text) {
        // 字节数按这个文件的编码算（758）
        value = withContext(Dispatchers.Default) {
            EditorStats.of(text, EditorEncoding.charsetOrNull(encoding) ?: Charsets.UTF_8)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.editor_stats_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            val current = stats
            if (current == null) {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Primer.Blue500, modifier = Modifier.size(22.dp))
                }
            } else {
                Column {
                    FileEditorStatRow(R.string.editor_stats_bytes, current.bytes)
                    FileEditorStatRow(R.string.editor_stats_characters, current.characters)
                    FileEditorStatRow(R.string.editor_stats_words, current.words)
                    FileEditorStatRow(R.string.editor_stats_chinese, current.chinese)
                    FileEditorStatRow(R.string.editor_stats_lines, current.lines)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

/**
 * 搜索条（versionCode 754）：一行 —— 检索框、命中计数、上一处 / 下一处、选项菜单、关闭。
 *
 * 计数直接读句柄：`当前 / 总数`；查询非空但没有命中是「无结果」，正则写错了是「正则无效」。
 * 选项（大小写 / 正则 / 全词）在右上角的菜单里，开了任意一项时那枚图标变蓝。
 * 检索框一出现就拿焦点、弹出键盘；键盘上的「搜索」键等同「下一处」。
 *
 * 「替换」在选项菜单里（versionCode 755）：开着时多一行 —— 替换内容、替换（当前这一处）、全部替换。
 * 替换内容为空是合法的（把命中换成空串）。
 */
@Composable
private fun FileEditorSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    options: EditorSearchOptions,
    onOptionsChange: (EditorSearchOptions) -> Unit,
    matchCount: Int,
    currentMatch: Int,
    invalid: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    surface: Color,
    replaceOpen: Boolean,
    replaceText: String,
    onReplaceTextChange: (String) -> Unit,
    onToggleReplace: () -> Unit,
    canReplace: Boolean,
    onReplaceCurrent: () -> Unit,
    onReplaceAll: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    var menuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // 搜索条是刚组合出来的：等这一帧量完再请焦点
        delay(60)
        runCatching { focus.requestFocus() }
    }
    val status = when {
        query.isEmpty() -> ""
        invalid -> stringResource(R.string.editor_search_invalid_regex)
        matchCount == 0 -> stringResource(R.string.editor_search_no_result)
        else -> "$currentMatch/$matchCount"
    }
    val hasMatches = matchCount > 0
    Column(Modifier.fillMaxWidth().background(surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = themedTextStyle(fontSize = 14.sp, color = Primer.TextPrimary),
                cursorBrush = SolidColor(Primer.Blue500),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onNext() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Primer.Gray100)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            BranchbaseIcons.Filled.Search,
                            contentDescription = null,
                            tint = Primer.IconSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(stringResource(R.string.action_search), fontSize = 14.sp, color = Primer.TextTertiary)
                            }
                            inner()
                        }
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                status,
                fontSize = 12.sp,
                color = if (invalid) Primer.DangerText else Primer.TextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                BranchbaseIcons.Filled.ArrowUpward,
                contentDescription = stringResource(R.string.editor_search_previous),
                tint = if (hasMatches) Primer.TextSecondary else Primer.TextTertiary,
                modifier = Modifier.size(22.dp).clickable(enabled = hasMatches) { onPrevious() },
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                BranchbaseIcons.Filled.ArrowDownward,
                contentDescription = stringResource(R.string.editor_search_next),
                tint = if (hasMatches) Primer.TextSecondary else Primer.TextTertiary,
                modifier = Modifier.size(22.dp).clickable(enabled = hasMatches) { onNext() },
            )
            Spacer(Modifier.width(10.dp))
            val anyOption = options.caseSensitive || options.regex || options.wholeWord
            Box {
                Icon(
                    BranchbaseIcons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.editor_search_options),
                    tint = if (anyOption) Primer.Blue500 else Primer.TextSecondary,
                    modifier = Modifier.size(22.dp).clickable { menuOpen = true },
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    SearchOptionItem(R.string.editor_search_replace, replaceOpen) { onToggleReplace() }
                    SearchOptionItem(R.string.editor_search_case_sensitive, options.caseSensitive) {
                        onOptionsChange(options.copy(caseSensitive = !options.caseSensitive))
                    }
                    SearchOptionItem(R.string.editor_search_regex, options.regex) {
                        onOptionsChange(options.copy(regex = !options.regex))
                    }
                    SearchOptionItem(R.string.editor_search_whole_word, options.wholeWord) {
                        onOptionsChange(options.copy(wholeWord = !options.wholeWord))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                BranchbaseIcons.Filled.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = Primer.TextSecondary,
                modifier = Modifier.size(22.dp).clickable { onClose() },
            )
        }
        if (replaceOpen) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = replaceText,
                    onValueChange = onReplaceTextChange,
                    singleLine = true,
                    textStyle = themedTextStyle(fontSize = 14.sp, color = Primer.TextPrimary),
                    cursorBrush = SolidColor(Primer.Blue500),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onReplaceCurrent() }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Primer.Gray100)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (replaceText.isEmpty()) {
                                    Text(stringResource(R.string.editor_search_replace_with), fontSize = 14.sp, color = Primer.TextTertiary)
                                }
                                inner()
                            }
                        }
                    },
                )
                Spacer(Modifier.width(4.dp))
                val canReplaceOne = canReplace && currentMatch > 0
                Text(
                    stringResource(R.string.editor_search_replace),
                    fontSize = 13.5.sp,
                    color = if (canReplaceOne) Primer.Blue500 else Primer.TextTertiary,
                    modifier = Modifier
                        .clickable(enabled = canReplaceOne) { onReplaceCurrent() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                val canReplaceAll = canReplace && hasMatches
                Text(
                    stringResource(R.string.editor_search_replace_all),
                    fontSize = 13.5.sp,
                    color = if (canReplaceAll) Primer.Blue500 else Primer.TextTertiary,
                    modifier = Modifier
                        .clickable(enabled = canReplaceAll) { onReplaceAll() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** 搜索选项菜单里的一行：名称 + 勾。点了切换开关，不关菜单（几个开关可以连着拨）。 */
@Composable
private fun SearchOptionItem(labelRes: Int, checked: Boolean, onToggle: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes), fontSize = 13.5.sp, color = Primer.TextPrimary) },
        onClick = onToggle,
        trailingIcon = {
            if (checked) {
                Icon(
                    BranchbaseIcons.Filled.Check,
                    contentDescription = null,
                    tint = Primer.Blue500,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    )
}

/** 统计弹窗里的一行：左边名称，右边数值，各自一个单元。 */
@Composable
private fun FileEditorStatRow(labelRes: Int, value: Int) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(labelRes), fontSize = 13.5.sp, color = Primer.TextSecondary)
        Spacer(Modifier.weight(1f))
        Text(value.toString(), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Primer.TextPrimary)
    }
}

/**
 * 转到指定行弹窗（versionCode 752）：只收数字，范围写在占位里；越界由编辑器夹到第一行 / 最后一行。
 *
 * 空着按确定就是关掉（没有要跳的地方）。弹窗一开就请输入框拿焦点、数字键盘跟着出来。
 */
@Composable
private fun FileEditorGoToLineDialog(
    lineCount: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // 弹窗的窗口要等这一帧才拿到焦点，立刻请会落空
        delay(60)
        runCatching { focus.requestFocus() }
    }
    val submit = {
        val line = input.toIntOrNull()
        if (line == null) onDismiss() else onConfirm(line)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.editor_go_to_line),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            TextField(
                value = input,
                // 只留 0-9：全角数字与别的数字字符 toIntOrNull 认不出来
                onValueChange = { input = it.filter { ch -> ch in '0'..'9' }.take(9) },
                singleLine = true,
                placeholder = {
                    Text(
                        stringResource(R.string.editor_go_to_line_hint, lineCount),
                        fontSize = 13.sp,
                        color = Primer.TextTertiary,
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Primer.Gray100,
                    unfocusedContainerColor = Primer.Gray100,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = submit) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** 切回预览时等正文量出高度（滚动范围 > 0）的上限；到点还没量出来就不对齐。 */
private const val PREVIEW_SYNC_TIMEOUT_MS = 1_500L
