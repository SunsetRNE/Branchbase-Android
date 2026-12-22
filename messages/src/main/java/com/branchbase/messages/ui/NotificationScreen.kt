package com.branchbase.messages.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.branchbase.core.optNonNullString
import com.branchbase.messages.MessageKeys
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifCategory
import com.branchbase.messages.model.NotifFocus
import com.branchbase.messages.model.NotifFold
import com.branchbase.messages.model.NotifLayout
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.NotifListSource
import com.branchbase.messages.model.NotifRange
import com.branchbase.messages.model.NotifSort
import com.branchbase.messages.model.NotifTarget
import com.branchbase.messages.model.Notification
import com.branchbase.messages.model.collapseCiRuns
import com.branchbase.messages.model.matchesAnyFocus
import com.branchbase.messages.model.matchesFocus
import com.branchbase.messages.model.matchesList
import com.branchbase.messages.model.needsPrMeta
import com.branchbase.messages.model.notifListPath
import com.branchbase.messages.model.parseCheckSuiteTitle
import com.branchbase.messages.model.parseNotifications
import com.branchbase.messages.model.parseSearchItems
import com.branchbase.messages.model.resolveTarget
import com.branchbase.messages.model.rowsForLayout
import com.branchbase.messages.model.searchQuery
import com.branchbase.messages.model.source
import com.branchbase.messages.mutation.NotifMutation
import com.branchbase.messages.preview.NotificationPreview
import com.branchbase.messages.review.NotifPrMeta
import com.branchbase.messages.review.NotifPrRef
import com.branchbase.messages.review.NotifReviewStage
import com.branchbase.messages.review.NotifThreadScan
import com.branchbase.messages.review.prRefsOf
import com.branchbase.messages.review.stageOf
import com.branchbase.messages.review.waitingOnMe
import com.branchbase.messages.source.FetchSource
import com.branchbase.messages.source.MessageSources
import com.branchbase.messages.state.ArchivedThread
import com.branchbase.messages.state.NotifFilterStore
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.theme.color
import com.branchbase.theme.textColor
import com.branchbase.uikit.PageHeaderScaffold
import com.branchbase.uikit.RoundCountBadge
import com.branchbase.uikit.TintTag
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.loading.BranchPullToRefresh
import com.branchbase.uikit.loading.BranchRefreshIndicator
import com.branchbase.uikit.loading.WaitingGlyph
import com.branchbase.uikit.loading.rememberBranchPullToRefreshState
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ProvideShimmer
import com.branchbase.uikit.theme.rememberPressFeedback
import com.branchbase.uikit.theme.revealEnter
import com.branchbase.uikit.theme.revealExit
import com.branchbase.uikit.theme.skeletonBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 消息（通知收件箱）页。
 *
 * ## 这一版改了什么
 *
 * **① 入口收进「三语义图标动作条 + 筛选抽屉」（1.4.99 风格统一）**
 *
 * 退回一版：上一版用右下角悬浮球 + 锚定弹窗承载全部筛选维度，球与面板之间靠一枚 45° 小箭头
 * 互相指认，而列表被它们反复遮挡。现在改用全 App 已经收敛的原语重建：
 *
 * - 标题行右侧**三枚纯图标按钮**（筛选 / 刷新 / 已读，[NotifActionRow]；点击做动作、长按出提示气泡），
 *   图标牌与仓库页「星标 / 复刻 / 关注」同源 → 悬浮球删除；
 * - 点「筛选」升起 `CardDrawer` 抽屉（[NotifFilterDrawer]），里面是
 *   `CardSegments` 分段弹簧控件 + 搜索卡 + 方块标签 + 高密度浮层行；
 * - 搜索（标题 / 仓库名）常驻抽屉顶部，改一个字列表就变（只过滤**渲染**，不过滤操作口径）；
 * - 列表行从「行 + 分隔线」改成**浮层卡**（`cardSurface`，12dp 圆角 / 3dp 卡距）。
 *
 * 保留的设计：每行左侧那条**未读竖条**与右滑「✓ 已读」（用户明确要求，见 [NotificationRow]）。
 *
 * **② 卡片长按补全为完整状态机**
 * | 手势 | 普通态 | 多选态 |
 * |---|---|---|
 * | 轻点 | 本地标已读 → 远端 PATCH → 深链接跳转 | 切换选中 |
 * | 右滑 | 标记已读、原地复位、不跳转 | 禁用（避免批量时误触） |
 * | 长按 | 触觉 + **快捷动作面板**（含「多选」入口） | **锚点 → 当前行区间选中** |
 * | 长按后拖动 | —— | **刷选**：划过即选中 |
 * | 点分组头 | 展开 / 收起 | 整组选中 / 取消（半选显示横杠） |
 *
 * **③ 预渲染 / 预加载提前到首页阶段**
 * 首帧同步读取 `sources.snapshot`（首页渲染时已由 [MessageSources] 填好），
 * 因此进入本页**没有骨架屏这一帧**；网络回源在后台进行（超过 150ms 才在列表顶部撑开一道间隙、给一枚分支字形指示器，
 * 与下拉刷新共用同一个指示器，见 `hintActive`）。
 *
 * **④ 列表重绘（1.0.76）：CI 通知折叠 + 卡片盒改行形态**
 * 真机上连着 8 条 `Build workflow run failed for main branch`（同仓库 / 同分支 / 同一天，
 * 标题逐字相同），逐条渲染就是一屏一模一样的行 —— 与动态页「30 条里 28 条是 PushEvent」
 * 同一个问题，因此口径照抄那边的 `collapsePushes`，纯函数在 [collapseCiRuns]。
 * 同时把「卡片盒」改成「行 + 1dp 分隔线」（浅色板里 canvas 与 canvasSubtle 都是纯白，
 * 卡片只靠灰边撑着），原因标签只在 [Notification.reasonHighSignal] 时渲染。
 * 设计依据：`docs/specs/screens-design.md` §3、`docs/archive/VERSION-NOTES-1.x.md` 的 `### 1.0.76`。
 *
 * 数据读取走本模块的消息守护（[MessageSources]：401 按账号单飞续期后重试一次、过期兜底、每轮一行日志），
 * 未新增读接口；M4 起安全告警 / run 解析 / 四种写操作也在模块里。
 *
 * ## M6：整页搬进 `:messages`（versionCode 513）
 *
 * 页面、页面上的乐观更新 / 回滚状态机、三个加载入口、多选态一起搬进来。三个加载入口的**调用路径**
 * 由壳薄封装改指向模块的 L1（`sources.fetch` / `sources.cache.stale`），**策略一个字没动**。
 * 壳只提供它才知道的东西：[NotifPageHost]（返回键链路、重新可见、系统通知横幅、两行日志）、
 * [MessageSources] 与筛选任务那份 [MessagePrefs]（落在壳的设置偏好）、显示模式（[layout] / [onLayout]）
 * 与悬浮栏让位高度（[barReserved]）。壳的薄封装是 `ui/notification/NotificationScreenShell.kt`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen(
    sessionJson: String,
    onOpenTarget: (NotifTarget) -> Unit,
    onUnreadCountChange: (Int) -> Unit,
    /** 消息的取数 / 本地状态 / 写操作（壳只建一个实例）。 */
    sources: MessageSources,
    /** 筛选任务（`notif_filters:<账号>` / `notif_views:<账号>`）落的那份偏好；与已读 / 归档的 `notif_state` 不是同一份。 */
    filterPrefs: MessagePrefs,
    /** 通知显示模式（壳的 `NotifLayoutRuntime` 是单一真源：消息页抽屉与「设置 → 通知」两个入口）。 */
    layout: NotifLayout,
    onLayout: (NotifLayout) -> Unit,
    /** 悬浮玻璃栏的让位高度（占位形态下为 0）：贴底浮动件与列表尾部按它让位。 */
    barReserved: Dp,
    host: NotifPageHost,
    /** 外部请求应用轨道上的某个列表（首页「我的工作」跳进来）；`null` = 没有请求。 */
    requestedList: NotifListRequest? = null,
) {
    val logged = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!logged.value) {
            logged.value = true
            host.logUi("进入消息页")
        }
    }

    /**
     * 账号桶键：`host|login`。
     *
     * 抽屉里的筛选口径按它分桶（见 [NotifFilterStore]）—— 同一个人可能在同一个 host 上登多个账号，
     * 也可能一个账号挂在不同 host（github.com / GHE），两者任一不同就是「另一个人在看」，
     * 沿用上一份筛选会让人以为消息丢了。
     */
    val accountKey = remember(sessionJson) {
        runCatching {
            val root = org.json.JSONObject(sessionJson)
            val h = root.optNonNullString("host", "github.com").ifBlank { "github.com" }
            val login = root.optJSONObject("user")?.optNonNullString("login").orEmpty()
            "$h|$login"
        }.getOrDefault("github.com|")
    }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // 共享键的解析器：回调里（非组合期）按 Context 解析文案要靠它，所以在这里捕获进闭包。
    val strings = LocalNotifStrings.current
    // 评审富化 / 未解决讨论的缓存按**账号**分桶（thread id 在不同账号之间会撞）。
    val storeAccount = sources.session.accountKey

    // ── 首帧：同步吃快照（③ 的落点）──
    // 有快照 = 直接进 Content，不经过 Loading，因此不会闪一帧骨架
    val fromSnapshot = remember { sources.snapshot.isFresh() && sources.snapshot.value.isNotEmpty() }
    var items by remember { mutableStateOf(if (fromSnapshot) sources.snapshot.value else emptyList()) }
    var loadState by remember { mutableStateOf(if (fromSnapshot) LoadState.Content else LoadState.Loading) }
    var refreshing by remember { mutableStateOf(false) }
    /** 有内容在手时的后台回源（首帧快照直出 / 切回页面重新校验）：列表照常显示，顶部间隙里的指示器自己出现（见 [hintActive]）。 */
    var revalidating by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf(if (fromSnapshot) sources.snapshot.value.lastOrNull()?.updatedAt else null) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(fromSnapshot && sources.snapshot.value.size >= 50) }

    // ── 筛选 / 视图维度（全部由「筛选与视图」抽屉驱动）──
    // 初值取**该账号**上一次的口径（[NotifFilterStore]）：换账号/重启后仍是「我上次怎么看的」，
    // 不会再出现「切到 B 号结果列表一片空」（A 号的类型筛选被继承过来）。
    val savedFilters = remember(accountKey) { NotifFilterStore.load(filterPrefs, accountKey) }
    var category by remember(accountKey) { mutableStateOf(savedFilters.category) }
    /** 关注点（与分类正交的多选并集，空集 = 不筛）。 */
    var focus by remember(accountKey) { mutableStateOf(savedFilters.focus) }
    var types by remember(accountKey) { mutableStateOf(savedFilters.types) }
    /**
     * 顶栏「扩展常驻槽」上应用中的功能列表：**自带判定**，与抽屉里的参数是两层
     * （列表判定 ∧ 分类 ∧ 参数 同时成立），`null` = 没有应用。
     */
    var appliedList by remember(accountKey) { mutableStateOf(savedFilters.list) }
    /** 存下的待办任务（同一账号桶）。 */
    var tasks by remember(accountKey) { mutableStateOf(NotifFilterStore.tasks(filterPrefs, accountKey)) }
    /** 轨道上应用中的**待办任务**的名字；与 [appliedList] 互斥。存的任务已被删掉时回落成「没有应用」。 */
    var appliedTask by remember(accountKey) {
        mutableStateOf(savedFilters.task?.takeIf { n -> NotifFilterStore.tasks(filterPrefs, accountKey).any { it.name == n } })
    }
    /** 轨道按钮展开中（全部列表图标露出）；应用某个列表后自动收起。 */
    var railOpen by remember { mutableStateOf(false) }
    /** 正在改名的任务（轨道上长按 → 改名）；null = 没有弹窗。 */
    var renamingTask by remember { mutableStateOf<String?>(null) }
    // 显示模式的**单一真源**在壳（`NotifLayoutRuntime`）：设置 → 通知 那个入口也在写同一份，
    // 各页各持一份 `remember { readNotifLayout() }` 的话，在设置页改成「平铺」后退回这里
    // 仍是旧布局 —— 用户看到的是「选了平铺，列表还是按仓库分组」。这里只收 [layout] / [onLayout]。
    /**
     * 标签 / 里程碑筛选：**只存在当前会话**，不进 [NotifFilterStore]。
     *
     * 候选值来自「当前富化到的 PR」，本身是随页面滚动的动态集合；持久化它会在下次进来时
     * 指向一个还没核对到的标签 —— 列表空得像坏了，而用户什么都没做。
     */
    var labelFilter by remember { mutableStateOf<Set<String>>(emptySet()) }
    var milestoneFilter by remember { mutableStateOf<String?>(null) }
    var range by remember(accountKey) { mutableStateOf(savedFilters.range) }
    var sort by remember(accountKey) { mutableStateOf(savedFilters.sort) }

    // 落盘：任何一维变化都写回**当前账号**那一桶。用 LaunchedEffect 而不是在每个 setter 里写，
    // 是因为写入点有 6 处（抽屉各段 + 重置），分散写迟早漏一处。
    // 首次组合也会写一次 —— 等于「第一次进入时把默认值记下来」，无害。
    LaunchedEffect(accountKey, category, focus, types, range, sort, appliedList, appliedTask) {
        NotifFilterStore.save(
            filterPrefs,
            accountKey,
            NotifFilterStore.State(
                category = category,
                focus = focus,
                types = types,
                range = range,
                sort = sort,
                list = appliedList,
                task = appliedTask,
            ),
        )
    }
    /**
     * 「我的评审」富化结果（threadId → meta）。
     *
     * 只对**当前可见的 PR 行**按批拉取（[prRefsOf] + [fetchPrMeta]），TTL 90s、失败退避 5 分钟。
     * 没拿到的 thread 在这里**没有条目**，上层按 `NotifReviewStage.UNKNOWN` 处理 ——
     * 绝不能用「默认没在等我」去补空，否则「没核对完」会显示成「没有待办」。
     */
    var prMeta by remember(accountKey) { mutableStateOf(sources.prMetaStore.snapshot(storeAccount)) }

    /**
     * 「未解决讨论」扫描结果（按需：只有选中该关注点之后才扫，TTL 5 分钟）。
     *
     * 与 [prMeta] 分开存：它的成本高一个量级，生命周期也不同（评审状态 90 秒就会变，
     * resolved 状态几分钟不变），各自一条缓存与退避。
     */
    var threadScans by remember(accountKey) { mutableStateOf(sources.prMetaStore.threadScansSnapshot(storeAccount)) }
    var drawerOpen by remember { mutableStateOf(false) }
    /**
     * 列表内的搜索词（标题 / 仓库名本地过滤）。
     *
     * 只作用在**渲染层**（[listRows]），不进 [rows]：`rows` 还驱动批量动作、区间选择与
     * 「全部已读」的本地回滚口径 —— 若搜索也把它们筛掉，「已读」会只标中搜索结果，
     * 而服务端接口是整表清空，两边对不上。搜索是「看得更少」，不是「操作得更少」。
     */
    var query by remember { mutableStateOf("") }

    // 从外面跳进来 = 用户明确要看这个列表：应用它（与点轨道图标同一条路），并收起轨道与抽屉。
    // 键是 `seq` 而不是 `list`：消息页是 Tab 保活的，同一个列表连点两次也要重新应用。
    LaunchedEffect(requestedList?.seq) {
        val request = requestedList ?: return@LaunchedEffect
        appliedList = request.list
        appliedTask = null
        railOpen = false
        drawerOpen = false
    }
    /**
     * 服务端口径的「我参与的」列表（`/notifications?participating=true`）。
     *
     * 它和首屏列表是**两份不同查询**（键不同、服务端过滤条件不同），因此单独存一份，
     * 切回其它分类时不重新请求；为 null 表示还没拉过（此时先用客户端近似口径兜底，避免白屏）。
     */
    var participatingItems by remember { mutableStateOf<List<Notification>?>(null) }
    /** 轨道上「搜索源」列表（过往 PR / 过往历史 Issue）的行，按列表分桶；没有条目 = 还没取过。 */
    var searchRows by remember(accountKey) { mutableStateOf<Map<NotifList, List<Notification>>>(emptyMap()) }
    /** 搜索源列表的三态（加载中 / 失败 / 有数据），按列表分桶。 */
    var searchStates by remember(accountKey) { mutableStateOf<Map<NotifList, LoadState>>(emptyMap()) }
    var participatingLoading by remember { mutableStateOf(false) }
    val expandedGroups = remember { mutableStateOf(setOf<String>()) }

    // ── 本地归档（「已完成」分类；「过往 Issue」已改走远端搜索）──
    var archiveVersion by remember { mutableStateOf(0) }
    val archive = remember(archiveVersion) { sources.archive.entries() }
    val doneIds = remember(archive) { archive.filter { it.isDone }.map { it.id }.toSet() }

    // ── 本地「已丢弃」（见 NotifDiscard：不再出现在任何分类；远端在撤销窗口结束后标记为 done）──
    var discardVersion by remember { mutableStateOf(0) }
    val discardedIds = remember(discardVersion) { sources.discard.ids() }
    /**
     * 已丢弃、但**还没写远端**的 thread id：撤销窗口结束后统一在 GitHub 标记为 done。
     *
     * 为什么不在丢弃当下就写：`DELETE /notifications/threads/{id}` 在 GitHub 侧没有反向操作，
     * 而丢弃有 5 秒撤销 —— 当下就写，「撤销」就成了假承诺（卡片本地回来了，下次刷新又被远端收走）。
     */
    val pendingRemoteDone = remember { ArrayDeque<String>() }

    // ── 多选状态机 ──
    // 只以「选中集合」为状态本身，进入/退出都由它推导，避免两个状态不同步
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var anchorId by remember { mutableStateOf<String?>(null) }
    var bulkRunning by remember { mutableStateOf(false) }
    // 批次代次：只增不减。批量是「远端逐条写」的长任务，用户完全可能在它跑完前退出多选、
    // 甚至重新选一批再点一次；收尾逻辑靠它分辨「我是不是最新一批」，见 [runBulk]。
    var bulkSeq by remember { mutableStateOf(0) }
    var sheetTarget by remember { mutableStateOf<Notification?>(null) }
    var undo by remember { mutableStateOf<UndoState?>(null) }

    // issue/PR 内容预览：threadId → 最新评论（作者 + 正文），见 `:messages` 的 `preview/NotificationPreviewLoader.kt`。
    // 首页阶段的预取已经把首屏预览填进快照，这里只补增量。
    var previews by remember { mutableStateOf(sources.snapshot.previewMap) }

    // ── 可见数据（**按数据键重算，不随每次重组重算**，review #4 P1-9a）──
    // ⚠️ 从这里到 [categoryCounts] 这一整段必须在 [markReadRemote] / [runBulk] 等函数**之前**：
    //    Kotlin 的局部变量不能被声明在它上面的函数前向引用，而那些函数要读 [rows]
    //    （折叠行代表 N 条，写远端必须打散）。
    //
    // 计算顺序固定为「分类基准 → 类型/时间维度 → 排序 → 折叠」，每段各自独立、可分别解释；
    // 之前是「先按类型/时间过滤再各分类各写一遍」，加一个分类就要复制一遍过滤逻辑。
    //
    // ⚠️ 有几处 `remember` 必须带 key：`doneItems` / `doneIds` / `discardedIds` 是
    // `remember(archiveVersion / discardVersion)` 的**普通值**（不是 State），闭包会把它们
    // **按值**捕获；归档 / 丢弃后不重建 derivedState，它们就会一直用旧集合（丢弃完列表不消失）。
    // 所以这一类按 `archiveVersion` / `discardVersion` 重建；依赖它们的下游 derived 再按
    // 上游 derived 重建（`remember(categoryBaseState)` / `remember(dimensionedState)` 等）。
    //
    // 为什么用 `derivedStateOf` 而不是 `remember(keys)`：这些计算的输入是
    // `List<Notification>`（data class，带 ImageVector），`remember(keys)` 每次重组都要做
    // 一遍**结构比较**，几百条时比较本身就不比重新过滤便宜；`derivedStateOf` 只订阅
    // 「读到的快照状态」，状态没写就不重算，也不做值比较。
    //
    // 时钟：范围筛选的「现在」取**重算那一刻**的时间。7 天 / 30 天是粗粒度口径，
    // 页面停留期间不需要跟着秒走（原来每次重组都换一个 now，同一份列表在两个组合里
    // 可能得出不同结果，反而更难解释）。
    // 归档条目还原成与网络同构的行；「已丢弃」的在 [notifCategoryBase] 里统一滤掉
    val doneItems = remember(archive) { archive.filter { it.isDone }.map { it.toNotification() } }

    /** 本地归档里处理过的 Issue / PR，按时间倒序（目前没有轨道列表用它：「过往 Issue」已改走搜索）。 */
    val archiveRows = remember(archive, discardedIds) {
        archive.filter { it.isIssueLike && it.id !in discardedIds }
            .sortedByDescending { it.updatedAtMs }
            .map { it.toNotification() }
    }

    /**
     * 主列表换成「另一套数据源」时的内容；`null` = 普通消息列表。
     *
     * 归档（`ARCHIVE`）与搜索（`SEARCH`）的抽屉分类与参数都不参与；行上只有「打开」，
     * 归档多一个「恢复未读」。
     */
    val altList: NotifList? = appliedList?.takeIf { it.source != NotifListSource.INBOX }
    val altRows: List<Notification>? = when (val list = appliedList) {
        null -> null
        else -> when (list.source) {
            NotifListSource.ARCHIVE -> archiveRows
            NotifListSource.SEARCH -> searchRows[list]
            NotifListSource.INBOX -> null
        }
    }
    val altState: LoadState = when (val list = appliedList) {
        null -> LoadState.Content
        else -> when (list.source) {
            NotifListSource.SEARCH -> searchStates[list] ?: LoadState.Loading
            NotifListSource.ARCHIVE, NotifListSource.INBOX -> LoadState.Content
        }
    }

    /** 分类基准（纯函数 `notifCategoryBase`：三条本地覆盖 × 四个分类的矩阵有单测钉住）。 */
    val categoryBaseState = remember(archiveVersion, discardVersion) {
        derivedStateOf {
            notifCategoryBase(
                category = category,
                items = items,
                doneItems = doneItems,
                participatingItems = participatingItems,
                doneIds = doneIds,
                discardedIds = discardedIds,
            )
        }
    }

    /** 轨道列表 / 类型 / 时间 / 关注点 / 标签 / 里程碑过滤后的可见列表（未排序）。 */
    val dimensionedState = remember(categoryBaseState) {
        derivedStateOf {
            val cutoff = range.maxAgeMs?.let { System.currentTimeMillis() - it }
            categoryBaseState.value.filter {
                matchesFilters(it, appliedList, focus, prMeta, threadScans, labelFilter, milestoneFilter, types, cutoff)
            }
        }
    }
    val dimensioned = dimensionedState.value

    /**
     * 渲染用的行：排序后按显示模式收口（[rowsForLayout]）—— 三种分组模式把「同一仓库 + 同一工作流 +
     * 同一分支 + 同一天」的**相邻** CI 通知折成一行（[collapseCiRuns]）；**平铺模式完全平铺**，
     * 一条通知一行，不折。
     *
     * ⚠️ `layout` 必须进 `remember` 的 key：它是普通参数（不是 State），`derivedStateOf` 不会跟踪它；
     *    只按 `dimensionedState` 记的话，在抽屉里从「按仓库分组」切到「平铺」后这个 derived 仍是
     *    旧闭包，列表还是折叠的 —— 用户看到的就是「选了平铺，列表没变」。
     *
     * ⚠️ 位置有要求：必须在 [markReadRemote] / [runBulk] 这些函数**之前**声明 ——
     * 它们要读 [rows]（折叠行代表 N 条，写远端必须打散），而局部变量不能被前向引用。
     */
    val rowsState = remember(dimensionedState, layout) {
        derivedStateOf { rowsForLayout(sortedNotifications(dimensionedState.value, sort, prMeta), layout) }
    }
    val rows = rowsState.value

    /**
     * 搜索后的**渲染行**：`query` 非空时按「标题 / 仓库名」本地过滤（不区分大小写）。
     *
     * 与 [rows] 分开的理由见 `query` 的注释：搜索只改变「看见什么」，不改变
     * 「操作覆盖哪些行」。区间选择 / 刷选 / 全选都跟着 [listRows] 走（用户看得到的才可选），
     * 而批量写远端与「全部已读」的本地回滚仍按 [rows]。
     */
    val listRowsState = remember(rowsState) {
        derivedStateOf {
            val q = query.trim()
            val all = rowsState.value
            if (q.isEmpty()) all
            else all.filter { n ->
                n.title.contains(q, ignoreCase = true) ||
                    n.repoFullName.contains(q, ignoreCase = true)
            }
        }
    }
    val listRows = listRowsState.value

    /** 渲染行的 id 串：同时是「补拉评审状态 / 未解决讨论」的 effect key（稳定实例，免每次重组重算）。 */
    val listRowIdsState = remember(listRowsState) { derivedStateOf { listRowsState.value.map { it.id } } }
    val listRowIds = listRowIdsState.value

    /** 「未丢弃 / 未归档」的收件箱（未读徽标的口径）。 */
    val liveItemsState = remember(archiveVersion, discardVersion) {
        derivedStateOf { items.filterNot { it.id in doneIds || it.id in discardedIds } }
    }
    val liveItems = liveItemsState.value

    /**
     * 已展开的折叠行 key（取 [Notification.allIds] 的首个 id）。
     *
     * 默认收起：这一屏的噪点正是「8 条一模一样的行」，默认铺开等于没折。
     * 展开态是**一次浏览动作**，不是用户设置，因此不进 [NotifReadStore] 那类持久层。
     *
     * 平铺模式下没有折叠行（见 [rowsForLayout]），这份状态用不上；切回分组模式时它仍在。
     */
    var foldExpanded by remember { mutableStateOf(setOf<String>()) }

    /**
     * 当前**可见**的 id 集合（渲染口径），以及收敛后的选中集合。
     *
     * 为什么要收敛：`selectedIds` 是「用户点过的 id」，而列表会因为换分类 / 类型 / 时间范围 /
     * 下拉刷新 / 「完成」归档而换一批条目。若直接用 `selectedIds`：
     * - 「全选」判断 `selectedIds.size >= visible.size` 会失真（集合里混着看不见的 id）；
     * - 批量操作（已读 / 完成 / 静音 / 复制链接）会作用到**屏幕上根本看不到**的条目。
     * 所以对外一律用 [selected]（= 选中集合 ∩ 可见集合），`selectedIds` 只作为原始记录保留。
     *
     * ⚠️ 这里的口径是**行**：折叠行只贡献一个 id（代表那条），因为用户看到的就是一行。
     * 但「写远端」必须打散成组内全部 id —— 见 [Notification.allIds] 与 [markReadRemote]。
     */
    // ── 富化：只为「当前可见的 PR 行」补评审状态 ──
    // 换账号先清缓存：store 是进程内单例，不带账号维度，不清的话会把 A 号的评审状态挂到 B 号。
    LaunchedEffect(accountKey) {
        sources.prMetaStore.clear(storeAccount)
        prMeta = emptyMap()
    }
    /**
     * 富化的**底**：只套用不依赖富化结果的轴（见 [matchesEnrichBase]）。
     *
     * 不能直接用可见行（`listRows`）：轨道列表「待我审查 PR」与关注点「待我审批 / 未解决讨论」、
     * 标签 / 里程碑的判据都要先拿到富化结果，而富化只给可见行拉 —— 「没核对 → 不匹配 → 不可见 →
     * 不去核对」会死锁，列表永远空。`listRowIds` 仍是渲染与多选的口径，这里只换「去核对谁」。
     */
    val enrichRowsState = remember(categoryBaseState) {
        derivedStateOf {
            val cutoff = range.maxAgeMs?.let { System.currentTimeMillis() - it }
            categoryBaseState.value.filter { matchesEnrichBase(it, appliedList, focus, types, cutoff, query) }
        }
    }
    val enrichRows = enrichRowsState.value
    val enrichRowIdsState = remember(enrichRowsState) { derivedStateOf { enrichRowsState.value.map { it.id } } }
    val enrichRowIds = enrichRowIdsState.value
    // 底变化时补拉：`enrichRowIds` 作为 key（滚动 / 筛选 / 下拉刷新都会变），
    // TTL 与失败退避都在 [NotifPrMetaStore] 里，所以这里不必自己做节流。
    LaunchedEffect(accountKey, enrichRowIds) {
        val refs = prRefsOf(enrichRows).filter { sources.prMetaStore.needsFetch(storeAccount, it.threadId, System.currentTimeMillis()) }
        if (refs.isEmpty()) return@LaunchedEffect
        sources.fetchPrMeta(refs)
        prMeta = sources.prMetaStore.snapshot(storeAccount)
    }

    // ── 未解决讨论：**按需**扫描（只有选中该关注点才发起；TTL 5 分钟、失败退避 10 分钟）──
    LaunchedEffect(accountKey, focus.contains(NotifFocus.UNRESOLVED), enrichRowIds) {
        if (!focus.contains(NotifFocus.UNRESOLVED)) return@LaunchedEffect
        val refs = prRefsOf(enrichRows).filter { sources.prMetaStore.needsThreadScan(storeAccount, it.threadId, System.currentTimeMillis()) }
        if (refs.isEmpty()) return@LaunchedEffect
        sources.fetchThreadScans(refs)
        threadScans = sources.prMetaStore.threadScansSnapshot(storeAccount)
    }

    val visibleIds = remember(listRowIds) { listRowIds.toSet() }
    val selected = remember(selectedIds, visibleIds) { effectiveSelection(selectedIds, visibleIds) }
    val allVisibleSelected = isAllVisibleSelected(selectedIds, visibleIds)

    // 渲染顺序（区间 / 刷选依赖它）：与 [NotificationList] 的分组顺序保持一致
    val renderOrder = remember(listRows, layout) { renderOrderIds(listRows, layout) }

    // 未读数上报（驱动底部导航 badge）：始终基于「全部」列表，不受当前筛选与折叠影响。
    // 按**行**数而不是条数：折叠行在屏幕上就是一个未读点，报 8 会让底部徽标与眼睛看到的对不上。
    //
    // ⚠️ 语义见 [unreadRowCount]：折叠行只要**组内有任意一条未读**就算一个未读点。
    //    先筛未读再折叠是错的 —— 组里已读的那几条被抽走后组不再成立，于是「8 条折成 1 行」
    //    在这里退回 3 行，屏幕上明明只有一个点、徽标却报 3。
    val unread = unreadRowCount(liveItems)
    LaunchedEffect(unread) { onUnreadCountChange(unread) }

    val allTypes = remember(items.map { it.subjectType }) {
        items.map { it.subjectType }.distinct().filter { it.isNotBlank() }
    }
    /**
     * 类型计数的底：套用列表 / 关注点 / 标签 / 里程碑 / 时间，**不套用类型自己**。
     *
     * 套了自己的话，勾上「PR」之后其余类型会全部变成 0（口径同关注点计数那条）。
     */
    val typeCountBaseState = remember(categoryBaseState) {
        derivedStateOf {
            val cutoff = range.maxAgeMs?.let { System.currentTimeMillis() - it }
            categoryBaseState.value.filter {
                matchesFiltersExceptType(it, appliedList, focus, prMeta, threadScans, labelFilter, milestoneFilter, cutoff)
            }
        }
    }
    val typeCounts = remember(typeCountBaseState.value) {
        typeCountBaseState.value.groupingBy { it.subjectType }.eachCount()
    }

    // 计数与列表走**同一个**判定（[matchesFilters]）：各写一遍过滤是这个页面出过 bug 的地方
    // （已丢弃的条目若只从列表里滤掉、没从计数里滤掉，面板上就会出现「全部 12」但只有 11 行）。
    /** 分类计数：套用**另外几条轴**（轨道列表 / 关注点 / 标签 / 里程碑 / 类型 / 时间），与列表里看到的条数一致 */
    val categoryCountsState = remember(archiveVersion, discardVersion) {
        derivedStateOf {
            val cutoff = range.maxAgeMs?.let { System.currentTimeMillis() - it }
            NotifCategory.entries.associateWith { c ->
                notifCategoryBase(c, items, doneItems, participatingItems, doneIds, discardedIds)
                    .count {
                        matchesFilters(it, appliedList, focus, prMeta, threadScans, labelFilter, milestoneFilter, types, cutoff)
                    }
            }
        }
    }
    val categoryCounts = categoryCountsState.value

    /** 标签候选：取自当前已富化的 PR，按出现次数取前 12 个（再多就不是「筛」而是「翻」了） */
    val availableLabels = remember(prMeta) {
        prMeta.values.flatMap { it.labels }.groupingBy { it.name }.eachCount()
            .entries.sortedByDescending { it.value }.take(12).map { it.key }
    }

    /** 里程碑候选：同理，取前 8 个 */
    val availableMilestones = remember(prMeta) {
        prMeta.values.mapNotNull { it.milestone }.distinct().take(8)
    }

    /**
     * 关注点计数的底：只套用列表 / 类型 / 时间，**不套用关注点自己**。
     *
     * 套了自己的话，勾上「CI」之后其余五个的计数会全部变成 0（因为并集里只剩 CI 的那些），
     * 读起来像「别的关注点没有消息」，而用户其实只是还没取消 CI。
     */
    val focusCountBaseState = remember(categoryBaseState) {
        derivedStateOf {
            val cutoff = range.maxAgeMs?.let { System.currentTimeMillis() - it }
            categoryBaseState.value.filter { matchesTypeAndTime(it, appliedList, prMeta, types, cutoff) }
        }
    }
    val focusCountBase = focusCountBaseState.value

    /** 关注点在**当前分类**下的条数（口径同上面的分类计数说明） */
    val focusCounts = remember(focusCountBase, prMeta, threadScans) {
        NotifFocus.entries.associateWith { f ->
            focusCountBase.count { matchesFocus(it, f, prMeta[it.id], threadScans[it.id]?.unresolved) }
        }
    }

    /**
     * 「待我审批」的计数是否**已核对完**（该口径下所有 PR 行都拿到了 meta）。
     *
     * 没核对完时 chip 不显示数字：富化是异步的，显示 `0` 就等于说「你没有待审的 PR」，
     * 而这正是这个功能最不该撒的谎。
     */
    val reviewCountKnown = remember(focusCountBase, prMeta) {
        focusCountBase
            .filter { it.subjectType == "PullRequest" && it.targetNumber != null }
            .all { prMeta[it.id] != null }
    }

    /** 「未解决讨论」：该口径下的 PR 行是否都扫过了 */
    val unresolvedCountKnown = remember(focusCountBase, threadScans) {
        focusCountBase
            .filter { it.subjectType == "PullRequest" && it.targetNumber != null }
            .all { threadScans[it.id] != null }
    }

    /**
     * 计数可信的关注点集合。chip 只有在这里面才显示数字 ——
     * 富化/扫描都是异步的，`0` 必须能区分「确实没有」与「还没核对完」。
     */
    val countsKnown = remember(reviewCountKnown, unresolvedCountKnown) {
        buildSet {
            if (reviewCountKnown) add(NotifFocus.REVIEW)
            if (unresolvedCountKnown) add(NotifFocus.UNRESOLVED)
        }
    }

    /** 用户选中了「未解决讨论」，且还有 PR 没扫完 —— 列表要显示「正在核对」而不是「没有」 */
    val scanningThreads = focus.contains(NotifFocus.UNRESOLVED) && !unresolvedCountKnown

    /**
     * 轨道列表「待我审查 PR」还没核对完（这一屏还有 PR 行没拿到评审状态）。
     *
     * 与 [scanningThreads] 同一条纪律：富化是异步的，列表空着的时候说「没有」等于撒谎。
     */
    val verifyingReview = appliedList == NotifList.REVIEW_PR &&
        enrichRows.any { it.subjectType == "PullRequest" && it.targetNumber != null && prMeta[it.id] == null }

    val listState = rememberLazyListState()

    /** 下拉刷新指示器的状态（[BranchPullToRefresh] 与 [BranchRefreshIndicator] 共用一份）。 */
    val pullState = rememberBranchPullToRefreshState()

    /**
     * 后台回源的指示器开关：延迟 [HINT_DELAY_MS] 才出现（缓存秒回时不闪）、至少停留 [HINT_MIN_MS]（回源很快时也不闪）。
     *
     * 出现时与下拉刷新**共用同一个指示器** —— `BranchPullToRefresh` 的 `isRefreshing` 为真就把间隙撑到保持高度，
     * 所以「首帧直出、后台正在回源」不再是一行文字提示，而是列表顶部间隙里那枚正在走的分支字形。
     */
    var hintActive by remember { mutableStateOf(false) }
    LaunchedEffect(revalidating) {
        if (revalidating) {
            delay(HINT_DELAY_MS)
            hintActive = true
        } else {
            if (hintActive) delay(HINT_MIN_MS)
            hintActive = false
        }
    }

    /** 远端结果 + 本地已读覆盖（唯一入口，保证「已读」口径只有一份） */
    fun applyRemote(list: List<Notification>): List<Notification> = sources.readStore.apply(list)

    /**
     * 解析 + 合入本地已读：**放到后台线程**。
     *
     * [parseNotifications] 会把整份列表 JSON（首屏 50~200 条）解析成全量对象，而调用点原先
     * 直接写在 `scope.launch { }` 里 —— 那是主线程。于是「进入消息页」那一帧上压着一坨 JSON 解析；
     * 又因为 `TabSwitcher` 每次切 Tab 都会销毁并重建这一页，这笔开销是**每次进都付**，
     * 不是只有首次（首次还额外叠了 DB/预取/类加载）。
     */
    suspend fun parseAndApply(json: String): List<Notification> =
        withContext(Dispatchers.Default) { applyRemote(parseNotifications(json)) }

    fun load(force: Boolean = false) {
        scope.launch {
            // 下拉刷新时骨架屏让位给顶部指示器，避免「骨架 + 转圈」双加载态叠加
            if (force) refreshing = true else if (items.isEmpty()) loadState = LoadState.Loading
            // 有内容在手时的后台回源（首帧快照直出 / 切回页面重新校验）：列表照常显示，只给顶部一枚指示器。
            if (!force && items.isNotEmpty()) revalidating = true
            before = null
            hasMore = true
            val path = notifListPath()
            val key = MessageKeys.notificationsKey(path)
            // 先直出缓存（含过期数据）：返回上一层再进来不再空转一圈转圈。
            // 首帧已有快照时这里通常命中同一份数据，等于零成本。
            val cached = if (force) null else sources.cache.stale(key)?.body
            if (cached != null) {
                items = parseAndApply(cached)
                before = items.lastOrNull()?.updatedAt
                hasMore = items.size >= 50
                loadState = LoadState.Content
            }
            // 回源并写回（未过期时直接返回缓存内容，失败返回 null，且不覆盖旧缓存）。
            // 478 起走消息守护（[MessageSources]）：401 会单飞续期后重试一次，失败按 `staleOnFailure`
            // 决定要不要用过期缓存兜底（手动刷新不兜底 —— 用户明确要求「真的回源」）。
            val fetched = sources.fetch(path, key, force = force, staleOnFailure = !force)
            val json = fetched.json
            // `finally`：解析 / 落快照万一抛了，下拉指示器不能一直转下去（失败态要能收场）。
            try {
                if (json == null || json.startsWith("ERROR:")) {
                    // 回源失败：只有「本次确实直出了缓存」时才静默保留旧内容；
                    // 首次进入（无缓存、无快照）仍按原语义落到错误态。
                    if (cached == null && items.isEmpty()) {
                        loadState = LoadState.Failed(strings.resolve(context, NotifOwnedKey.ERROR_MESSAGES_LOAD_FAILED))
                    } else if (force) {
                        // 手动刷新失败：屏幕上还是旧数据，一个字都不说等于骗人
                        // （规格 §5「静默给旧数据等于骗人」）—— 给一条提示，用户知道这次没刷上。
                        // M5：撞上限流退避时一个请求都没发，提示要说清「约 N 秒后再试」而不是「加载失败」。
                        val limited = fetched.source == FetchSource.SKIPPED_BACKOFF
                        val wait = fetched.retryAfterSec
                        toast(
                            context,
                            if (limited && wait != null) {
                                strings.resolve(context, NotifTextKey.ERROR_MESSAGES_RATE_LIMITED, wait)
                            } else {
                                strings.resolve(context, NotifOwnedKey.ERROR_MESSAGES_LOAD_FAILED)
                            },
                        )
                    }
                } else {
                    items = parseAndApply(json)
                    before = items.lastOrNull()?.updatedAt
                    hasMore = items.size >= 50
                    loadState = LoadState.Content
                    // 写快照时剔除本地已「完成」的会话：它们已经从收件箱移出，
                    // 若照原样写进去，首页徽标会把它们重新算成未读（远端仍是 unread）。
                    sources.snapshot.update(items.filterNot { it.id in doneIds })
                    // 只有**真的回源**才记：缓存命中与过期兜底也走这个分支，
                    // 照记 200 会把「一个请求都没发」和「回源失败、给的是旧数据」都写成成功
                    // （479 走查：日志说谎）。结局本身由模块记在 `消息守护` tag 下。
                    // M5：304 也是真的回源（请求发出去了、服务器说没变），只是不能写成 200。
                    when (fetched.source) {
                        FetchSource.NETWORK, FetchSource.RETRY_AFTER_RENEW ->
                            host.logNet("GET /notifications → 200（${items.size} 条）")
                        FetchSource.NOT_MODIFIED ->
                            host.logNet("GET /notifications → 304（${items.size} 条，未变）")
                        else -> Unit
                    }
                }
            } finally {
                refreshing = false
                revalidating = false
            }
        }
    }

    // 加载更早的通知（`before` 游标分页）
    fun loadMore() {
        val b = before
        if (b == null || loadingMore || !hasMore) return
        scope.launch {
            loadingMore = true
            try {
                val path = notifListPath(before = b)
                val key = MessageKeys.notificationsKey(path)
                // 分页（`before` 游标）也走缓存：同一游标 == 同一页，
                // force = true：分页只在滚动触达时调用一次，这里必须真的能拿到下一页。
                val json = sources.fetch(path, key, force = true, staleOnFailure = false).json
                if (json == null || json.startsWith("ERROR:")) {
                    // 失败**不是**「没有更早的了」：footer 是列表里唯一承诺「还有内容」的位置，
                    // 把它收掉等于谎称到底，而且用户再没有重试的入口（479 走查）。
                    // 保持 `hasMore`：footer 仍是一个能点的按钮，滚回来时也会自动再试一次。
                } else {
                    val newItems = parseAndApply(json)
                    if (newItems.isEmpty()) {
                        hasMore = false
                    } else {
                        val existing = items.map { it.id }.toSet()
                        val dedup = newItems.filter { it.id !in existing }
                        items = items + dedup
                        before = newItems.last().updatedAt
                        hasMore = newItems.size >= 50 && dedup.isNotEmpty()
                        sources.snapshot.update(items.filterNot { it.id in doneIds })
                    }
                }
            } finally {
                loadingMore = false
            }
        }
    }

    /** 拉取服务端口径的「我参与的」：与首屏同构（先直出缓存再回源），失败时保留近似口径 */
    fun loadParticipating() {
        if (participatingLoading) return
        participatingLoading = true
        scope.launch {
            try {
                val path = notifListPath(participating = true)
                val key = MessageKeys.notificationsKey(path)
                sources.cache.stale(key)?.body?.let { cached ->
                    withContext(Dispatchers.Default) {
                        runCatching { parseNotifications(cached) }.getOrNull()?.let { applyRemote(it) }
                    }?.let { participatingItems = it }
                }
                val json = sources.fetch(path, key).json
                if (json != null && !json.startsWith("ERROR:")) {
                    participatingItems = parseAndApply(json)
                }
            } finally {
                participatingLoading = false
            }
        }
    }

    /**
     * 拉取轨道上的「搜索源」列表：与首屏同构（先直出缓存再回源），走消息守护的搜索那一路
     * （401 单飞续期后重试一次；手动刷新不静默给旧数据）。
     */
    fun loadSearchList(list: NotifList, force: Boolean = false) {
        val query = list.searchQuery ?: return
        scope.launch {
            if (force) {
                refreshing = true
            } else if (searchStates[list] == null) {
                searchStates = searchStates + (list to LoadState.Loading)
            }
            val key = MessageKeys.searchListKey(query)
            // 先直出缓存（含过期数据）：返回上一层再进来不再空转一圈转圈
            val cached = if (force) null else sources.cache.stale(key)?.body
            try {
                if (cached != null) {
                    val rows = withContext(Dispatchers.Default) { parseSearchItems(cached) }
                    searchRows = searchRows + (list to rows)
                    searchStates = searchStates + (list to LoadState.Content)
                }
                val fetched = sources.fetchSearch(query, key, force = force, staleOnFailure = !force)
                val json = fetched.json
                if (json == null || json.startsWith("ERROR:")) {
                    if (cached == null && searchRows[list] == null) {
                        searchStates = searchStates + (list to LoadState.Failed(strings.resolve(context, NotifOwnedKey.ERROR_LIST_LOAD_FAILED)))
                    } else if (force) {
                        // 手动刷新失败：屏幕上还是旧数据，一个字都不说等于骗人
                        val limited = fetched.source == FetchSource.SKIPPED_BACKOFF
                        val wait = fetched.retryAfterSec
                        toast(
                            context,
                            if (limited && wait != null) {
                                strings.resolve(context, NotifTextKey.ERROR_MESSAGES_RATE_LIMITED, wait)
                            } else {
                                strings.resolve(context, NotifOwnedKey.ERROR_LIST_LOAD_FAILED)
                            },
                        )
                    }
                } else {
                    val rows = withContext(Dispatchers.Default) { parseSearchItems(json) }
                    searchRows = searchRows + (list to rows)
                    searchStates = searchStates + (list to LoadState.Content)
                }
            } finally {
                refreshing = false
            }
        }
    }

    /** 重新可见：按当前主列表的数据源校验（收件箱 / 搜索源列表各自 cachedFirst → refresh）。 */
    fun reload() {
        val list = appliedList
        if (list != null && list.source == NotifListSource.SEARCH) loadSearchList(list) else load()
    }

    /** 手动刷新（顶栏 / 下拉）：用户明确要求「真的回源」，不静默给旧数据。 */
    fun refresh() {
        val list = appliedList
        if (list != null && list.source == NotifListSource.SEARCH) loadSearchList(list, force = true) else load(force = true)
    }

    // Tab 保活 ⇒ `LaunchedEffect(Unit)` 只跑一次；挂上「重新可见」的 effect，
    // 切回消息页时重新校验（`reload()` 内部是 cachedFirst → refresh：TTL 内不联网）。
    // 可见性只在 effect 里读，切页不会让消息页重组。
    host.ResumeEffect { reload() }

    // 应用「搜索源」列表时取它（每个列表每个账号只自动取一次，切回来不重复请求）；
    // 从另一套数据源切回收件箱、而收件箱那份还没取过时补一次。
    LaunchedEffect(accountKey, appliedList) {
        val list = appliedList
        when {
            list != null && list.source == NotifListSource.SEARCH ->
                if (searchStates[list] == null) loadSearchList(list)
            items.isEmpty() && loadState == LoadState.Content -> load()
        }
    }

    // 首次切到「参与」时补一次服务端口径的查询（切回来不重复请求）
    LaunchedEffect(category) {
        if (category == NotifCategory.PARTICIPATING && participatingItems == null) loadParticipating()
    }

    // ── issue/PR 内容预览（补齐快照里还没有的那些）──
    // 三条约束（预览是纯增强，绝不能反过来拖累主列表）：
    // ① 只取**未读**的 Issue/PullRequest，且最多前 [NOTIF_PREVIEW_MAX] 条 —— 每条预览都是一次额外
    //    HTTP，全量预取会撞 GitHub 二级速率限制（被限流时整个通知列表一起拉不到）；
    // ② 并发上限 2（在 prefetchPreviews 内部用 Semaphore 控制），并用 TYPE_NOTIFICATION 缓存兜住重复请求；
    // ③ 任何一条失败都静默跳过（loader 内部 runCatching），不 Toast、不打断、不影响列表加载态。
    val previewTargets = items.filter {
        it.unread && it.issueLike && !it.latestCommentUrl.isNullOrBlank() && it.id !in previews
    }.take(NOTIF_PREVIEW_MAX)
    val previewUrlById = previewTargets.associate { it.id to it.latestCommentUrl }
    val previewCandidates = previewTargets.map { it.id }
    // ⚠️ 两个「必须这样写」的点，写错了功能只在第一条上生效：
    // ① key 只取「候选集合」，**不能**包含「已取到的预览」—— 否则第一条结果回流就改变 key、
    //    触发 LaunchedEffect 重启并取消整批预取，剩下 11 条永远发不出去（表现为只出 1 条预览）；
    // ② 真正的请求放进页面级 scope 而不是 LaunchedEffect 自己的协程：候选集合因刷新 / 标记已读
    //    变化时 effect 会被重启，但在跑的这批请求不该跟着被掐断。
    // 「这条 thread 已经发起过」的去重 M5 起在模块里（按账号，首页预取与页面预取共用一份）。
    LaunchedEffect(previewCandidates) {
        scope.launch {
            sources.prefetchPreviews(
                threadIds = previewCandidates,
                commentUrlOf = { id -> previewUrlById[id] },
            ) { p -> previews = previews + (p.threadId to p) }
        }
    }

    fun exitSelection() {
        selectedIds = emptySet()
        anchorId = null
        // 这里**不能**重置 [bulkRunning]：批量是仍在跑的远端长任务，用户中途退出多选
        // 只是收起选择 UI，不等于那批请求停了。旧实现把它置 false 有两个后果 ——
        // ① 退出后能再触发一批，两批并发打远端（每条之间 120ms 的限流保护失效）；
        // ② 旧批次收尾时调用本函数，会把用户**新选的一批**一起清掉。
        // 批次是否在跑只由 [runBulk] 自己管，收尾是否清选择由 [bulkSeq] + 选择是否被改过共同决定。
    }

    fun enterSelection(n: Notification) {
        drawerOpen = false
        railOpen = false
        sheetTarget = null
        selectedIds = setOf(n.id)
        anchorId = n.id
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        anchorId = id
    }

    // ── 已读 / 未读 / 完成（本地覆盖 + 远端写）──

    /** 本地已读：持久化集合 + 列表状态 + 快照（首页徽标同源）+ issue 留档 */
    fun markReadLocal(list: List<Notification>) {
        // 折叠行代表组内 N 条：本地集合也要写全，否则只读集合里只留代表那条，
        // 刷新后组内其余几条仍是未读、又凑出一折（表现成「标了已读没生效」）
        val ids = list.flatMap { it.allIds }
        sources.readStore.add(ids)
        items = items.map { if (it.id in ids) it.copy(unread = false) else it }
        sources.snapshot.mutate { snap -> snap.map { if (it.id in ids) it.copy(unread = false) else it } }
        // issue/PR 读过后留档（本地归档；「过往 Issue」改走远端搜索后，这份 `read` 留档不再进任何列表）
        sources.archive.put(
            sources.archive.of(list.filter { it.issueLike && it.targetNumber != null }, ArchivedThread.STATE_READ),
        )
        archiveVersion++
    }

    fun markUnreadLocal(list: List<Notification>) {
        val ids = list.map { it.id }
        sources.readStore.remove(ids)
        sources.archive.remove(ids)
        archiveVersion++
        items = items.map { if (it.id in ids) it.copy(unread = true) else it }
        sources.snapshot.mutate { snap -> snap.map { if (it.id in ids) it.copy(unread = true) else it } }
    }

    fun markDoneLocal(list: List<Notification>) {
        if (list.isEmpty()) return
        val ids = list.map { it.id }
        sources.archive.put(sources.archive.of(list, ArchivedThread.STATE_DONE))
        sources.readStore.add(ids)
        archiveVersion++
        items = items.map { if (it.id in ids) it.copy(unread = false) else it }
        sources.snapshot.mutate { snap -> snap.filterNot { it.id in ids } }
    }

    /**
     * 丢弃：**本地立即隐藏**（从此不再出现在任何分类里），撤销窗口结束后再在 GitHub 标记为 done。
     *
     * 本地这一层是必须的：GitHub 没有「永久隐藏 / 拉黑这条通知」的接口，远端只有
     * `DELETE /notifications/threads/{id}`（= done，移出收件箱）这一个动作能表达「别再让我看见它」。
     * 它不可逆，所以等撤销窗口结束才写（见 [pendingRemoteDone]）；远端写失败时本地隐藏照旧生效。
     *
     * 归档条目**故意保留**：撤销只需要把 id 从丢弃集合里去掉；删了归档就找不回来了。
     */
    fun discardLocal(list: List<Notification>) {
        // 折叠行整折丢弃：只丢代表那条的话，刷新后组内剩下的会重新冒出来
        val ids = list.flatMap { it.allIds }
        if (ids.isEmpty()) return
        sources.discard.add(ids)
        discardVersion++
        // 列表态也同步一下：丢弃只挂在「已完成」，但同一条若还在收件箱态里被渲染
        // （例如刚做过「恢复未读」），不能让它继续留在 `items` 里
        items = items.filterNot { it.id in ids }
        sources.snapshot.mutate { snap -> snap.filterNot { it.id in ids } }
    }

    /** 带撤销的丢弃：5 秒内可撤回。 */
    fun discardWithUndo(list: List<Notification>) {
        if (list.isEmpty()) return
        val before = sources.discard.ids()
        val ids = list.flatMap { it.allIds }.toSet()
        // 回滚素材：被丢掉这批在各自列表里的**原位置与内容**。
        // `discardLocal` 会把它们从 items / 快照里删掉；撤销时只把 id 从「丢弃集合」里去掉
        // 是不够的 —— 行已经不在列表里了。DONE 分类看起来「撤销有效」只是因为它的行源是
        // 归档（归档本来就没删），而「全部 / 未读 / 参与」三个分类都会静默不恢复
        // （issue #3 P1-3）。
        val itemsBefore = items
        val snapshotBefore = sources.snapshot.value
        val participatingBefore = participatingItems
        discardLocal(list)
        // 远端写先排队：撤销窗口结束才发（见 [pendingRemoteDone]），撤销时把这批从队列里撤掉。
        // 已在「已完成」里的（归档 state = done）远端早就是 done，再删一次只会吃到一个非 2xx。
        pendingRemoteDone.addAll(ids - doneIds)
        val label = if (list.size == 1) list.first().title else strings.resolve(context, NotifOwnedKey.LABEL_SELECTED_MESSAGES, list.size)
        undo = UndoState(strings.resolve(context, NotifOwnedKey.STATE_DISCARDED, label)) {
            pendingRemoteDone.removeAll(ids)
            sources.discard.replace(before)
            discardVersion++
            items = restoreDiscardedRows(items, itemsBefore, ids)
            participatingItems = participatingItems?.let {
                restoreDiscardedRows(it, participatingBefore.orEmpty(), ids)
            }
            sources.snapshot.mutate { snap -> restoreDiscardedRows(snap, snapshotBefore, ids) }
        }
    }

    /**
     * 把已过撤销窗口的丢弃同步到 GitHub（标记为 done，移出远端收件箱）。
     *
     * 失败**不回滚本地隐藏、也不重试**（写操作不重试）：丢弃在本机已经生效，远端没跟上只意味着
     * 这条在 GitHub 网页 / 其它端还看得到 —— 用一句提示说清，不悄悄把卡片放回来。
     */
    fun flushPendingRemoteDone() {
        if (pendingRemoteDone.isEmpty()) return
        val ids = pendingRemoteDone.toList()
        pendingRemoteDone.clear()
        scope.launch {
            // 折叠行已按 allIds 打散；串行与间隔由模块的写操作层管，成功后模块失效缓存与快照。
            val ok = sources.mutations.markDone(ids)
            if (!ok) toast(context, strings.resolve(context, NotifOwnedKey.ERROR_DISCARD_SYNC_FAILED))
        }
    }

    /** 单条已读：乐观更新 → 远端 PATCH → 失败回滚。不跳转。 */
    /**
     * 把「行 id」展开成「要写远端的全部 thread id」——折叠行代表 N 条，写的时候必须逐条打散。
     *
     * 只认折叠行自己的 id：不能靠 `id in n.allIds` 之类反查，那样 `["a","b"]` 碰巧覆盖到
     * 另一折的 id 时会连带把无关条目也标掉。
     */
    fun expandFoldIds(ids: Collection<String>): List<String> =
        rows.filter { it.id in ids }.flatMap { it.allIds }.distinct()

    fun markReadRemote(n: Notification) {
        val ids = n.allIds
        scope.launch {
            // 远端写经模块（串行 + 120ms 间隔；成功后模块失效缓存与快照）
            val ok = sources.mutations.markRead(ids)
            if (!ok && n.unread) {
                // 同一 thread 的其它行不受影响：按 id 精确回滚。折叠行整体回滚 ——
                // 半读的折叠行会让「连续失败 N 次」这句话与视觉状态自相矛盾。
                sources.readStore.remove(ids)
                items = items.map { if (it.id in ids) it.copy(unread = true) else it }
                sources.snapshot.mutate { snap -> snap.map { if (it.id in ids) it.copy(unread = true) else it } }
                toast(context, strings.resolve(context, NotifOwnedKey.ERROR_MARK_READ_FAILED))
            }
        }
    }

    /** 点击通知：本地标记已读 + 跳转；工作流通知要先解析出具体这次 run。 */
    fun onNotifClick(n: Notification) {
        markReadLocal(listOf(n))
        // 已读的条目再点不该再发一次写请求：GitHub 对同秒内的写请求有二级限流，
        // 而「点开一条早已读过的消息」是很常见的动作。与 DioHub 一致：只在未读时才标记。
        if (n.unread) markReadRemote(n)

        val target = resolveTarget(n)
        if (target !is NotifTarget.Workflows) {
            onOpenTarget(target)
            return
        }
        // 工作流通知：先解析出具体这次 run 再跳（一次 /actions/runs 请求）。
        // 解析不出来就按原样落到工作流列表 —— 并说明原因，而不是让用户以为自己点错了。
        scope.launch {
            val hint = parseCheckSuiteTitle(n.title)
            // run 解析在模块里（`workflow/`：一次 `/actions/runs` 请求 + 配对，401 单飞续期后重试一次）；
            // 配对不上就返回 null —— 绝不猜一个编号去开一个无关的 run（1.0.29 修过「把 check id 当 run id」）。
            val runId = hint?.let { sources.workflow.resolve(n.owner, n.repo, it, n.updatedAtMs) }
            if (runId != null) {
                onOpenTarget(NotifTarget.Run(n.owner, n.repo, runId))
            } else {
                if (hint != null) toast(context, strings.resolve(context, NotifOwnedKey.NOTE_RUN_NOT_LOCATED))
                onOpenTarget(target)
            }
        }
    }

    /** 归档条目回填为列表行（恢复未读用） */
    fun unsendToInbox(entry: ArchivedThread) {
        // 「恢复未读」的撤销：必须把 entry **原样**放回归档（read 就回 read）。
        // 硬编码 done 会把只读过的条目从「过往 Issue」升级进「已完成」——
        // 状态被永久改写，而且这不是任何用户操作的结果。
        sources.archive.put(listOf(entry))
        sources.readStore.add(listOf(entry.id))
        archiveVersion++
        items = items.map { if (it.id == entry.id) it.copy(unread = false) else it }
        sources.snapshot.mutate { snap -> snap.filterNot { it.id == entry.id } }
    }

    /** 恢复未读：从归档取回、插回列表顶部（远端没有「标记未读」接口，本地覆盖层负责） */
    fun restoreFromArchive(entry: ArchivedThread) {
        sources.archive.remove(listOf(entry.id))
        sources.readStore.remove(listOf(entry.id))
        archiveVersion++
        val restored = entry.toNotification().copy(unread = true)
        items = if (items.none { it.id == entry.id }) listOf(restored) + items
        else items.map { if (it.id == entry.id) it.copy(unread = true) else it }
        sources.snapshot.mutate { snap -> listOf(restored) + snap.filterNot { it.id == entry.id } }
        category = NotifCategory.UNREAD
        undo = UndoState(strings.resolve(context, NotifOwnedKey.TOAST_RESTORED_UNREAD, entry.title)) { unsendToInbox(entry) }
    }

    /**
     * 锚点 → 目标：按当前渲染顺序整段选中。
     * 长按（含按住拖动）刷选与「长按另一条」共用这一个原语。
     */
    fun selectRangeTo(id: String, order: List<String>) {
        val from = anchorId ?: id
        val i = order.indexOf(from)
        val j = order.indexOf(id)
        if (i < 0 || j < 0) {
            selectedIds = selectedIds + id
            return
        }
        selectedIds = selectedIds + order.subList(minOf(i, j), maxOf(i, j) + 1)
    }

    /** 整组选中 / 取消（多选态点分组头）：全选中则整组取消，否则补齐 */
    fun toggleGroupSelection(ids: List<String>) {
        if (ids.isEmpty()) return
        selectedIds = if (ids.all { it in selectedIds }) selectedIds - ids.toSet() else selectedIds + ids.toSet()
    }

    /**
     * 批量操作失败 / 撤销时的**本地回滚**。
     *
     * 只回滚本次操作涉及的那些 id，**不整体替换 `items` / 快照**：
     * 批量操作要串行打远端（每条之间还有 120ms 间隔），这段时间里用户完全可能
     * 下拉刷新或翻页成功 —— 整体替换会把刚落地的**新数据一起扔掉**，
     * 回首页看到的还是被回滚过的旧未读数。
     *
     * 远端不可逆的部分（GitHub 没有「标记未读」接口）不在承诺范围内，见 [runBulk] 的注释。
     */
    fun rollbackLocal(
        targets: List<Notification>,
        unreadBefore: Map<String, Boolean>,
        archiveBefore: List<ArchivedThread>,
        readBefore: Set<String>,
    ) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toSet()

        // ① 列表：只改这些 id 的未读标志
        items = items.map { n -> unreadBefore[n.id]?.let { unread -> n.copy(unread = unread) } ?: n }

        // ② 快照：同样只动这些 id；被 markDoneLocal 移出快照的条目补回来（否则徽标会少算）
        sources.snapshot.mutate { snapshot ->
            val known = snapshot.map { n -> unreadBefore[n.id]?.let { unread -> n.copy(unread = unread) } ?: n }
            val missing = targets.filter { t -> snapshot.none { it.id == t.id } }
                .map { t -> t.copy(unread = unreadBefore[t.id] ?: false) }
            known + missing
        }

        // ③ 已读集合：按 id 恢复成员关系（而不是整表替换 —— 期间的其它已读不该被抹掉）
        val wasRead = targets.filter { it.id in readBefore }.map { it.id }
        val wasUnread = targets.filterNot { it.id in readBefore }.map { it.id }
        if (wasRead.isNotEmpty()) sources.readStore.add(wasRead)
        if (wasUnread.isNotEmpty()) sources.readStore.remove(wasUnread)

        // ④ 归档：以当前表为底，把这些 id 强制写回操作前的状态（put 的「done 不可降级」会挡住撤销）
        val beforeById = archiveBefore.associateBy { it.id }
        sources.archive.replace(
            sources.archive.entries().filterNot { it.id in ids } + targets.mapNotNull { beforeById[it.id] },
        )
        archiveVersion++
    }

    /**
     * 单条完成：先本地归档（乐观），再远端 `DELETE /notifications/threads/{id}`，失败按 id 回滚。
     *
     * 为什么必须打远端：完成在本地只是「加进 [NotifArchive] + 从快照移出」，服务端完全不知情。
     * 不打远端的话，下拉刷新（或下次进页面）时这条又会原样回来 —— 用户会认为「完成没生效」。
     * 这里曾经只在 [runBulk] 里调用过远端的「标记完成」写操作：
     * 长按面板的单条「标记完成」是纯本地的空操作（且因为长按接线错，那个按钮当时还点不到）。
     */
    fun markDoneRemote(n: Notification) {
        val ids = n.allIds
        val unreadBefore = n.allIds.associateWith { n.unread }
        val archiveBefore = sources.archive.entries()
        val readBefore = sources.readStore.ids()
        markDoneLocal(listOf(n))
        scope.launch {
            // 折叠行整体写：远端逐条 DELETE（GitHub 的 done 是 per-thread 的）——
            // 串行与间隔由模块的写操作层管，成功后模块失效缓存与快照。
            val ok = sources.mutations.markDone(ids)
            if (!ok) {
                rollbackLocal(listOf(n), unreadBefore, archiveBefore, readBefore)
                toast(context, strings.resolve(context, NotifOwnedKey.ERROR_MARK_DONE_FAILED))
            }
        }
    }

    /**
     * 批量操作：先本地乐观更新，再**按顺序**逐条调用远端（每条之间 120ms 间隔，不并发，
     * 避免触发二级速率限制 —— 限流保护在模块的写操作层）；失败逐条回滚并在结束时 Toast 汇总；全部结束退出多选模式。
     *
     * 撤销：本地状态按 id 回到操作前（[rollbackLocal]）。远端不可逆 —— GitHub 没有「标记未读」接口，
     * 已读 / 已 done 的线程无法在服务端回滚，因此这里只承诺本地可见状态可撤销。
     */
    fun runBulk(op: BulkOp, targetIds: Set<String>) {
        if (bulkRunning || targetIds.isEmpty()) return
        // 「行 id」→ 实际要写的**条目**：折叠行代表 N 条，全部都要写。
        // 不展开的话，把一折标为已读后有 7 条留在服务端未读，刷新回来又组成一个新的折叠行
        // （表现为「标了已读没生效」）。
        val targetIdList = expandFoldIds(targetIds)
        val targets = items.filter { it.id in targetIdList }
        if (targets.isEmpty()) return

        val unreadBefore = targets.associate { it.id to it.unread }
        val archiveBefore = sources.archive.entries()
        val readBefore = sources.readStore.ids()
        val seq = ++bulkSeq

        bulkRunning = true
        // ① 本地乐观更新：
        // 列表按 id 逐条改未读标志 **且不以「当前是否未读」为条件** ——
        // 折叠行在界面上是一个已读点，但组内可能还有几条已经在别处被标过，这里统一改到位；
        // 「归档」走 thread 粒度，只喂**代表行**（组内 8 条是 8 次运行，留 8 条归档记录没有意义）。
        val reps = rows.filter { it.id in targetIds }
        when (op) {
            BulkOp.READ -> {
                sources.readStore.add(targets.map { it.id })
                items = items.map { if (it.id in targetIdList) it.copy(unread = false) else it }
                markReadLocal(reps)
            }
            BulkOp.DONE -> markDoneLocal(reps)
            BulkOp.MUTE -> Unit // 静音只动远端，本地不隐藏（用户可能还想看）
        }

        scope.launch {
            // ② 远端顺序执行：串行 + 每条之间 120ms（模块的限流保护），单条失败不影响后续；
            //    全部成功时模块顺手失效缓存与快照，这里只拿回失败的那些 id。
            val failedIds = sources.mutations.bulk(op.toMutation(), targets.map { it.id })
            val failed = targets.filter { it.id in failedIds }
            // ③ 终态：**只回滚失败的那些**（规则见 [bulkRollbackTargets]，纯函数、有单测）；
            // 折叠行按**整行**回滚（[rollingBackRows]）—— 一折里 8 条只失败 2 条时，
            // 把折叠行显示成「已读」而其中两条还挂着未读，行状态与「连续失败 N 次」的表述自相矛盾。
            // 要回滚的**行**：折叠行只要有一条失败就整行回滚（判据见 [rollingBackRows]）
            val rowsDone = rollingBackRows(rows, if (op == BulkOp.MUTE) emptySet() else failedIds)
            // 要回滚的**条目**：折叠行整行回滚，普通行只有自己
            val rollbackItems = targets.filter { n -> rowsDone.any { n.id in it.allIds } }
            if (rollbackItems.isNotEmpty()) {
                rollbackLocal(rollbackItems, unreadBefore, archiveBefore, readBefore)
            }
            val what = when (op) {
                BulkOp.READ -> strings.resolve(context, NotifOwnedKey.ACTION_MARK_READ)
                BulkOp.DONE -> strings.resolve(context, NotifOwnedKey.ACTION_MARK_DONE)
                BulkOp.MUTE -> strings.resolve(context, NotifOwnedKey.ACTION_MUTE)
            }
            // 计数一律按**行**（折叠行算一条）：界面上一折就是一行，
            // 报「成功 8 条」而屏幕上只动了一行，会让人以为误伤了别的消息
            if (failed.isNotEmpty()) {
                toast(context, strings.resolve(context, NotifOwnedKey.TOAST_BATCH_RESULT, what, reps.size - rowsDone.size, rowsDone.size))
            } else {
                // 静音在本地没有任何可见状态可回退（远端也没有 subscribe 接口），
                // 因此不给撤销 —— 给一个按下去什么都不变的「撤销」比不给更糟。
                if (op != BulkOp.MUTE) {
                    undo = UndoState(strings.resolve(context, NotifOwnedKey.TOAST_BATCH_SUMMARY, reps.size, what)) {
                        rollbackLocal(targets, unreadBefore, archiveBefore, readBefore)
                    }
                }
            }
            bulkRunning = false

            // ④ 收尾：只在「本批仍是最新一批」且「用户没动过选择」时才收拾多选态。
            // 否则旧批次收尾时调用 exitSelection() 会把用户中途重新选的一批一起清掉。
            if (seq != bulkSeq || selectedIds != targetIds) return@launch
            if (failed.isEmpty()) {
                exitSelection()
            } else {
                // 失败的保留选中：用户可以直接再点一次重试，不用重新一条条勾。
                // 值取**行 id**：折叠行失败时选中的是那一行，而不是组内某一条看不见的 id。
                selectedIds = rowsDone.map { it.id }.toSet()
                anchorId = selectedIds.firstOrNull()
            }
        }
    }



    /** 生效中的筛选维度数（只当「筛选有没有在生效」用：> 0 时顶栏筛选角标才显示结果条数） */
    val activeDims = (if (category != NotifCategory.UNREAD) 1 else 0) +
        (if (focus.isNotEmpty()) 1 else 0) +
        (if (labelFilter.isNotEmpty()) 1 else 0) +
        (if (milestoneFilter != null) 1 else 0) +
        (if (types.isNotEmpty()) 1 else 0) +
        (if (layout != NotifLayout.FLAT) 1 else 0) +
        (if (range != NotifRange.ALL) 1 else 0) +
        (if (sort != NotifSort.NEWEST) 1 else 0) +
        (if (query.isNotBlank()) 1 else 0) +
        (if (appliedList != null || appliedTask != null) 1 else 0)

    // 多选态只看「可见的选中项」：筛选把最后一条也滤掉时自动退出（不会留下一个空的多选条）
    val inSelection = selected.isNotEmpty()

    // 多选态下返回键 = 退出多选（而不是退出页面）：多选时不看内容，返回键留给「取消选择」更符合预期。
    // 抽屉是 Dialog（`CardDrawer`），返回键由它自己收；这里只管「快捷动作面板 / 多选」。
    host.PageBackKey(enabled = inSelection || sheetTarget != null) {
        when {
            sheetTarget != null -> sheetTarget = null
            else -> exitSelection()
        }
    }

    // 撤销条的 5 秒倒计时；窗口一结束（或用户撤销）就把待定的丢弃同步到远端
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(UNDO_WINDOW_MS)
            undo = null
        }
        flushPendingRemoteDone()
    }

    // 悬浮玻璃栏是**覆盖层**：页面里贴底的浮动件要按壳下发的高度 [barReserved] 让位（占位形态下为 0）。
    // 不让位就会被栏压住 —— 2026-10-08 用户报告：消息页筛选悬浮球被悬浮导航栏遮挡。

    // 列表与下拉刷新只写一份：普通态铺满整页、顶部留出顶栏的高度；多选态排在选择条下面
    val list: @Composable (Modifier, Dp, (@Composable () -> Unit)?) -> Unit = { listModifier, topPadding, listHeader ->
        BranchPullToRefresh(
            // 后台回源与手动刷新共用同一个指示器：两者都是「这一页正在重新取数」。
            isRefreshing = refreshing || hintActive,
            onRefresh = { refresh() },
            modifier = listModifier,
            state = pullState,
            // 指示器从顶栏下沿长出来（顶栏是盖在列表上面的透明层，贴顶会被它挡住）；多选态没有顶栏，topPadding = 0。
            indicatorInset = topPadding,
            indicator = {
                BranchRefreshIndicator(
                    state = pullState,
                    label = if (hintActive) notifText(NotifOwnedKey.NOTE_PREFETCHED_FIRST_FRAME) else null,
                )
            },
        ) {
            NotificationList(
                listTopPadding = topPadding,
                header = listHeader,
                barReserved = barReserved,
                state = loadState,
                rows = listRows,
                prMeta = prMeta,
                threadScans = threadScans,
                scanningThreads = scanningThreads,
                category = category,
                layout = layout,
                expandedGroups = expandedGroups.value,
                onToggleGroup = { key ->
                    expandedGroups.value = if (key in expandedGroups.value) {
                        expandedGroups.value - key
                    } else {
                        expandedGroups.value + key
                    }
                },
                typeFiltered = types.isNotEmpty() || range != NotifRange.ALL ||
                    labelFilter.isNotEmpty() || milestoneFilter != null,
                searching = query.isNotBlank(),
                selectionEnabled = inSelection,
                forceExpandGroups = inSelection,
                previews = previews,
                selectedIds = selected,
                listState = listState,
                foldExpanded = foldExpanded,
                onToggleFold = { key ->
                    foldExpanded = if (key in foldExpanded) foldExpanded - key else foldExpanded + key
                },
                onClick = { onNotifClick(it) },
                // 长按 → 快捷动作面板（**不是**直接进多选）：想「只把这一条标成已读」时，
                // 先长按进多选再点「已读」多一步、且列表结构已经变了。多选是面板里的一个显式选项。
                // 这里曾经是 `enterSelection(it)`，于是面板的非多选分支从引入起就没被显示过（死代码），
                // 长按退化成「进多选」—— 与文档和 design/messages-redesign 原型描述的状态机不一致。
                onLongClick = { sheetTarget = it },
                onToggleSelection = { id -> toggleSelection(id) },
                onToggleGroupSelection = { toggleGroupSelection(it) },
                onSwipeRead = { n -> markReadLocal(listOf(n)); markReadRemote(n) },
                onDiscard = { n -> discardWithUndo(listOf(n)) },
                hasMore = hasMore && category != NotifCategory.DONE,
                loadingMore = loadingMore,
                onLoadMore = { loadMore() },
                onRetry = { load() },
                onRangeSelect = { id -> selectRangeTo(id, renderOrder) },
                renderOrder = renderOrder,
                altList = altList,
                altRows = altRows,
                altState = altState,
                reviewList = appliedList == NotifList.REVIEW_PR,
                verifyingReview = verifyingReview,
                onOpenAlt = { n -> onOpenTarget(resolveTarget(n)) },
                onRetryAlt = { appliedList?.let { loadSearchList(it, force = true) } },
                onRestorePastIssue = { n -> archive.firstOrNull { it.id == n.id }?.let { restoreFromArchive(it) } },
            )
        }
    }

    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        if (inSelection) {
            // 多选态：选择条覆盖顶栏（它自带底色），列表从它下沿开始
            Column(Modifier.fillMaxSize()) {
                NotifSelectionTopBar(
                    selectedCount = selected.size,
                    visibleCount = visibleIds.size,
                    allSelected = allVisibleSelected,
                    onExit = { exitSelection() },
                    onToggleAll = {
                        // 「全选 / 全不选」的判定与产出都在 [toggledAllSelection]（纯函数、有单测）：
                        // 用 size 比较判断「是否已全选」在选中集合混进过看不见的 id 时会误判。
                        selectedIds = toggledAllSelection(selectedIds, visibleIds)
                        anchorId = if (allVisibleSelected) null else visibleIds.firstOrNull() ?: anchorId
                    },
                )
                list(Modifier.weight(1f).fillMaxWidth(), 0.dp, null)
            }
        } else {
            NotifScaffold(
                unread = unread,
                filterActive = activeDims > 0,
                // 角标报的是**屏幕上这几行**的条数（含搜索词），与列表同一个口径；
                // 主列表换成另一套数据源（归档 / 搜索）时报它的行数
                resultCount = if (altList != null) altRows?.size ?: 0 else listRows.size,
                filterOpen = drawerOpen,
                onFilter = { drawerOpen = true; railOpen = false },
                onRefresh = { refresh() },
                appliedList = appliedList,
                appliedTask = appliedTask,
                tasks = tasks.map { it.name },
                railOpen = railOpen,
                onToggleRail = { railOpen = !railOpen },
                onSelectList = { l ->
                    // 再点一次已应用的图标 = 取消；应用后轨道收起，只留这一枚
                    appliedList = if (appliedList == l) null else l
                    appliedTask = null
                    railOpen = false
                },
                onSelectTask = { name ->
                    if (appliedTask == name) {
                        // 再点一次 = 取消应用；抽屉参数留在原样
                        appliedTask = null
                    } else {
                        tasks.firstOrNull { it.name == name }?.let { t ->
                            category = t.category
                            focus = t.focus
                            types = t.types
                            range = t.range
                            sort = t.sort
                            labelFilter = t.labels
                            milestoneFilter = t.milestone
                        }
                        appliedTask = name
                        // 任务只存手动参数：应用任务即取消预设列表
                        appliedList = null
                    }
                    railOpen = false
                },
                onRenameTask = { renamingTask = it },
                onDeleteTask = { name ->
                    val next = tasks.filterNot { it.name == name }
                    tasks = next
                    NotifFilterStore.saveTasks(filterPrefs, accountKey, next)
                    if (appliedTask == name) appliedTask = null
                    toast(context, strings.resolve(context, NotifOwnedKey.TOAST_TASK_DELETED, name))
                },
                onMarkAllRead = {
                    // ⚠️ 作用范围是**整个收件箱**，不是当前视图的 `rows`：
                    // 服务端 `mark-all-read` 一次清空整表，而 `rows` 已经被分类 / 关注点 /
                    // 类型 / 时间 / 搜索收窄过。按 `rows` 算「0 未读」就发请求 = 用户明明还
                    // 有未读（只是被筛掉看不见），全站却被他没看见地清掉了 —— 本地连回滚依据
                    // 都没有（issue #2 P0-4 J「0 未读仍清全站」）。
                    val targets = markAllReadTargets(liveItems)
                    if (targets.isEmpty()) {
                        // 按钮不再因「0 未读」而变灰，所以「点了没事」必须解释清楚，
                        // 否则读起来就是「这颗按钮坏了」。这里只做一次**只读**刷新，
                        // 让本地与服务端口径对齐（换设备 / 撤销过时能自愈）；
                        // 绝不能拿「当前视图 0 未读」去换一次服务端整表清空。
                        toast(context, strings.resolve(context, NotifOwnedKey.STATE_NO_UNREAD_MESSAGES))
                        load(force = true)
                        return@NotifScaffold
                    }
                    val ids = targets.flatMap { it.allIds }
                    // 这些条目操作前都是未读；回滚要按 id 精确恢复，不能整表替换
                    val unreadBefore = ids.associateWith { true }
                    val readBefore = sources.readStore.ids()
                    val archiveBefore = sources.archive.entries()
                    markReadLocal(targets)
                    scope.launch {
                        // 远端整表清空一次请求；成功后模块失效缓存与快照。
                        val ok = sources.mutations.markAllRead()
                        if (ok) {
                            // 计数按**行**（折叠行算一条）：与动作卡上的数字同口径，
                            // 报「已将 8 条标记为已读」而屏幕上只动了 1 行会让人以为误伤
                            undo = UndoState(strings.resolve(context, NotifOwnedKey.TOAST_MARKED_READ_COUNT, unread)) {
                                rollbackLocal(targets, unreadBefore, archiveBefore, readBefore)
                            }
                        } else {
                            rollbackLocal(targets, unreadBefore, archiveBefore, readBefore)
                            toast(context, strings.resolve(context, NotifOwnedKey.ERROR_MARK_ALL_READ_FAILED))
                        }
                    }
                },
            ) { pv ->
                // 权限横幅并入列表首位（顶栏透明后它不能挡在顶栏下面）；列表从顶栏底下穿过去。
                // 首帧「后台正在回源」不再是一行文字提示，而是顶部那枚指示器（见 [hintActive]）。
                list(
                    Modifier.fillMaxSize(),
                    pv.calculateTopPadding(),
                    {
                        if (!inSelection) host.SystemNotificationBanner()
                    },
                )
            }
        }


        // ── 筛选与视图抽屉（`CardDrawer`：贴底滑入 + 遮罩 + 240ms 退场）──
        if (drawerOpen) {
            NotifFilterDrawer(
                category = category,
                categoryCounts = categoryCounts,
                onCategory = { category = it },
                focus = focus,
                focusCounts = focusCounts,
                countsKnown = countsKnown,
                onToggleFocus = { f -> focus = if (f in focus) focus - f else focus + f },
                allTypes = allTypes,
                typeCounts = typeCounts,
                selectedTypes = types,
                onToggleType = { t -> types = if (t in types) types - t else types + t },
                layout = layout,
                onLayout = { onLayout(it) },
                range = range,
                onRange = { range = it },
                sort = sort,
                onSort = { sort = it },
                labelOptions = availableLabels,
                selectedLabels = labelFilter,
                onToggleLabel = { l -> labelFilter = if (l in labelFilter) labelFilter - l else labelFilter + l },
                milestones = availableMilestones,
                selectedMilestone = milestoneFilter,
                onMilestone = { m -> milestoneFilter = if (milestoneFilter == m) null else m },
                query = query,
                onQuery = { query = it },
                onReset = {
                    category = NotifCategory.UNREAD
                    focus = emptySet()
                    types = emptySet()
                    onLayout(NotifLayout.FLAT)
                    range = NotifRange.ALL
                    sort = NotifSort.NEWEST
                    labelFilter = emptySet()
                    milestoneFilter = null
                    query = ""
                    expandedGroups.value = emptySet()
                },
                onSaveTask = { name ->
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        // 空名字在抽屉里长得和「保存成功」一样（按钮只是变灰），必须明说
                        toast(context, strings.resolve(context, NotifOwnedKey.ERROR_TASK_NAME_EMPTY))
                        false
                    } else {
                        // 同名覆盖：用户改名重存时不该堆出两条一样的任务
                        val next = tasks.filterNot { it.name == trimmed } +
                            NotifFilterStore.SavedTask(
                                name = trimmed,
                                category = category,
                                focus = focus,
                                types = types,
                                range = range,
                                sort = sort,
                                labels = labelFilter,
                                milestone = milestoneFilter,
                            )
                        tasks = next
                        NotifFilterStore.saveTasks(filterPrefs, accountKey, next)
                        toast(context, strings.resolve(context, NotifOwnedKey.TOAST_TASK_SAVED, trimmed))
                        true
                    }
                },
                onDismiss = { drawerOpen = false },
            )
        }

        // ── 任务改名（轨道上长按任务图标 → 改名）──
        renamingTask?.let { old ->
            var draft by remember(old) { mutableStateOf(old) }
            AlertDialog(
                onDismissRequest = { renamingTask = null },
                title = {
                    Text(
                        notifText(NotifOwnedKey.ACTION_RENAME),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextPrimary,
                    )
                },
                text = {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = Primer.TextPrimary),
                        cursorBrush = SolidColor(Primer.Blue500),
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val newName = draft.trim()
                            when {
                                newName.isEmpty() -> toast(context, strings.resolve(context, NotifOwnedKey.ERROR_TASK_NAME_EMPTY))
                                newName == old -> renamingTask = null
                                else -> {
                                    // 同名覆盖（与保存同一条规则）：先去掉目标名的那条，再把这条改名
                                    val next = tasks.filterNot { it.name == newName }
                                        .map { if (it.name == old) it.copy(name = newName) else it }
                                    tasks = next
                                    NotifFilterStore.saveTasks(filterPrefs, accountKey, next)
                                    if (appliedTask == old) appliedTask = newName
                                    renamingTask = null
                                }
                            }
                        },
                    ) {
                        Text(notifText(NotifTextKey.ACTION_SAVE), color = Primer.Blue500)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { renamingTask = null }) {
                        Text(notifText(NotifTextKey.ACTION_CANCEL), color = Primer.TextSecondary)
                    }
                },
            )
        }

        // ── 多选底部操作条（进入/退出多选时列表原地不动）──
        AnimatedVisibility(
            visible = inSelection,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = barReserved),
        ) {
            NotifSelectionBar(
                selectedCount = selected.size,
                running = bulkRunning,
                // 批量动作只作用于「可见的选中项」：不会误伤被筛选掉 / 已归档的条目
                onRead = { runBulk(BulkOp.READ, selected) },
                onDone = { runBulk(BulkOp.DONE, selected) },
                onMute = { runBulk(BulkOp.MUTE, selected) },
                onMore = { sheetTarget = items.firstOrNull { it.id in selected } },
                onExit = { exitSelection() },
            )
        }

        // ── 撤销条 ──
        UndoBar(
            state = undo,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    bottom = barReserved + if (inSelection) 66.dp else 12.dp,
                ),
            onDismiss = { undo = null },
        )
    }

    // ── 长按快捷动作面板 ──
    sheetTarget?.let { target ->
        val bulkMode = inSelection
        NotifActionSheet(
            target = target,
            bulkMode = bulkMode,
            selectionCount = selected.size,
            onDismiss = { sheetTarget = null },
            onMarkRead = { markReadLocal(listOf(target)); markReadRemote(target); sheetTarget = null },
            onMarkUnread = {
                // 折叠行整行恢复未读：组内 N 条都要动，只动代表那条会让折叠行「半读」
                if (bulkMode) {
                    val ids = expandFoldIds(selected).toSet()
                    markUnreadLocal(items.filter { it.id in ids })
                } else {
                    markUnreadLocal(items.filter { it.id in target.allIds.toSet() })
                }
                sheetTarget = null
            },
            onMarkDone = {
                if (bulkMode) runBulk(BulkOp.DONE, selected) else markDoneRemote(target)
                sheetTarget = null
            },
            // 「丢弃」只出现在**已完成**分类：它是归档区的清理动作。
            // 放在收件箱分类里会与「完成」抢语义（用户分不清「完成」和「丢弃」哪个才是收拾干净）
            showDiscard = !bulkMode && category == NotifCategory.DONE,
            onDiscard = {
                // 已完成的行来自本地归档，不在 `items` 里 —— 目标集合必须从**渲染行 + 归档行**取，
                // 否则批量丢弃会「点了没反应」（`items.filter { id in selected }` 恒为空）
                val targets = if (bulkMode) {
                    (rows + doneItems).distinctBy { it.id }.filter { it.id in selected }
                } else {
                    listOf(target)
                }
                discardWithUndo(targets)
                sheetTarget = null
            },
            onMute = {
                // 折叠行代表 N 条，逐条静音 —— 只静音代表那条，其余几条下次仍会推送
                val ids = expandFoldIds(if (bulkMode) selected else setOf(target.id))
                scope.launch {
                    // 远端写经模块（串行 + 120ms 间隔；静音不改列表内容，成功后不做失效）
                    val ok = sources.mutations.mute(ids)
                    if (ok) toast(context, strings.resolve(context, NotifOwnedKey.TOAST_CONVERSATION_MUTED)) else toast(context, strings.resolve(context, NotifOwnedKey.ERROR_MUTE_FAILED))
                }
                sheetTarget = null
            },
            onCopyLink = {
                if (bulkMode) copyLinks(strings, context, items.filter { it.id in expandFoldIds(selected).toSet() })
                else copyLinks(strings, context, items.filter { it.id in target.allIds.toSet() })
                sheetTarget = null
            },
            onOpenBrowser = { openInBrowser(strings, context, target); sheetTarget = null },
            onShare = { shareThread(strings, context, target); sheetTarget = null },
            onMultiSelect = { enterSelection(target) },
            onExitSelection = { exitSelection(); sheetTarget = null },
        )
    }
}

// ───────────────────────────────── 顶部栏 ─────────────────────────────────

/**
 * 消息页顶部：**只有一行** —— 左边「消息」标题 + 未读徽标，右边筛选 / 刷新 / 已读三枚图标。
 *
 * 标题行下面原先还有一行三张等宽的动作卡（[NotifActionRow]，34dp 高），整行让给了列表：
 * 三枚动作压成纯图标并进标题行右侧，与标题、未读徽标同一条基线。
 *
 * 未读徽标是**圆形**的（1~2 位正圆、`99+` 退化成胶囊，见 `RoundCountBadge`），0 时不显示；
 * 三枚图标各自的计数在右上角角标上（筛选 = 当前筛选下的结果条数、已读 = 未读数），点击做动作、
 * 长按出提示气泡。
 */
@Composable
private fun NotifScaffold(
    unread: Int,
    filterActive: Boolean,
    resultCount: Int,
    filterOpen: Boolean,
    onFilter: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
    appliedList: NotifList?,
    appliedTask: String?,
    tasks: List<String>,
    railOpen: Boolean,
    onToggleRail: () -> Unit,
    onSelectList: (NotifList) -> Unit,
    onSelectTask: (String) -> Unit,
    onRenameTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    // 统一顶栏：标题卡（未读徽标跟标题同卡）+ 扩展常驻槽（中间槽）+ 三枚图标动作钉在右缘。
    // 动作条自己不再取外边距 —— 顶栏的左右 12dp 由 [PageHeaderScaffold] 一处给。
    PageHeaderScaffold(
        title = notifText(NotifTextKey.NAV_MESSAGES),
        titleAccessory = {
            // 未读徽标：0 时不显示
            if (unread > 0) {
                Spacer(Modifier.width(8.dp))
                RoundCountBadge(
                    count = unread,
                    containerColor = Primer.Blue500,
                    contentColor = Color.White,
                    size = 18.dp,
                    fontSize = 11.sp,
                )
            }
        },
        center = {
            NotifListRail(
                appliedList = appliedList,
                appliedTask = appliedTask,
                tasks = tasks,
                expanded = railOpen,
                onToggleExpanded = onToggleRail,
                onSelectList = onSelectList,
                onSelectTask = onSelectTask,
                onRenameTask = onRenameTask,
                onDeleteTask = onDeleteTask,
            )
        },
        actions = {
            NotifActionRow(
                unread = unread,
                filterActive = filterActive,
                resultCount = resultCount,
                filterOpen = filterOpen,
                onFilter = onFilter,
                onRefresh = onRefresh,
                onMarkAllRead = onMarkAllRead,
            )
        },
        content = content,
    )
}

// ───────────────────────────────── 撤销条 ─────────────────────────────────

/** 可撤销操作：本地状态整体回滚（远端不可逆，见 [NotificationScreen] 的 runBulk 注释）。 */
private data class UndoState(val message: String, val restore: () -> Unit)

private const val UNDO_WINDOW_MS = 5000L

/** 后台回源的指示器：延迟这么久才出现（缓存秒回时不闪）。 */
private const val HINT_DELAY_MS = 150L

/** 后台回源的指示器：出现后至少停留这么久（回源很快时也不闪）。 */
private const val HINT_MIN_MS = 400L

@Composable
private fun UndoBar(state: UndoState?, modifier: Modifier = Modifier, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = state != null,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        Surface(
            color = Primer.Gray900,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 8.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state?.message.orEmpty(),
                    fontSize = 13.sp,
                    // 这层底是 `Gray900`（强调底）：深色下反转为浅底深字，
                    // 写死白色会变成浅底白字（对比度约 1.1，等于看不见）。
                    color = Primer.OnEmphasis,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    notifText(NotifTextKey.ACTION_UNDO),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    // 浮层反色：深色下底是浅的，亮蓝会掉到 3.4，必须换 `inverseAccent`。
                    color = Primer.InverseAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            state?.restore?.invoke()
                            onDismiss()
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

// ───────────────────────────────── 列表 ─────────────────────────────────

@Composable
private fun NotificationList(
    /** 悬浮栏让位高度：列表尾部留白按它抬到「栏高 + 16dp」（见 [NotificationScreen] 的 `barReserved`）。 */
    barReserved: Dp,
    /** 顶栏让出的顶部留白：首条落在顶栏下面，滚起来从卡片底下穿过去。 */
    listTopPadding: Dp = 0.dp,
    /** 排在列表首位的内容（预加载提示 / 权限横幅）：跟着列表一起滚。 */
    header: (@Composable () -> Unit)? = null,
    state: LoadState,
    rows: List<Notification>,
    category: NotifCategory,
    layout: NotifLayout,
    expandedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    /** 评审富化结果（PR 行才有）；没拿到就没有条目，行上不显示评审徽标。 */
    prMeta: Map<String, NotifPrMeta>,
    /** 未解决讨论扫描结果（按需拉取）。 */
    threadScans: Map<String, NotifThreadScan>,
    /** 正在扫描 → 空列表要说明「还在核对」，而不是「没有匹配」。 */
    scanningThreads: Boolean,
    typeFiltered: Boolean,
    /** 有搜索词时，空列表要说「没有匹配」而不是「全部读完了」。 */
    searching: Boolean,
    selectionEnabled: Boolean,
    forceExpandGroups: Boolean,
    previews: Map<String, NotificationPreview>,
    selectedIds: Set<String>,
    listState: LazyListState,
    foldExpanded: Set<String>,
    onToggleFold: (String) -> Unit,
    onClick: (Notification) -> Unit,
    onLongClick: (Notification) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleGroupSelection: (List<String>) -> Unit,
    onSwipeRead: (Notification) -> Unit,
    /** 左滑丢弃（只在「已完成」分类里接线，见 [SwipeToReadRow]）。 */
    onDiscard: (Notification) -> Unit,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRangeSelect: (String) -> Unit,
    renderOrder: List<String>,
    /** 主列表换成「另一套数据源」（本地归档 / 搜索）时是哪一枚；null = 普通消息列表。 */
    altList: NotifList?,
    /** 另一套数据源的行；搜索源在加载完成前为 null。 */
    altRows: List<Notification>?,
    /** 另一套数据源的三态（只有搜索源会加载 / 失败）。 */
    altState: LoadState,
    /** 轨道列表「待我审查 PR」应用中（空态要说这套口径的话，而不是「没有未读消息」）。 */
    reviewList: Boolean,
    /** 「待我审查 PR」还没核对完（空列表要显示「正在核对」而不是「没有」）。 */
    verifyingReview: Boolean,
    onOpenAlt: (Notification) -> Unit,
    /** 搜索源列表的失败重试。 */
    onRetryAlt: () -> Unit,
    onRestorePastIssue: (Notification) -> Unit,
) {
    // 多选态的「长按 → 区间 / 按住划过刷选」放在列表容器上统一处理，而不是每行各写一份 ——
    // 手指跨行时只有容器能看到完整位移。普通态直接 return（不挂手势检测器），
    // 行自己的 combinedClickable 负责长按菜单。
    //
    // 分组布局下 LazyColumn 的每个 item 是**一整个分组容器**（key = `repo:x` / `thread:x` / `l2repo:x`），
    // 通知行嵌在容器内部：指针只能映射到容器 key，因此必须把「容器 key → 它包含的 id」查出来，
    // 否则刷选在三种分组布局下永远匹配不上（划过即选中失效）。
    val keyToIds = remember(rows, layout) { renderKeyToIds(rows, layout) }
    val haptics = LocalHapticFeedback.current
    val dragSelectModifier = Modifier.pointerInput(selectionEnabled, renderOrder, keyToIds) {
        if (!selectionEnabled) return@pointerInput
        // 一行可能对应多条（分组）：区间端点取这一行的**首尾 id**，
        // 两次合并即可把整行纳入区间（同一分组在渲染序里必然是连续的一段）。
        fun selectRowAt(y: Float) {
            val key = idAtOffset(y, listState.layoutInfo) ?: return
            val ids = keyToIds[key] ?: return
            ids.firstOrNull()?.let(onRangeSelect)
            ids.lastOrNull()?.let(onRangeSelect)
        }
        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                // 长按进入「区间 / 刷选」时补一次触觉确认：多选态下每行不再有自己的长按菜单，
                // 没有反馈就分不清「长按没生效」还是「这一行本来就没反应」
                // （Compose 手势文档建议在长按 / 拖动开始时给 haptic 反馈）。
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                selectRowAt(offset.y)
            },
            onDrag = { change, _ -> selectRowAt(change.position.y) },
        )
    }

    // ── 分组结构：按「数据 + 布局」算一次（review #4 P1-9a「折叠在组合体现算」）──
    // 每帧重组都重新 `groupBy` 是纯浪费：分组只依赖 rows 与布局；而 rows 已经是
    // `derivedStateOf` 的稳定实例，所以 `remember` 的 key 比较也退化成引用比较。
    val byRepo = remember(rows, layout) {
        if (layout == NotifLayout.GROUP_BY_REPO || layout == NotifLayout.TWO_LEVEL) {
            rows.groupBy { it.repoFullName }
        } else {
            emptyMap()
        }
    }
    val byThread = remember(rows, layout) {
        if (layout == NotifLayout.MERGE_BY_THREAD) rows.groupBy { it.url.ifBlank { it.id } } else emptyMap()
    }
    val byThreadInRepo = remember(byRepo, layout) {
        if (layout == NotifLayout.TWO_LEVEL) {
            byRepo.mapValues { (_, list) -> list.groupBy { it.url.ifBlank { it.id } } }
        } else {
            emptyMap()
        }
    }

    // 壳的 `BranchbaseLazyColumn` 在模块里没有（它是壳的包装容器）；这里用裸 `LazyColumn`，
    // 尾部留白按同一条规则算：栏可见时至少「栏高 + 16dp」，原留白（110dp）更大则保留。
    val listBottom = if (barReserved > 0.dp) maxOf(110.dp, barReserved + 16.dp) else 110.dp
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(dragSelectModifier)
            // 多选态把整个列表标记为「可选择集合」：读屏会把每个 selectable 行播报成
            // 「第 x 项，共 y 项」，否则每行都是孤立控件，用户不知道自己在列表里的位置。
            .then(if (selectionEnabled) Modifier.selectableGroup() else Modifier),
        // 列表改为**浮层卡**（1.4.99 风格统一）：每行自己带 `padding(horizontal = 12dp)`
        // 与 `cardSurface()`，容器只管上下 —— 否则会变成「卡里再套一层内边距」，左右各多 24dp。
        contentPadding = PaddingValues(top = 4.dp + listTopPadding, bottom = listBottom),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        header?.let { item(key = "__header__") { it() } }
        if (altList != null) {
            // 「另一套数据源」（本地归档 / 搜索）：行上只有「打开」，归档多一个「恢复未读」
            when (altState) {
                LoadState.Loading -> {
                    item(key = "__alt_skeleton__") {
                        ProvideShimmer {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                repeat(6) { NotificationSkeleton() }
                            }
                        }
                    }
                }
                is LoadState.Failed -> {
                    item(key = "__alt_error__") { ErrorState(altState.message, onRetryAlt) }
                }
                LoadState.Content -> {
                    if (altRows.isNullOrEmpty()) {
                        item(key = "__alt_empty__") {
                            EmptyState(category, typeFiltered, searching, scanningThreads, altList = altList)
                        }
                    } else {
                        items(altRows, key = { it.id }) { n ->
                            Box(Modifier.animateItem()) {
                                AltListRow(
                                    n = n,
                                    onClick = { onOpenAlt(n) },
                                    onRestore = if (altList.source == NotifListSource.ARCHIVE) {
                                        { onRestorePastIssue(n) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else when (state) {
            LoadState.Loading -> {
                // 一整格装 6 行骨架，而不是 `items(6) { NotificationSkeleton() }`：
                // ProvideShimmer 只在这一格里存在 —— 一条动画驱动 6 行。
                // 旧写法是每行各自 `rememberInfiniteTransition`（6 条动画 + 每帧 6 次重组）。
                item(key = "__skeleton__") {
                    ProvideShimmer {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(6) { NotificationSkeleton() }
                        }
                    }
                }
            }
            is LoadState.Failed -> {
                item(key = "__error__") { ErrorState(state.message, onRetry) }
            }
            LoadState.Content -> {
                if (rows.isEmpty()) {
                    item(key = "__empty__") {
                        EmptyState(
                            category,
                            typeFiltered,
                            searching,
                            scanningThreads,
                            reviewList = reviewList,
                            verifyingReview = verifyingReview,
                        )
                    }
                } else {
                    val rowContent: @Composable (Notification) -> Unit = { n ->
                        NotificationRow(
                            n = n,
                            preview = previews[n.id],
                            review = prMeta[n.id],
                            unresolved = threadScans[n.id],
                            selectionEnabled = selectionEnabled,
                            selected = n.id in selectedIds,
                            foldOpen = n.id in foldExpanded,
                            onToggleFold = { onToggleFold(n.id) },
                            onClick = { onClick(n) },
                            // 多选态下长按交给容器做区间/刷选，行不再触发「进入多选」
                            onLongClick = if (selectionEnabled) null else ({ onLongClick(n) }),
                            onToggleSelection = { onToggleSelection(n.id) },
                            onSwipeRead = { onSwipeRead(n) },
                            category = category,
                            onDiscard = onDiscard,
                        )
                    }
                    when (layout) {
                        NotifLayout.FLAT -> {
                            items(rows, key = { it.id }) { n ->
                                // 增删动画：拉到新通知时滑入、已读移除时收起（列表带 key，位置动画才有意义）
                                Box(Modifier.animateItem()) { rowContent(n) }
                            }
                        }
                        NotifLayout.GROUP_BY_REPO -> {
                            for ((repoName, list) in byRepo) {
                                val expanded = forceExpandGroups || repoName in expandedGroups
                                item(key = "repo:$repoName") {
                                    NotifGroupHeader(
                                        title = repoName,
                                        unreadCount = list.count { it.unread },
                                        expanded = expanded,
                                        selectionMode = forceExpandGroups,
                                        selectedState = groupSelectedState(list.map { it.id }, selectedIds),
                                        onToggleSelection = { onToggleGroupSelection(list.map { it.id }) },
                                        onToggle = { onToggleGroup(repoName) },
                                    )
                                }
                                if (expanded) {
                                    items(list, key = { it.id }) { n ->
                                        Box(Modifier.animateItem()) { rowContent(n) }
                                    }
                                }
                            }
                        }
                        NotifLayout.MERGE_BY_THREAD -> {
                            for ((threadKey, list) in byThread) {
                                val expanded = forceExpandGroups || threadKey in expandedGroups
                                item(key = "thread:$threadKey") {
                                    NotifGroupHeader(
                                        title = list.first().title,
                                        unreadCount = list.count { it.unread },
                                        expanded = expanded,
                                        selectionMode = forceExpandGroups,
                                        selectedState = groupSelectedState(list.map { it.id }, selectedIds),
                                        onToggleSelection = { onToggleGroupSelection(list.map { it.id }) },
                                        onToggle = { onToggleGroup(threadKey) },
                                    )
                                }
                                if (expanded) {
                                    items(list, key = { it.id }) { n ->
                                        Box(Modifier.animateItem()) { rowContent(n) }
                                    }
                                }
                            }
                        }
                        NotifLayout.TWO_LEVEL -> {
                            for ((repoName, list) in byRepo) {
                                val repoExpanded = forceExpandGroups || repoName in expandedGroups
                                item(key = "l2repo:$repoName") {
                                    NotifGroupHeader(
                                        title = repoName,
                                        unreadCount = list.count { it.unread },
                                        expanded = repoExpanded,
                                        selectionMode = forceExpandGroups,
                                        selectedState = groupSelectedState(list.map { it.id }, selectedIds),
                                        onToggleSelection = { onToggleGroupSelection(list.map { it.id }) },
                                        onToggle = { onToggleGroup(repoName) },
                                    )
                                }
                                if (!repoExpanded) continue
                                for ((tKey, threadList) in byThreadInRepo[repoName].orEmpty()) {
                                    if (threadList.size > 1) {
                                        val threadExpanded = forceExpandGroups || tKey in expandedGroups
                                        item(key = "l2thread:$repoName|$tKey") {
                                            NotifGroupHeader(
                                                title = threadList.first().title,
                                                unreadCount = threadList.count { it.unread },
                                                expanded = threadExpanded,
                                                selectionMode = forceExpandGroups,
                                                selectedState = groupSelectedState(threadList.map { it.id }, selectedIds),
                                                onToggleSelection = { onToggleGroupSelection(threadList.map { it.id }) },
                                                onToggle = { onToggleGroup(tKey) },
                                            )
                                        }
                                        if (threadExpanded) {
                                            items(threadList, key = { it.id }) { n ->
                                                Box(Modifier.animateItem()) { rowContent(n) }
                                            }
                                        }
                                    } else {
                                        val n = threadList.first()
                                        item(key = n.id) { Box(Modifier.animateItem()) { rowContent(n) } }
                                    }
                                }
                            }
                        }
                    }
                    // 分页 footer：进入可视即自动拉下一页（无限滚动），同时它本身也是**一个真的能点的按钮**。
                    //
                    // 旧写法只在加载中画转圈、其余时候画一行**不可点**的「加载更多」：
                    // 自动触发若没生效（结果被当前筛选滤空 / 游标没拿到 / 上页请求被缓存吞掉），
                    // 这一行就永久停在那里 —— 看起来是「还有更多，点我」，实际点了没有任何反应。
                    // 现在两种状态都诚实：加载中说明正在加载，非加载中就是可点的「加载更早的消息」。
                    if (hasMore) {
                        item(key = "__load_more__") {
                            LaunchedEffect(Unit) { onLoadMore() }
                            LoadMoreFooter(loading = loadingMore, onLoadMore = onLoadMore)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「全部」列表的未读**行**数（驱动底部导航的徽标；纯函数，见 `NotificationCiFoldTest`）。
 *
 * 为什么按行而不按条：折叠行在屏幕上就是一个未读点，报 8 会让徽标与眼睛看到的对不上。
 *
 * ⚠️ 顺序要求：必须**先折叠再筛未读**。反过来先把未读挑出来的话，组里已读的那几条被抽走、
 * 折叠组不再成立 —— 「8 条折成 1 行」在这里会退回 3 行，徽标报 3 而屏幕上只有一个点。
 *
 * 输入需要已按时间倒序（与其他折叠调用同一前提）；顺序不对只会让折叠被切成几段、
 * 结果偏大，不会漏报未读。
 */
internal fun unreadRowCount(list: List<Notification>): Int {
    val unreadIds = list.filterTo(mutableSetOf()) { it.unread }.mapTo(mutableSetOf()) { it.id }
    if (unreadIds.isEmpty()) return 0
    return collapseCiRuns(list).count { row -> row.allIds.any { it in unreadIds } }
}

/**
 * 把手指位置映射到当前可见**渲染行**的 key（刷选用）。
 *
 * 分组布局下渲染行就是分组容器（`repo:x` / `thread:x` / `l2repo:x`），
 * 需要再用 [renderKeyToIds] 换成它包含的通知 id（行 item 即它自己，组头映射到整组）。
 * 落在 footer / 骨架屏上返回其 key（查不到映射即忽略）。
 */
private fun idAtOffset(y: Float, info: LazyListLayoutInfo): String? {
    val hit = info.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: return null
    return hit.key as? String
}

/**
 * 多选集合的纯函数（`internal` 是为了可单测，见 `NotificationSelectionTest`）。
 *
 * 抽出来的理由：选中集合与可见集合会**各自变化** —— 换分类 / 类型 / 时间范围、下拉刷新、
 * 「完成」归档都会换掉一批可见条目。两者不收敛时，出问题的地方全在边界上：
 * 「全选」判断用 `size >=` 会失真、批量操作会打到看不见的条目、分组头半选态算错。
 * 这些都不该靠真机点出来。
 */

/** 有效选中集合 = 用户点过的 ∩ 当前可见（看不见的 id 一律不参与计数与批量操作）。 */
internal fun effectiveSelection(selectedIds: Set<String>, visibleIds: Set<String>): Set<String> =
    if (selectedIds.isEmpty() || visibleIds.isEmpty()) emptySet() else selectedIds intersect visibleIds

/** 是否「已全选」：可见集合非空，且其中每一条都在选中集合里。 */
internal fun isAllVisibleSelected(selectedIds: Set<String>, visibleIds: Set<String>): Boolean =
    visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }

/** 「全选 / 全不选」的下一状态：已全选 → 清空，否则 → 选中当前可见的全部。 */
internal fun toggledAllSelection(selectedIds: Set<String>, visibleIds: Set<String>): Set<String> =
    if (isAllVisibleSelected(selectedIds, visibleIds)) emptySet() else visibleIds

/** 分组头的三种选中态（半选必须有独立信号，否则用户无法判断「点了会不会全取消」）。 */
internal fun groupSelectedState(ids: List<String>, selected: Set<String>): GroupSelectState {
    val on = ids.count { it in selected }
    return when {
        on == 0 -> GroupSelectState.NONE
        on == ids.size -> GroupSelectState.ALL
        else -> GroupSelectState.MIXED
    }
}

internal enum class GroupSelectState { NONE, ALL, MIXED }

/**
 * 行几何：**行外留白与卡面圆角只此一份**。
 *
 * 为什么必须是常量，而不是「卡面一处、滑动底色一处」各写一遍数字：
 * [SwipeToReadRow] 的提示底色画在内容**之下**，它必须和卡面是同一副脚印 ——
 * 左右 12dp、上下 3dp 的留白只让卡面让开、底色不让开，静止时就会从卡片四周
 * 透出一圈 12% 的色（真机反馈的「红 / 蓝底色没有收束到卡片底」）。
 * 各写一份数字，改卡距 / 圆角时必然漂一次 —— 1.4.99 把留白挪进滑动盒、
 * 圆角 8dp 改 12dp 时就是这么漏的。
 */
private val NotifRowPadH = 12.dp
private val NotifRowPadV = 3.dp
private val NotifRowShape = RoundedCornerShape(12.dp)

/**
 * 单条消息行。
 *
 * 形态是**行 + 分隔线**，不是卡片盒：浅色主题下卡片底与页面底都是纯白（`canvas = canvasSubtle`），
 * 卡片原本只靠那圈灰边撑着，一屏十几个盒子就是「空格子」观感的来源。
 *
 * 识别特征保留「类型图标块」；未读额外有左侧 3dp 蓝色竖条 + 极浅蓝底 + 加粗标题 + 尾点
 * （多重视觉冗余，不依赖单一信号，色弱 / 灰度屏也能区分）。
 *
 * ## 布局结构（固定「识别槽」，多选方框不再与标题重叠）
 *
 * 正文顺序对齐 DioHub - Dev：元信息行（仓库 #号 · 原因 · 时间）在**最上**、标题居中、
 * 评论预览在**最下**。理由见 README「卡片的约束」表 —— 「哪来的、什么时候」是定位坐标，
 * 先给坐标再读标题；预览仍是「要不要点进去」的依据，但标题必须是第一眼看到的那一行。
 *
 * ```
 *  ▍┌──────┐  仓库 #号 · [原因]              2 天前
 *  ▍│ 识别 │  标题（最多 2 行）
 *  ▍│ 槽位 │  评论预览（作者：正文）
 *  ▍└──────┘  ⌄ 展开其余 7 次        ← 折叠行才有（见 FoldExpandRow）
 * ─────────────────────────────────────────────────  ← 1dp 分隔线
 *  ▍ = 未读竖条（overlay 绘制，不占布局宽度）
 * ```
 *
 * 三条硬约束（上一版正是这里出的问题）：
 * 1. **行首槽位固定 32dp**：普通态是类型图标块、多选态是 20dp 复选方框，两者都锚在同一个
 *    32dp 槽里。上一版多选态把 32dp 图标直接换成 24dp 的 M3 `Checkbox`，标题左边界会跳 8dp；
 *    而 M3 Checkbox 按「独立控件」设计（内部 `wrapContentSize` + `requiredSize` + 最小触摸目标），
 *    在 `size(...)`/`padding(...)` 组合下会按自身约束重新落位，方框被画到槽位之外压住标题。
 * 2. **未读竖条 overlay 绘制**（`matchParentSize` + [drawBehind]）：作为 flex 子项时，
 *    未读行比已读行少 3dp 正文宽度，同样的标题会换行到不同位置。
 * 3. **方框只表达状态，点击归整行**：多选态整行是触摸目标（Material 列表选择规范），
 *    方框自身不带点击与最小触摸目标，选择语义由整行的 `selectable` 统一提供。
 *
 * 手势分工（[selectionEnabled] = 当前是否处于多选态）：
 * - 非多选态：点击 → 打开（未读时顺带标已读并打远端）；长按 → 快捷动作面板（单条动作，
 *   多选是面板里的一个显式选项）；
 * - 多选态：点击 → 切换选中（不跳转）；长按由列表容器接管做区间 / 刷选；
 * - **左滑 / 右滑两个方向同效** → 标记已读、复位、不跳转，**多选态下一律禁用**：
 *   旧实现用「是否平铺布局」同时控制多选和滑动，导致多选态下未选中的未读行仍可被滑动，
 *   批量选择过程中很容易误触把行标成已读。现在改为「多选态一律禁用滑动」，
 *   并且滑动在 4 种布局下都可用（此前只在平铺布局可用属于顺带的耦合，并非设计）。
 */
@Composable
private fun NotificationRow(
    n: Notification,
    preview: NotificationPreview? = null,
    /** 评审富化结果（PR 才有）；null = 没核对到，不显示徽标。 */
    review: NotifPrMeta? = null,
    /** 未解决讨论扫描结果；null = 没扫过（不显示徽标，也不当成 0）。 */
    unresolved: NotifThreadScan? = null,
    selectionEnabled: Boolean,
    selected: Boolean,
    /** 折叠行是否已展开（见 [NotifFold]；普通行恒为 false） */
    foldOpen: Boolean,
    onToggleFold: () -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onToggleSelection: () -> Unit,
    onSwipeRead: () -> Unit,
    /** 当前分类：决定滑动语义（「已完成」是左滑丢弃，其余是标记已读）。 */
    category: NotifCategory,
    onDiscard: (Notification) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // 按下反馈：缩放值在 graphicsLayer 里读，只在绘制阶段消费（不触发每帧重组）。
    // ⚠️ graphicsLayer 必须排在 clip/background **之前** —— 否则只缩内容不缩底。
    val press = rememberPressFeedback(pressedScale = 0.985f)
    // 左滑 = 丢弃（带 5 秒撤销），**所有分类都可用**；右滑 = 标记已读（只有未读行才接）。
    //
    // 为什么不再只限「已完成」：卡片化之后，用户在任何一个分类里都期望「滑一下就清掉这张卡」，
    // 而右滑已读在「全部 / 参与」里不会让行消失（行还在，只是去掉未读标记）——
    // 于是看起来像「滑了没用」。左滑丢弃在本地把 id 写进 `NotifDiscard`（不动归档；远端在撤销窗口结束后标记为 done），
    // 撤销只需把 id 撤掉，是这一屏里唯一「滑完真的少一张卡」的语义。
    val discardBelow = if (!selectionEnabled) onDiscard else null
    SwipeToReadRow(enabled = !selectionEnabled && n.unread, onRead = onSwipeRead, discard = discardBelow?.let { d -> { d(n) } }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 卡距 3dp（相邻两行共 6dp 空白，与首页 / 搜索结果的列表卡同一个数）。
                // 内边距放在最外层：卡面（阴影 + 圆角 + 底）只包住内容，不包住留白。
                // ⚠️ 但滑动盒（`SwipeToReadRow`）**确实**包住了这块留白，所以那边的
                // 提示底色必须戴上同一份留白 + 同一个圆角，见 [NotifRowPadH] / [NotifRowShape]。
                .padding(horizontal = NotifRowPadH, vertical = NotifRowPadV)
                .graphicsLayer {
                    scaleX = press.scale.value
                    scaleY = press.scale.value
                }
                // 卡面：白面 + 4dp 阴影 + 12dp 圆角（同时承担 clip 与不透明底）。
                //
                // 「不透明底」是硬要求，不是装饰：`SwipeToReadRow` 的滑动提示（「✓ 已读」）
                // 画在内容**之下**，内容背景一透明它就常驻透出来 —— 看着就像「已读」两个字
                // 和标题叠在一起。`cardSurface` 的底是不透明的 `canvasSubtle`，正好挡住。
                .cardSurface(shape = NotifRowShape)
                // 未读**不铺底**（真机复看后的修正）：一屏里未读常常是多数，
                // 每行都带底色会让「高亮」失去对比对象。未读只靠左侧竖条 + 粗标题 + 尾部圆点。
                // 这里只叠选中色。
                .background(if (selected) Primer.Blue500.copy(alpha = 0.06f) else Color.Transparent)
                // 选中态另加一圈描边：多选时底色只差 6%，只有底没有边的话，
                // 在浅色屏 / 强光下几乎看不出哪几行被选中了
                .then(
                    if (selected) {
                        Modifier.border(1.5.dp, Primer.BorderControl, NotifRowShape)
                    } else {
                        Modifier
                    },
                )
                // 多选态用 selectable + Role.Checkbox：读屏会播报「已选中 / 未选中，复选框」；
                // 只画一个方框（不带语义）时，无障碍用户完全不知道行处于什么选择状态。
                .then(
                    if (selectionEnabled) {
                        Modifier.selectable(
                            selected = selected,
                            role = Role.Checkbox,
                            interactionSource = press.interaction,
                            indication = null,
                            onClick = onToggleSelection,
                        )
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = press.interaction,
                            indication = null,
                            // 长按 → 快捷动作面板，补一次触觉确认：
                            // 没有反馈就分不清「长按没生效」还是「这一行本来就没反应」
                            onLongClick = onLongClick?.let { action ->
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    action()
                                }
                            },
                            onClick = onClick,
                        )
                    },
                ),
        ) {
            val unreadBar = Primer.AccentText
            Box(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    NotificationLead(
                        selectionEnabled = selectionEnabled,
                        selected = selected,
                        n = n,
                        foldCount = n.fold?.count ?: 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        // 元信息行（仓库 #号 · 原因 · 时间）提到标题**上方** —— 排布对齐 DioHub - Dev：
                        // 「哪来的、什么时候」是定位坐标，先给坐标再读标题，扫一眼就能决定要不要点进去。
                        // 仓库名仍用 weight(fill = false)：短名字时原因胶囊与时间贴右，长名字先省略号。
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                n.repoFullName + (n.targetNumber?.let { " #$it" } ?: ""),
                                fontSize = 12.sp,
                                color = Primer.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            // 原因标签只在「这条通知要我动手」时出现（见 Notification.reasonHighSignal）：
                            // 同屏 8 个「CI 运行结果」只是重复占位，结论已经在标题里。
                            // 文案没丢 —— 长按动作面板仍会读 reasonLabel。
                            if (n.reasonHighSignal) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    notifText(n.reasonLabelKey),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    // 用**文字色**角色而不是填充色：填充色压在自己的 12% 浅底上
                                    // 过不了 WCAG AA（WARNING 只有 2.6、DANGER 3.9、ACCENT 4.4）
                                    color = n.reasonColor.textColor(),
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(n.reasonColor.textColor().copy(alpha = 0.12f))
                                        .padding(horizontal = 7.dp, vertical = 1.dp),
                                )
                            }
                            // 折叠行 = 同一条 CI 连挂 N 次：计数从图标位挪到这里，
                            // 与仓库 / 时间同一条基线（不再压住图标），也顺带解释下面那句
                            // 「展开其余 N-1 次」是从哪儿来的
                            val foldMeta = n.fold
                            if (n.isFolded && foldMeta != null) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "×${foldMeta.count}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Primer.Blue500,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Primer.Blue500.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                            // 「我的评审」徽标：只表达**我的**下一步。
                            // 整体结论（reviewDecision）是别人的结论，塞进同一行会让「已打回」
                            // 分不清是谁打回的 —— 它放在长按面板里。
                            val reviewBadge = when (stageOf(review)) {
                                NotifReviewStage.WAITING_ME ->
                                    notifText(NotifOwnedKey.LABEL_REVIEW_WAITING) to TintRole.ACCENT
                                NotifReviewStage.WAITING_ME_AGAIN ->
                                    notifText(NotifOwnedKey.LABEL_REVIEW_RECHECK) to TintRole.WARNING
                                NotifReviewStage.AWAITING_AUTHOR ->
                                    notifText(NotifOwnedKey.LABEL_REVIEW_AWAITING_AUTHOR) to TintRole.NEUTRAL_SUBTLE
                                else -> null
                            }
                            if (reviewBadge != null) {
                                Spacer(Modifier.width(6.dp))
                                TintTag(reviewBadge.first, reviewBadge.second)
                            }
                            // 未解决讨论：只在**扫到且 > 0** 时显示，带下界标记（超过一页时）
                            val scan = unresolved
                            if (scan != null && scan.unresolved > 0) {
                                Spacer(Modifier.width(6.dp))
                                TintTag(
                                    notifText(
                                        NotifOwnedKey.LABEL_UNRESOLVED_COUNT,
                                        if (scan.truncated) "${scan.unresolved}+" else "${scan.unresolved}",
                                    ),
                                    TintRole.DANGER,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        // 折叠行的汇总文案、以及「无标题」兜底都按**界面语言**渲染：
                        // 模型层的 title 只负责承载数据（折叠时是 `工作流 · 分支`），
                        // 写死中文会让英文界面里的 CI 汇总行读起来还是中文。
                        val foldForTitle = n.fold
                        val rowTitle = when {
                            n.isFolded && foldForTitle != null && foldForTitle.ids.size > 1 ->
                                notifText(
                                    NotifOwnedKey.NOTIFICATION_CI_FOLDED_TITLE,
                                    foldForTitle.workflowName,
                                    foldForTitle.branch,
                                )
                            n.isFolded && foldForTitle != null ->
                                notifText(
                                    NotifOwnedKey.NOTIFICATION_CI_TITLE,
                                    foldForTitle.workflowName,
                                    foldForTitle.branch,
                                )
                            else -> n.title.ifBlank { notifText(NotifOwnedKey.NOTIFICATION_UNTITLED) }
                        }
                        Text(
                            rowTitle,
                            fontSize = 13.5.sp,
                            fontWeight = if (n.unread) FontWeight.Bold else FontWeight.SemiBold,
                            color = Primer.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 折叠行：展开其余运行的入口。没有这个入口，用户会以为消息被吞了 ——
                        // 收起时也必须让人看出「这里其实是 N 条」。
                        // isFolded ⟺ fold != null（见 Notification.isFolded），这里一次收口，
                        // 免得在行渲染里堆 !! 与 ?. 两种写法
                        val fold = n.fold
                        if (n.isFolded && fold != null) {
                            Spacer(Modifier.height(6.dp))
                            FoldExpandRow(
                                fold = fold,
                                open = foldOpen,
                                onToggle = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFold()
                                },
                            )
                        }
                        // 动态预览（最新评论「作者：正文」）下移到标题**下方** —— 对齐 DioHub - Dev，
                        // 它把「最新动态」放在卡片最底。预览仍是「要不要点进去」的关键依据，
                        // 但标题永远是第一眼看到的那一行。未取到（未预取 / 取失败 / 正文为空）时整行不占位。
                        if (preview != null) {
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (preview.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = preview.avatarUrl,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp).clip(CircleShape),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    if (preview.author.isBlank()) preview.body else notifText(NotifOwnedKey.LABEL_PREVIEW_AUTHOR_BODY, preview.author, preview.body),
                                    fontSize = 12.sp,
                                    color = Primer.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        // 相对时间在**渲染期**由原始时间戳算出：快照 / 缓存里的时间不会失真
                        Text(relativeTimeText(n.updatedAtMs), fontSize = 11.sp, color = Primer.TextTertiary)
                        if (n.unread && !selectionEnabled) {
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(unreadBar))
                        }
                    }
                }
                // 未读竖条：overlay 画在最上层，不参与测量（正文宽度与已读行完全一致）。
                // 宽度 3 → **4dp**：去掉未读底之后它是主要的未读信号，3dp 在真机上偏细
                // （已读行是干净白底，4dp 的蓝条边界清楚，不需要靠底色再衬一层）。
                if (n.unread) {
                    Spacer(
                        Modifier.matchParentSize().drawBehind {
                            drawRect(color = unreadBar, size = Size(width = 4.dp.toPx(), height = size.height))
                        },
                    )
                }
            }
        }
    }
}

/**
 * 折叠行的「展开其余 N 次 / 收起」控件 + 展开后的逐条运行明细。
 *
 * 明细里保留每一次运行的**原始标题与时间**，所以折叠不丢信息：收起来是「今天挂了几次」，
 * 展开是「哪几次、什么时候」。
 *
 * ## 真机复看后的两处修正
 *
 * 1. **去掉胶囊边框**：原先是带描边的小胶囊，真机上它压在标题下方、每折都出现一次，
 *    读起来像「第二个标题」，把本已收起来的重复又加回来一层。现在只是一行安静的蓝色文字 +
 *    箭头 —— 它是动作，不是内容。
 * 2. **明细从属于父行**：明细用三级文字色 + 左侧导轨，且**父行不再铺未读底**（见
 *    [NotificationRow]），于是「1 条汇总 + N 条明细」的层次在视觉上真正成立；此前父行带底色时，
 *    明细跟着继承同一片底色，整块连成一片、层次被抹平。
 */
@Composable
private fun FoldExpandRow(fold: NotifFold, open: Boolean, onToggle: () -> Unit) {
    // 在组合里取色（drawBehind 的 lambda 不是 @Composable，里面读不到 Primer）
    val railColor = Primer.Gray200
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (open) notifText(NotifTextKey.ACTION_COLLAPSE) else notifText(NotifOwnedKey.ACTION_EXPAND_REMAINING_RUNS, fold.count - 1),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.AccentText,
            )
            Spacer(Modifier.width(3.dp))
            val rotation by animateFloatAsState(if (open) 180f else 0f, label = "fold-chevron")
            Icon(
                BranchbaseIcons.Filled.ExpandMore,
                contentDescription = null,
                tint = Primer.AccentText,
                modifier = Modifier.size(13.dp).rotate(rotation),
            )
        }
        AnimatedVisibility(visible = open, enter = revealEnter(), exit = revealExit()) {
            Column(
                Modifier
                    .padding(top = 5.dp, start = 1.dp)
                    .drawBehind {
                        // 左侧 2dp 导轨：把明细「挂在」折叠行下面，而不是看起来像新的几条消息
                        drawRect(
                            color = railColor,
                            size = Size(width = 2.dp.toPx(), height = size.height),
                        )
                    }
                    .padding(start = 9.dp),
            ) {
                fold.runs.forEach { run ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            run.title,
                            fontSize = 11.5.sp,
                            color = Primer.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(relativeTimeText(run.updatedAtMs), fontSize = 11.sp, color = Primer.TextTertiary)
                    }
                }
            }
        }
    }
}

/**
 * 行首「识别槽」——固定 32dp，**任何模式下都占位**。
 *
 * 固定宽度的意义有两条：
 * 1. 普通态 ↔ 多选态切换时**标题左边界不动**（旧版 32dp 图标 → 24dp 复选框，标题会左右跳）；
 * 2. 让「方框压到标题」在结构上不可能发生 —— 方框最大 20dp，槽位 32dp，正文从槽位右侧 10dp 才开始。
 *
 * [foldCount] > 1 时（折叠行）在图标块外补一层**错位的圆角描边**：一眼看出「这里是一叠」。
 *
 * 计数（×N）**不再压在图标上** —— 0.54 版把它挂在图标右下角，真机上它盖住了图标的
 * 下半个圆角，读起来像「图标被人贴了张价签」。现在计数挪到标题行句末（见 `NotificationRow`），
 * 图标位只保留「一叠卡」的轮廓暗示。
 */
@Composable
private fun NotificationLead(selectionEnabled: Boolean, selected: Boolean, n: Notification, foldCount: Int) {
    Box(Modifier.size(32.dp), contentAlignment = Alignment.TopStart) {
        if (selectionEnabled) {
            SelectionCheckbox(checked = selected, modifier = Modifier.padding(top = 2.dp))
        } else {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                if (foldCount > 1) {
                    // 只做「还有几条」的暗示：不参与语义（读屏从行文案就能知道条数）
                    Box(
                        Modifier
                            .matchParentSize()
                            .offset(x = 2.5.dp, y = 2.5.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Primer.Gray200, RoundedCornerShape(8.dp)),
                    )
                }
                Icon(
                    n.icon,
                    contentDescription = n.subjectType,
                    tint = n.tint.textColor(),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * 自绘复选方框（20dp，支持「半选」横杠）。
 *
 * 为什么不用 M3 `Checkbox`：
 * 1. 它按**独立控件**设计（内部 `wrapContentSize` + `requiredSize(20dp)`，可点时还会撑出最小触摸目标），
 *    塞进行首窄槽位时，`size(...)`/`padding(...)` 的组合顺序会让方框按内部约束重新落位并画出槽位；
 * 2. 它的勾选语义会和整行 `selectable` 的语义重复，读屏会念两遍；
 * 3. 这里只需要「一个能表达 未选 / 已选 / 半选 的方框」，自绘 20dp 反而完全可控。
 */
@Composable
private fun SelectionCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    mixed: Boolean = false,
) {
    val active = checked || mixed
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .size(20.dp)
            .clip(shape)
            .background(if (active) Primer.Blue500 else Color.Transparent)
            .border(1.5.dp, if (active) Primer.Blue500 else Primer.Gray300, shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            // 半选：M3 没有三态 Checkbox，用一条横杠表达「组内部分选中」
            mixed -> Box(Modifier.size(width = 10.dp, height = 2.dp).background(Color.White))
            checked -> Icon(
                BranchbaseIcons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/**
 * 滑动包装：**收件箱分类里两个方向都是「标记已读」**，**「已完成」里左滑是「丢弃」**。
 *
 * **两个方向都可用**（对齐 DioHub - Dev：左右滑都是 Mark as read）。只放开单方向时，
 * 「从哪一侧滑」纯粹是用户的握持习惯 —— 左滑在单手 / 手小的场景下更顺手，没有理由拒绝。
 * 已完成分类走另一套语义（[discard] 参数）：那里的行恒为已读，滑动留给「丢弃」，
 * 而且**只放开左滑** —— 右滑在这个分类里没有可执行的动作，放开它只会滑出一个空承诺。
 * `onDismiss` 里调用已读逻辑后必须 `reset()` 复位 —— 已读只是状态变化，
 * **不能真的把行从列表移除**。未读点/竖条的消失本身就是「已生效」的反馈。
 *
 * 背景提示按方向贴边：`backgroundContent` 本身不带方向参数（M3 1.4 的签名是
 * `@Composable RowScope.() -> Unit`），方向从 [SwipeToDismissBoxState.dismissDirection] 读 ——
 * 从左往右滑时内容右移、露出的是**左边缘**，提示就该靠左；反向同理。
 */
@Composable
private fun SwipeToReadRow(
    enabled: Boolean,
    onRead: () -> Unit,
    /**
     * 非空 = 这个分类的滑动语义换成**左滑丢弃**（「已完成」用它，见调用点）。
     *
     * 为什么同一个包装要带两种语义：已完成的行恒为已读，「标记已读」在那里是空操作，
     * 而「丢弃」才是这个分类里用户真正想做的收拾动作；左滑是它唯一的手势入口。
     * 两种语义**互斥**：传了 [discard] 就只有左滑可用（右滑不再标已读）。
     */
    discard: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val currentOnRead by rememberUpdatedState(onRead)
    val currentOnDiscard by rememberUpdatedState(discard)
    // ⚠️ `enabled` 变 false（这一行刚被标成已读 / 进入多选）时必须换一个**新的** state：
    // 否则内容停在「已滑出」的位置、屏幕上只剩一块没有内容的背景色块
    // （真机上见过一整块「✓ 已读」假卡片停在原地，列表里那一行其实已经读完了）。
    val dismissState = key(enabled) { rememberSwipeToDismissBoxState() }
    LaunchedEffect(dismissState.currentValue) {
        dismissState.reset() // 兜底：任何残留在已滑出状态的情况都复位
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled || discard != null,
        backgroundContent = {
            // 只有「还在手上 / 正在回弹」时才画背景：判据是**内容是否真的被移动**，
            // 即 `dismissDirection` 不再是 `Settled`（它由 offset 的符号直接算出，offset == 0 ⇔ Settled）。
            //
            // ⚠️ 别拿 `currentValue == Settled` 当这个条件：那只表示「没有停在已滑出的锚点上」，
            // **静止时它同样是 `Settled`** —— 于是这段底色每时每刻都在画。以前内容正好铺满
            // 整个滑动盒，不透明的卡面把它全挡住，写错了也看不出来；1.4.99 把卡距 / 左右留白
            // 挪进滑动盒之后，它就常驻从卡片四周（左右 12dp、上下 3dp）透出来，
            // 真机反馈的「红 / 蓝底色没有收束到卡片底」就是这么来的。
            val direction = dismissState.dismissDirection
            val fromStart = direction != SwipeToDismissBoxValue.EndToStart
            // 左滑且这个分类是「丢弃」语义 → 背景提示也换成丢弃（红色 + 垃圾桶）
            val discarding = !fromStart && currentOnDiscard != null
            val tint = if (discarding) Primer.DangerText else Primer.Blue500
            if (direction != SwipeToDismissBoxValue.Settled) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        // 与卡面同一副脚印：留白同样让开，否则色块左右各宽 12dp、上下各高 3dp，
                        // 卡片底部会漏出半条底色（见 [NotifRowPadH]）
                        .padding(horizontal = NotifRowPadH, vertical = NotifRowPadV)
                        // 圆角也必须是卡面那一档，否则卡片四角露出「方一点的角」
                        .clip(NotifRowShape)
                        .background(tint.copy(alpha = 0.12f))
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = if (fromStart) Arrangement.Start else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (discarding) BranchbaseIcons.Filled.Delete else BranchbaseIcons.Filled.Check,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        notifText(if (discarding) NotifTextKey.ACTION_DISCARD else NotifOwnedKey.STATE_READ),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                    )
                }
            }
        },
        onDismiss = { direction ->
            if (direction != SwipeToDismissBoxValue.Settled) {
                // 左滑优先看「丢弃」：这个分类里右滑本来就没接线（enabled=false）
                if (direction == SwipeToDismissBoxValue.EndToStart && currentOnDiscard != null) {
                    currentOnDiscard?.invoke()
                } else {
                    currentOnRead()
                }
            }
        },
    ) {
        content()
    }
}

// ───────────────────────────────── 分组 / 空态 / 骨架 ─────────────────────────────────

/**
 * 分组头：标题 + 未读数 + 展开箭头（多选态换成三态复选框）。
 *
 * 它现在是**独立的一条 LazyColumn item**，不再把组内行包在同一个 `Column` 里
 * （review #4 P1-9b：整组塞一个 `item { Column }`，滚动时组内所有行一起组合、离屏行也付钱）。
 * 展开 / 收起只决定后面要不要发那些行 item；行的出现 / 消失动画交给 `animateItem()`。
 */
@Composable
private fun NotifGroupHeader(
    title: String,
    unreadCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    // 多选态：分组头点击改为「整组选中/取消」，末端用复选框体现组内是否已全选
    selectionMode: Boolean = false,
    selectedState: GroupSelectState = GroupSelectState.NONE,
    onToggleSelection: () -> Unit = {},
) {
    // 分组头的三态（全选 / 未选 / 半选）：交给 triStateToggleable 统一表达，
    // 读屏才会把「半选」播报出来 —— 只画一条横杠的话，无障碍用户无法判断点下去是「全选」还是「全不选」。
    val triState = when (selectedState) {
        GroupSelectState.ALL -> ToggleableState.On
        GroupSelectState.NONE -> ToggleableState.Off
        GroupSelectState.MIXED -> ToggleableState.Indeterminate
    }
    // 分组头 = **一张浮层卡**（与下面的消息卡同宽同圆角同卡距），不再是一块无阴影的色块：
    // 1.4.99 把行改成浮层卡之后，分组头如果还是「圆角 8dp + 纯底色」，在浅色画布上
    // 完全没有边界（白压白），整段读起来就是「一列没有容器的文字 + 一个 ›」。
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
            .then(
                if (selectionMode) {
                    Modifier.triStateToggleable(
                        state = triState,
                        role = Role.Checkbox,
                        onClick = onToggleSelection,
                    )
                } else {
                    Modifier.clickable { onToggle() }
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (unreadCount > 0) {
            Box(Modifier.clip(CircleShape).background(Primer.Blue500).padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text("$unreadCount", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(6.dp))
        }
        if (selectionMode) {
            // 纯视觉：点击由整个分组头统一消费（triStateToggleable），避免一次点击被消费两次
            SelectionCheckbox(
                checked = triState == ToggleableState.On,
                mixed = triState == ToggleableState.Indeterminate,
            )
        } else {
            val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "arrow")
            Icon(
                BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (expanded) notifText(NotifOwnedKey.ACTION_COLLAPSE_GROUP) else notifText(NotifOwnedKey.ACTION_EXPAND_GROUP),
                tint = Primer.IconSecondary,
                modifier = Modifier.size(18.dp).rotate(rotation),
            )
        }
    }
}

/**
 * 分页 footer：**加载中就说明加载中，没在加载就是个按钮**。
 *
 * 之前的版本在非加载态画一行纯文字「加载更多」——那是自动触发用的提示，本身不可点。
 * 一旦自动触发没生效（新一页全被当前筛选滤掉时最常见），这一行就长时间停在屏幕上，
 * 读起来是「还有更多，点我」，点下去却毫无反应。footer 是列表里唯一一个「承诺还有内容」的位置，
 * 它必须要么在干活、要么能点。
 */
@Composable
private fun LoadMoreFooter(loading: Boolean, onLoadMore: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WaitingGlyph(size = 16.dp, color = Primer.TextTertiary)
                Spacer(Modifier.width(6.dp))
                Text(
                    notifText(NotifOwnedKey.STATE_LOADING_EARLIER),
                    fontSize = 11.5.sp,
                    color = Primer.TextTertiary,
                )
            }
        } else {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onLoadMore() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    BranchbaseIcons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = Primer.TextTertiary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    notifText(NotifOwnedKey.ACTION_LOAD_EARLIER),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextSecondary,
                )
            }
        }
    }
}

/**
 * 「另一套数据源」的一行：类型方块 + 标题 + `仓库 #号 · 时间`；归档多一个「恢复未读」。
 *
 * [onRestore] 为 null（搜索源）时不画那一枚：它不是本地状态，没有「恢复」这回事。
 */
@Composable
private fun AltListRow(
    n: Notification,
    onClick: () -> Unit,
    onRestore: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // 与普通消息行同一套留白与卡面（[NotifRowPadH] / [NotifRowPadV] / [NotifRowShape]）
            .padding(horizontal = NotifRowPadH, vertical = NotifRowPadV)
            .cardSurface(shape = NotifRowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Primer.Gray150),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                typeShortLabel(n.subjectType).take(2),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextSecondary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                n.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Primer.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    n.repoFullName + (n.targetNumber?.let { " #$it" } ?: ""),
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    relativeTimeText(n.updatedAtMs),
                    fontSize = 10.5.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
        if (onRestore != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                notifText(NotifOwnedKey.ACTION_RESTORE_UNREAD),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.Blue500,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .border(1.dp, Primer.Gray200, RoundedCornerShape(7.dp))
                    .clickable { onRestore() }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(
    category: NotifCategory,
    typeFiltered: Boolean,
    searching: Boolean,
    scanningThreads: Boolean = false,
    /** 主列表换成了「另一套数据源」（归档 / 搜索）时的空态：文案与普通消息不同。 */
    altList: NotifList? = null,
    /** 轨道列表「待我审查 PR」应用中。 */
    reviewList: Boolean = false,
    /** 「待我审查 PR」还没核对完：此时列表空着是「还没查完」，不是「没有」。 */
    verifyingReview: Boolean = false,
) {
    Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                when (altList) {
                    NotifList.PAST_ISSUE -> BranchbaseIcons.Filled.Archive
                    NotifList.PAST_PR -> BranchbaseIcons.AutoMirrored.Filled.CallMerge
                    NotifList.PAST_HISTORY_ISSUE -> BranchbaseIcons.Filled.Adjust
                    NotifList.ASSIGNED_ISSUE -> BranchbaseIcons.Filled.PersonAdd
                    else -> if (reviewList) BranchbaseIcons.Filled.RateReview else if (searching) BranchbaseIcons.Filled.Search else BranchbaseIcons.Filled.CheckCircle
                },
                contentDescription = null,
                tint = Primer.Gray300,
                modifier = Modifier.size(48.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    altList == NotifList.PAST_ISSUE -> notifText(NotifOwnedKey.STATE_NO_PAST_ISSUES)
                    altList == NotifList.PAST_PR -> notifText(NotifOwnedKey.STATE_NO_PAST_PRS)
                    altList == NotifList.PAST_HISTORY_ISSUE -> notifText(NotifOwnedKey.STATE_NO_PAST_HISTORY_ISSUES)
                    altList == NotifList.ASSIGNED_ISSUE -> notifText(NotifOwnedKey.STATE_NO_ASSIGNED_ISSUES)
                    // 核对中优先：还没核对完就说「没有」，是这个功能最不该撒的谎
                    reviewList && verifyingReview -> notifText(NotifOwnedKey.STATE_VERIFYING_REVIEW)
                    // 搜索优先：此时「该筛选下没有消息」与「全部读完了」都会误导，
                    // 因为用户刚刚明确输入了一个词
                    searching -> notifText(NotifOwnedKey.STATE_NO_MESSAGE_MATCH)
                    reviewList -> notifText(NotifOwnedKey.STATE_NO_REVIEW_PRS)
                    scanningThreads -> notifText(NotifOwnedKey.STATE_SCANNING_THREADS)
                    typeFiltered && category != NotifCategory.UNREAD -> notifText(NotifOwnedKey.STATE_NO_MESSAGES_IN_FILTER)
                    category == NotifCategory.DONE -> notifText(NotifOwnedKey.STATE_NO_COMPLETED_MESSAGES)
                    category == NotifCategory.UNREAD -> notifText(NotifOwnedKey.STATE_NO_UNREAD_MESSAGES)
                    else -> notifText(NotifOwnedKey.STATE_NO_MESSAGES)
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextSecondary,
            )
            // 副句只在它说得清「这里将来会出现什么」时才有；「没有指派给我的议题」一句已经说完，不补说明
            val note = when {
                altList == NotifList.ASSIGNED_ISSUE -> null
                altList == NotifList.PAST_ISSUE -> notifText(NotifOwnedKey.NOTE_NO_PAST_ISSUES)
                altList == NotifList.PAST_PR -> notifText(NotifOwnedKey.NOTE_NO_PAST_PRS)
                altList == NotifList.PAST_HISTORY_ISSUE -> notifText(NotifOwnedKey.NOTE_NO_PAST_HISTORY_ISSUES)
                reviewList && verifyingReview -> notifText(NotifOwnedKey.NOTE_VERIFYING_REVIEW)
                searching -> notifText(NotifOwnedKey.NOTE_NO_MESSAGE_MATCH)
                reviewList -> notifText(NotifOwnedKey.NOTE_NO_REVIEW_PRS)
                scanningThreads -> notifText(NotifOwnedKey.NOTE_SCANNING_THREADS)
                category == NotifCategory.DONE -> notifText(NotifOwnedKey.NOTE_ARCHIVED_HERE)
                category == NotifCategory.UNREAD -> notifText(NotifOwnedKey.STATE_ALL_CAUGHT_UP)
                else -> notifText(NotifOwnedKey.NOTE_WHEN_MESSAGES_ARRIVE)
            }
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    note,
                    fontSize = 12.5.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(BranchbaseIcons.Filled.ErrorOutline, contentDescription = null, tint = Primer.Gray300, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text(message, fontSize = 13.sp, color = Primer.TextTertiary)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) { Text(notifText(NotifTextKey.ACTION_RETRY), color = Primer.Blue500) }
        }
    }
}

/**
 * 骨架行：**结构与尺寸都与 [NotificationRow] 一一对应**
 * （同行高：内边距 12/11dp / 图标 32dp / meta 行 15dp + 间隔 5dp + 标题行 18dp）。
 *
 * 注意行形态之后**没有卡片盒了**，骨架也不该再画一圈边框 —— 否则加载完会「抖」一下：
 * 骨架看起来是一叠卡片、结果是分隔线列表。骨架屏与真实行的结构必须同步改，这是老坑。
 *
 * 现在只在一件事上会看到它：首页阶段没有预取到快照（计费网络 / 关闭了预加载开关 / 刚登录）。
 */
@Composable
private fun NotificationSkeleton() {
    // 之前是静态灰块（加载期间整页「死住」），后来接了 shimmer。
    // 占位块一律用 [skeletonBlock]：微光值在绘制期读。
    // 早先的写法是 `background(color.copy(alpha = shimmer))` —— 组合期读状态，
    // 6 行骨架各挂一条无限动画，加载时每帧把整块骨架重组一遍。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .cardSurface(shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .skeletonBlock(cornerRadius = 8.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            // 顺序与真实行一致：元信息行（仓库 · 时间）在上，标题在下
            Box(Modifier.fillMaxWidth(0.42f).height(15.dp).skeletonBlock())
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth(0.72f).height(18.dp).skeletonBlock())
        }
    }
}

// ───────────────────────────────── 长按动作面板 ─────────────────────────────────

/**
 * 长按卡片的快捷动作面板（需求 ② 的入口）。
 *
 * 为什么长按不直接进多选：用户想「只把这一条标成已读」时，
 * 旧实现要先长按进多选、再点「已读」，多了一步且列表结构发生了变化。
 * 现在长按先给**单条动作**，把多选作为一个显式选项放在末尾。
 *
 * 从多选条「更多」进来时（[bulkMode]）换成批量语义：动作作用于整个选中集合。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifActionSheet(
    target: Notification,
    bulkMode: Boolean,
    selectionCount: Int,
    onDismiss: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onMarkDone: () -> Unit,
    /** 只在「已完成」分类里给「丢弃」（见调用点注释）。 */
    showDiscard: Boolean,
    onDiscard: () -> Unit,
    onMute: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
    onShare: () -> Unit,
    onMultiSelect: () -> Unit,
    onExitSelection: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(target.tint.color().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(target.icon, null, tint = target.tint.color(), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (bulkMode) notifText(NotifOwnedKey.LABEL_SELECTED_MESSAGES, selectionCount) else target.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Primer.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (bulkMode) notifText(NotifOwnedKey.NOTE_BULK_SCOPE)
                        else target.repoFullName + (target.targetNumber?.let { " #$it" } ?: "") +
                            " · " + relativeTimeText(target.updatedAtMs),
                        fontSize = 11.5.sp,
                        color = Primer.TextTertiary,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Gray150))

            if (bulkMode) {
                SheetAction(BranchbaseIcons.Filled.Done, notifText(NotifOwnedKey.ACTION_COMPLETE_SELECTED, selectionCount), onMarkDone, hint = notifText(NotifOwnedKey.ACTION_MOVE_TO_DONE))
                SheetAction(BranchbaseIcons.Filled.MarkEmailUnread, notifText(NotifOwnedKey.ACTION_MARK_ALL_UNREAD), onMarkUnread, hint = notifText(NotifOwnedKey.LABEL_LOCAL_ONLY))
                SheetAction(BranchbaseIcons.Filled.ContentCopy, notifText(NotifOwnedKey.ACTION_COPY_SELECTED_LINKS), onCopyLink)
                SheetAction(BranchbaseIcons.Filled.Share, notifText(NotifOwnedKey.ACTION_SHARE_FIRST), onShare)
                Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(Primer.Gray150))
                SheetAction(BranchbaseIcons.Filled.SelectAll, notifText(NotifOwnedKey.ACTION_EXIT_MULTISELECT), onExitSelection)
            } else {
                if (target.unread) {
                    SheetAction(BranchbaseIcons.Filled.MarkEmailRead, notifText(NotifOwnedKey.ACTION_MARK_AS_READ), onMarkRead, hint = notifText(NotifOwnedKey.HINT_SWIPE_RIGHT_SAME))
                } else {
                    SheetAction(BranchbaseIcons.Filled.MarkEmailUnread, notifText(NotifOwnedKey.ACTION_MARK_AS_UNREAD), onMarkUnread)
                }
                SheetAction(BranchbaseIcons.Filled.Done, notifText(NotifOwnedKey.ACTION_MARK_DONE), onMarkDone, hint = notifText(NotifOwnedKey.ACTION_MOVE_TO_DONE))
                if (showDiscard) {
                    SheetAction(
                        BranchbaseIcons.Filled.Delete,
                        notifText(NotifTextKey.ACTION_DISCARD),
                        onDiscard,
                        hint = notifText(NotifOwnedKey.HINT_DISCARD_HIDDEN),
                        danger = true,
                    )
                }
                SheetAction(BranchbaseIcons.Filled.VolumeOff, notifText(NotifOwnedKey.ACTION_MUTE_CONVERSATION), onMute, hint = notifText(NotifOwnedKey.NOTE_MUTE_THREAD))
                Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(Primer.Gray150))
                SheetAction(BranchbaseIcons.Filled.ContentCopy, notifText(NotifTextKey.ACTION_COPY_LINK), onCopyLink)
                SheetAction(BranchbaseIcons.AutoMirrored.Filled.OpenInNew, notifText(NotifTextKey.ACTION_OPEN_IN_BROWSER), onOpenBrowser)
                SheetAction(BranchbaseIcons.Filled.Share, notifText(NotifTextKey.ACTION_SHARE), onShare)
                Box(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(Primer.Gray150))
                SheetAction(BranchbaseIcons.Filled.SelectAll, notifText(NotifOwnedKey.LABEL_MULTI_SELECT), onMultiSelect, hint = notifText(NotifOwnedKey.HINT_LONG_PRESS_RANGE))
            }
            Text(
                notifText(NotifOwnedKey.NOTE_MULTISELECT_HELP),
                fontSize = 11.5.sp,
                color = Primer.Blue600,
                lineHeight = 17.sp,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Primer.Blue500.copy(alpha = 0.06f))
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    hint: String? = null,
    /** 破坏性动作（丢弃）：文字与图标走语义危险色 —— 与 `DangerRow` 同一条规矩（规范 §7.2）。 */
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) Primer.DangerText else Primer.IconPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 13.5.sp, color = if (danger) Primer.DangerText else Primer.TextPrimary)
        if (hint != null) {
            Spacer(Modifier.weight(1f))
            Text(hint, fontSize = 11.5.sp, color = Primer.TextTertiary)
        }
    }
}

// ───────────────────────────────── 状态 / 工具 ─────────────────────────────────

/** 一级页状态：加载中 / 错误 / 有数据（错误与数据互斥，用密封类避免二者同时为真） */
private sealed interface LoadState {
    data object Loading : LoadState
    data class Failed(val message: String) : LoadState
    data object Content : LoadState
}

/** 多选批量操作 */
internal enum class BulkOp { READ, DONE, MUTE }

/** 页面的批量动作 → 模块写操作层的动作（搬进模块前由壳的 `NotifWrites.bulk` 映射）。 */
private fun BulkOp.toMutation(): NotifMutation = when (this) {
    BulkOp.READ -> NotifMutation.READ
    BulkOp.DONE -> NotifMutation.DONE
    BulkOp.MUTE -> NotifMutation.MUTE
}

/**
 * 批量结束后**要回滚**的条目（纯函数，有单测）。
 *
 * 只回滚**失败**的那些。旧实现一失败就整批回滚，于是远端已经改成功的条目在本地又被撤回：
 * 用户看到「批量失败」，过一会儿下拉刷新，其中一部分又自己变回已改 —— 这段窗口里
 * 本地与远端并不一致，而「回滚是为了跟远端一致」恰恰是整批回滚的理由，逻辑上是自相矛盾的。
 *
 * 静音（[BulkOp.MUTE]）不改变任何本地可见状态，没有可回滚的东西 —— 回滚它反而会
 * 顺带重写 [NotifArchive]（把期间用户从别的入口产生的归档改动覆盖掉）。
 */
internal fun bulkRollbackTargets(
    targets: List<Notification>,
    failedIds: Set<String>,
    op: BulkOp,
): List<Notification> =
    if (op == BulkOp.MUTE) emptyList() else targets.filter { it.id in failedIds }

/**
 * 批量失败后要整行回滚的**行**（纯函数，钉子在 `NotificationBulkRollbackTest`）。
 *
 * 折叠行是一个「汇总」：它显示的未读点与「连续失败 N 次」是一句话。组内 8 条只失败 2 条时，
 * 若按条回滚，界面会显示这一折仍是「已读」而其中两条在服务端还是未读 ——
 * 刷新后它们会重新组一折冒出来，与 [bulkRollbackTargets] 要解决的「本地与远端不一致」是同一个问题。
 * 所以折叠行**要么整行成功、要么整行回滚**。
 *
 * 返回的是行（[Notification]）而不是 id：调用方既要用它回滚条目，也要用它把「失败的行」留在选中态。
 */
internal fun rollingBackRows(rows: List<Notification>, failedIds: Set<String>): List<Notification> =
    if (failedIds.isEmpty()) emptyList()
    else rows.filter { row -> row.allIds.any { it in failedIds } }

/** 一次最多预取多少条 issue/PR 内容预览（每条一次额外请求，宁少勿多，避免二级速率限制） */
private const val NOTIF_PREVIEW_MAX = 12

/**
 * 「我参与的」客户端口径。
 *
 * 服务端 `participating=true` 更准，但它要求每次切换分类都重新请求一页，
 * 而手机上「切分类 = 立刻想看结果」，等一次网络往返反而更差。
 * 这里用 reason 近似（与面板计数同源），保证分类切换零延迟、零流量。
 * 需要严格口径时把 [notifListPath] 的 `participating` 打开即可（键会随之不同，缓存不冲突）。
 */
private fun isParticipating(reason: String): Boolean =
    reason in setOf("mention", "team_mention", "review_requested", "assign", "author")

/** 排序（客户端）：分页游标场景下只作用于已加载段。 */
private fun sortedNotifications(
    list: List<Notification>,
    sort: NotifSort,
    prMeta: Map<String, NotifPrMeta> = emptyMap(),
): List<Notification> = when (sort) {
    // 「等我审批优先」：先按「是否等我」分组，组内仍按时间倒序。
    // 用 waitingOnMe 而不是 stage 排序：复审与首次待审是同一类「现在轮到我」。
    NotifSort.REVIEW_FIRST -> list.sortedWith(
        compareByDescending<Notification> { stageOf(prMeta[it.id]).waitingOnMe }
            .thenByDescending { it.updatedAtMs },
    )
    NotifSort.NEWEST -> list.sortedByDescending { it.updatedAtMs }
    NotifSort.OLDEST -> list.sortedBy { it.updatedAtMs }
    NotifSort.UNREAD_FIRST -> list.sortedWith(
        compareByDescending<Notification> { it.unread }.thenByDescending { it.updatedAtMs },
    )
}

/**
 * 「全部标为已读」的作用集合：收件箱里**全部**未读条目 —— 不只是当前视图（`rows`）里看得见的那些。
 *
 * 服务端 `mark-all-read` 一次清空整表；按当前视图算目标，会把被分类 / 关注点 / 类型 / 时间 /
 * 搜索筛掉的未读也一起清掉，而本地连回滚依据都没有。目标为空时调用方必须**不写远端**
 * （只做一次只读刷新），否则就是「0 未读仍清全站」。
 */
internal fun markAllReadTargets(live: List<Notification>): List<Notification> = live.filter { it.unread }

/**
 * 把「丢弃」操作带走的那批行放回列表（纯函数，有单测）。
 *
 * 撤销丢弃时 `items` / 快照 / 「参与」列表都已经没有这些行了 —— 必须按它们**原来的下标**
 * 插回去（不能用「拼到末尾」：消息页按时间排序，插错位置会跳出一行旧消息）。
 * `current` 可能已经被下拉刷新换过一批（下标会变），所以插入位置要夹在当前长度内。
 *
 * @param current 撤销时的列表
 * @param before 丢弃前的列表（原位置来源）
 * @param ids 这次丢弃涉及的 thread id
 */
internal fun restoreDiscardedRows(
    current: List<Notification>,
    before: List<Notification>,
    ids: Set<String>,
): List<Notification> {
    if (ids.isEmpty()) return current
    val present = current.mapTo(HashSet()) { it.id }
    val missing = before.withIndex()
        .filter { (_, n) -> n.id in ids && n.id !in present }
        .sortedBy { it.index }
    if (missing.isEmpty()) return current
    val out = current.toMutableList()
    missing.forEach { (index, n) -> out.add(index.coerceIn(0, out.size), n) }
    return out
}

/**
 * 分类基准列表（**纯函数**，抽出来是为了能钉住「分类 × 本地覆盖」这个矩阵）。
 *
 * 两条本地覆盖必须**在每个分类里都生效**，漏掉哪一个都会出现同一类 bug：
 * - **已完成**（[doneIds]）：归档条目从收件箱移出，不能同时出现在「未读 / 全部」里；
 * - **已丢弃**（[discardedIds]，见 `NotifDiscard`）：用户说过「别再让我看见它」，
 *   那么在**四个**分类里都不能再出现 —— 只在「已完成」里过滤的话，丢弃完切到「全部」，
 *   同一条会从收件箱冒出来（看起来像「丢弃没生效」）。
 *
 * 「参与」优先用服务端口径（`participating=true` 的结果），没拉到才退回客户端近似口径；
 * 两条路径都要过同一层本地覆盖，所以过滤写在这里，而不是各分支各写一遍。
 */
internal fun notifCategoryBase(
    category: NotifCategory,
    items: List<Notification>,
    doneItems: List<Notification>,
    participatingItems: List<Notification>?,
    doneIds: Set<String>,
    discardedIds: Set<String>,
): List<Notification> {
    val hidden = doneIds + discardedIds
    val live = items.filterNot { it.id in hidden }
    return when (category) {
        NotifCategory.UNREAD -> live.filter { it.unread }
        NotifCategory.ALL -> live
        // 服务端口径优先；尚未拉到（或请求失败）时退回 reason 近似口径：
        // 近似口径会漏掉「我在该 thread 里评论过但没被 @」的会话，但绝不会漏掉 @我 / 指派给我 / 我发起的。
        NotifCategory.PARTICIPATING -> participatingItems?.filterNot { it.id in hidden }
            ?: live.filter { isParticipating(it.reason) }
        NotifCategory.DONE -> doneItems.filterNot { it.id in discardedIds }
    }
}

/**
 * 一条通知是否通过「轨道列表 / 关注点 / 标签 / 里程碑 / 类型 / 时间」。
 *
 * 列表与三个计数（分类 / 关注点 / 类型）都走**同一个判定** —— 以前列表与计数各写一遍
 * 同样的几条 `filter { }`，加一条轴就要改三处，而且已经出现过「计数与列表口径不一致」。
 *
 * @param cutoffMs 时间下限（包含）；`null` = 不限时间
 */
private fun matchesFilters(
    n: Notification,
    list: NotifList?,
    focus: Set<NotifFocus>,
    prMeta: Map<String, NotifPrMeta>,
    threadScans: Map<String, NotifThreadScan>,
    labelFilter: Set<String>,
    milestoneFilter: String?,
    types: Set<String>,
    cutoffMs: Long?,
): Boolean {
    if (!matchesFiltersExceptType(n, list, focus, prMeta, threadScans, labelFilter, milestoneFilter, cutoffMs)) return false
    if (types.isNotEmpty() && n.subjectType !in types) return false
    return true
}

/** [matchesFilters] 去掉「类型」这一条：类型计数的底（类型计数不套用自己）。 */
private fun matchesFiltersExceptType(
    n: Notification,
    list: NotifList?,
    focus: Set<NotifFocus>,
    prMeta: Map<String, NotifPrMeta>,
    threadScans: Map<String, NotifThreadScan>,
    labelFilter: Set<String>,
    milestoneFilter: String?,
    cutoffMs: Long?,
): Boolean {
    // 轨道列表是**第 0 条轴**（预设的一套口径），接在状态基准之后、抽屉那几条轴之前
    if (!matchesList(n, list, prMeta[n.id])) return false
    // 关注点是**第二条轴**（要我做什么），接在状态基准之后、类型/时间之前
    if (!matchesAnyFocus(n, focus, prMeta[n.id], threadScans[n.id]?.unresolved)) return false
    if (labelFilter.isNotEmpty() && prMeta[n.id]?.labels?.any { l -> l.name in labelFilter } != true) return false
    if (milestoneFilter != null && prMeta[n.id]?.milestone != milestoneFilter) return false
    if (cutoffMs != null && n.updatedAtMs < cutoffMs) return false
    return true
}

/** 「关注点计数」的底：只套用列表 / 类型 / 时间（关注点自己不能参与，见 `focusCountBaseState`）。 */
private fun matchesTypeAndTime(
    n: Notification,
    list: NotifList?,
    prMeta: Map<String, NotifPrMeta>,
    types: Set<String>,
    cutoffMs: Long?,
): Boolean {
    if (!matchesList(n, list, prMeta[n.id])) return false
    if (types.isNotEmpty() && n.subjectType !in types) return false
    if (cutoffMs != null && n.updatedAtMs < cutoffMs) return false
    return true
}

/**
 * 富化的底（纯函数，钉子见模块的 `NotificationEnrichBaseTest`）：一条通知**值不值得去核对**。
 *
 * 只套用**不依赖富化结果**的轴：轨道列表（依赖富化的那一枚跳过判定）、关注点（依赖富化 / 扫描的
 * 那两项跳过判定）、类型、时间、搜索词。标签与里程碑整条不参与 —— 它们的候选值本身就来自富化结果。
 *
 * 为什么必须这样切开：富化只给「底里的 PR 行」拉，而列表 / 关注点 / 标签 / 里程碑又要拿富化结果才判得动；
 * 拿可见行当底，「没核对 → 不匹配 → 不可见 → 不去核对」会死锁（列表永远空）。
 */
internal fun matchesEnrichBase(
    n: Notification,
    list: NotifList?,
    focus: Set<NotifFocus>,
    types: Set<String>,
    cutoffMs: Long?,
    query: String,
): Boolean {
    if (list != null && !list.needsPrMeta && !matchesList(n, list)) return false
    if (focus.isNotEmpty() && focus.none { it.needsPrMeta } && !matchesAnyFocus(n, focus)) return false
    if (types.isNotEmpty() && n.subjectType !in types) return false
    if (cutoffMs != null && n.updatedAtMs < cutoffMs) return false
    val q = query.trim()
    if (q.isNotEmpty() && !(n.title.contains(q, ignoreCase = true) || n.repoFullName.contains(q, ignoreCase = true))) return false
    return true
}

/**
 * 渲染顺序 = 用户在屏幕上从上到下看到的行顺序。
 * 分组布局会改变行的先后（同一仓库的通知被拉到一起），因此区间 / 刷选必须按这个顺序算，
 * 否则「从 A 拖到 B」选出来的是另一个集合。
 */
internal fun renderOrderIds(list: List<Notification>, layout: NotifLayout): List<String> = when (layout) {
    NotifLayout.FLAT -> list.map { it.id }
    NotifLayout.GROUP_BY_REPO -> list.groupBy { it.repoFullName }.values.flatten().map { it.id }
    NotifLayout.MERGE_BY_THREAD -> list.groupBy { it.url.ifBlank { it.id } }.values.flatten().map { it.id }
    NotifLayout.TWO_LEVEL -> list.groupBy { it.repoFullName }.values
        .flatMap { repo -> repo.groupBy { it.url.ifBlank { it.id } }.values.flatten() }
        .map { it.id }
}

/**
 * 渲染行 key → 该行包含的通知 id（刷选用，见 [NotificationList] 的手势处理）。
 *
 * 415 起分组布局的 item 拆分（review #4 P1-9b）：**组头是一条 item、每一行各是一条 item**。
 * 所以：
 * - 行 key = 通知 id，映射回它自己（拖过一行 = 选中那一行）；
 * - 组头 key（`repo:` / `thread:` / `l2repo:` / `l2thread:`）仍映射到整组 —— 拖过组头
 *   等于选中整组，保留旧实现「容器级」的语义。
 *
 * key 的拼法必须与 [NotificationList] 里 `item(key = …)` 一致，因此这里与 [renderOrderIds]
 * 放在一起、一起被单测钉住。
 */
internal fun renderKeyToIds(list: List<Notification>, layout: NotifLayout): Map<String, List<String>> {
    val rows = list.associate { it.id to listOf(it.id) }
    val headers: Map<String, List<String>> = when (layout) {
        NotifLayout.FLAT -> emptyMap()
        NotifLayout.GROUP_BY_REPO -> list.groupBy { it.repoFullName }
            .mapKeys { (repoName, _) -> "repo:$repoName" }
            .mapValues { (_, group) -> group.map { it.id } }
        NotifLayout.MERGE_BY_THREAD -> list.groupBy { it.url.ifBlank { it.id } }
            .mapKeys { (threadKey, _) -> "thread:$threadKey" }
            .mapValues { (_, group) -> group.map { it.id } }
        NotifLayout.TWO_LEVEL -> {
            val out = LinkedHashMap<String, List<String>>()
            list.groupBy { it.repoFullName }.forEach { (repoName, group) ->
                out["l2repo:$repoName"] = group.map { it.id }
                group.groupBy { it.url.ifBlank { it.id } }.forEach { (threadKey, threadRows) ->
                    // 只有多行主题才有组头（单行直接是行 item），与列表发射的 item 一一对应
                    if (threadRows.size > 1) {
                        out["l2thread:$repoName|$threadKey"] = threadRows.map { it.id }
                    }
                }
            }
            out
        }
    }
    return headers + rows
}

/** 归档条目是否属于「过往 Issue」列表（issue / PR）。 */
private val ArchivedThread.isIssueLike: Boolean
    get() = subjectType == "Issue" || subjectType == "PullRequest"

/**
 * 通知对应的网页地址（复制链接 / 在浏览器打开 / 分享共用）。
 *
 * 以前一律拼 `/issues/{number}`：Release 与工作流通知会打开一个**编号巧合的 issue**。
 * 这里按 subject 类型分派；编号缺失时退到仓库页（比一个必然 404 的地址强）。
 */
private fun threadUrlOf(n: Notification): String {
    val repo = "https://github.com/${n.repoFullName}"
    val number = n.targetNumber
    return when (n.subjectType) {
        "Issue" -> number?.let { "$repo/issues/$it" } ?: repo
        "PullRequest" -> number?.let { "$repo/pull/$it" } ?: repo
        "Commit" -> n.targetSha?.let { "$repo/commit/$it" } ?: repo
        "CheckSuite", "CheckRun", "WorkflowRun" -> number?.let { "$repo/actions/runs/$it" } ?: repo
        "Discussion" -> number?.let { "$repo/discussions/$it" } ?: repo
        // Release 通知里抽到的编号是 release id（不是 tag），拼不出网页地址 → 退到发布列表
        "Release" -> "$repo/releases"
        else -> repo
    }
}

private fun copyThreadLink(strings: NotifStrings, context: Context, n: Notification) {
    copyToClipboard(context, threadUrlOf(n), strings.resolve(context, NotifTextKey.TOAST_LINK_COPIED))
}

private fun copyLinks(strings: NotifStrings, context: Context, list: List<Notification>) {
    if (list.isEmpty()) return
    copyToClipboard(context, list.joinToString("\n") { threadUrlOf(it) }, strings.resolve(context, NotifOwnedKey.TOAST_LINKS_COPIED, list.size))
}

private fun copyToClipboard(context: Context, text: String, okMessage: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GitHub", text))
        toast(context, okMessage)
    }.onFailure { toast(context, text) }
}

private fun openInBrowser(strings: NotifStrings, context: Context, n: Notification) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(threadUrlOf(n))))
    }.onFailure { toast(context, strings.resolve(context, NotifTextKey.ERROR_NO_BROWSER)) }
}

private fun shareThread(strings: NotifStrings, context: Context, n: Notification) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${n.title}\n${threadUrlOf(n)}")
        }
        context.startActivity(Intent.createChooser(send, strings.resolve(context, NotifOwnedKey.TITLE_SHARE_MESSAGE)))
    }.onFailure { toast(context, strings.resolve(context, NotifTextKey.ERROR_SHARE_FAILED)) }
}

private fun toast(context: Context, text: String) {
    // 搬进模块前这里还有一层 `engineErrorText`（提示边界：把引擎错误串翻成当前界面语言）。
    // 本页所有调用点传的都是**已解析的文案**（资源串或一条链接），没有一个传引擎错误串 ——
    // 那一层对它们恒为原样透出；模块读不到壳的 `R`，所以不再经过它。
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
