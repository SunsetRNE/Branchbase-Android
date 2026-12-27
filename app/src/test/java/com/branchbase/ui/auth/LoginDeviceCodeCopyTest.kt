package com.branchbase.ui.auth

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设备码「复制失败不许提示已复制」的钉子（versionCode 793）。
 *
 * ## 它守的是哪条结论
 *
 * 787 的静默兜底盘点里这两处（进屏自动复制、点卡片再复制）都是
 * `runCatching { clipboard.setText(…) }` 之后无条件 `copied = true`：
 * 写剪贴板失败（系统拒绝 / 剪贴板服务异常）时界面照样显示「已复制到剪贴板」，
 * 用户去粘贴的是上一个内容。793 起状态按结果给，失败有单独的提示。
 *
 * JVM 上没有剪贴板，钉的是源码形状：两处复制都读结果、失败提示的键必须在。
 */
class LoginDeviceCodeCopyTest {

    private val body: String = run {
        val file = File("src/main/java/com/branchbase/ui/auth/LoginScreens.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        val src = file.readText()
        val at = src.indexOf("fun DeviceAuthorizingScreen(")
        assertTrue("找不到 DeviceAuthorizingScreen", at >= 0)
        src.substring(at).substringBefore("\n/** 换取 token 中")
    }

    @Test
    fun `两处复制都按结果给状态`() {
        val copy = Regex("""val ok = runCatching \{ clipboard\.setText\(AnnotatedString\(userCode\)\) \}\.isSuccess""")
        assertEquals("进屏自动复制与点卡片复制各一处", 2, copy.findAll(body).count())
        assertEquals("两处都要把结果写进 copied", 2, Regex("""copied = ok""").findAll(body).count())
        assertEquals("两处都要把失败写进 copyFailed", 2, Regex("""copyFailed = !ok""").findAll(body).count())
    }

    @Test
    fun `不许回到无条件提示已复制`() {
        // 语句位置的那一行（结果被忽略）不许再出现；`val ok = runCatching { … }.isSuccess` 里也有同一段文本，不算
        val ignored = body.lines().map { it.trim() }.count { it == "runCatching { clipboard.setText(AnnotatedString(userCode)) }" }
        assertEquals("写剪贴板之后不许再出现结果被忽略的 runCatching 语句", 0, ignored)
        assertFalse("不许再出现无条件 copied = true", Regex("""copied = true""").containsMatchIn(body))
    }

    @Test
    fun `失败有单独的提示`() {
        assertTrue("失败提示的键必须在", body.contains("R.string.note_device_code_copy_failed"))
        assertTrue("成功提示的键必须在", body.contains("R.string.note_device_code_copied"))
        assertTrue("默认提示的键必须在", body.contains("R.string.note_device_code_tap_to_copy"))
    }
}
