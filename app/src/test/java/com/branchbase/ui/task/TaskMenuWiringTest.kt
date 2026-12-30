package com.branchbase.ui.task

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 任务页顶栏汉堡入口 + 浮窗的钉子（2026-12-30 用户裁决）。
 *
 * 版式只在真机上看得出，JVM 单测里没有 Compose 运行时，所以形状与接线按源码钉住：
 * 条数与三项清理都在浮窗里、底部操作条不再回来、「清除未完成」只删运行中的记录。
 */
class TaskMenuWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val screen = "src/main/java/com/branchbase/ui/task/TaskScreen.kt"

    private fun body(src: String, signature: String): String =
        src.substringAfter(signature).substringBefore("\n}\n")

    @Test
    fun `入口是汉堡卡_浮窗贴入口下方右对齐`() {
        val src = source(screen)
        val entry = body(src, "private fun TaskMenuEntry(")
        assertTrue("顶栏右侧换成入口卡", src.contains("TaskMenuEntry(total = tasks.size"))
        assertFalse(
            "顶栏不再直接写条数文字",
            src.contains("pluralStringResource(R.plurals.label_record_count, tasks.size, tasks.size)"),
        )
        assertTrue("汉堡图标", entry.contains("BranchbaseIcons.Filled.Menu"))
        assertTrue("浮窗是 Popup", entry.contains("Popup("))
        assertTrue("右对齐贴入口下方", entry.contains("alignment = Alignment.TopEnd"))
        assertTrue("点外面 / 返回键能收起", entry.contains("PopupProperties(focusable = true)"))
        assertTrue("缩放原点取右上角", entry.contains("bubbleEnter(TransformOrigin(1f, 0f))"))
        assertTrue("收起动画播完才卸载", entry.contains("if (popupState.currentState || popupState.targetState) {"))
        assertTrue(
            "选中先落动作再收起",
            entry.contains("onPick = { mode -> onPick(mode); open = false; popupState.targetState = false }"),
        )
    }

    @Test
    fun `浮窗里是条数与三项清理_底部操作条撤掉`() {
        val src = source(screen)
        val panel = body(src, "private fun TaskMenuPanel(")
        assertTrue("条数在浮窗里", panel.contains("pluralStringResource(R.plurals.label_record_count, total, total)"))
        assertTrue(
            "清理已完成",
            panel.contains("R.string.action_clear_completed") && panel.contains("TaskClearMode.FINISHED"),
        )
        assertTrue(
            "清除未完成",
            panel.contains("R.string.action_clear_unfinished") && panel.contains("TaskClearMode.UNFINISHED"),
        )
        assertTrue("全部清除", panel.contains("R.string.action_clear_all)") && panel.contains("TaskClearMode.ALL"))
        // 列表页那一支（从「任务列表」到确认弹窗之前）不再有底部操作条；BottomBtn 本身留着给详情页用
        val list = src.substringAfter("// ── 任务列表 ──").substringBefore("clearMode?.let { mode ->")
        assertFalse("列表页的底部操作条不再回来", list.contains("BottomBtn"))
    }

    @Test
    fun `三项都过二次确认_清除未完成只删运行中`() {
        val src = source(screen)
        val store = source("src/main/java/com/branchbase/ui/task/TaskStore.kt")
        val db = source("src/main/java/com/branchbase/ui/task/TaskDatabase.kt")
        assertTrue("确认弹窗由清理方式驱动", src.contains("clearMode?.let { mode ->"))
        assertTrue("勾选确认才可点清理", src.contains("enabled = confirmed"))
        assertTrue(
            "三种方式各走各的清理",
            src.contains("TaskClearMode.UNFINISHED -> TaskStore.clearUnfinished(context)"),
        )
        assertTrue("门面有清除未完成", store.contains("suspend fun clearUnfinished(context: Context): Int"))
        assertTrue(
            "只删运行中的记录",
            db.contains("DELETE FROM tasks WHERE account = :account AND status = 'RUNNING'"),
        )
    }
}
