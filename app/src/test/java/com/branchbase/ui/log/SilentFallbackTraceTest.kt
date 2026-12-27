package com.branchbase.ui.log

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兜底留痕（versionCode 785）的钉子：结果被忽略的兜底要留痕，这几处补的是日志。
 *
 * 规则正文：`docs/specs/agent-constraints.md` §四。这里钉的是 785 动过的四个文件 ——
 * 启动各步、高亮守望的读写、刷新率监听注册、设备档案三处。
 * 留痕只记异常类型，不记异常消息（可能带路径或令牌）。
 */
class SilentFallbackTraceTest {

    private fun source(rel: String): String {
        val file = File("src/main/java/com/branchbase/$rel")
        assertTrue("源文件不在这里（单测工作目录应为 app 模块根）：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private fun helperBody(text: String, name: String): String {
        val match = Regex("""private inline fun <T> $name\([\s\S]*?\n        \}\n""").find(text)
        assertTrue("找不到 $name 这个留痕包装", match != null)
        return match!!.value
    }

    @Test
    fun `StartupWork 的每一步都经 step 留痕`() {
        val text = source("StartupWork.kt")
        val body = helperBody(text, "step")
        assertTrue("step 要记一条日志", body.contains("Logger.warn(LogCategory.LOCAL_TASK, \"启动\""))
        assertTrue("只记异常类型", body.contains("\$name 失败：\${it.javaClass.simpleName}"))
        assertFalse("不记异常消息", body.contains(".message"))
        // 裸的 runCatching { … } 只剩预热那一处（它按预缓存崩溃记，不是静默兜底）
        assertEquals("新加的启动任务要走 step，不要直接 runCatching", 1, Regex("runCatching \\{").findAll(text).count())
        assertTrue(
            "预热那处要按预缓存崩溃记",
            Regex("""runCatching \{ HighlightCrashWatch\.warm\(app\) \}\s*\.onFailure \{ HighlightCrashWatch\.reportPreCacheCrash""")
                .containsMatchIn(text),
        )
        listOf(
            "会话加载", "旧设置迁移", "任务清理", "高亮开关归并", "高亮闪退归因",
            "本地仓库迁移", "账号检查", "头像预热", "字体预取",
        ).forEach { assertTrue("启动步骤「$it」没有走 step", text.contains("step(\"$it\")")) }
    }

    @Test
    fun `HighlightCrashWatch 的兜底都经 logged 留痕`() {
        val text = source("ui/settings/HighlightCrashWatch.kt")
        val body = helperBody(text, "logged")
        assertTrue("logged 要记一条日志", body.contains("Logger.warn(LogCategory.LOCAL_TASK, \"高亮守望\""))
        assertTrue("只记异常类型", body.contains("\$step 失败：\${it.javaClass.simpleName}"))
        assertFalse("不记异常消息", body.contains(".message"))
        // 裸的 runCatching { … } 只剩预热那处（它按预缓存崩溃记，不是静默兜底）
        assertEquals("兜底一律走 logged，不要直接 runCatching", 1, Regex("runCatching \\{").findAll(text).count())
        assertTrue(
            "预热那处要按预缓存崩溃记",
            Regex("""runCatching \{ warm\(app\) \}\.onFailure \{ reportPreCacheCrash""").containsMatchIn(text),
        )
        listOf("写面包屑", "读面包屑", "读退出记录", "读崩溃栈", "记提示").forEach {
            assertTrue("「$it」没有走 logged", text.contains("logged(\"$it\")"))
        }
        assertEquals("写面包屑两处、记提示两处", 7, Regex("logged\\(\"").findAll(text).count())
    }

    @Test
    fun `FrameWatch 注册刷新率监听失败要留痕`() {
        val text = source("ui/log/FrameWatch.kt")
        assertTrue(
            "注册失败要有 onFailure 日志",
            Regex("""dm\.registerDisplayListener\([\s\S]{0,80}?\}\s*\.onFailure \{[\s\S]{0,260}?Logger\.warn\(""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `DeviceProfile 三处兜底要留痕`() {
        val text = source("ui/log/DeviceProfile.kt")
        listOf(
            "getMemoryInfo(mem)",
            "Settings.Secure.getInt(resolver, \"oplus_customize_screen_refresh_rate\"",
            "Settings.Secure.getInt(context.contentResolver, \"oplus_customize_screen_refresh_rate\"",
        ).forEach { anchor ->
            val at = text.indexOf(anchor)
            assertTrue("找不到 $anchor", at >= 0)
            val after = text.substring(at, minOf(text.length, at + 420))
            assertTrue("$anchor 之后没有 onFailure 日志", after.contains(".onFailure {") && after.contains("Logger.warn("))
        }
    }
}
