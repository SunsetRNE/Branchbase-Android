package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.branchbase.theme.Primer
import com.branchbase.ui.navigation.LocalPredictiveBackPreview
import com.branchbase.ui.navigation.TieredPredictiveBackHandler

/**
 * 空顶栏的高度（681）：与其它页的顶栏同一占高（32dp 小卡那一行 + 上下各 8dp 外距），**不画任何卡片**。
 *
 * 683 起它有一层与页面略有差别的底（`Primer.Gray100`）：路径条与列表从它底下穿过时会被盖住，顶部有收口。
 */
internal val CodeTopBarHeight = 48.dp

/**
 * 文件列表页（679 起独立成页）：路径条 + 目录 / 文件行，右下角一枚「新建」悬浮球。
 *
 * ## 没有返回 UI，只有一块空顶栏
 *
 * 这一页不带返回卡与标题卡，返回只靠系统手势。顶部是一块不带卡片的顶栏（[CodeTopBarHeight]，
 * 有一层与页面略有差别的底）：路径条静止时紧跟在它下面，往下滚时路径条与列表一起从它底下穿过、被它盖住。
 *
 * ## 侧滑返回按拖动距离分档
 *
 * 在子目录里（[path] 非空）由 [TieredPredictiveBackHandler] 接管这一格的预测性返回：
 * 没拖够弹回原位；近处松手回上一层目录（[onUp]）；远处松手退出整页（[onExit]）。
 * 在根目录不注册 —— 切换器给这一格的默认返回直接退出页面。
 * 非手势返回（返回键 / 读屏 / 低版本）没有距离可谈，一律回上一层。
 *
 * @param path 当前目录（仓库内相对路径，空 = 仓库根）。状态在宿主：打开文件会切走这一页。
 * @param onNavigate 进 / 退目录都走它（宿主改 `codePath`）。
 * @param onOpenFile 点开一个文件。
 * @param onCreateFile 路径条零命中时点「创建」：这条路径还不存在，交给文件页开成新文件。
 * @param onUp 侧滑「近」档：回上一层目录。
 * @param onExit 侧滑「远」档：退出本页。
 * @param onCreated 悬浮球在本地工作树里建好了一个条目（带仓库内相对路径）：宿主据此刷新并给结果反馈。
 */
@Composable
internal fun RepositoryCodePage(
    sessionJson: String,
    owner: String,
    repo: String,
    branch: String?,
    refreshTick: Int,
    path: String,
    onNavigate: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onUp: () -> Unit,
    onExit: () -> Unit,
    onCreated: (String) -> Unit,
) {
    val preview = LocalPredictiveBackPreview.current
    if (preview != null) {
        TieredPredictiveBackHandler(
            enabled = path.isNotBlank(),
            preview = preview,
            onNear = onUp,
            onFar = onExit,
        )
    }
    Box(Modifier.fillMaxSize().background(Primer.BackgroundPrimary)) {
        Box(
            Modifier
                .fillMaxSize()
                // 这一页没有底部导航栏（`barVisible = route is RepoRoute.Tab`），状态栏与手势条都要自己让开
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            RepositoryCodeContent(
                sessionJson = sessionJson,
                owner = owner,
                repo = repo,
                branch = branch,
                refreshTick = refreshTick,
                path = path,
                onNavigate = onNavigate,
                onOpenFile = onOpenFile,
                onCreateFile = onCreateFile,
                topBarHeight = CodeTopBarHeight,
            )
            // 「新建」悬浮球（右下角、离底部有一段距离）：有本地克隆时在**本地工作树**的当前目录里建文件 / 文件夹，
            // 之后走既有的提交 → 推送（落在当前分支）；没有本地克隆时只建文件，交给文件页走网页提交
            CodeCreateFab(
                owner = owner,
                repo = repo,
                path = path,
                refreshTick = refreshTick,
                onCreated = onCreated,
                onCreateFile = onCreateFile,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = CodeCreateFabEndInset, bottom = CodeCreateFabBottomInset),
            )
        }
        // 空顶栏的底（683）：状态栏那一截 + 顶栏那一行，比页面底略深一档，**画在内容之后** ——
        // 路径条与列表滚到它底下就被盖住，顶部有收口（681 的全透明顶栏「没封顶」）。
        // 不带手势：手指落在这一截照样能滚下面的列表。
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + CodeTopBarHeight)
                .background(Primer.Gray100),
        )
    }
}
