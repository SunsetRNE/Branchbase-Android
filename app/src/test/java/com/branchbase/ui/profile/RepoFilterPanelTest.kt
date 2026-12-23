package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「仓库」Tab 语言筛选**浮窗**的钉子（2026-12-24 用户裁决：抽屉改浮窗）。
 *
 * 版式只在真机上看得出，JVM 单测里没有 Compose 运行时，所以形状与接线按源码钉住 ——
 * 浮窗一旦退回贴底抽屉（遮罩 + 半屏面板 + 标题），真机上要等用户点开才看得到，而它是「换个语言」
 * 这一件事，不该再盖住半屏。
 */
class RepoFilterPanelTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val screen = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"

    private fun body(src: String, signature: String): String =
        src.substringAfter(signature).substringBefore("\n}\n")

    @Test
    fun `入口卡自己持有浮窗_贴入口下方右对齐`() {
        val entry = body(source(screen), "private fun RepoFilterEntry(")
        assertTrue("浮窗是 Popup", entry.contains("Popup("))
        assertTrue("右对齐贴入口下方", entry.contains("alignment = Alignment.TopEnd"))
        assertTrue("点外面 / 返回键能收起", entry.contains("PopupProperties(focusable = true)"))
        assertTrue("缩放原点取右上角", entry.contains("bubbleEnter(TransformOrigin(1f, 0f))"))
        assertTrue("收起动画播完才卸载", entry.contains("if (popupState.currentState || popupState.targetState) {"))
        assertTrue("选中即生效并收起", entry.contains("onSelect = { language -> onSelect(language); popupState.targetState = false }"))
        assertTrue("浮窗顶边落在入口下沿", entry.contains("(RepoFilterRowHeight + RepoFilterAnchorGap).roundToPx()"))
    }

    @Test
    fun `面板是浮层卡_不设标题_限高滚动`() {
        val src = source(screen)
        val panel = body(src, "private fun RepoFilterPanel(")
        assertTrue("浮层卡的 Float 阴影", panel.contains("cardShadow(CardShadowLevel.Float, RepoFilterPanelShape)"))
        assertTrue("白底", panel.contains("background(Primer.BackgroundPrimary, RepoFilterPanelShape)"))
        assertTrue("1dp 描边", panel.contains("border(1.dp, Primer.Border, RepoFilterPanelShape)"))
        assertTrue("分段控件", panel.contains("RepoLangSegments("))
        assertTrue("不限语言常驻行", panel.contains("R.string.label_all_languages"))
        assertTrue("限高滚动", panel.contains("verticalScroll(rememberScrollState())"))
        assertFalse("面板不再走抽屉容器", panel.contains("CardDrawer("))
        assertFalse("面板不设标题", src.contains("R.string.title_repo_lang_filter"))
    }

    @Test
    fun `列表不再持有抽屉开关`() {
        val list = body(source(screen), "internal fun ProfileRepositories(")
        assertFalse("语言筛选不再是列表自己挂的抽屉", list.contains("drawerOpen") || list.contains("RepoFilterSheet"))
        assertTrue("入口拿得到语言清单与条数", list.contains("languages = languages,") && list.contains("counts = counts,"))
    }

    @Test
    fun `分段与语言行常驻_不按账号裁剪`() {
        val src = source(screen)
        val panel = body(src, "private fun RepoFilterPanel(")
        assertTrue("分段固定四段（全部 + 三档大类）", src.contains("listOf<RepoLangClass?>(null) + RepoLangClass.entries"))
        assertFalse("不再按账号里有没有该类仓库决定分段", panel.contains("languages.any { it in cls.languages }"))
        assertTrue("各档列该档声明的全部语言", panel.contains("val rows = if (cls == null) languages else cls.languages"))
        assertTrue("账号没有的语言行尾写 0", panel.contains("count = counts[language] ?: 0"))
    }
}
