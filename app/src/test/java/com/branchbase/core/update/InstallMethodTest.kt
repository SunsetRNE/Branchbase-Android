package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「安装方式」卡片槽的通道顺序（纯函数）：root > adb > 系统安装器。 */
class InstallMethodTest {

    private val root = InstallMethod.ROOT
    private val adb = InstallMethod.ADB
    private val installer = InstallMethod.INSTALLER

    @Test
    fun `自动档取当前可用的最高一档`() {
        assertEquals(listOf(root, adb, installer), installOrder(InstallMethod.AUTO, rootUsable = true, adbReady = true))
        assertEquals(listOf(root, installer), installOrder(InstallMethod.AUTO, rootUsable = true, adbReady = false))
        assertEquals(listOf(adb, installer), installOrder(InstallMethod.AUTO, rootUsable = false, adbReady = true))
        assertEquals(listOf(installer), installOrder(InstallMethod.AUTO, rootUsable = false, adbReady = false))
    }

    @Test
    fun `手动档以用户选的为准_不可用时顺延`() {
        // 选了 adb：有 root 也不先走 root
        assertEquals(listOf(adb, installer), installOrder(adb, rootUsable = true, adbReady = true))
        assertEquals(listOf(installer), installOrder(adb, rootUsable = true, adbReady = false))
        // 选了 root：不可用就顺延到 adb
        assertEquals(listOf(root, adb, installer), installOrder(root, rootUsable = true, adbReady = true))
        assertEquals(listOf(adb, installer), installOrder(root, rootUsable = false, adbReady = true))
        assertEquals(listOf(installer), installOrder(root, rootUsable = false, adbReady = false))
    }

    @Test
    fun `选了系统安装器就永远走系统安装器`() {
        assertEquals(listOf(installer), installOrder(installer, rootUsable = true, adbReady = true))
    }

    @Test
    fun `结果永远以系统安装器收尾`() {
        InstallMethod.entries.forEach { preferred ->
            listOf(true, false).forEach { r ->
                listOf(true, false).forEach { a ->
                    val order = installOrder(preferred, rootUsable = r, adbReady = a)
                    assertEquals("$preferred root=$r adb=$a", installer, order.last())
                }
            }
        }
    }
}
