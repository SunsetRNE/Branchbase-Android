package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面 ↔ README 渲染器的两处新出口（versionCode 608）：
 * 页面可以在持有者的 WebView 上执行脚本（读小标题、量位置），并得知文档就绪。
 */
class ReadmeOutlineBridgeTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `页面可以执行脚本并得知文档就绪`() {
        val text = source("src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt")
        assertTrue(
            "持有者要提供执行脚本的出口",
            text.contains("fun evaluateJavascript(script: String, onResult: (String?) -> Unit)"),
        )
        assertTrue("渲染器要接受文档就绪回调", text.contains("onDocumentReady: () -> Unit = {}"))
        assertTrue(
            "文档就绪回调要在页面装载完成时触发",
            Regex("""onDocumentReady = \{ currentOnDocumentReady\(\) \}""").containsMatchIn(text),
        )
    }
}
