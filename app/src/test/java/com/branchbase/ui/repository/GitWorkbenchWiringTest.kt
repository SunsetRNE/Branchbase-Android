package com.branchbase.ui.repository

import com.branchbase.ui.log.LOG_ANCHORS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Git 宿主（侧栏）的**接线与插桩**钉子（源码级，与 `GitPanelStageTest` / `LogAnchorsTest` 同一套路）。
 *
 * 为什么这些必须在源码上钉：它们全都**只表现成真机上的行为**，JVM 单测里既没有 Compose 运行时、
 * 也跑不起 libgit2 ——
 *
 * 1. **侧栏里不许执行任何写操作**：面板 / 侧栏只「读 + 给出口」，有后果的动作走决策页或既有的
 *    运行器；推送那条链路（确认弹窗 / 改名弹窗 / 建 fork / `gitPushToFork`）是**宿主侧的流程**，
 *    只在用户确认之后才动仓库；
 * 2. **两个页面（仓库页 / 文件页）的出口不能只接一边**：只接一边的表现是
 *    「代码页有分支管理、文件页没有」—— 用户报过同类不一致；
 * 3. **日志锚点是契约**：`LOG_ANCHORS` 那张表会被打进导出的 `report.md`，收到日志的人照着 grep；
 * 4. **不静默 fork / 不静默改名 / 判定失败不弹框**（§5.3.3）：这三条写错都不会编译报错，
 *    只会让用户「什么都没点就多了一个仓库」或者「明明没权限却被要求建复刻」。
 */
class GitWorkbenchWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 类成员函数的正文（从签名到下一个行首 `    }`）：钉「这个函数里有没有这件事」。 */
    private fun memberBody(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue("找不到函数：$signature", start >= 0)
        val end = src.indexOf("\n    }\n", start)
        return if (end > start) src.substring(start, end) else src.substring(start)
    }

    /** 侧栏与四档内容的源码（只给出口、不自己取数、不执行任何写操作）。 */
    private val panelSources = listOf(
        "src/main/java/com/branchbase/ui/repository/GitBubblePanel.kt",
        "src/main/java/com/branchbase/ui/repository/GitPanelStage.kt",
        "src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt",
        "src/main/java/com/branchbase/ui/repository/GitRefsPanel.kt",
        "src/main/java/com/branchbase/ui/repository/GitRefsModels.kt",
        "src/main/java/com/branchbase/ui/repository/CommitGraphPanel.kt",
        "src/main/java/com/branchbase/ui/repository/GitFileHistoryPanel.kt",
        "src/main/java/com/branchbase/ui/repository/FileHistoryModels.kt",
        "src/main/java/com/branchbase/ui/repository/GitRailHost.kt",
        "src/main/java/com/branchbase/ui/repository/GitRailContribution.kt",
        // 556：根层覆盖物（提示条 + 弹窗）拆出来单独一个文件，同样接受「零 git 写操作」的扫描。
        "src/main/java/com/branchbase/ui/repository/GitRailOverlays.kt",
    )

    /** `:ui-kit` 的侧栏容器（目录级：容器文件名由 A 定，钉子不写死）。 */
    private val containerSources: List<String>
        get() {
            val dir = File("../ui-kit/src/main/java/com/branchbase/uikit/rail")
            assertTrue(
                "找不到侧栏容器目录：${dir.absolutePath}（容器在 481 落地，本单依赖它）",
                dir.isDirectory,
            )
            return dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.map { it.path }.toList()
        }

    /**
     * 与侧栏同族、但**允许自己取数**的只读页面 / 模型（本地 diff）。
     *
     * 它们和侧栏一起接受「零 git 写操作」的扫描（都是只读界面），但不接受
     * 「不许自己取 diff」那条 —— 取 diff 正是那个页面存在的理由。
     */
    private val readOnlyPageSources = listOf(
        "src/main/java/com/branchbase/ui/repository/LocalDiffModels.kt",
        "src/main/java/com/branchbase/ui/repository/LocalDiffScreen.kt",
    )

    /** 推送链路（宿主侧的流程，不是侧栏本体）：它在用户确认之后才动仓库。 */
    private val pushFlowSource = "src/main/java/com/branchbase/ui/repository/GitRailPushFlow.kt"

    private val repoPage = "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt"
    private val filePage = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    @Test
    fun `侧栏里不许出现任何 git 写操作`() {
        // 写操作全表（与 RustBridge 的公开方法同名）：出现任何一个都说明有人把「有后果的动作」
        // 搬进了浮层，而不是让它走决策页 / 既有管理页 / 宿主侧的推送流程
        val writes = listOf(
            "gitCommit", "gitPushDetailed", "gitPushSetUpstream", "gitPushToFork", "gitPullDetailed",
            "gitCloneDetailed", "gitResetSoft", "gitResetHardRemote", "gitAmend", "gitRevert",
            "gitFetchRemote", "checkoutBranch", "createBranchLocal", "deleteBranchLocal",
            "discardAllChanges",
            // 加深也是「落到仓库上的一次网络写」：侧栏只给出口（onDeepen），跑它的是页面
            "gitFetchDeepen",
        )
        val offenders = (panelSources + containerSources + readOnlyPageSources).flatMap { path ->
            val text = source(path)
            writes.filter { text.contains("RustBridge.$it(") }.map { "$path → $it" }
        }
        assertEquals(
            "Git 侧栏只能读 + 给出口：写操作必须走决策页 / 分支管理页 / 宿主侧的推送流程",
            emptyList<String>(),
            offenders,
        )
        // 侧栏本体也不许自己发起复刻（那是推送链路里用户确认之后的事）
        for (path in panelSources + containerSources) {
            assertFalse("$path 不许直接发起复刻", source(path).contains("RepoActions.createFork("))
        }
    }

    @Test
    fun `推送链路只在用户确认之后动仓库`() {
        val flow = source(pushFlowSource)
        assertEquals(
            "推送到复刻只应有一处入口（pushToFork）",
            1,
            Regex("RustBridge\\.gitPushToFork\\(").findAll(flow).count(),
        )
        assertTrue(
            "必须先弹确认弹窗（不静默 fork）；560 起是根层自绘的贴轨模态弹窗卡",
            flow.contains("RailOverlayCard(") && flow.contains("modal = true,"),
        )
        assertTrue("创建复刻只应有一处入口", flow.contains("private suspend fun createFork("))
        // 取消 = 什么都没发生：cancel 只关流程
        val cancelAt = flow.indexOf("fun cancel()")
        val confirmAt = flow.indexOf("fun confirm()")
        assertTrue("cancel 必须在 confirm 之前（源码顺序即先声明后用）", cancelAt in 1 until confirmAt)
        val cancelBody = flow.substring(cancelAt, confirmAt)
        assertTrue("取消只关流程", cancelBody.contains("host.closePushFlow()"))
        assertFalse("取消不许创建复刻", cancelBody.contains("createFork("))
        assertFalse("取消不许推送到复刻", cancelBody.contains("gitPushToFork("))
        // 协程要真的被取消（否则用户点了「取消」，myRepoState → createFork → gitPushToFork 照跑一遍）
        assertTrue("取消必须 cancel 在途协程", cancelBody.contains("job?.cancel()"))
        assertTrue("取消必须立起显式闸门", cancelBody.contains("cancelled = true"))
        // 显式闸门：网络 / 引擎调用不保证可取消，动仓库的两个动作之前各把一次
        val createBody = memberBody(flow, "private suspend fun createFork(")
        assertTrue(
            "创建复刻之前必须有 `if (cancelled) return`",
            createBody.substringBefore("RepoActions.createFork(").contains("if (cancelled) return"),
        )
        val pushBody = memberBody(flow, "private suspend fun pushToFork(")
        assertTrue(
            "推送到复刻之前必须有 `if (cancelled) return`",
            pushBody.substringBefore("RustBridge.gitPushToFork(").contains("if (cancelled) return"),
        )
        // 在途时弹窗不许被关掉（关了停不下来）
        assertTrue(
            "请求在途时点外面 / 取消按钮不许生效",
            flow.contains("onDismiss = { if (!flow.busy) flow.cancel() }") &&
                flow.contains("TextButton(onClick = { flow.cancel() }, enabled = !flow.busy)"),
        )
    }

    @Test
    fun `判定失败与同名查询失败都不弹 fork 框`() {
        val flow = source(pushFlowSource)
        assertTrue(
            "二次判定失败（读不到权限）→ 如实报「无法确认」，不弹 fork 框",
            flow.contains("error_cannot_confirm_permission"),
        )
        assertTrue(
            "同名查询失败 → 按不可确认处理，不发起创建",
            flow.contains("error_cannot_check_name"),
        )
        assertTrue(
            "403 之后要**再主动查一次权限**（不吃 5 分钟缓存）",
            flow.contains("private suspend fun recheckAfterDenied(") && flow.contains("RepoActions.repoInfoNow("),
        )
        assertTrue(
            "403 认**稳定码**，不靠错误文本里有没有 403",
            flow.contains("EngineCodes.REMOTE_DENIED"),
        )
        assertFalse("不许用文本匹配判 403", flow.contains("contains(\"403\")"))
        // 二次判定查的是**本地 origin 指向的那个远端**（复刻成功后 origin 已指向自己的复刻，
        // 再按页面上的 owner/repo 查就永远 canPush = false，每次都过确认弹窗）
        val resolve = memberBody(flow, "private suspend fun resolveTarget(")
        assertTrue("必须读 gitStatus 的 remoteUrl", resolve.contains("RustBridge.gitStatus(dir)") && resolve.contains("remoteUrl"))
        assertTrue("两种地址形状都要认", flow.contains("private fun remoteFullName("))
        assertTrue("解析不出来按不可确认处理", flow.contains("if (!resolveTarget())"))
        // 判定链路上的引擎调用必须包 runCatching（旧 .so 会抛 UnsatisfiedLinkError，不能掀掉组合树）
        assertTrue("gitStatus 的调用要有兜底", resolve.contains("runCatching"))
        val actions = source("src/main/java/com/branchbase/ui/repository/RepoActions.kt")
        assertTrue(
            "repoInfoNow / myRepoState 要有兜底（各一处 runCatching）",
            Regex("runCatching \\{ RustBridge\\.getJson\\(").findAll(actions).count() >= 2,
        )
    }

    @Test
    fun `组织禁用复刻时不弹 fork 框只给原因`() {
        val flow = source(pushFlowSource)
        val host = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        assertTrue("推送链路：DISABLED → 给原因、关流程", flow.contains("ForkMode.DISABLED") && flow.contains("host.disabledReason"))
        assertTrue("其它写出口：DISABLED → 弹层给原因", host.contains("ForkMode.DISABLED") && host.contains("disabledReason"))
        // 自己的仓库但 permissions.push = false（LIST_ONLY）：建 fork 只会被 422 挡回 → 不弹创建框
        assertTrue(
            "LIST_ONLY → 如实报无写权限 + 给「打开我的复刻」出口",
            flow.contains("ForkMode.LIST_ONLY") && flow.contains("action_open_my_fork"),
        )
        // 562：原因弹层是根层自绘的贴轨弹窗卡（只有一句原因 + 一枚「取消」，不给假出口）
        val overlays = source("src/main/java/com/branchbase/ui/repository/GitRailOverlays.kt")
        assertTrue(
            "原因弹层走贴轨弹窗卡",
            overlays.contains("private fun BoxScope.GitRailDisabledCard(") && overlays.contains("modal = true,"),
        )
        assertFalse("Git 根层覆盖物里不许再有独立窗口", overlays.contains("AlertDialog("))
        assertTrue(
            "弹层是这一页的：离开仓库页后不许留在根层（原来会残留）",
            memberBody(host, "internal fun clear(").contains("disabledReason = null") &&
                memberBody(host, "internal fun absent(").contains("disabledReason = null"),
        )
    }

    @Test
    fun `改名弹窗：预填、冲突不可点、防抖、确认时再查一次`() {
        val flow = source(pushFlowSource)
        assertTrue("输入框预填仓库名（预填的是**本地 origin 指向的那个仓库**的名字，不是页面仓库的）", flow.contains("renameName = targetRepo"))
        assertTrue("确认按钮只在名称可用时可点", flow.contains("enabled = flow.renameCheck == GitRailPushFlow.RenameCheck.Available && !flow.busy"))
        assertTrue("命名规则对齐 GitHub（不自己发明）", flow.contains("RepoRelationRules.isValidRepoName"))
        assertTrue("输入时防抖查询", flow.contains("delay(RENAME_DEBOUNCE_MS)"))
        val checks = Regex("RepoActions\\.myRepoState\\(").findAll(flow).count()
        assertTrue("输入时查 + 确认时再查一次（至少两处）", checks >= 2)
        assertTrue("冲突时如实说明它不是本仓库的复刻", flow.contains("note_name_taken_not_fork"))
        // 561：改名弹窗也是根层自绘的贴轨弹窗卡，不再是独立窗口
        assertFalse("推送链路的弹窗不许再是独立窗口（盖住侧轨、返回键到不了根层）", flow.contains("AlertDialog("))
        assertTrue("改名弹窗走贴轨弹窗卡", flow.contains("private fun BoxScope.GitRailRenameCard("))
    }

    @Test
    fun `origin 改指向走 gitPushToFork 且失败回滚`() {
        val engine = source("../core/src/git/mod.rs")
        assertTrue("引擎侧有 push_to_fork", engine.contains("pub fn push_to_fork("))
        assertTrue(
            "原远端**只创建**为 upstream（已存在且指向别处时绝不动它）",
            engine.contains("fn preserve_as_upstream(") && engine.contains("UpstreamOutcome::Conflict"),
        )
        assertTrue("失败回滚 origin", engine.contains("rollback_origin(&repo, &before, fork_url)"))
        assertTrue("原本没有 origin 时删掉加的那一个", engine.contains("remote_delete(\"origin\")"))
        assertTrue(
            "原本存在但没有 url 的 origin 配置不许被删",
            engine.contains("if !before.had {") && engine.contains("if repo.find_remote(\"origin\").is_err()"),
        )
        assertTrue("pushurl 要一起改（libgit2 推送优先用 pushurl）", engine.contains("remote_set_pushurl(\"origin\""))
        assertTrue(
            "设上游失败不回滚 origin（推送已经进了复刻）",
            engine.contains("upstream_set=failed") || engine.contains("if upstream_set { \"ok\" } else { \"failed\" }"),
        )
        assertTrue("既有语义不动", engine.contains("pub fn push_set_upstream("))
        val bridge = source("src/main/java/com/branchbase/core/RustBridge.kt")
        assertTrue("Kotlin 侧接线", bridge.contains("suspend fun gitPushToFork(") && bridge.contains("nativeGitPushToFork("))
        assertTrue(
            "壳侧按 upstream 的结局选文案（conflict / none 不许说「已保留为 upstream」）",
            bridge.contains("sealed interface GitPushToForkResult") &&
                flowContains(pushFlowSource, "state_origin_upstream_conflict") &&
                flowContains(pushFlowSource, "state_origin_no_upstream"),
        )
    }

    private fun flowContains(path: String, token: String): Boolean = source(path).contains(token)

    @Test
    fun `两个页面都必须把出口接上侧栏`() {
        val outlets = listOf(
            "onOpenBranchManage =", "onOpenLocalSync =", "onOpenDiff =", "onOpenCommitDiff =",
            "onMerge =", "onResumeMerge =", "onAbortMerge =", "onCommit =", "onUndo =", "onUpstream =",
            "onDeepen =", "onRefresh =", "onPickMode =", "onOpenForkDecision =", "onOpenUpstreamSetup =",
            "onOpenRepo =", "onForkToMyAccount =",
        )
        val missing = outlets.flatMap { outlet ->
            listOf(repoPage to "仓库页", filePage to "文件页")
                .filter { (path, _) -> !source(path).contains(outlet) }
                .map { (path, label) -> "$label 缺 $outlet（$path）" }
        }
        assertEquals("这两个页面都必须把出口接上：$missing", emptyList<String>(), missing)
        for (path in listOf(repoPage, filePage)) {
            assertTrue("$path 必须向根层宿主上报上下文", source(path).contains("GitRailPage("))
            assertTrue("$path 必须真的上报（report）", Regex("""\.report\(""").containsMatchIn(source(path)))
        }
        assertTrue("文件页必须把当前文件传进去", source(filePage).contains("filePath = path,"))
        assertFalse("其它页面没有文件上下文：不能声明文件历史", source(repoPage).contains("filePath ="))
    }

    @Test
    fun `设置列表的进入必须带 openGitPanel`() {
        val settings = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
        val at = settings.indexOf("fun enterRepo(")
        assertTrue("找不到 enterRepo（签名改了就同步这条钉子）", at >= 0)
        val body = settings.substring(at, settings.indexOf("\n    }", at))
        assertTrue("进入必须带 RepoDeepLink", body.contains("RepoDeepLink("))
        assertTrue("进入必须带 openGitPanel = true", body.contains("openGitPanel = true"))
    }

    @Test
    fun `新锚点 Git工作台 的四个入口都真的打了日志`() {
        assertTrue(
            "锚点表里要有 Git工作台（tag 是契约，不改字面量）",
            LOG_ANCHORS.any { it.first == GIT_WORKBENCH_LOG_TAG },
        )
        val entries = mapOf(
            "src/main/java/com/branchbase/ui/repository/GitPanelStage.kt" to "常量本体",
            repoPage to "仓库页（深链接 / 推送链路）",
            "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt" to "设置列表的进入",
            "src/main/java/com/branchbase/ui/repository/GitRefsPanel.kt" to "引用树档",
        )
        val missing = entries.filter { (path, _) -> !source(path).contains("GIT_WORKBENCH_LOG_TAG") }
        assertEquals("这些入口都必须真的打日志：$missing", emptyMap<String, String>(), missing)
        assertTrue(
            "常量本体必须写着那个字面量",
            source("src/main/java/com/branchbase/ui/repository/GitPanelStage.kt").contains("\"Git工作台\""),
        )
    }

    @Test
    fun `图形档的取数结果与失败都要留痕`() {
        val graph = source("src/main/java/com/branchbase/ui/repository/CommitGraphPanel.kt")
        assertTrue("成功要留痕（条数 / 来源）", graph.contains("提交图 ▸") && graph.contains("Logger.net("))
        assertTrue("失败要留痕（原因）", graph.contains("Logger.warn("))
        assertTrue("退回 REST 的原因也要留痕", graph.contains("退回 REST"))
    }

    @Test
    fun `加深历史的出口两个页面都要接，且侧栏自己不许调引擎`() {
        for (path in listOf(repoPage, filePage)) {
            assertTrue("$path 必须接上加深出口", source(path).contains("onDeepen = deepen::start"))
        }
        for (path in panelSources + containerSources) {
            assertFalse("$path 不许自己调加深", source(path).contains("gitFetchDeepen("))
        }
    }

    @Test
    fun `diff 出口两个页面都要接`() {
        for (path in listOf(repoPage, filePage)) {
            val text = source(path)
            assertTrue("$path 必须接上工作区 diff 出口", text.contains("onOpenDiff ="))
            assertTrue("$path 必须接上提交 diff 出口", text.contains("onOpenCommitDiff ="))
        }
        for (path in panelSources + containerSources) {
            val text = source(path)
            assertFalse("$path 不许自己取工作区 diff", text.contains("gitDiffWorktree("))
            assertFalse("$path 不许自己取提交 diff", text.contains("gitDiffCommit("))
        }
        val diffPage = source("src/main/java/com/branchbase/ui/repository/LocalDiffScreen.kt")
        assertTrue("diff 页自己必须真的调这两条", diffPage.contains("gitDiffWorktree(") && diffPage.contains("gitDiffCommit("))
    }

    @Test
    fun `合并：侧栏只给出口，动作全在宿主的运行器里`() {
        val mergeWrites = listOf(
            "RustBridge.gitMerge(", "RustBridge.gitMergeAbort(", "RustBridge.gitMergeContinue(",
            "RustBridge.gitResolveConflict(", "RustBridge.gitWriteResolved(",
        )
        val offenders = (panelSources + containerSources).flatMap { path ->
            val text = source(path)
            mergeWrites.filter { text.contains(it) }.map { "$path → $it" }
        }
        assertEquals("合并的执行点只有运行器一处：$offenders", emptyList<String>(), offenders)
        val runner = source("src/main/java/com/branchbase/ui/repository/MergeFlow.kt")
        assertTrue("运行器必须真的调合并", runner.contains("gitMerge("))
        assertTrue("运行器必须真的调放弃合并", runner.contains("gitMergeAbort("))
    }

    @Test
    fun `合并：两个页面都要接三个出口，且弹窗渲染在外层`() {
        for (path in listOf(repoPage, filePage)) {
            val text = source(path)
            for (outlet in listOf("onMerge =", "onResumeMerge =", "onAbortMerge =")) {
                assertTrue("$path 必须接上 $outlet", text.contains(outlet))
            }
            assertTrue("$path 的冲突弹窗必须在页面外层", text.contains("MergeConflictDialog(") && text.contains("mergeFlow.conflict?.let"))
            assertTrue("$path 必须能进冲突详情页", text.contains("MergeConflict"))
        }
    }

    @Test
    fun `合并：预解析的触发点是弹窗出现那一刻`() {
        val runner = source("src/main/java/com/branchbase/ui/repository/MergeFlow.kt")
        val screen = source("src/main/java/com/branchbase/ui/repository/MergeConflictScreen.kt")
        assertTrue("冲突弹窗出现时就预解析", runner.contains("MergePreparse.start("))
        assertTrue("冲突页读预解析结果", screen.contains("MergePreparse.stateOf("))
        assertEquals(
            "预解析只应有一个触发点（注释里也别写第二处）",
            1,
            Regex("MergePreparse\\.start\\(").findAll(screen).count(),
        )
        assertTrue("冲突页自己触发的那个带 force", screen.contains("force = true"))
    }

    @Test
    fun `未推送段：侧栏必须真的画出来，不是只解析`() {
        val graph = source("src/main/java/com/branchbase/ui/repository/CommitGraphPanel.kt")
        assertTrue("行数据里带 unpushed 标记", graph.contains("row.commit.unpushed"))
        assertTrue("这一屏里有几条没推的", graph.contains("unpushedCount("))
        assertTrue("解析器认得 unpushed", graph.contains("::parseLocalGraphCommits"))
    }

    @Test
    fun `文件历史档：只在文件页声明，且文件页真的把文件传进去`() {
        assertTrue("文件页必须把当前文件传进去", source(filePage).contains("filePath = path,"))
        assertTrue(
            "四档内容宿主必须渲染文件历史",
            source("src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt")
                .contains("GitPanelKind.FileHistory -> GitFileHistoryPanel("),
        )
        val history = source("src/main/java/com/branchbase/ui/repository/GitFileHistoryPanel.kt")
        assertTrue("文件历史取数成功要留痕", history.contains("文件历史 ▸") && history.contains("Logger.net("))
        assertTrue("文件历史取数失败要留痕", history.contains("Logger.warn("))
        assertTrue("退回 REST 的原因也要留痕", history.contains("退回 REST"))
    }

    @Test
    fun `推拉与加深跑的是任务中心那一套`() {
        val deepen = source("src/main/java/com/branchbase/ui/repository/LocalRepoDeepen.kt")
        assertTrue("加深走任务中心", deepen.contains("TaskStore.start(") && deepen.contains("TaskKind.DEEPEN"))
        assertTrue("加深走 clone 的进度通道", deepen.contains("RustBridge.gitCloneProgress()") && deepen.contains("RustBridge.gitCloneCancel()"))
        assertTrue("加深弹窗复用 clone 那只", deepen.contains("CloneProgressDialog("))
        // 动作段的推 / 拉走 **A 链路**：任务中心记一条，`nff` 进既有的分叉决策页，上游缺失先引导
        val runner = source("src/main/java/com/branchbase/ui/repository/LocalRepoPushPull.kt")
        assertTrue("拉取走任务中心", runner.contains("TaskKind.PULL") && runner.contains("RustBridge.gitPullDetailed("))
        assertTrue("推送走任务中心", runner.contains("TaskKind.PUSH") && runner.contains("RustBridge.gitPushDetailed("))
        assertTrue("上游缺失先引导", runner.contains("LocalSyncOutcome.NeedsUpstream"))
        // 同步页（B）仍是另一套口径 —— 文档里写明「动作段走 A、同步页走 B」
        assertFalse("同步页不进任务中心", source("src/main/java/com/branchbase/ui/repository/LocalBranchSyncScreen.kt").contains("TaskStore."))
    }

    @Test
    fun `占位：立刻现身、与内容等高、三态分明`() {
        val workspace = source("src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt")
        assertTrue("内容区高度按档给", workspace.contains("panelViewAreaHeight("))
        assertTrue("没读完不许画成「没有本地仓库」", workspace.contains("if (!git.loaded)"))
        val state = source("src/main/java/com/branchbase/ui/repository/LocalRepoGitState.kt")
        assertTrue("loaded 与 exists 是两件事", state.contains("val loaded: Boolean"))
        assertTrue("首帧是「还没读到」", state.contains("LocalRepoGitState(exists = false, loaded = false)"))
        for (path in listOf(
            "src/main/java/com/branchbase/ui/repository/CommitGraphPanel.kt",
            "src/main/java/com/branchbase/ui/repository/GitRefsPanel.kt",
            "src/main/java/com/branchbase/ui/repository/GitFileHistoryPanel.kt",
        )) {
            val text = source(path)
            assertTrue("$path 骨架必须与真实行同高", text.contains("BoxWithConstraints(") && text.contains("SkeletonRows("))
            assertTrue("$path 加载判据走 LoadState", text.contains("loadStateOf("))
            assertFalse("$path 浮层不用 PlaceholderSwap 的加载态", text.contains("PlaceholderSwap(loading = true"))
        }
        val picker = source("src/main/java/com/branchbase/ui/profile/LocalRepoUi.kt")
        assertTrue("仓库选择器固定高", picker.contains("fun RepoPickerSheet(") && picker.contains("fillMaxHeight(0.88f)"))
        assertTrue("加载与空态各有分支", picker.contains("loading && repos.isEmpty()") && picker.contains("entries.isEmpty()"))
        assertTrue("加载态是进度环", picker.contains("CircularProgressIndicator("))
        val repo = source(repoPage)
        assertTrue("分支弹窗固定高", repo.contains("BRANCH_LIST_HEIGHT") && repo.contains("SkeletonRows("))
        assertTrue("分支弹窗三态", repo.contains("branchesLoaded") && repo.contains("loadStateOf(loading, branches.size)"))
    }

    @Test
    fun `阶段 5 的两条入口都要接上，且动作仍只在运行器里跑`() {
        val settings = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
        assertTrue("设置那条路：合并远端出口", settings.contains("onMergeRemote =") && settings.contains("runMerge("))
        assertTrue("设置那条路：冲突弹窗在外层", settings.contains("MergeConflictDialog(") && settings.contains("MergeConflict("))
        assertTrue("设置那条路：合并上下文", settings.contains("mergeRepo") && settings.contains("mergeReloadKey"))
        val dialogAt = settings.indexOf("MergeConflictDialog(")
        val dispatchAt = settings.indexOf("when (val p = page)")
        assertTrue("冲突弹窗必须在决策页分发**之前**渲染（那一屏在的时候它要在）", dialogAt in 1 until dispatchAt)

        val pullDetail = source("../feature-browse/src/main/java/com/branchbase/ui/repository/PullCommitDetailContent.kt")
        assertTrue("PR 页那条路：解析入口", pullDetail.contains("LocalResolveEntry(") && pullDetail.contains("pullLocalResolveEntry("))
        val detail = source("src/main/java/com/branchbase/ui/repository/RepositoryDetailScreens.kt")
        assertTrue("PR 详情页把入口交给宿主", detail.contains("override fun resolveLocally(headRef: String)"))
        assertFalse("PR 详情页不许自己调合并", detail.contains("RustBridge.gitMerge("))
        val repo = source(repoPage)
        assertTrue("PR → 合并决策页要预选 head", repo.contains("mergePreselect = head"))
        assertTrue("合并页接收预选", repo.contains("initialPick = mergePreselect"))
        assertTrue("合并页返回时清掉预选", repo.contains("mergePreselect = null"))
        assertTrue("合并页的参数存在", source("src/main/java/com/branchbase/ui/repository/MergeDecisionScreen.kt").contains("initialPick: String?"))
        assertTrue("预选落在 preferred 上", source("src/main/java/com/branchbase/ui/repository/MergeDecisionScreen.kt").contains("preferred"))
    }

    @Test
    fun `四个写出口：两个页面都接、弹窗在外层、动作只在宿主侧`() {
        for (outlet in listOf("onCommit =", "onUndo =", "onUpstream =")) {
            for (path in listOf(repoPage, filePage)) {
                assertTrue("$path 必须接上 $outlet", source(path).contains(outlet))
            }
        }
        for (path in listOf(repoPage, filePage)) {
            val text = source(path)
            assertTrue("$path 的后果弹窗必须渲染在外层", text.contains("GitOutletDialog(") && text.contains("outletFlow.pending?.let"))
            for (destination in listOf("StageCommitScreen(", "UndoCommitScreen(", "UpstreamSetupScreen(")) {
                assertTrue("$path 必须有 $destination 这个目的地", text.contains(destination))
            }
        }
        val all = panelSources + containerSources
        assertFalse("侧栏那一族不许有后果弹窗", all.any { source(it).contains("GitOutletDialog(") })
        assertFalse("侧栏那一族不许自己跑提交", all.any { source(it).contains("runLocalRepoCommit(") })
    }

    @Test
    fun `三个出口各查各的说明文案，且回退已并入删除（D-l）`() {
        val flow = source("src/main/java/com/branchbase/ui/repository/GitOutletFlow.kt")
        assertTrue("提交", flow.contains("note_outlet_commit"))
        assertTrue("撤销", flow.contains("note_outlet_undo"))
        assertTrue("上游", flow.contains("note_outlet_upstream"))
        assertFalse("回退已并入删除", flow.contains("GitOutlet.Rollback"))
        assertFalse("回退文案不该还在", flow.contains("note_outlet_rollback"))
        val strings = source("src/main/res/values/strings.xml")
        val undo = Regex("""<string name="note_outlet_undo">([^<]+)</string>""").find(strings)?.groupValues?.get(1).orEmpty()
        val delete = Regex("""<string name="note_delete_local_copy">([^<]+)</string>""").find(strings)?.groupValues?.get(1).orEmpty()
        assertTrue("撤销说明必须有文案", undo.isNotBlank())
        assertTrue("删除说明必须有文案", delete.isNotBlank())
        assertFalse("两条近义动作的文案不许共用", undo == delete)
    }

    @Test
    fun `本地仓库档的提交不提供按文件勾选`() {
        val prep = source("src/main/java/com/branchbase/ui/decision/CommitPrepScreens.kt")
        assertTrue("本地仓库档的标题口径", prep.contains("CommitMode.LOCAL_REPO"))
        assertTrue("本地仓库档不提供按文件勾选", prep.contains("if (!localRepo && mode != CommitMode.SINGLE_FILE && selectedCount == 0)"))
        assertTrue("本地仓库档的文件行不许可点（勾选无意义）", prep.contains("localRepo"))
        // 反过来：引擎那边确实是整树加入索引 —— 钉子留在改口径的那一天
        val engine = source("../core/src/git/mod.rs")
        assertTrue("引擎 commit_repo 是整树提交（侧栏 / 页面文案都是照这个写的）", engine.contains("add_all([\".\"]"))
    }

    @Test
    fun `侧栏身份必须含仓库`() {
        // A 仓库代码页 → B 仓库代码页：token 相同 ⇒ 根层不收起、组件页带着 A 的选中态留在 B 上，
        // 换页过渡期旧页的 onDispose 还会把新页刚报上来的上下文清成 null
        val repo = source(repoPage)
        val file = source(filePage)
        assertTrue("仓库页的 token 要带 owner/repo", repo.contains("val railToken = \"\$owner/\$repo|\""))
        assertTrue("文件页的 token 要带 owner/repo", file.contains("val railToken = \"\$owner/\$repo|file:\$path\""))
        assertTrue(
            "仓库页 Absent 时按**上次上报的身份**退场（不比身份会把新页刚报上来的上下文清成 null）",
            repo.contains("host.absent(lastReported.value)"),
        )
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        assertTrue(
            "clear 按身份比对",
            memberBody(hostFile, "internal fun clear(").contains("page?.pageToken == pageToken"),
        )
        assertTrue(
            "absent 按身份比对",
            memberBody(hostFile, "internal fun absent(").contains("page?.pageToken == token"),
        )
    }

    @Test
    fun `决策页是 Absent：进全屏决策页时侧栏整体退场`() {
        val repo = source(repoPage)
        val at = repo.indexOf("private fun RepoRoute.gitRailPresence(")
        assertTrue("找不到 gitRailPresence", at >= 0)
        val body = repo.substring(at)
        // Present 组以 `-> GitRailPresence.Present` 收尾；Absent 组在 `Delegated`（文件页自己报）之后。
        // 不能用 `substringBefore("-> GitRailPresence.Absent")` 当 Present 侧 —— 那个箭头在 Absent 组**末尾**，
        // 它之前会把 Absent 组的路由标签一起算进来。
        val present = body.substringBefore("-> GitRailPresence.Present")
        val absent = body.substringAfter("-> GitRailPresence.Delegated").substringBefore("-> GitRailPresence.Absent")
        // 按**行**匹配（不靠尾逗号 —— 哪一项被写成组内最后一项就漏检）
        val presentLines = present.lines().map { it.trim() }
        val absentLines = absent.lines().map { it.trim() }
        for (route in listOf("BranchSync", "BranchManage", "LocalSync", "ForkDecision", "UpstreamSetup")) {
            val pattern = Regex("^(is )?RepoRoute\\.$route\\b")
            assertFalse(
                "$route 是决策页：不在场那一组里，不能出现在 Present 侧",
                presentLines.any { pattern.containsMatchIn(it) },
            )
            assertTrue("$route 必须在 Absent 那一组", absentLines.any { pattern.containsMatchIn(it) })
        }
    }

    @Test
    fun `根层消费深链接后直接开到工作区组件页，且武装状态会复位`() {
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        val reportBody = memberBody(hostFile, "internal fun report(")
        assertTrue(
            "只在本地仓库模式 + 页面活跃 + 这一页第一次上报时武装",
            reportBody.contains("page.mode == CommitMode.LOCAL_REPO") &&
                reportBody.contains("page.active") &&
                reportBody.contains("page.openGitPanel") &&
                reportBody.contains("deepLinkArmedToken != page.pageToken"),
        )
        assertTrue(
            "页面离开组合时武装状态跟着复位（否则第二次「进入」不再直达工作区）",
            memberBody(hostFile, "internal fun clear(").contains("deepLinkArmedToken = null"),
        )
        // 路由变化 / 进决策页**不许**复位：否则从决策页返回会再武装一次、把组件页自动弹开
        // 566：页面这一侧也只武装一次 —— 第一次「在场」上报带 openGitPanel，之后恒 false
        val repo = source(repoPage)
        assertTrue(
            "页面侧的一次性标志（跨页面重建活着）",
            repo.contains("var deepLinkPending by rememberSaveable { mutableStateOf(initial?.openGitPanel == true) }"),
        )
        assertTrue("上报的是一次性标志，不是常驻的 initial", repo.contains("openGitPanel = deepLinkPending,"))
        assertTrue(
            "第一次在场上报之后不再武装",
            repo.contains("if (deepLinkPending && railPresence == GitRailPresence.Present && railActive &&"),
        )
        val releaseBody = memberBody(hostFile, "internal fun release(")
        assertTrue("路由变化只收声明", releaseBody.contains("page = null"))
        assertFalse("路由变化不许复位武装状态", releaseBody.contains("deepLinkArmedToken"))
        assertFalse(
            "进决策页不许复位武装状态",
            memberBody(hostFile, "internal fun absent(").contains("deepLinkArmedToken"),
        )
        assertTrue(
            "提示条是这一页的：离开仓库页后不许留在根层",
            memberBody(hostFile, "internal fun clear(").contains("hint = null") &&
                memberBody(hostFile, "internal fun absent(").contains("hint = null"),
        )
        val root = File("src/main/java/com/branchbase/ui/rail/SideRailHost.kt")
        assertTrue(
            "根层宿主（481）必须消费深链接：${root.absolutePath}",
            root.isFile && root.readText().contains("gitRailHost.consumeDeepLink()") &&
                root.readText().contains("RailStage.Sheet("),
        )
    }

    @Test
    fun `推拉在途被取消时任务中心仍记真实结果`() {
        // 568：引擎调用是阻塞的、停不下来；协程一取消，任务中心那条就永远停在「运行中」。
        val runner = source("src/main/java/com/branchbase/ui/repository/LocalRepoPushPull.kt")
        assertEquals(
            "拉取 / 推送：从建任务到任务收尾各整段走 NonCancellable",
            2,
            Regex("""LocalSyncOutcome = withContext\(NonCancellable\)""").findAll(runner).count(),
        )
        val flow = source(pushFlowSource)
        assertTrue(
            "推到复刻：建任务到任务收尾走 NonCancellable",
            memberBody(flow, "private suspend fun pushToFork(").contains("withContext(NonCancellable)"),
        )
        assertTrue(
            "直推：结果回来后先判 cancelled，再写提示 / 调页面回调",
            memberBody(flow, "private suspend fun directPush(").contains("if (cancelled) return"),
        )
    }

    @Test
    fun `提交模式改动后各页按修订号重读`() {
        // 567：页面把模式读进自己的 remember 之后，别处改了模式它不知道 —— 回到这一页时还在用旧值。
        val store = source("src/main/java/com/branchbase/ui/profile/CommitModeStore.kt")
        assertTrue(
            "进程级修订号",
            store.contains("internal object CommitModeStore") && store.contains("var revision by mutableIntStateOf(0)"),
        )
        val saveAt = store.indexOf("internal fun saveCommitMode(")
        assertTrue("找不到 saveCommitMode", saveAt >= 0)
        assertTrue(
            "保存时自增",
            store.substring(saveAt, store.indexOf("\n}", saveAt)).contains("CommitModeStore.bump()"),
        )
        for (path in listOf(repoPage, filePage, "src/main/java/com/branchbase/ui/profile/CommitModeScreen.kt")) {
            assertTrue("$path 必须按修订号重读", source(path).contains("LaunchedEffect(CommitModeStore.revision)"))
        }
    }

    @Test
    fun `上报只在摘要变了时才写 state，回调走最新上下文`() {
        // 写一次 `host.page` = 根层失效一次 → `content()` 重跑 → 页面重组 → 再报 → 帧帧循环。
        // 所以页面每次重组都可以重报（回调闭包要最新的），但只有摘要变了才写 state。
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        val report = memberBody(hostFile, "internal fun report(")
        assertTrue(
            "必须先比摘要",
            report.contains("val next = page.digest()") && report.contains("if (next != digest)"),
        )
        assertTrue(
            "最新上下文不是 state（重报不失效）",
            hostFile.contains("internal var latestPage: GitRailPage? = null") && hostFile.contains("@Volatile"),
        )
        assertTrue("页面模型要有摘要", hostFile.contains("internal fun digest(): String"))
        // 569：可空回调的存在性要进摘要 —— 文件页加载完成后才接上「编辑」出口，否则那一行永远不出现
        val digestAt = hostFile.indexOf("internal fun digest(): String")
        val digestBody = hostFile.substring(digestAt, hostFile.indexOf("\n    }", digestAt))
        assertTrue(
            "摘要要纳入可空回调的存在性",
            digestBody.contains("onEditFile != null") && digestBody.contains("onOpenBranchSwitch != null"),
        )
        val contrib = source("src/main/java/com/branchbase/ui/repository/GitRailContribution.kt")
        assertTrue("回调在调用时从最新上下文取", contrib.contains("host.latestPage?.let(block)"))
        assertFalse(
            "不许把声明时那一份上下文的回调直接挂上去",
            Regex("onClick = page\\.").containsMatchIn(contrib),
        )
    }

    @Test
    fun `离开页面或换页会取消在途的推送流程`() {
        // 否则用户在 Checking / createFork / pushToFork 在途时切走，协程照样建 fork、改 origin、推送，
        // 确认弹窗还压在新页面上
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        val report = memberBody(hostFile, "internal fun report(")
        assertTrue(
            "换页时取消",
            report.contains("it.pageToken != page.pageToken") && report.contains("it.cancel()"),
        )
        val clear = memberBody(hostFile, "internal fun clear(")
        assertTrue(
            "离开页面时取消",
            clear.contains("pushFlow?.pageToken == pageToken") && clear.contains("pushFlow?.cancel()"),
        )
        val absent = memberBody(hostFile, "internal fun absent(")
        assertTrue(
            "进决策页时取消",
            absent.contains("pushFlow?.pageToken == token") && absent.contains("pushFlow?.cancel()"),
        )
        val flow = source(pushFlowSource)
        assertTrue("链路记着自己的页面身份", flow.contains("internal val pageToken: String get() = page.pageToken"))
        assertTrue(
            "复刻已经建出来但已取消 → 如实提示（不让它悄悄多一个仓库）",
            flow.contains("state_fork_created_not_pushed"),
        )
    }

    @Test
    fun `档位住在根层：页面里没有面板档位状态`() {
        // 侧栏档位由根层宿主的 `RailStage` 持有（§6.2.1 ⑦）；页面里不许再留一份面板档位
        val repo = source(repoPage)
        assertFalse("页面不再持有面板档位", repo.contains("var gitPanelStage by remember {"))
        assertFalse("侧栏不许自己 remember 档位", repo.contains("var stage by remember {"))
        assertFalse(
            "贴底抽屉已删除",
            File("src/main/java/com/branchbase/ui/repository/GitWorkbenchSheet.kt").exists(),
        )
        // 四档内容宿主的签名被 `GitPanelStageTest` 按字面量定位：这里只钉它没被换成别的名字
        assertTrue(
            "四档内容宿主签名不变",
            source("src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt").contains("fun GitPanelContent("),
        )
    }

    @Test
    fun `状态牌与分支切换不同图标`() {
        // 575：状态牌原先与动作段的「分支切换」同用 CallSplit —— 侧轨上两枚同图标，用户分不出哪枚是状态
        // 注释里写着 CallSplit 不算（钉的是代码）：先去行注释
        val contrib = source("src/main/java/com/branchbase/ui/repository/GitRailContribution.kt")
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        val statusAt = contrib.indexOf("""id = "git.status",""")
        assertTrue("状态牌还在", statusAt >= 0)
        val statusIcon = contrib.substring(statusAt, contrib.indexOf("label = branchLabel", statusAt))
        assertTrue("状态牌用 Terminal", statusIcon.contains("BranchbaseIcons.Filled.Terminal"))
        assertFalse("状态牌不许再用 CallSplit", statusIcon.contains("CallSplit"))
        assertTrue(
            "「分支切换」仍是 CallSplit",
            contrib.contains("icon = BranchbaseIcons.AutoMirrored.Filled.CallSplit"),
        )
    }

    @Test
    fun `离开页面后在途的拉取与写门不再写根层提示`() {
        // 578：拉取 / 查「我的仓库状态」是网络调用，协程挂在宿主作用域上、离开页面不会取消；
        // 收尾不判页面身份的话，提示条 / 「组织禁用复刻」弹层会落到别的页面上
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        val gate = "if (latestPage?.pageToken != page.pageToken) return@launch"
        assertTrue(
            "拉取收尾先比对页面身份（连那一页的回调也不再调）",
            memberBody(hostFile, "internal fun pull(").contains(gate),
        )
        val write = memberBody(hostFile, "internal fun requireWrite(")
        assertTrue(
            "写门收尾先比对页面身份（弹层一处、提示条一处）",
            write.split(gate).size - 1 >= 2,
        )
    }

    @Test
    fun `拉取有在途保护`() {
        // 579：连点两下「拉取」会起两趟 fetch（互相踩），第二趟还会把第一趟的提示条清掉
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        assertTrue("记着在途的那一趟", hostFile.contains("private var pullJob: Job? = null"))
        val pull = memberBody(hostFile, "internal fun pull(")
        assertTrue(
            "在途时再点直接返回",
            pull.contains("if (pullJob?.isActive == true) return") && pull.contains("pullJob = scope.launch {"),
        )
    }

    @Test
    fun `复刻已建但已取消时如实提示_且离开页面不清`() {
        // 586：建复刻是网络调用、停不下来；协程一取消，createFork 返回后那句 if (cancelled) 根本跑不到
        // （挂起点直接抛 CancellationException）—— 复刻已经建出来了却没人告诉用户
        val flow = source(pushFlowSource)
        val body = memberBody(flow, "private suspend fun createFork(")
        assertTrue("建复刻整段走 NonCancellable", body.contains("withContext(NonCancellable)"))
        assertTrue("返回后再判 cancelled", body.contains("if (cancelled) {"))
        assertTrue(
            "提示走 showOrphanHint（只写提示、不碰 pushFlow）",
            body.contains("host.showOrphanHint(") && body.contains("R.string.state_fork_created_not_pushed"),
        )
        val hostFile = source("src/main/java/com/branchbase/ui/repository/GitRailHost.kt")
        assertTrue("提示有 orphan 标记", hostFile.contains("val orphan: Boolean = false"))
        assertTrue("showOrphanHint 只写提示", memberBody(hostFile, "internal fun showOrphanHint(").let {
            it.contains("hint = GitRailHint(text, orphan = true)") && !it.contains("pushFlow = null")
        })
        for (fn in listOf("internal fun clear(", "internal fun absent(")) {
            assertTrue(
                "$fn 不清 orphan 提示",
                memberBody(hostFile, fn).contains("if (hint?.orphan != true) hint = null"),
            )
        }
    }
}
