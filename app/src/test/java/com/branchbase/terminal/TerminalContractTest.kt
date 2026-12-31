package com.branchbase.terminal

import com.branchbase.ui.task.TerminalContract
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳与 `:terminal` 的约定逐字对齐：终端页类名、Intent 额外键、接线类名。
 *
 * 壳在编译期不依赖 `:terminal`（只有 Beta 类通道带），两边各写一份字面量；这里只读源码文本核对，
 * 与 [PtyNativeSignatureTest] 同款（单测工作目录是 app 模块根）。
 */
class TerminalContractTest {

    private val activitySource = File("../terminal/src/main/java/com/branchbase/terminal/TerminalActivity.kt")
    private val glueSource = File("src/terminal/java/com/branchbase/ui/task/TerminalTaskGlue.kt")
    private val manifest = File("../terminal/src/main/AndroidManifest.xml")

    private fun source(file: File): String {
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun activityExtraKeyMatchesShellConstant() {
        val literal = Regex("""const val EXTRA_SESSION_ID = "([^"]+)"""").find(source(activitySource))?.groupValues?.get(1)
        assertEquals(TerminalContract.EXTRA_SESSION_ID, literal)
    }

    @Test
    fun activityClassNameMatchesShellConstant() {
        assertEquals("com.branchbase.terminal.TerminalActivity", TerminalContract.ACTIVITY_CLASS)
        assertTrue(source(manifest).contains("android:name=\".TerminalActivity\""))
    }

    @Test
    fun glueClassNameMatchesShellConstant() {
        val text = source(glueSource)
        val packageName = Regex("""^package (\S+)$""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)
        val objectName = Regex("""object (\w+)""").find(text)?.groupValues?.get(1)
        assertEquals(TerminalContract.GLUE_CLASS, "$packageName.$objectName")
    }

    @Test
    fun glueIsReflectivelyInstallableAndImplementsBothSides() {
        val text = source(glueSource)
        // 按类名反射调用：必须是静态方法，否则 getMethod("install", Context) 找不到。
        assertTrue("install 前面要有 @JvmStatic", text.contains("@JvmStatic"))
        assertTrue("接线类要实现 :terminal 的 TerminalTaskHooks", text.contains(": TerminalTaskHooks"))
        assertTrue("接线类要实现壳的 TerminalTaskPort", text.contains("TerminalTaskPort"))
    }
}
