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
        assertTrue("文件列表页是独立路由", repo.contains("RepoRoute.Code.takeIf { showCodePage }"))
        assertTrue("默认返回：退出文件列表页", repo.contains("RepoRoute.Code -> showCodePage = false"))
        assertTrue(
            "文件列表页排在文件页**下面**（从列表点开文件盖在上面，返回时落回列表的同一目录）",
            repo.indexOf("RepoRoute.Code.takeIf { showCodePage }") > repo.indexOf("filePage?.let { RepoRoute.File(it) }"),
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
    fun `顶栏是空的一块透明留白_内容从它底下穿过`() {
        val page = source("src/main/java/com/branchbase/ui/repository/RepositoryCodePage.kt")
        val list = source("src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt")
        assertTrue("页面给内容一块顶栏高度", page.contains("topBarHeight = CodeTopBarHeight,"))
        assertTrue(
            "顶栏占高 24dp（689：用户按真机截图微调，路径条离状态栏再近一截）",
            page.contains("internal val CodeTopBarHeight = 24.dp"),
        )
        assertFalse(
            "顶栏里不加卡片",
            page.contains("PageHeaderCards(") || page.contains("PageHeaderScaffold("),
        )
        assertTrue(
            "列表的顶部留白 = 顶栏 + 路径条",
            list.contains("contentPadding = PaddingValues(top = topBarHeight + pathBarHeight, bottom = 16.dp),"),
        )
        assertTrue(
            "路径条跟着列表的滚动量走，顶到状态栏下沿就停",
            list.contains("pathBarScrolledPx(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, pathBarHeightPx, topBarPx)"),
        )
    }

    @Test
    fun `检索框是表格的第一行_没有卡面与描边`() {
        // 2026-12-21：用户裁决对齐 GitHub 网页端 —— 检索框一起改成平铺（去掉卡面、描边与阴影），
        // 变成列表上方的一整行。687–689 那套「描边胶囊」就此作废。
        val rows = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ListRows.kt")
        // 只看 PathFilterBar 自己的 modifier 链（到输入框为止）：中间可以有注释
        val bar = rows.substringAfter("fun PathFilterBar(").substringBefore("BasicTextField(")
        assertTrue("它画表格线（顶边 + 左右竖线 + 底分隔线）", bar.contains(".treeRow(topLine = true)"))
        assertTrue("底色与页面同色、不透明", bar.contains(".background(Primer.BackgroundPrimary)"))
        assertTrue(
            "底色必须在表格线之前 —— 写在后面会把竖线整条盖掉、横线盖掉一半（真机上表格没封口）",
            bar.indexOf(".background(Primer.BackgroundPrimary)") < bar.indexOf(".treeRow(topLine = true)"),
        )
        assertFalse("没有卡面", bar.contains(".cardSurface()"))
        assertFalse("没有描边", bar.contains(".border("))
        val filterEntry = rows.substringAfter("BranchbaseIcons.Filled.FilterList,").substringBefore("if (popupState")
        assertTrue("筛选入口是裸图标（没有底牌）", filterEntry.contains("tint = Primer.TreeMuted") && !filterEntry.contains("TintChip("))
    }

    @Test
    fun `列表行是平铺的表格行`() {
        // 同一轮裁决：目录 / 文件 / `..` 行去掉卡面与阴影（行卡片的卡面与阴影一并归到「边缘阴影」去掉），
        // 改成 40dp 行 + 行间横线 + 左右竖线；图标是裸图标；右列从文件大小换成最后一次提交时间。
        val rows = source("../feature-browse/src/main/java/com/branchbase/ui/repository/ListRows.kt")
        for (fn in listOf("fun ParentFolderRow(", "fun FileTreeRow(")) {
            val body = rows.substringAfter(fn).substringBefore("\n}\n")
            assertTrue("$fn 要画表格线", body.contains(".treeRow()"))
            assertTrue("$fn 行高 40dp", body.contains(".height(TreeRowHeight)"))
            assertFalse("$fn 不再有卡面", body.contains(".cardSurface()"))
            assertFalse("$fn 不再有图标牌", body.contains("TintChip("))
        }
        assertTrue("目录 = 蓝色实心文件夹、文件 = 灰色线性文档", rows.contains("tint = if (isDir) Primer.TreeFolder else Primer.TreeMuted"))
        assertTrue(
            "右列是最后一次提交的时间",
            rows.contains("Text(treeAgeText(updatedAtMs), fontSize = 14.sp, color = Primer.TreeMuted, maxLines = 1)"),
        )
        assertFalse("文件大小那一列撤了", rows.contains("formatBytes"))
    }

    @Test
    fun `路径条被顶上去多少`() {
        // 静止：路径条紧跟在顶栏下面
        assertEquals(0, pathBarScrolledPx(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0, pathBarHeightPx = 160))
        // 列表刚滚起来：路径条 1:1 跟着上抬
        assertEquals(40, pathBarScrolledPx(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 40, pathBarHeightPx = 160))
        // 顶到上限就停（上限 = 空顶栏 24dp ≈ 96px）：之后是首行自己在滚，路径条钉在状态栏下沿。
        // 第一版没有上限，路径条会顶进状态栏里 16dp、下面还露 24dp（2026-12-21 用户真机指出）。
        assertEquals(96, pathBarScrolledPx(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 130, pathBarHeightPx = 160, maxTravelPx = 96))
        assertEquals(96, pathBarScrolledPx(firstVisibleItemIndex = 3, firstVisibleItemScrollOffset = 12, pathBarHeightPx = 160, maxTravelPx = 96))
        // 不给上限（默认 = 路径条自己的高度）：整条滚出去
        assertEquals(160, pathBarScrolledPx(firstVisibleItemIndex = 3, firstVisibleItemScrollOffset = 12, pathBarHeightPx = 160))
        // 上限比路径条还大也没有意义：最多抬到自己整个滚出去
        assertEquals(160, pathBarScrolledPx(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 400, pathBarHeightPx = 160, maxTravelPx = 1000))
        // 还没量到路径条的高度：别把它挪走
        assertEquals(0, pathBarScrolledPx(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 50, pathBarHeightPx = 0))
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
        assertTrue("底栏第一格是 Lucide 的房子", repo.contains("RepoPage.Overview to LucideIcons.House,"))
        assertTrue("底栏第五格是「更多」", repo.contains("RepoPage.More to CustomIcons.Parcel,"))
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
