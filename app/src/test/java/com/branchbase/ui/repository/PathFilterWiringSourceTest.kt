package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码页路径条（输入 + 列表匹配）的**接线**钉子。
 *
 * 原 `BreadcrumbWiringSourceTest` 钉的是面包屑那套（拆层 / 整层折行 / 行尾挂 `…`）。路径条改成
 * 可编辑的输入之后那套没有调用方了（纯函数与渲染一并删除），本文件改成钉新的几件事：
 *
 * 1. 模块里的路径条只「画 + 转发」：输入框 + 倒金字塔菜单，文本 / 档位 / 焦点都交给调用方；
 * 2. 匹配与下钻的判定只有模块里的纯函数（`PathMatch.kt`）一个真源，壳不许自己再写一份；
 * 3. 壳把路径条接上，逐级取数与导航仍然只在壳里（模块不碰引擎与缓存）；
 * 4. 「文件即路径」：零命中时的全新路径由纯函数判定，「创建」只是输入框里的一枚转发。
 */
class PathFilterWiringSourceTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val rows = "$moduleDir/ListRows.kt"
    private val match = "$moduleDir/PathMatch.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt"

    @Test
    fun `路径条是输入框加倒金字塔菜单`() {
        val list = source(rows)
        assertTrue("路径条本体在模块里", list.contains("fun PathFilterBar("))
        assertTrue("路径是可编辑的输入框", list.contains("BasicTextField("))
        assertTrue("右端是倒金字塔入口", list.contains("BranchbaseIcons.Filled.FilterList"))
        assertTrue(
            "三档走自绘弹窗（不依赖 M3 默认菜单容器色）",
            list.contains("Popup(") && list.contains("PathMatchMode.entries.forEach"),
        )
        assertTrue("弹窗显隐走气泡动效原语", list.contains("bubbleEnter(") && list.contains("bubbleExit("))
        assertTrue(
            "没有整块白底：每一行是一枚独立小浮层卡，行间留白",
            list.contains("verticalArrangement = Arrangement.spacedBy(MENU_ROW_GAP)") &&
                !list.contains("MENU_PANEL_PADDING"),
        )
        assertTrue(
            "行口径与侧轨「更多」浮层同档：12dp 圆角 + 白底 + 1dp 描边 + Float 档阴影",
            list.contains("cardShadow(CardShadowLevel.Float, MenuRowShape)") &&
                list.contains("background(Primer.BackgroundPrimary, MenuRowShape)") &&
                list.contains("border(1.dp, Primer.Border, MenuRowShape)") &&
                list.contains("RoundedCornerShape(12.dp)"),
        )
        assertTrue("每行带图标牌（28dp / 9dp / 16dp）", list.contains("size = MENU_CHIP_SIZE"))
        assertTrue("当前档位打勾", list.contains("selected = option == mode"))
        assertTrue(
            "图标看不出含义，读屏标签要兜底",
            list.contains("contentDescription = browseText(BrowseOwnedKey.LABEL_PATH_MATCH_MODE)"),
        )
        assertTrue(
            "文本与档位由调用方持有",
            list.contains("text: String,") &&
                list.contains("onTextChange: (String) -> Unit,") &&
                list.contains("onModeChange: (PathMatchMode) -> Unit,"),
        )
        assertTrue(
            "焦点变化要回调（离开输入框时由调用方填回当前路径）",
            list.contains("onFocusChange: (Boolean) -> Unit,") &&
                list.contains("onFocusChanged { onFocusChange(it.isFocused) }"),
        )
        assertTrue("回车收起键盘", list.contains("focusManager.clearFocus()"))
    }

    @Test
    fun `面包屑那套不再有调用方`() {
        val list = source(rows)
        val matchSrc = source(match)
        val shellSrc = source(shell)
        listOf("BreadcrumbBar", "CrumbFlow", "breadcrumbLayers", "wrapCrumbs", "crumbRows").forEach {
            assertFalse("模块的 ListRows.kt 里还留着面包屑：$it", list.contains(it))
            assertFalse("模块的 PathMatch.kt 里还留着面包屑：$it", matchSrc.contains(it))
            assertFalse("壳里还留着面包屑：$it", shellSrc.contains(it))
        }
        assertFalse("面包屑纯函数文件不该还在", File("$moduleDir/BreadcrumbPath.kt").exists())
    }

    @Test
    fun `匹配与下钻的判定只有模块一个真源`() {
        val m = source(match)
        assertTrue(m.contains("enum class PathMatchMode"))
        assertTrue(m.contains("fun pathSegments("))
        assertTrue(m.contains("fun pathDisplay("))
        assertTrue(m.contains("fun matchName("))
        assertTrue(m.contains("fun filterBySegment("))
        assertTrue(m.contains("fun drillStep("))

        val shellSrc = source(shell)
        assertTrue("壳按段的匹配走纯函数", shellSrc.contains("drillStep(entries, rest, mode)"))
        assertTrue("壳的过滤走纯函数", shellSrc.contains("filterBySegment(items, segment.orEmpty(), mode)"))
        assertFalse(
            "壳里不许自己再写一份前缀 / 子串判断",
            shellSrc.contains("startsWith(segment") || shellSrc.contains("contains(segment"),
        )
    }

    @Test
    fun `壳把路径条接上并逐级下钻`() {
        val shellSrc = source(shell)
        assertTrue("调用点", shellSrc.contains("PathFilterBar("))
        assertTrue("未聚焦时显示当前路径", shellSrc.contains("text = if (focused) query else pathDisplay(path)"))
        assertTrue("解析从仓库根逐级取数", shellSrc.contains("val entries = entriesAt(dir) ?: return null"))
        assertTrue("解析出的目录不同就自动导航", shellSrc.contains("if (target != currentPath) onNavigate(target)"))
        assertTrue(
            "第一段在根目录全不命中要标出来（否则壳没法区分该不该导航）",
            shellSrc.contains("nothingMatched = dir.isEmpty(),"),
        )
        assertTrue(
            "什么都没命中时不导航、留在当前目录按这一段过滤",
            shellSrc.contains("val target = if (result.nothingMatched) currentPath else result.dir"),
        )
        assertTrue("空输入不过滤也不回根", shellSrc.contains("if (pathSegments(next).isEmpty()) {"))
        assertTrue("离开输入框回到当前路径", shellSrc.contains("query = pathDisplay(path)"))
        assertTrue("换档位要按新档位重新解析", shellSrc.contains("if (focused) onQueryChange(query)"))
        assertTrue("过滤时不画「上一层」", shellSrc.contains("if (path.isNotBlank() && segment == null)"))
        assertTrue("无匹配有单独的空态", shellSrc.contains("R.string.state_no_path_match"))
    }

    // ── 「文件即路径」：零命中 → 全新路径 → 输入框最右边的「创建」 ──

    @Test
    fun `创建按钮长在输入框里且由调用方决定出不出现`() {
        val list = source(rows)
        assertTrue("路径条只多接一个可空的创建回调", list.contains("onCreate: (() -> Unit)? = null"))
        assertTrue("创建画在输入框自己的最右边（decorationBox），不挤右端的档位牌", list.contains("decorationBox = { inner ->"))
        assertTrue("有回调才画", list.contains("if (onCreate != null) {"))
        assertTrue(
            "图标看不出含义，读屏标签要兜底",
            list.contains("contentDescription = browseText(BrowseOwnedKey.LABEL_CREATE_PATH)"),
        )
        assertTrue("模块不存路径：能不能创建由壳按纯函数判定", !list.contains("newPathOf("))
    }

    @Test
    fun `全新路径的判定只有模块一个真源`() {
        val m = source(match)
        assertTrue(m.contains("fun newPathOf("))
        assertTrue("PathMatch 带着这条全新路径", m.contains("val newPath: String? = null"))
        val shellSrc = source(shell)
        assertTrue(
            "壳只在解析出「一个都没命中」时算全新路径",
            shellSrc.contains("newPath = newPathOf(joinPath(dir, rest.joinToString(\"/\")))"),
        )
        assertTrue("解析结果交给创建按钮", shellSrc.contains("newPath = result.newPath"))
        assertTrue("输入一变就先清空（上一次输入的结论不能挂到下一次）", shellSrc.contains("newPath = null"))
        assertTrue("点创建把路径交给宿主", shellSrc.contains("onCreateFile(target)"))
        assertFalse(
            "壳里不许自己再写一份「末段是不是目录」的判断",
            shellSrc.contains("endsWith(\"/\")"),
        )
    }

    @Test
    fun `检索的树按提交模式选`() {
        val shellSrc = source(shell)
        assertTrue("本地管理读工作树", shellSrc.contains("if (localTree) localEntriesAt(repoDir, dir) else remoteEntriesAt(dir)"))
        assertTrue("列表也跟着换基准", shellSrc.contains("if (localTree) {"))
        assertTrue("本地没有克隆时不放一个必然失败的创建入口", shellSrc.contains("!localMode || cloned == true"))
        assertTrue(
            "被忽略的全新路径不给创建入口（建了也提交不上去）",
            shellSrc.contains("!localTree || !localNewPathIgnored(repoDir, candidate)"),
        )
    }
}
