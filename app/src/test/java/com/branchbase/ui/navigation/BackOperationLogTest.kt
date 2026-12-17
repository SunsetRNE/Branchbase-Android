package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 670 的钉子：返回操作自己留痕。
 *
 * 慢帧的注脚只说「进了哪一页」，不说「怎么退回来的」；用户没时间逐条标注手势，所以让操作自己打点：
 * 侧滑（开始 / 提交 / 取消）与无手势返回在 [PredictiveBack.kt]，子页退栈在个人页，关闭个人页在主界面。
 * 这三条是「一条条解释」的依据 —— 少一条，下一轮基线又要靠人回忆。
 */
class BackOperationLogTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `个人页的子页退栈留痕`() {
        val text = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        val body = text.substringAfter("fun backSubPage() {").substringBefore("\n    }")
        assertTrue(
            "backSubPage() 必须记一条（返回卡点按与系统返回都走它）",
            body.contains("Logger.ui(\"返回 · 子页退栈\", BACK_LOG_TAG)"),
        )
    }

    @Test
    fun `关闭个人页留痕`() {
        val text = source("src/main/java/com/branchbase/ui/main/MainScreen.kt")
        assertTrue(
            "个人主页的返回卡走宿主的 onBack，必须记一条",
            text.contains("Logger.ui(\"返回 · 关闭个人页\", BACK_LOG_TAG)"),
        )
    }

    @Test
    fun `帧基线脚本认得这些操作行`() {
        val text = source("../tools/perf/frame-baseline.py")
        assertTrue(text.contains("(\"侧滑返回\", re.compile(r\"^侧滑返回\"))"))
        assertTrue(text.contains("(\"点按 / 返回键返回\", re.compile(r\"^返回 ·\"))"))
    }
}
