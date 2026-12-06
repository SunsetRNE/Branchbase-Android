package com.branchbase.ui.home

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.cache.PrefsJsonCache
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.RustBridge
import com.branchbase.core.optNonNullString
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.BranchbaseLazyColumn
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.iconTap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 「常用仓库」管理页（首页长按标题 / 点右上管理图标进入）。
 *
 * ## 这一页只做一件事：决定首页那 5 个格子放谁、按什么顺序
 * - **选中 = 置顶到首页**，并且顺序就是点选先后（后点的排在后面）；
 * - 最多 [FrequentRepoRules.HOME_LIMIT] 个，选满之后点第 6 个给 Toast 说明原因，
 *   而不是静默无反应（静默失败在真机上看起来就是「点击坏了」）；
 * - 点一下**立刻落盘**：没有「保存」按钮。多一个保存按钮就多一个「返回时忘了保存」的丢数据路径，
 *   而这里每次点击的成本极低（`apply()` 异步写）。
 *
 * ## 为什么列表在这里全量展示、而不是只展示已置顶的
 * 置顶的对象是「我能用的仓库」—— 账号自己持有的 + 有权限/被协作的 + 所属组织与团队里的
 * （`/user/repos?affiliation=...`，见 [MY_REPOS_PATH]）。用户要先看见候选全集才能决定置顶谁，
 * 所以这一页的列表 = 候选全集（与首页同源：同一份 [MY_REPOS_CACHE_KEY] 缓存），选中态叠在列表上。
 *
 * ## 选中态 = 卡片底色（不是一圈静止的描边）
 * 未选中：[Primer.BackgroundSecondary] 白面 + 阴影（与首页仓库卡同一套，见 `ui/CardSurface.kt`）；
 * 选中：[Primer.InfoSurfaceStrong] 浅蓝实底 + 1.5dp [Primer.Blue500] 蓝环 + 右侧对勾。
 * 三者同时变：底色负责「一眼看出哪些已置顶」，蓝环负责在这一屏 20 张卡里把边界说清楚，
 * 对勾负责色弱与强光下的可读性（`NotificationScreen` 的多选行也是这么叠的）。
 *
 * 1.4.63：未选中的 `Gray100` 换白面 + 阴影。灰底在浅色下是「被染灰的白」，靠 5% 明度差硬造；
 * 深色下它又正好等于 `canvasSubtle`，与白面是同一个面。
 *
 * 上一版让**每一张**未选中的卡都带 1dp [Primer.Border] 黑框，等于用「框」表达「没选中」——
 * 满屏都是框，选中只是换了个框色 + 6% 蓝底，扫视时读不出来。现在框只在选中时出现。
 *
 * ## 计数徽标 = 抽屉入口
 * 右上角那粒蓝底徽标（`已选 N / 共 M`）点开是底部抽屉：解释「最多 5 个 + 点一下即置顶」、
 * 集中列出已选的仓库（可单个移除 / 一次清空）。原先这两件事占着列表上方一整行，
 * 说明文字又只在第一次有用 —— 现在它们按需出现，列表直接顶到标题下面。
 */
@Composable
fun FrequentReposScreen(sessionJson: String, onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入常用仓库管理页", "Compose") }
    val context = LocalContext.current
    val token = runCatching { JSONObject(sessionJson).getJSONObject("token").optNonNullString("access_token") }.getOrNull() ?: ""
    val host = runCatching { JSONObject(sessionJson).optNonNullString("host", "github.com") }.getOrDefault("github.com")
    val bucket = remember(sessionJson, context) { frequentRepoBucket(context, sessionJson) }

    var repos by remember { mutableStateOf<List<RepoSummary>>(emptyList()) }
    // null 与空列表在存储层是两种意思（见 FrequentRepoStore），进了这一页就统一成「当前勾选集合」
    var selected by remember { mutableStateOf(FrequentRepoStore.selection(context, bucket).orEmpty()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    // 计数徽标点开的抽屉（详见文件头「计数徽标 = 抽屉入口」）
    var drawerOpen by remember { mutableStateOf(false) }
    // 滚动反馈要用：顶部是否已离开首项、底部还有没有内容可滚
    val listState = rememberLazyListState()
    val scrolledFromTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val canScrollMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last != null && (last.index < info.totalItemsCount - 1 || last.offset + last.size > info.viewportEndOffset)
        }
    }
    // 两条边缘都只在`绘制期`读值（graphicsLayer / 颜色 alpha），不触发重组 —— 与 Motion.kt 的约定一致
    val topEdgeAlpha by animateFloatAsState(
        targetValue = if (scrolledFromTop) 1f else 0f,
        animationSpec = tween(140),
        label = "topEdge",
    )
    val bottomEdgeAlpha by animateFloatAsState(
        targetValue = if (canScrollMore) 1f else 0f,
        animationSpec = tween(140),
        label = "bottomEdge",
    )

    LaunchedEffect(refreshKey) {
        // 首页刚写过同一份缓存：先拿它渲染，用户看到的是「我已经置顶的那几个」，不是骨架
        if (refreshKey == 0) {
            // 与首页同源：大 JSON 走文件缓存（417 起不再写进设置）。
            PrefsJsonCache.readEntry(context, MY_REPOS_CACHE_KEY)?.let { cached ->
                repos = withContext(Dispatchers.Default) { parseRepoList(cached.json) }
                loading = false
            }
        }
        val json = withContext(Dispatchers.IO) { RustBridge.getJson(host, token, MY_REPOS_PATH) }
        if (json != null && !json.startsWith("ERROR:")) {
            repos = withContext(Dispatchers.Default) { parseRepoList(json) }
            PrefsJsonCache.write(context, MY_REPOS_CACHE_KEY, json)
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageHeader(stringResource(R.string.label_manage_frequent_repos), onBack) {
            if (repos.isNotEmpty()) {
                SelectionBadge(pinned = selected.size, limit = FrequentRepoRules.HOME_LIMIT) { drawerOpen = true }
                Spacer(Modifier.width(10.dp))
            }
            Icon(
                BranchbaseIcons.Filled.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
                tint = Primer.Blue500,
                modifier = Modifier.size(20.dp).iconTap { refreshKey++ },
            )
        }

        // ① 顶部边缘：离开首项才出现的那条 1dp 分隔线。
        // 用「淡入一条线」而不是「标题栏跟着压缩」：后者要把标题栏挪进滚动容器，
        // 整页结构跟着变，而这一页的信息密度不值得为一次滚动改结构。
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .graphicsLayer { alpha = topEdgeAlpha }
                .background(Primer.Border),
        )

        when {
            loading && repos.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.state_loading), color = Primer.TextTertiary)
            }

            repos.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.state_no_my_repos), fontSize = 13.sp, color = Primer.TextTertiary)
            }

            else -> Box(Modifier.weight(1f).fillMaxWidth()) {
                BranchbaseLazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(repos, key = { it.fullName }) { repo ->
                        PinnableRepoRow(
                            repo = repo,
                            selected = repo.fullName in selected,
                            onToggle = {
                                if (!FrequentRepoRules.canPin(selected, repo.fullName)) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.toast_frequent_repos_limit, FrequentRepoRules.HOME_LIMIT),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    selected = FrequentRepoRules.toggle(selected, repo.fullName)
                                    FrequentRepoStore.save(context, bucket, selected)
                                }
                            },
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
                // ① 底部边缘：还有内容可滚时，最后一行淡到页面底色（不是硬切一条线）
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                        .graphicsLayer { alpha = bottomEdgeAlpha }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Primer.BackgroundPrimary))),
                )
            }
        }
    }

    if (drawerOpen) {
        SelectedReposSheet(
            selected = selected,
            total = repos.size,
            limit = FrequentRepoRules.HOME_LIMIT,
            onRemove = { name ->
                selected = selected - name
                FrequentRepoStore.save(context, bucket, selected)
            },
            onClear = {
                selected = emptyList()
                FrequentRepoStore.save(context, bucket, emptyList())
            },
            onDismiss = { drawerOpen = false },
        )
    }
}
