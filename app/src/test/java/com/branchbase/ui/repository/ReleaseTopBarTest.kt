package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发布页顶栏右端**数量卡**（= 筛选入口）的钉子（2026-12-23 用户裁决）。
 *
 * 两条裁决叠在这一枚卡上：「发布数量」挪到右上角做成方块卡；点它弹出单列浮窗（全部 / 发行版 / 预发行版 / 标签）。
 * 版式只在真机上看得出，JVM 单测里没有 Compose 运行时，所以形状与接线按源码钉住；数字的压缩是纯函数，直接断言。
 */
class ReleaseTopBarTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val topBar = "src/main/java/com/branchbase/ui/repository/ReleaseTopBar.kt"
    private val list = "src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt"

    private fun body(src: String, signature: String): String =
        src.substringAfter(signature).substringBefore("\n}\n")

    @Test
    fun `数字压成三位以内`() {
        assertEquals("0", compactReleaseCount(0))
        assertEquals("30", compactReleaseCount(30))
        assertEquals("999", compactReleaseCount(999))
        assertEquals("1.0k", compactReleaseCount(1_000))
        assertEquals("1.2k", compactReleaseCount(1_234))
        assertEquals("12k", compactReleaseCount(12_345))
        assertEquals("123k", compactReleaseCount(123_456))
    }

    @Test
    fun `数量卡是方块卡`() {
        val src = source(topBar)
        val entry = body(src, "fun ReleaseFilterButton(")
        assertTrue(
            "32dp 见方（与返回小卡、「新建发布」入口同一行高）",
            entry.contains("defaultMinSize(minWidth = FloatCardRowHeight, minHeight = FloatCardRowHeight)"),
        )
        assertTrue("方块卡的 9dp 圆角", entry.contains("shape = FloatCardShape"))
        assertTrue("小卡的 Subtle 阴影档", entry.contains("level = CardShadowLevel.Subtle"))
        assertTrue("卡上只写数字", entry.contains("compactReleaseCount(count)"))
        assertFalse("卡上不写「发布」二字（32dp 里放不下）", src.contains("R.string.nav_releases"))
        assertTrue("有筛选生效时数字走主色", entry.contains("if (open || !view.isDefault) Primer.Blue500"))
        assertTrue("有筛选生效时右上角压一枚不写数字的圆点", entry.contains("if (!open && !view.isDefault) {"))
    }

    @Test
    fun `浮窗贴在入口下方_单列四项`() {
        val src = source(topBar)
        val entry = body(src, "fun ReleaseFilterButton(")
        assertTrue("浮窗是 Popup", entry.contains("Popup("))
        assertTrue("右对齐贴入口下方", entry.contains("alignment = Alignment.TopEnd"))
        assertTrue("点外面 / 返回键能收起", entry.contains("PopupProperties(focusable = true)"))
        assertTrue("缩放原点取右上角", entry.contains("bubbleEnter(TransformOrigin(1f, 0f))"))
        assertTrue("选中即生效并收起", entry.contains("onSelect = { onViewChange(it); open = false; popupState.targetState = false }"))

        val panel = body(src, "fun ReleaseFilterPanel(")
        assertTrue("四项各占一行", panel.contains("ReleaseView.entries.forEach { option ->"))
        assertTrue("行卡与 issue 筛选浮窗同一套", panel.contains("DrawerOptionRow("))
        assertFalse("单选清单不设「清除筛选」行（「全部」就是清除）", panel.contains("action_clear_filters"))

        val labels = body(src, "fun releaseViewLabelRes(")
        listOf("R.string.filter_all", "R.string.release_filter_releases", "R.string.release_filter_prereleases", "R.string.label_tag")
            .forEach { assertTrue("浮窗缺这一项：$it", labels.contains(it)) }
    }

    @Test
    fun `列表页不再画标题行`() {
        val src = source(list)
        assertFalse("「发布 · N」那一行已撤掉", src.contains("label_releases_count"))
        assertFalse("标题行组件不再出现在发布列表里", src.contains("DetailSectionTitle("))
    }

    @Test
    fun `前三档在已加载的发布里筛_标签走另一份数据`() {
        val src = source(list)
        assertTrue("纯客户端筛选，不重新取数", src.contains("items.filter { it.matches(view) }"))
        assertTrue("数量卡显示当前视图的条数", src.contains("LaunchedEffect(view, shown.size) { if (view != ReleaseView.TAGS) onCount(shown.size) }"))
        assertTrue("筛空了要说清是「筛选下没有」", src.contains("R.string.state_no_releases_in_filter"))
        assertTrue("标签视图走标签列表", src.contains("view == ReleaseView.TAGS -> TagListContent("))
        assertTrue("标签取自 /repos/{o}/{r}/tags", src.contains("\"/repos/\$owner/\$repo/tags\""))
        assertTrue("标签空态", src.contains("R.string.state_no_tags"))
        assertTrue(
            "没有对应发布的标签现取提交的时间",
            src.contains("\"/repos/\$owner/\$repo/commits/\$sha\""),
        )
    }
}
