package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件列表页「目录层级与返回」的钉子（纯函数 + 源码级接线，与 `ProfileBackTargetTest` 同一套路）。
 *
 * 旧缺陷（用户报的，2026-09-26 真机复现）：代码页点进任意文件夹（如 `core/src`）后，
 * **系统返回键与左上角返回箭头都直接跳出整个仓库页** —— 只有面包屑上那截 24dp 宽的蓝字能回上一层。
 * 679 起文件列表拆成独立页面、没有返回 UI：回上一层靠列表首行的 `..` 与侧滑返回的「近」档，
 * 退出整页靠「远」档（见 `PredictiveBackTierTest`）。
 *
 * 这里钉三件事，全是「只在真机上连按才看得出来」的：
 * 1. [parentPath] 的边界（根目录 / 多级 / 多余斜杠）—— 退目录退回 `/` 或空段是线上才炸的；
 * 2. 文件列表是一条独立路由：目录状态住页面级，文件页盖在它上面、返回时落回同一目录；
 * 3. 子目录里才注册分档返回，近处松手回上一层、远处松手退出本页；
 * 4. 入口在概览页（星标 / 复刻 / 关注下面那一整行），底栏不再有代码格（680）。
 */

class CodeFolderBackTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ── 1. 纯函数：上一层目录 ──

    @Test
    fun `上一层目录逐级退`() {
        assertEquals("core", parentPath("core/src"))
        assertEquals("core/src", parentPath("core/src/git"))
        assertEquals("", parentPath("core"))
    }

    @Test
    fun `根目录与空串退不出东西`() {
        assertEquals("", parentPath(""))
        assertEquals("", parentPath("/"))
        // 多余斜杠不该退出一段空目录（API 里空段就是根，退回 "" 才是对的）
        assertEquals("", parentPath("core/"))
        assertEquals("core", parentPath("core//src"))
        assertEquals("", parentPath("//"))
    }

    @Test
    fun `进目录与退目录是一对`() {
        listOf("", "core", "core/src/git").forEach { start ->
            listOf("src", "a b", "中文目录").forEach { name ->
                assertEquals("进 $name 再退必须回到 $start", start, parentPath(joinPath(start, name)))
            }
        }
    }

    // ── 2. 接线：独立路由、目录状态、分档返回 ──

    @Test
    fun `目录状态住在页面级且列表页是一条独立路由`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        assertTrue(
            "目录状态必须住页面级且可恢复（打开文件会切到文件页，返回 / 重建时不能丢）",
            repo.contains("var codePath by rememberSaveable(repo) { mutableStateOf(\"\") }"),
        )
        assertTrue("文件列表页是独立路由", repo.contains("showCodePage -> RepoRoute.Code"))
        assertTrue("默认返回：退出文件列表页", repo.contains("RepoRoute.Code -> showCodePage = false"))
        assertTrue(
            "文件列表页排在文件页**下面**（从列表点开文件盖在上面，返回时落回列表的同一目录）",
            repo.indexOf("showCodePage -> RepoRoute.Code") > repo.indexOf("filePage != null -> RepoRoute.File(filePage!!)"),
        )
        assertTrue(
            "列表页拿的是宿主那份目录，且进退目录都回调宿主",
            repo.contains("path = codePath,") && repo.contains("onNavigate = { codePath = it },"),
        )
    }

    @Test
    fun `侧滑返回按拖动距离分档`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val page = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        assertTrue("子目录里注册分档返回", page.contains("TieredPredictiveBackHandler("))
        assertTrue(
            "只在子目录里注册（根目录放手给切换器的默认返回，直接退出页面）",
            page.contains("enabled = path.isNotBlank(),"),
        )
        assertTrue("近处松手回上一层", repo.contains("onUp = { codePath = parentPath(codePath) },"))
        assertTrue("远处松手退出本页", repo.contains("onExit = { showCodePage = false },"))
        assertFalse("不再有「返回键先退目录」那套", repo.contains("codeFolderBackTarget"))
    }

    @Test
    fun `列表页没有返回 UI_新建是悬浮球`() {
        val page = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        assertTrue("先找到文件列表页", page.contains("fun RepositoryCodePage("))
        assertFalse(
            "页面不带返回 UI：没有顶栏",
            page.contains("RepoScaffold(") || page.contains("PageHeaderScaffold("),
        )
        assertTrue("「新建」是页面自己的悬浮球", page.contains("CodeCreateFab("))
        assertTrue(
            "状态栏与手势条自己让开（这一页没有底部导航栏）",
            page.contains("statusBarsPadding()") && page.contains("navigationBarsPadding()"),
        )
    }

    @Test
    fun `顶栏就是路径检索框_钉在顶部_列表从它底下穿过`() {
        val page = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        val list = source("src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt")
        val rows = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ListRows.kt")
        assertFalse("空顶栏那套占高不再有了", page.contains("CodeTopBarHeight") || list.contains("topBarHeight"))
        assertFalse(
            "顶栏里不加标题卡 / 返回卡",
            page.contains("PageHeaderCards(") || page.contains("PageHeaderScaffold(") || page.contains("RepoScaffold("),
        )
        assertTrue("列表的顶部留白 = 路径条的实测高度", list.contains("contentPadding = PaddingValues(top = pathBarHeight, bottom = 16.dp),"))
        assertTrue(
            "路径条钉在顶部（不跟着列表滚）",
            list.contains("modifier = Modifier\n                .zIndex(1f)\n                .onGloballyPositioned { pathBarHeightPx = it.size.height },"),
        )
        assertFalse("不再有「跟着列表滚」那套", list.contains("pathBarScrolledPx"))
        assertTrue("胶囊形（与下面 12dp 圆角的行不同形）", rows.contains(".cardSurface(shape = CircleShape, level = CardShadowLevel.Subtle)"))
        assertTrue("48dp 高", rows.contains("private val PathBarHeight = 48.dp"))
        assertTrue("放大镜", rows.contains("BranchbaseIcons.Filled.Search,"))
        assertTrue("路径用等宽字", rows.contains("fontFamily = FontFamily.Monospace"))
        assertTrue("底带与页面同色", rows.contains(".background(Primer.BackgroundPrimary)"))
        assertTrue(
            "底带往下投一层封顶的阴影（686）",
            rows.contains(".cardShadow(CardShadowLevel.Float, BandShadowShape, clip = false)"),
        )
        assertTrue(
            "阴影画在底带底色之前：上半截被不透明的底带盖住，只露出往下的那一截",
            rows.indexOf(".cardShadow(CardShadowLevel.Float, BandShadowShape") < rows.indexOf(".background(Primer.BackgroundPrimary)"),
        )
    }

    @Test
    fun `入口在概览页_底栏不再有代码格`() {
        val repo = source("src/main/java/com/branchbase/ui/repository/RepositoryScreen.kt")
        val overview = source("../feature-browse/src/main/java/com/branchbase/ui/repository/OverviewContent.kt")
        assertTrue("概览页接上入口", repo.contains("onOpenFiles = { showCodePage = true },"))
        assertTrue(
            "入口行夹在动作区与「自述文件」标题之间",
            overview.indexOf("item { FilesEntryRow(onClick = onOpenFiles) }") in
                overview.indexOf("item {\n                    ActionRow(")..overview.indexOf("item { SectionHeader("),
        )
        assertFalse("底栏不再有代码格", repo.contains("RepoPage.Code to BranchbaseIcons.Filled.Code"))
        assertTrue("底栏只剩四项", repo.contains("RepoPage.Releases to BranchbaseIcons.Filled.Sell,"))
    }

    @Test
    fun `列表首行有整行可点的上一层`() {
        // B6b（versionCode 458）起「上一层」那一行搬进 :feature-browse 的 ListRows.kt：
        // 壳里只剩「列表首行放它」这一句，行本身的渲染口径改读模块。
        val list = source("src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt")
        val rows = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ListRows.kt")
        assertFalse(
            "目录状态不该再留在列表里（页面级才是真源）",
            list.contains("var path by remember { mutableStateOf(\"\") }"),
        )
        assertTrue("子目录里要有「上一层」首行", list.contains("item(key = PARENT_ROW_KEY) { ParentFolderRow { go(parentPath(path)) } }"))
        assertTrue("「上一层」行要整行可点", rows.contains("fun ParentFolderRow(onClick: () -> Unit)"))
        // 渲染口径：文件管理器那套「文件夹 + `..`」（2026-09-26 用户拍板，替换掉原先的上箭头 + 「上一层」文案）
        assertTrue("上一层用 `..` 当名字（文件管理器的老约定）", rows.contains("private const val PARENT_ENTRY_NAME = \"..\""))
        assertTrue("上一层长得像目录项：与目录行同一个文件夹图标", rows.contains("BranchbaseIcons.Filled.Folder,") && rows.contains("PARENT_ENTRY_NAME,"))
        assertFalse("不该再有只在这里出现的上箭头", rows.contains("KeyboardArrowUp"))
        assertTrue(
            "看名字看不出「上一层」的含义，a11y 标签必须兜底",
            rows.contains("contentDescription = browseText(BrowseOwnedKey.NAV_UP_ONE_LEVEL),"),
        )
    }

    @Test
    fun `分档标签条不再把英文档名挤成窄列`() {
        val panel = source("src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt")
        val start = panel.indexOf("private fun GitPanelTabs(")
        assertTrue("找不到 GitPanelTabs", start >= 0)
        // 取到这个函数自己的结尾（顶层 `}` 收尾），别把文件下面别的函数扫进来
        val body = panel.substring(start).substringBefore("\n}\n")
        assertTrue(
            "标签条要用 FlowRow：Row 在英文四档下会把 File history 词内折成三行（268dp 面板装不下 273dp）",
            body.contains("FlowRow("),
        )
        assertFalse(
            "旧的 Row 版容器会把最后一档挤成窄列",
            body.contains(
                // 前缀 `\n    ` 是为了不误伤 `FlowRow(`（`FlowRow(` 里也含子串 `Row(`）
                "\n    Row(\n" +
                    "        Modifier.fillMaxWidth(),\n" +
                    "        horizontalArrangement = Arrangement.spacedBy(4.dp),",
            ),
        )
    }
}
