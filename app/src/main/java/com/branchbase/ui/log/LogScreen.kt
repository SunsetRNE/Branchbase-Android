package com.branchbase.ui.log

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Commit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.ui.CardDrawer
import com.branchbase.ui.CardElevation
import com.branchbase.ui.CardSegments
import com.branchbase.ui.DrawerOptionRow
import com.branchbase.ui.FloatCardShape
import com.branchbase.ui.FloatingCardButton
import com.branchbase.ui.TintChip
import com.branchbase.ui.cardSurface
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.theme.CodeSyntax
import com.branchbase.ui.theme.Primer
import com.branchbase.ui.theme.TintRole
import com.branchbase.ui.theme.color
import com.branchbase.ui.theme.iconTap
import com.branchbase.ui.theme.revealEnter
import com.branchbase.ui.theme.revealExit
import com.branchbase.ui.theme.textColor
import com.branchbase.ui.theme.CardShadowLevel
import com.branchbase.ui.theme.cardShadow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// ── 语义色 / 图标：日志页也走 TintRole，不再各存一套写死的色值 ──
private val categoryRole: Map<LogCategory, TintRole> = mapOf(
    LogCategory.UI_RENDER to TintRole.ACCENT,
    LogCategory.NETWORK to TintRole.SUCCESS,
    LogCategory.REMOTE_EXEC to TintRole.DONE,
    LogCategory.LOCAL_TASK to TintRole.WARNING,
)
private val categoryIcon: Map<LogCategory, ImageVector> = mapOf(
    LogCategory.UI_RENDER to Icons.Filled.Speed,
    LogCategory.NETWORK to Icons.Filled.Public,
    LogCategory.REMOTE_EXEC to Icons.Filled.Terminal,
    LogCategory.LOCAL_TASK to Icons.Filled.Commit,
)

private fun levelRole(level: LogLevel): TintRole = when (level) {
    LogLevel.DEBUG -> TintRole.NEUTRAL_SUBTLE
    LogLevel.INFO -> TintRole.ACCENT
    LogLevel.WARN -> TintRole.WARNING
    LogLevel.ERROR -> TintRole.DANGER
}

private fun levelIcon(level: LogLevel): ImageVector = when (level) {
    LogLevel.DEBUG -> Icons.Filled.Code
    LogLevel.INFO -> Icons.Filled.Info
    LogLevel.WARN -> Icons.Filled.Warning
    LogLevel.ERROR -> Icons.Filled.ErrorOutline
}

/**
 * 一行日志的完整文本（多行正文会有多行）。
 *
 * 原始日志、点按复制、过滤面板复制**共用这一个格式** —— 原先三处各拼一遍，
 * 改一处就会分家（`log-redesign` 文档把「点行复制的内容 = `branchbase.log` 的行格式」
 * 列为验收项）。
 *
 * 现在这个格式只有一处真源：[logFileLines]（`Logging.kt`）。多行正文（异常退出的栈）
 * 在这里也**逐行补表头**，与写进文件的样子**逐字节一致** —— 否则复制出来的栈粘到别处
 * 就分不清哪行是哪条日志。
 */
internal fun logLine(e: LogEntry): String = logFileLines(e).joinToString("\n")

private enum class LogMode { STREAM, RAW }

private enum class LogDrawerTab { CATEGORY, LEVEL, TAG }

/** 列表逐项退场的时长；过滤变化时页面等它播完再从数据里摘掉这些行。 */
private const val LOG_EXIT_MS = 170

/** 首屏只有最上面这么多行做错峰进场；再往下直接显示（否则 1000 条一起从 0 高度长出来）。 */
private const val LOG_ENTER_STAGGER_ROWS = 12

/**
 * 日志页（**紧凑版**）。
 *
 * ## 这一版复用了哪些既有原语
 *
 * | 既有原语 | 这里落在哪 |
 * |---|---|
 * | 浮层卡（`cardSurface` / `FloatingCardButton`） | 三个动作卡、搜索卡、每条日志、抽屉每一行 |
 * | 三语义图标（`TintChip` + `TintRole`） | 「筛选 / 搜索 / 导出」三张动作卡，三种角色色 |
 * | 抽屉（`CardDrawer`） | 「筛选」抽屉：重置 / 完成都在标题行 |
 * | 弹簧动画分段控件（`CardSegments`） | 时间流 / 原始日志；抽屉里 分类 / 级别 / 模块 tag |
 * | 抽屉列表浮层卡（`DrawerOptionRow`） | 分类、级别、tag 的选项行 |
 * | `AnimatedVisibility` 逐项进出场 | 日志流每一行：错峰淡入 + 展开；过滤时逐行收起淡出 |
 *
 * ## 为什么比以前紧凑
 *
 * 旧版：顶栏（导出 / 清空两颗文字按钮）+ 48dp 搜索框一行 + 级别下拉 + 过滤方块
 * + 33dp 徽章行 + 42dp 双档切换 = 约 200dp 才看到第一条日志，而且颜色全部写死成深色。
 * 现在：标题行（日志 + 总数胶囊）+ 34dp 三动作卡 + 36dp 分段控件 ≈ 130dp 进列表；
 * 搜索按需展开（`AnimatedVisibility`），类别 / 级别 / tag 三个维度收进抽屉。
 *
 * 颜色一律走 `Primer` / `TintRole` 角色（浅色 / 深色都成立），不再写死 `0xFF161B22` 那一套。
 */
@Composable
fun LogScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入日志页", "Compose") }
    var logs by remember { mutableStateOf(LogManager.all()) }
    var mode by remember { mutableStateOf(LogMode.STREAM) }
    var keyword by remember { mutableStateOf("") }
    var curCategory by remember { mutableStateOf<LogCategory?>(null) }
    var curLevel by remember { mutableStateOf<LogLevel?>(null) }
    var curTag by remember { mutableStateOf<String?>(null) }
    var drawerOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    // ── 导出（打包 zip 落到 Download/Branchbase/，成功后拉起系统分享）──
    var exporting by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportNeedsPermission by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val searchFocus = remember { FocusRequester() }

    fun shareZip(ok: LogExporter.Result.Ok) {
        val sent = runCatching {
            context.startActivity(
                Intent.createChooser(LogExporter.shareIntent(context, ok), context.getString(R.string.action_share_log_bundle)),
            )
        }.isSuccess
        if (!sent) exportError = context.getString(R.string.error_no_share_app, ok.displayDir)
    }

    fun doExport() {
        if (exporting) return
        exporting = true
        exportError = null
        scope.launch {
            when (val r = LogExporter.export(context)) {
                is LogExporter.Result.Ok -> shareZip(r)
                is LogExporter.Result.Failed -> {
                    exportError = r.message
                    exportNeedsPermission = r.needsStoragePermission
                }
            }
            exporting = false
        }
    }

    // API ≤ 28 写公共下载目录要存储权限；拿到授权后继续导出，被拒就弹失败框（引导去设置）
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) doExport() else {
            exportError = context.getString(R.string.error_no_storage_permission, LogExporter.DIR_NAME)
            exportNeedsPermission = true
        }
    }

    fun startExport() {
        if (LogExporter.needsStoragePermission(context)) {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            doExport()
        }
    }

    fun refresh() { logs = LogManager.all() }

    fun copyEntry(e: LogEntry) {
        clipboard.setText(AnnotatedString(logLine(e)))
        Toast.makeText(context, context.getString(R.string.toast_log_copied), Toast.LENGTH_SHORT).show()
    }

    // 搜索卡展开后把焦点交进去（等展开动画起一帧，否则输入框还没上屏）
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(80)
            searchFocus.requestFocus()
        }
    }

    val filtered = remember(logs, keyword, curCategory, curLevel, curTag) {
        logs.filter { e ->
            (curCategory == null || e.category == curCategory) &&
                (curLevel == null || e.level == curLevel) &&
                (curTag == null || e.tag == curTag) &&
                (keyword.isBlank() || e.message.contains(keyword, true) || e.tag.contains(keyword, true))
        }
    }

    // 四类计数一次遍历算完（原来是每个徽章各扫一遍 logs）
    val counts = remember(logs) { logs.groupingBy { it.category }.eachCount() }
    val levelCounts = remember(logs) { logs.groupingBy { it.level }.eachCount() }
    val tagCounts = remember(logs) {
        logs.groupingBy { it.tag }.eachCount().entries.sortedByDescending { it.value }
    }

    // ── 逐项进出场的数据面 ──
    // `display` 是「屏幕上此刻还排着的行」：过滤收紧时先保留要离开的行（`exiting` 置 true），
    // `AnimatedVisibility` 播完收起淡出后再从 `display` 摘掉；过滤放宽时新行自然进入。
    var display by remember { mutableStateOf(filtered) }
    val exiting = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(filtered) {
        val target = filtered
        val targetKeys = target.mapTo(HashSet(target.size)) { it.seq }
        // 重新匹配上的行：取消退场标记，让同一行原地重新进场
        target.forEach { exiting.remove(it.seq) }
        val leaving = display.filter { it.seq !in targetKeys }
        if (leaving.isEmpty()) {
            display = target
            return@LaunchedEffect
        }
        leaving.forEach { exiting[it.seq] = true }
        delay(LOG_EXIT_MS + 40L)
        leaving.forEach { exiting.remove(it.seq) }
        display = target
    }

    val activeDims = listOfNotNull(curCategory, curLevel, curTag).size

    Column(
        modifier = Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        // 标题行：日志 + 总数胶囊（旧版这里是「导出 / 清空」两颗文字按钮，已下沉成动作卡 / 抽屉）
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.action_back),
                tint = Primer.IconPrimary,
                modifier = Modifier.size(24.dp).iconTap { onBack() },
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nav_logs), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Primer.TextPrimary)
            Spacer(Modifier.width(8.dp))
            Text(
                "${stringResource(R.string.label_total)} ${logs.size}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextTertiary,
                modifier = Modifier.clip(CircleShape).background(Primer.Gray150).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }

        // 三语义图标动作条：筛选 / 搜索 / 导出（与消息页的「筛选 / 刷新 / 已读」同构）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LogActionCard(
                icon = Icons.Filled.Tune,
                role = TintRole.ACCENT,
                label = stringResource(R.string.label_filter),
                count = activeDims.takeIf { it > 0 },
                onClick = { drawerOpen = true },
            )
            LogActionCard(
                icon = Icons.Filled.Search,
                role = if (searchOpen || keyword.isNotBlank()) TintRole.ACCENT else TintRole.NEUTRAL,
                label = stringResource(R.string.action_search),
                count = null,
                onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) {
                        keyword = ""
                        keyboard?.hide()
                    }
                },
            )
            LogActionCard(
                icon = Icons.Filled.Share,
                role = TintRole.DONE,
                label = if (exporting) stringResource(R.string.state_exporting) else stringResource(R.string.action_export),
                count = null,
                enabled = !exporting,
                onClick = { startExport() },
            )
        }

        // 搜索卡：按需展开（浮层卡 + 语义搜索牌 + 真输入框，与仓库 Tab / 消息抽屉同一张）
        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(150)) + expandVertically(tween(180)) + slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { -it / 4 },
            exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
        ) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SearchCard(
                    keyword = keyword,
                    onKeyword = { keyword = it },
                    onClear = { keyword = "" },
                    focus = searchFocus,
                )
            }
        }

        Spacer(Modifier.height(if (searchOpen) 2.dp else 8.dp))

        // 双档：弹簧动画分段控件（选中胶囊弹簧滑动）
        CardSegments(
            labels = listOf(stringResource(R.string.label_timeline), stringResource(R.string.label_raw_log)),
            selectedIndex = mode.ordinal,
            onSelect = { mode = LogMode.entries[it] },
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(8.dp))

        when (mode) {
            LogMode.STREAM -> StreamList(
                entries = display,
                empty = filtered.isEmpty(),
                exiting = exiting,
                onCopy = { copyEntry(it) },
                onTag = { curTag = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            LogMode.RAW -> RawList(
                entries = filtered,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }

    if (drawerOpen) {
        LogFilterDrawer(
            total = logs.size,
            categoryCounts = counts,
            levelCounts = levelCounts,
            tags = tagCounts,
            curCategory = curCategory,
            curLevel = curLevel,
            curTag = curTag,
            onCategory = { curCategory = it },
            onLevel = { curLevel = it },
            onTag = { curTag = it },
            onReset = {
                curCategory = null
                curLevel = null
                curTag = null
            },
            onClearLogs = {
                LogManager.clear()
                refresh()
                drawerOpen = false
            },
            onDismiss = { drawerOpen = false },
        )
    }

    // 导出失败提示：**必须说清是哪一种失败** —— 权限问题引导去授权，其它问题（磁盘满、
    // 系统拒绝）只如实说明原因。混成一句「导出失败」会让用户去改一个本来没问题的开关。
    exportError?.let { message ->
        AlertDialog(
            onDismissRequest = { exportError = null },
            title = { Text(stringResource(R.string.error_export_failed)) },
            text = {
                Column {
                    Text(message, fontSize = 13.sp)
                    if (exportNeedsPermission) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.note_allow_storage), fontSize = 12.sp, color = Primer.TextTertiary)
                    }
                }
            },
            confirmButton = {
                if (exportNeedsPermission) {
                    TextButton(onClick = {
                        exportError = null
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    }) { Text(stringResource(R.string.action_grant_permission), color = Primer.Blue500) }
                } else {
                    TextButton(onClick = { exportError = null }) { Text(stringResource(R.string.action_got_it), color = Primer.Blue500) }
                }
            },
            dismissButton = if (exportNeedsPermission) {
                { TextButton(onClick = { exportError = null }) { Text(stringResource(R.string.action_later), color = Primer.TextSecondary) } }
            } else {
                null
            },
        )
    }
}

// ───────────────────────────── 顶部动作条 ─────────────────────────────

/** 一张动作卡：`cardSurface` + 语义图标牌 + 文案（+ 计数），整张卡是点击目标。 */
@Composable
private fun RowScope.LogActionCard(
    icon: ImageVector,
    role: TintRole,
    label: String,
    count: Int?,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    FloatingCardButton(
        onClick = { if (enabled) onClick() },
        shape = FloatCardShape,
        level = CardElevation,
        modifier = Modifier.weight(1f).height(34.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TintChip(
                icon = icon,
                role = if (enabled) role else TintRole.NEUTRAL_SUBTLE,
                size = 18.dp,
                corner = 6.dp,
                iconSize = 11.dp,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Primer.TextPrimary else Primer.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Spacer(Modifier.width(4.dp))
                Text("$count", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Primer.TextTertiary)
            }
        }
    }
}

/** 搜索卡：浮层卡 + 语义搜索牌 + 输入框 + 清除。 */
@Composable
private fun SearchCard(
    keyword: String,
    onKeyword: (String) -> Unit,
    onClear: () -> Unit,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .cardSurface(shape = FloatCardShape, level = CardElevation)
            .height(34.dp)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintChip(Icons.Filled.Search, TintRole.ACCENT, size = 20.dp, corner = 6.dp, iconSize = 12.dp)
        Spacer(Modifier.width(7.dp))
        BasicTextField(
            value = keyword,
            onValueChange = onKeyword,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = Primer.TextPrimary),
            cursorBrush = SolidColor(Primer.Blue500),
            modifier = Modifier.weight(1f).focusRequester(focus),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (keyword.isEmpty()) {
                        Text(stringResource(R.string.action_search_logs), fontSize = 13.sp, color = Primer.TextTertiary)
                    }
                    inner()
                }
            },
        )
        if (keyword.isNotEmpty()) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_clear_search),
                tint = Primer.IconSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable { onClear() }
                    .padding(2.dp),
            )
        }
    }
}

// ───────────────────────────── 时间流 ─────────────────────────────

/**
 * 日志流：LazyColumn 里**每一行**是一张浮层卡，外套一层 `AnimatedVisibility`。
 *
 * - 进场：首屏最上面 [LOG_ENTER_STAGGER_ROWS] 行错峰（每行 16ms）淡入 + 展开 + 上浮；
 * - 退场：过滤收紧时 `exiting` 置 true，行收起淡出，页面等 [LOG_EXIT_MS] 后再摘数据；
 * - 已经在本次页面会话里进过场的行记在 `entered` 里：滚出屏幕再滚回来**不重播**。
 */
@Composable
private fun StreamList(
    entries: List<LogEntry>,
    empty: Boolean,
    exiting: Map<Long, Boolean>,
    onCopy: (LogEntry) -> Unit,
    onTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                stringResource(if (empty) R.string.state_no_matching_logs else R.string.state_no_logs),
                fontSize = 12.5.sp,
                color = Primer.TextTertiary,
            )
        }
        return
    }
    val entered = remember { mutableStateMapOf<Long, Boolean>() }
    BranchbaseLazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
    ) {
        itemsIndexed(entries, key = { _, e -> e.seq }) { index, e ->
            val shown = exiting[e.seq] != true
            // 首屏之外的行不做进场（否则 1000 条同时从 0 高度长出来，首帧会把列表撑爆）
            val stagger = index < LOG_ENTER_STAGGER_ROWS
            val state = remember(e.seq) { MutableTransitionState(!stagger || entered[e.seq] == true) }
            LaunchedEffect(shown) {
                if (shown && stagger && entered[e.seq] != true) {
                    entered[e.seq] = true
                    state.targetState = true
                } else {
                    state.targetState = shown
                }
            }
            val delayMs = if (stagger) index * 16 else 0
            AnimatedVisibility(
                visibleState = state,
                enter = fadeIn(tween(150, delayMillis = delayMs)) +
                    expandVertically(tween(180, delayMillis = delayMs)) +
                    slideInVertically(
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                        initialOffsetY = { it / 4 },
                    ),
                exit = fadeOut(tween(110)) + shrinkVertically(tween(LOG_EXIT_MS)),
            ) {
                LogRowCard(e, onCopy, onTag, Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

/**
 * 一条日志：浮层卡（10dp / 2dp）+ 类别语义图标 + 进一步解析过的正文 + 时间 / 类别 / 级别 / tag。
 *
 * 旧版左侧是一根按**级别**取色的竖条 —— 一屏 78 条 INFO 全是同一根蓝条，等于没有信息。
 * 现在改用**类别**的语义图标（UI 蓝 / 网络绿 / 远端紫 / 本地黄），一眼分得出这条是谁打的；
 * WARN / ERROR 再把整张卡换成警告 / 危险语义面（三语义底色），不必逐条读级别字。
 */
@Composable
private fun LogRowCard(e: LogEntry, onCopy: (LogEntry) -> Unit, onTag: (String) -> Unit, modifier: Modifier = Modifier) {
    val lvRole = levelRole(e.level)
    val lvInk = lvRole.textColor()
    val cardTint = when (e.level) {
        LogLevel.ERROR -> Primer.DangerSurfaceSoft
        LogLevel.WARN -> Primer.WarningSurface
        else -> Primer.BackgroundSecondary
    }
    val body = remember(e.seq) { parseLogBody(e.message) }
    Row(
        modifier
            .fillMaxWidth()
            .logCardSurface(cardTint)
            .clickable { onCopy(e) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TintChip(
            icon = categoryIcon.getValue(e.category),
            role = categoryRole.getValue(e.category),
            size = 22.dp,
            corner = 7.dp,
            iconSize = 13.dp,
            contentDescription = e.category.label,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            LogBodyView(body, lvRole, lvInk)
            Spacer(Modifier.height(4.dp))
            // 关键数据一律「同色浅底方块」：时间 / 类别 / 级别 / tag 各有颜色，tag 可点即筛
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TokenChip(formatLogTime(e.time), TintRole.ACCENT)
                TokenChip(e.category.label, categoryRole.getValue(e.category))
                TokenChip(e.level.name, lvRole)
                if (e.tag.isNotBlank()) {
                    TokenChip(e.tag, tagTintRole(e.tag), onClick = { onTag(e.tag) })
                }
            }
        }
    }
}

/** 按解析结果选一种正文形态；认不出来就是原文（[LogBody.Plain]）。 */
@Composable
private fun LogBodyView(body: LogBody, role: TintRole, ink: Color) {
    when (body) {
        is LogBody.Plain -> Text(
            body.text,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = if (role == TintRole.WARNING || role == TintRole.DANGER) ink else Primer.TextPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        is LogBody.SlowFrame -> SlowFrameView(body, role.color(), ink)
        is LogBody.Summary -> SummaryView(body, ink)
        is LogBody.Http -> HttpView(body)
        is LogBody.Request -> RequestView(body)
        is LogBody.Resource -> ResourceView(body)
    }
}

/** 单帧慢帧：总耗时 + 页面标签 + 一条按段耗时比例画的分段条 + 最长段说明。 */
@Composable
private fun SlowFrameView(body: LogBody.SlowFrame, fill: Color, ink: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("慢帧", fontSize = 11.sp, color = Primer.TextSecondary)
            Spacer(Modifier.width(4.dp))
            Text("${oneDecimal(body.totalMs)}ms", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ink)
            if (body.page != null) {
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                TokenChip(body.page, TintRole.DONE, Modifier.widthIn(max = 150.dp), fontSize = 9.5.sp)
            }
        }
        Spacer(Modifier.height(5.dp))
        SegmentBar(body.segments, fill)
        val dominant = body.segments.maxByOrNull { it.ms }
        val sum = body.segments.sumOf { it.ms }
        Spacer(Modifier.height(4.dp))
        Text(
            buildString {
                if (dominant != null) {
                    append(dominant.label).append(' ').append(oneDecimal(dominant.ms)).append("ms")
                    if (sum > 0) append(" · ").append((dominant.ms / sum * 100).roundToInt()).append('%')
                }
                if (body.dropped != null) {
                    if (isNotEmpty()) append(" · ")
                    append("漏采 ").append(body.dropped)
                }
            },
            fontSize = 10.sp,
            color = Primer.TextTertiary,
        )
    }
}

/** 分段条：宽度按各段耗时占比；最长的那段用级别色，其余用中性色。 */
@Composable
private fun SegmentBar(segments: List<LogBody.Segment>, fill: Color) {
    Row(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Primer.Gray150)) {
        segments.forEach { seg ->
            // 极小分段也给一个非零权重，否则比例条上会凭空消失
            Box(
                Modifier
                    .weight(seg.ms.coerceAtLeast(0.05).toFloat())
                    .fillMaxHeight()
                    .background(if (seg.dominant) fill else Primer.Gray300),
            )
        }
    }
}

/** 每分钟小结：次数 + 窗口 / 最慢 / 页面 / 超预算四枚小标签。 */
@Composable
private fun SummaryView(body: LogBody.Summary, ink: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("慢帧", fontSize = 11.sp, color = Primer.TextSecondary)
            Spacer(Modifier.width(4.dp))
            Text("${body.count} 次", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ink)
        }
        Spacer(Modifier.height(5.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TokenChip("近 ${body.windowSec}s", TintRole.ACCENT, fontSize = 9.5.sp)
            TokenChip("最慢 ${oneDecimal(body.worstMs)}ms", TintRole.WARNING, fontSize = 9.5.sp)
            if (body.worstPage != null) TokenChip(body.worstPage, TintRole.DONE, fontSize = 9.5.sp)
            TokenChip("超 16ms ${body.overBudget}/${body.frames} 帧", TintRole.DANGER, fontSize = 9.5.sp)
        }
    }
}

/**
 * 网络请求：`[GET] [path] [200]` 三段彩色标签 + 括号里的说明。
 *
 * 方法 / 路径 / 状态码各占一种颜色（蓝 / 紫 / 语义色）：请求行是日志里最需要**扫**的一类，
 * 以前整行正文只能逐字读。
 */
@Composable
private fun HttpView(body: LogBody.Http) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TokenChip(body.method, TintRole.ACCENT, fontSize = 9.sp)
            TokenChip(body.path, TintRole.DONE, fontSize = 10.sp, mono = true)
            TokenChip("${body.status}", statusRole(body.status), fontSize = 9.5.sp)
        }
        if (body.detail != null) {
            Spacer(Modifier.height(3.dp))
            Text(body.detail, fontSize = 10.5.sp, color = Primer.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 账号复核：`[GET] [/user] [正常]` + 探测上下文 / 原始 JSON 各压成一行。 */
@Composable
private fun RequestView(body: LogBody.Request) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TokenChip(body.method, TintRole.ACCENT, fontSize = 9.sp)
            TokenChip(body.path, TintRole.DONE, fontSize = 10.sp, mono = true)
            TokenChip(body.status, requestStatusRole(body.status), fontSize = 9.5.sp)
        }
        if (body.context != null) {
            Spacer(Modifier.height(3.dp))
            Text(body.context, fontSize = 10.sp, color = Primer.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (body.detail != null) {
            Spacer(Modifier.height(2.dp))
            Text(body.detail, fontSize = 10.sp, color = Primer.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 校验 / 拉取行：中文前缀 + `[path]` + `[200]`（路径和状态码才是关键数据）。 */
@Composable
private fun ResourceView(body: LogBody.Resource) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(body.prefix, fontSize = 12.5.sp, color = Primer.TextPrimary)
            TokenChip(body.path, TintRole.DONE, fontSize = 10.sp, mono = true)
            TokenChip("${body.status}", statusRole(body.status), fontSize = 9.5.sp)
        }
        if (body.detail != null) {
            Spacer(Modifier.height(3.dp))
            Text(body.detail, fontSize = 10.5.sp, color = Primer.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 状态码 → 语义角色（2xx 绿 / 3xx 蓝 / 4xx 黄 / 5xx 红）。 */
private fun statusRole(status: Int): TintRole = when {
    status in 200..299 -> TintRole.SUCCESS
    status in 300..399 -> TintRole.ACCENT
    status in 400..499 -> TintRole.WARNING
    status >= 500 -> TintRole.DANGER
    else -> TintRole.NEUTRAL_SUBTLE
}

/** 账号复核的中文结论 → 语义角色（正常 / 失效 / 过期 / 未知）。 */
private fun requestStatusRole(status: String): TintRole = when {
    status.startsWith("正常") -> TintRole.SUCCESS
    status.contains("失效") || status.contains("无法连接") || status.contains("异常") -> TintRole.DANGER
    status.contains("过期") || status.contains("限流") || status.contains("可疑") -> TintRole.WARNING
    else -> TintRole.NEUTRAL_SUBTLE
}

/**
 * 关键数据的「方块标签」：**文字色的 14% 浅底 + 该文字色**（与 `TintChip` / `TintTag` 同一套浓度）。
 *
 * 为什么不把底做成实色：9sp 字压在同色实底上只有白字或浅字能读，而 4 枚标签一行时实色块会
 * 直接盖过正文；浅底 + 语义文字色既分得开，又不会让一屏变成色板。
 * [onClick] 给了才有水波纹（目前只有 tag 用它做「按 tag 筛选」）。
 */
@Composable
private fun TokenChip(
    text: String,
    role: TintRole,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.sp,
    mono: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val ink = role.textColor()
    Text(
        text,
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
        fontFamily = if (mono) FontFamily.Monospace else null,
        color = ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(role.color().copy(alpha = 0.14f))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    )
}

/** tag → 固定颜色：同一个 tag 每次都是同一色，换屏 / 重启也不变（按字符串哈希取）。 */
private val TAG_ROLE_CYCLE = listOf(TintRole.DONE, TintRole.SUCCESS, TintRole.WARNING, TintRole.ACCENT)

private fun tagTintRole(tag: String): TintRole =
    TAG_ROLE_CYCLE[(tag.hashCode() and 0x7fffffff) % TAG_ROLE_CYCLE.size]

/** 日志卡的卡面：与 `cardSurface` 同一套圆角 / 阴影，但允许按语义换成警告 / 危险底色。 */
@Composable
private fun Modifier.logCardSurface(tint: Color): Modifier =
    cardShadow(CardShadowLevel.Subtle, RoundedCornerShape(10.dp))
        .clip(RoundedCornerShape(10.dp))
        .background(tint)

private fun oneDecimal(v: Double): String = String.format(Locale.US, "%.1f", v)

// ───────────────────────────── 原始日志 ─────────────────────────────

/**
 * 原始日志：一张深/浅色代码卡里逐行渲染（等宽 + 行号），不再拼成一个巨大的 `Text`。
 *
 * 长行**自动换行**（不裁成「…」）：raw 档就是给排障看的，宁可一行占三行，也不要把栈 / 请求
 * 的尾巴裁掉。行号只在第一行，换行后的行不再缩进 —— 与 `branchbase.log` 的「一行一条」保持一致。
 */
@Composable
private fun RawList(entries: List<LogEntry>, modifier: Modifier = Modifier) {
    val lines = remember(entries) { entries.flatMap { logFileLines(it) } }
    Box(
        modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CodeSyntax.CodeBg)
            .border(0.5.dp, CodeSyntax.CardBorder, RoundedCornerShape(12.dp)),
    ) {
        if (lines.isEmpty()) {
            Text(
                stringResource(R.string.state_no_logs),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                lineHeight = 18.sp,
                modifier = Modifier.padding(14.dp),
            )
        } else {
            BranchbaseLazyColumn(Modifier.fillMaxSize().padding(vertical = 6.dp)) {
                itemsIndexed(lines) { index, line ->
                    RawLine(index + 1, line)
                }
            }
        }
    }
}

@Composable
private fun RawLine(number: Int, line: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
        // 行号对齐**第一行**的基线；长行换行后下面几行不再被行号挡着
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "$number",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            color = Primer.TextTertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(30.dp).padding(top = 2.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            line,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

// ───────────────────────────── 抽屉：筛选 ─────────────────────────────

/**
 * 筛选抽屉：`CardDrawer` + 弹簧分段控件（分类 / 级别 / 模块 tag）+ 高密度浮层行。
 *
 * 三个维度是**与**关系（与原页面一致）；计数显示的是全局总数，不是条件计数 ——
 * 抽屉是「这一维有谁」，不是「选完还剩谁」。清空日志放在抽屉最底部，带二次确认（就地展开，
 * 不在抽屉上再叠一个 Dialog —— 部分 ROM 上第二个 Dialog 会掉到遮罩后面）。
 */
@Composable
private fun LogFilterDrawer(
    total: Int,
    categoryCounts: Map<LogCategory, Int>,
    levelCounts: Map<LogLevel, Int>,
    tags: List<Map.Entry<String, Int>>,
    curCategory: LogCategory?,
    curLevel: LogLevel?,
    curTag: String?,
    onCategory: (LogCategory?) -> Unit,
    onLevel: (LogLevel?) -> Unit,
    onTag: (String?) -> Unit,
    onReset: () -> Unit,
    onClearLogs: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(LogDrawerTab.CATEGORY) }
    var confirmClear by remember { mutableStateOf(false) }

    CardDrawer(
        title = stringResource(R.string.label_filter),
        onDismiss = onDismiss,
        trailing = { close ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.action_reset),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onReset() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(4.dp))
                FloatingCardButton(
                    onClick = close,
                    shape = FloatCardShape,
                    level = CardShadowLevel.Subtle,
                    modifier = Modifier.height(28.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(stringResource(R.string.state_done), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.Blue500)
                }
            }
        },
    ) { close ->
        CardSegments(
            labels = listOf(
                stringResource(R.string.label_category),
                stringResource(R.string.label_level),
                stringResource(R.string.label_module_tag),
            ),
            selectedIndex = tab.ordinal,
            onSelect = { tab = LogDrawerTab.entries[it] },
        )
        Spacer(Modifier.height(6.dp))

        // 兜底滚动：tag 可能很多，抽屉不能长到顶掉标题与分段控件
        Box(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            AnimatedContent(
                targetState = tab,
                // 段与段之间是「同一张清单换了内容」：弹簧滑入 + 短暂淡出，
                // 与滑动胶囊一起读成「换了一格」，而不是整块被替换
                transitionSpec = {
                    (
                        fadeIn(tween(160)) +
                            slideInVertically(spring(dampingRatio = 0.72f, stiffness = 480f)) { it / 4 }
                        ) togetherWith fadeOut(tween(90))
                },
                label = "log-drawer-rows",
            ) { current ->
                Column(Modifier.fillMaxWidth()) {
                    when (current) {
                        LogDrawerTab.CATEGORY -> {
                            DrawerOptionRow(
                                label = stringResource(R.string.filter_all),
                                secondary = null,
                                count = total,
                                selected = curCategory == null,
                                onClick = { onCategory(null) },
                                leading = {
                                    TintChip(
                                        Icons.Filled.DoneAll,
                                        role = if (curCategory == null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                            LogCategory.entries.forEach { c ->
                                DrawerOptionRow(
                                    label = c.label,
                                    secondary = null,
                                    count = categoryCounts[c] ?: 0,
                                    selected = curCategory == c,
                                    onClick = { onCategory(c) },
                                    leading = {
                                        TintChip(
                                            categoryIcon.getValue(c),
                                            role = if (curCategory == c) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                            size = 22.dp,
                                            corner = 7.dp,
                                            iconSize = 13.dp,
                                        )
                                    },
                                )
                            }
                        }

                        LogDrawerTab.LEVEL -> {
                            DrawerOptionRow(
                                label = stringResource(R.string.filter_all_levels),
                                secondary = null,
                                count = total,
                                selected = curLevel == null,
                                onClick = { onLevel(null) },
                                leading = {
                                    TintChip(
                                        Icons.Filled.DoneAll,
                                        role = if (curLevel == null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                            LogLevel.entries.forEach { lv ->
                                DrawerOptionRow(
                                    label = lv.name,
                                    secondary = null,
                                    count = levelCounts[lv] ?: 0,
                                    selected = curLevel == lv,
                                    onClick = { onLevel(lv) },
                                    leading = {
                                        TintChip(
                                            levelIcon(lv),
                                            role = if (curLevel == lv) TintRole.ACCENT else levelRole(lv),
                                            size = 22.dp,
                                            corner = 7.dp,
                                            iconSize = 13.dp,
                                        )
                                    },
                                )
                            }
                        }

                        LogDrawerTab.TAG -> {
                            DrawerOptionRow(
                                label = stringResource(R.string.label_all_tags),
                                secondary = null,
                                count = total,
                                selected = curTag == null,
                                onClick = { onTag(null) },
                                leading = {
                                    TintChip(
                                        Icons.Filled.DoneAll,
                                        role = if (curTag == null) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                        size = 22.dp,
                                        corner = 7.dp,
                                        iconSize = 13.dp,
                                    )
                                },
                            )
                            tags.forEach { (tag, count) ->
                                DrawerOptionRow(
                                    label = tag,
                                    secondary = null,
                                    count = count,
                                    selected = curTag == tag,
                                    onClick = { onTag(tag) },
                                    leading = {
                                        TintChip(
                                            Icons.Filled.LocalOffer,
                                            role = if (curTag == tag) TintRole.ACCENT else TintRole.NEUTRAL_SUBTLE,
                                            size = 22.dp,
                                            corner = 7.dp,
                                            iconSize = 13.dp,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        ClearLogsRow(
            total = total,
            expanded = confirmClear,
            onExpand = { confirmClear = !confirmClear },
            onCancel = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                onClearLogs()
                close()
            },
        )
    }
}

/** 清空日志：危险语义的浮层行；展开后才出现说明与「取消 / 清空」。 */
@Composable
private fun ClearLogsRow(
    total: Int,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onExpand() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TintChip(Icons.Filled.Delete, TintRole.DANGER, size = 22.dp, corner = 7.dp, iconSize = 13.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.label_clear_log_list),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.DangerText,
                modifier = Modifier.weight(1f),
            )
            Text("$total", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Primer.TextTertiary)
        }
        AnimatedVisibility(visible = expanded, enter = revealEnter(), exit = revealExit()) {
            Column {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.note_clear_log_list), fontSize = 11.sp, lineHeight = 16.sp, color = Primer.TextTertiary)
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.action_cancel), fontSize = 12.sp, color = Primer.TextSecondary)
                    }
                    TextButton(onClick = onConfirm) {
                        Text(stringResource(R.string.action_clear), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Primer.DangerText)
                    }
                }
            }
        }
    }
}
