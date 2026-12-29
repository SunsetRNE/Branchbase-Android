package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * IME 全仓收口的钉子（issue #3 P0-3）。
 *
 * ## 为什么是一半真值表、一半源码扫描
 *
 * 键盘遮挡是**布局 + 窗口**的事：JVM 单测里没有 Compose 运行时、没有 IME inset、
 * 也没有真机窗口。能提成纯函数的提出来钉死（`navigationBarVisible` 的四行真值表），
 * 剩下的「接线有没有被拆掉」用源码扫描钉住（与 `GlassBarWiringTest` / `LogAnchorsTest`
 * 同一手法）—— 要挡的是这些静默回退：
 * - 把 `adjustResize` 从 manifest 里删掉（Android 15+ 上键盘会重新变成覆盖窗口）；
 * - 在组合期直接 `WindowInsets.ime.getBottom()`（键盘升降每帧都让整棵树重组）；
 * - 让底栏在键盘上继续显示（挡住输入框与页面底部按钮）；
 * - 新增一个输入页却不表态它由谁负责 IME。
 *
 * ## 输入框文件的三个归属（[@Test] `everyInputFileDeclaresItsImeOwner`）
 *
 * 全仓 24 个含输入框的文件，按「输入框落在哪个窗口」分三类：
 * 1. [HOSTED_PAGES]：Activity 组合树里的页面 → 根宿主 `ImeContentHost` 统一 `imePadding()`；
 * 2. [DIALOG_WINDOW_FILES]：自绘对话框窗口（`CardDrawer` / `ModalBottomSheet`）→ 容器自己补；
 * 3. [SYSTEM_DIALOG_FILES]：Material `AlertDialog` 里的输入（窗口 `decorFitsSystemWindows=true`，
 *    由系统 resize/pan 保证聚焦框可见）—— 不叠加 `imePadding()`，否则与系统位移重复。
 */
class ImeInsetsTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private fun mainSources(): List<Pair<String, String>> =
        File("src/main")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.path.replace('\\', '/') to it.readText() }
            .toList()

    // ── ① 窗口：adjustResize ───────────────────────────────────────────────────

    @Test
    fun `manifest declares adjustResize for MainActivity`() {
        val manifest = source("src/main/AndroidManifest.xml")
        val activity = Regex("""<activity[^>]*android:name="\.MainActivity"[\s\S]*?>""")
            .find(manifest)?.value
        assertTrue("manifest 里找不到 MainActivity", activity != null)
        assertTrue(
            "MainActivity 必须声明 android:windowSoftInputMode=\"adjustResize\"：" +
                "targetSdk 35 在 Android 15+ 强制 edge-to-edge，不声明 adjustResize 时窗口不会为键盘让位，" +
                "而全仓又没有任何页面自己消费 IME insets。",
            activity!!.contains("android:windowSoftInputMode=\"adjustResize\""),
        )
    }

    @Test
    fun `MainActivity 自己消化转屏与系统深浅色`() {
        // 不声明这些 configChanges 时，转屏 / 分屏会重建 Activity：
        // 路由与返回栈、编辑中的输入、各 Tab 的滚动位置全被清掉（表现为「转一下屏回首页」）。
        // 语言（locale|layoutDirection）是应用内语言刻意加的，不能丢。
        val manifest = source("src/main/AndroidManifest.xml")
        val activity = Regex("""<activity[^>]*android:name="\.MainActivity"[\s\S]*?>""")
            .find(manifest)?.value
        assertTrue("manifest 里找不到 MainActivity", activity != null)
        listOf("orientation", "screenSize", "uiMode", "locale", "layoutDirection").forEach { flag ->
            assertTrue(
                "MainActivity 的 configChanges 缺 $flag：转屏 / 分屏 / 系统深色会重建 Activity，" +
                    "路由栈与输入状态会丢（当前：${activity!!.substringAfter("android:configChanges=")}）",
                activity!!.contains(flag),
            )
        }
    }

    // ── ② 底栏可见性：纯函数真值表 ─────────────────────────────────────────────

    @Test
    fun `keyboard hides the navigation bar`() {
        // 调用方要显示 + 键盘弹起 → 收起（底栏与键盘都在底部，叠着就挡住输入框 / 页面按钮）
        assertFalse(navigationBarVisible(barVisible = true, imeVisible = true))
        // 调用方要显示 + 键盘收起 → 正常显示
        assertTrue(navigationBarVisible(barVisible = true, imeVisible = false))
        // 调用方自己不要（进了全屏详情页）→ 与键盘无关，永远不显示
        assertFalse(navigationBarVisible(barVisible = false, imeVisible = true))
        assertFalse(navigationBarVisible(barVisible = false, imeVisible = false))
    }

    // ── ③ 可见性读取：只在翻转时重组 ───────────────────────────────────────────

    @Test
    fun `ime visibility is derived instead of read in composition`() {
        // B4c1 起 rememberImeVisible 搬进 :ui-kit（CardDrawer 在那边）；签名没变，B7c 起包名收敛到
        // `com.branchbase.uikit.navigation`。
        val text = source("../ui-kit/src/main/java/com/branchbase/uikit/navigation/ImeVisibility.kt")
        assertTrue("IME 可见性必须收在 derivedStateOf 里", text.contains("derivedStateOf"))
        assertTrue("只把「底边 > 0」暴露出去", text.contains("ime.getBottom(density) > 0"))
        assertFalse(
            "不要直接读 `WindowInsets.ime.getBottom(...)` 当组合期状态：" +
                "键盘升降动画期间 inset 高度逐帧变化，会让读它的 composable 每帧重组。",
            text.contains("val bottom = ime.getBottom") || text.contains("val imeHeight = ime.getBottom"),
        )
    }

    @Test
    fun `only the ime host touches WindowInsets_ime`() {
        // 全仓只允许「读 ime inset 的那一处」直接碰 WindowInsets.ime；其它文件一律通过
        // rememberImeVisible() / imePadding() 消费 —— 否则「哪里在听键盘」就散成十几处，改一处漏一处。
        // B4c1 起那一处搬进了 :ui-kit（ImeVisibility.kt），:app 侧应当一处都没有。
        val appReaders = mainSources()
            .filter { it.second.contains("WindowInsets.ime") }
            .map { it.first }
            .sorted()
        assertEquals("：app 侧不许再有直接读 ime inset 的文件", emptyList<String>(), appReaders)
        val moduleReaders = File("../ui-kit/src/main")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.readText().contains("WindowInsets.ime") }
            .map { it.path.replace('\\', '/') }
            .sorted()
            .toList()
        assertEquals(
            listOf("../ui-kit/src/main/java/com/branchbase/uikit/navigation/ImeVisibility.kt"),
            moduleReaders,
        )
    }

    // ── ④ 接线：根宿主 / 壳子 / 对话框 ─────────────────────────────────────────

    @Test
    fun `root content is wrapped by the single ime host`() {
        val activity = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue("MainActivity 的根内容必须包在 ImeContentHost 里", activity.contains("ImeContentHost {"))
        val host = source("src/main/java/com/branchbase/ui/navigation/ImeInsets.kt")
        assertTrue("宿主必须对 Activity 窗口做 imePadding()", host.contains("imePadding()"))
        assertTrue(
            "键盘可见时还要收掉 navigationBars：IME 高度已含手势条那块，否则页面再补一次会多一条空白",
            host.contains("consumeWindowInsets(WindowInsets.navigationBars)"),
        )
    }

    @Test
    fun `navigation shell composes bar visibility with ime`() {
        val text = source("src/main/java/com/branchbase/ui/navigation/NavigationShell.kt")
        assertTrue("壳子必须读 IME 可见性", text.contains("rememberImeVisible()"))
        assertTrue(
            "底栏可见性必须走纯函数（真值表在本文件另一条测试里）",
            text.contains("navigationBarVisible(barVisible, imeVisible)"),
        )
        assertTrue(
            "键盘弹起时悬浮栏的让位高度要归零 —— 底部已经是键盘，没有栏需要躲",
            text.contains("LocalFloatingBarReservedHeight provides if (imeVisible) 0.dp else reservedBottom"),
        )
    }

    @Test
    fun `dialog windows pad themselves`() {
        // 对话框是独立窗口，拿不到 Activity 根的 imePadding：容器必须自己补。
        val drawer = source("../ui-kit/src/main/java/com/branchbase/uikit/CardDrawer.kt")
        assertTrue("CardDrawer 的对话框窗口必须自己 imePadding()", drawer.contains("imePadding()"))
        assertTrue(
            "CardDrawer 在键盘可见时要收掉 navigationBars（与根宿主同一条口径）",
            drawer.contains("consumeWindowInsets(WindowInsets.navigationBars)"),
        )
        val fork = source("src/main/java/com/branchbase/ui/repository/RepoRelationSheets.kt")
        assertTrue("复刻名称所在的 ModalBottomSheet 必须自己 imePadding()", fork.contains("imePadding()"))
        val rename = source("src/main/java/com/branchbase/ui/repository/GitRailPushFlow.kt")
        val renameAt = rename.indexOf("private fun BoxScope.GitRailRenameCard(")
        assertTrue("找不到改名弹窗", renameAt >= 0)
        val renameBody = rename.substring(renameAt)
        assertTrue(
            "改名弹窗是根层自绘的贴轨弹窗卡（561）：留在 ImeContentHost 的组合树里，键盘让位由根宿主统一做，这里不叠 imePadding",
            renameBody.contains("RailOverlayCard(") && !renameBody.contains("imePadding("),
        )
    }

    // ── ⑤ 覆盖：每个输入框文件都要有归属 ───────────────────────────────────────

    @Test
    fun `everyInputFileDeclaresItsImeOwner`() {
        val fieldFiles = mainSources()
            .filter { TEXT_FIELD.containsMatchIn(it.second) }
            .map { it.first }
            .sorted()

        assertEquals(
            "含输入框的源文件集合变了：新增/删除了输入页，请在这里重新表态它的 IME 归属",
            EXPECTED_INPUT_FILES.sorted(),
            fieldFiles,
        )

        val byHost = fieldFiles.filter { it in HOSTED_PAGES }
        val byDialog = fieldFiles.filter { it in DIALOG_WINDOW_FILES }
        val bySystemDialog = fieldFiles.filter { it in SYSTEM_DIALOG_FILES }
        val unaccounted = fieldFiles - byHost.toSet() - byDialog.toSet() - bySystemDialog.toSet()
        assertTrue(
            "这些文件含输入框却没有声明 IME 归属（宿主页面 / 自绘对话框 / 系统 AlertDialog）：$unaccounted",
            unaccounted.isEmpty(),
        )

        // 自绘对话框窗口必须真的补了 padding —— 它们不在 Activity 组合树的根 padding 之内。
        for (path in byDialog) {
            assertTrue(
                "$path 的输入在独立对话框窗口里，必须自己写 imePadding()",
                source(path).contains("imePadding("),
            )
        }
    }

    private companion object {
        /** 输入框调用：排除 `innerTextField(`（那是 BasicTextField 的 decorationBox 回调，不是输入框）。 */
        val TEXT_FIELD = Regex("""(?<!inner)(?:OutlinedTextField|BasicTextField|TextField)\(""")

        /**
         * 25 个含输入框的源文件（相对 `src/main` 的路径）。
         *
         * M6（versionCode 513）起消息页的 `NotificationPanel.kt` / `NotificationScreen.kt` 搬进了 `:messages`
         * （`../messages/src/main/java/com/branchbase/messages/ui/`）—— 本清单只扫 `:app` 的 `src/main`，
         * 所以两个文件从这里删掉；模块那两个文件仍走同一套归属（搜索卡 / 任务命名行归根宿主、
         * 任务改名弹窗归 `AlertDialog`），与 B6c 搬搜索页时同一处理。
         *
         * 716 起多一个 `IssueFilterPanel.kt`：issue 筛选浮窗里的检索框（归属见 [DIALOG_WINDOW_FILES]）。
         */
        val EXPECTED_INPUT_FILES = listOf(
            "src/main/java/com/branchbase/ui/auth/LoginScreens.kt",
            "src/main/java/com/branchbase/ui/decision/CollabScreens.kt",
            "src/main/java/com/branchbase/ui/decision/CommitPrepScreens.kt",
            "src/main/java/com/branchbase/ui/decision/PrFlowPages.kt",
            "src/main/java/com/branchbase/ui/decision/SyncDecisionScreens.kt",
            "src/main/java/com/branchbase/ui/log/LogScreen.kt",
            "src/main/java/com/branchbase/ui/profile/LocalRepoUi.kt",
            "src/main/java/com/branchbase/ui/profile/ProfileEditScreen.kt",
            "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt",
            "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt",
            "src/main/java/com/branchbase/ui/profile/TranslateModelDialogs.kt",
            "src/main/java/com/branchbase/ui/repository/BranchManageScreen.kt",
            "src/main/java/com/branchbase/ui/repository/EditorSymbolBarScreen.kt",
            "src/main/java/com/branchbase/ui/repository/IssueDetailScreen.kt",
            "src/main/java/com/branchbase/ui/repository/IssueFilterPanel.kt",
            "src/main/java/com/branchbase/ui/repository/JobLogScreen.kt",
            "src/main/java/com/branchbase/ui/repository/LocalEntryCreate.kt",
            "src/main/java/com/branchbase/ui/repository/MergeConflictScreen.kt",
            "src/main/java/com/branchbase/ui/repository/ReleaseEditParts.kt",
            "src/main/java/com/branchbase/ui/repository/ReleaseNotesEditor.kt",
            "src/main/java/com/branchbase/ui/repository/RepoRelationSheets.kt",
            "src/main/java/com/branchbase/ui/repository/GitRailPushFlow.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
            "src/main/java/com/branchbase/ui/repository/WorkflowDispatchScreen.kt",
            "src/main/java/com/branchbase/ui/settings/SettingsRow.kt",
        )

        /**
         * 由根宿主 [ImeContentHost] 托管的页面。这些文件里的输入框都在 Activity 组合树里，
         * 根部的 `imePadding()` 会把整页抬到键盘上沿 —— 页面不需要（也不该）再补一次。
         *
         * B6c（versionCode 459）起搜索页的两个输入框（搜索卡与高级筛选行）搬进了 `:feature-browse`
         * 的 `SearchRows.kt` / `SearchOptionsContent.kt` —— 本清单只扫 `:app` 的 `src/main`，
         * 所以 `SearchScreen.kt` 从这里删掉；模块那两个文件仍走同一套归属（搜索卡归根宿主、
         * 抽屉里的输入框归 `CardDrawer`）。
         */
        val HOSTED_PAGES = setOf(
            "src/main/java/com/branchbase/ui/auth/LoginScreens.kt",
            "src/main/java/com/branchbase/ui/decision/CollabScreens.kt",
            "src/main/java/com/branchbase/ui/decision/CommitPrepScreens.kt",
            "src/main/java/com/branchbase/ui/decision/PrFlowPages.kt",
            "src/main/java/com/branchbase/ui/decision/SyncDecisionScreens.kt",
            "src/main/java/com/branchbase/ui/log/LogScreen.kt",
            "src/main/java/com/branchbase/ui/profile/LocalRepoUi.kt",
            "src/main/java/com/branchbase/ui/profile/ProfileEditScreen.kt",
            "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt",
            "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt",
            "src/main/java/com/branchbase/ui/profile/TranslateModelDialogs.kt",
            "src/main/java/com/branchbase/ui/repository/IssueDetailScreen.kt",
            "src/main/java/com/branchbase/ui/repository/JobLogScreen.kt",
            // 561：推送链路的改名弹窗从系统 AlertDialog 改成根层自绘的贴轨弹窗卡，归属跟着变。
            "src/main/java/com/branchbase/ui/repository/GitRailPushFlow.kt",
            "src/main/java/com/branchbase/ui/repository/MergeConflictScreen.kt",
            "src/main/java/com/branchbase/ui/repository/ReleaseEditParts.kt",
            "src/main/java/com/branchbase/ui/repository/ReleaseNotesEditor.kt",
            // 754：文件页搜索条的检索框（同一文件里的行号输入框在系统 AlertDialog 里，见 SYSTEM_DIALOG_FILES）
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
            "src/main/java/com/branchbase/ui/repository/WorkflowDispatchScreen.kt",
            "src/main/java/com/branchbase/ui/settings/SettingsRow.kt",
        )

        /**
         * 输入框在**自绘对话框窗口**里（`CardDrawer` 的 `Dialog(decorFitsSystemWindows = false)`
         * 与 M3 `ModalBottomSheet`）：窗口拿不到 Activity 根的 padding。
         *
         * `IssueFilterPanel.kt`（716）是同一类：`Popup` 也是独立窗口，浮窗自己 `imePadding()`。
         */
        val DIALOG_WINDOW_FILES = setOf(
            "src/main/java/com/branchbase/ui/repository/IssueFilterPanel.kt",
            "src/main/java/com/branchbase/ui/repository/RepoRelationSheets.kt",
        )

        /**
         * 输入框在 Material `AlertDialog` 里。这类窗口 `decorFitsSystemWindows = true`，
         * Compose 不强制 adjustResize，交给系统 resize/pan 保证聚焦框可见；
         * 再叠加 `imePadding()` 会和系统的位移重复。
         */
        val SYSTEM_DIALOG_FILES = setOf(
            "src/main/java/com/branchbase/ui/repository/BranchManageScreen.kt",
            // 837：「编辑快捷功能栏」页的键位弹窗与改名弹窗（都在系统 AlertDialog 里）
            "src/main/java/com/branchbase/ui/repository/EditorSymbolBarScreen.kt",
            "src/main/java/com/branchbase/ui/repository/LocalEntryCreate.kt",
            // 752：文件页「转到指定行」弹窗里的行号输入框（正文编辑器是 EditText，不在这条扫描里）
            "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt",
            "src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt",
        )
    }
}
