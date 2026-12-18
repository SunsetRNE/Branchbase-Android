package com.branchbase.core.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * root 命令的拼法与扫描输出解析（纯函数）。
 *
 * 这几条直接决定「删什么」：解析放宽一点，就可能删掉 `/data/local/tmp` 之外的东西。
 */
class RootCommandsTest {

    @Test
    fun `shellQuote 用单引号包住_里面的单引号按 sh 的写法拆开`() {
        assertEquals("'/data/local/tmp/a b.apk'", shellQuote("/data/local/tmp/a b.apk"))
        assertEquals("'it'\\''s'", shellQuote("it's"))
        assertEquals("''", shellQuote(""))
    }

    @Test
    fun `扫描命令只碰顶层_普通文件_超过七天没改过`() {
        val command = tmpScanCommand()
        assertTrue(command.startsWith("find /data/local/tmp "))
        assertTrue("不递归进子目录", command.contains("-maxdepth 1"))
        assertTrue("只要普通文件（符号链接不算）", command.contains("-type f"))
        assertTrue("只要超过 7 天没改过的", command.contains("-mtime +7"))
    }

    @Test
    fun `解析扫描输出_路径可以含空格_对不上的行丢掉`() {
        val output = buildString {
            appendLine("907025 1786421955.0 /data/local/tmp/NOTICE.xml.gz")
            appendLine("12 1786421955 /data/local/tmp/my file (1).apk")
            appendLine("")
            appendLine("find: /data/local/tmp/x: Permission denied")
            appendLine("5 1786421955 /data/local/tmp/other")
            appendLine("7 1786421955 /etc/passwd")
        }
        val junk = parseTmpScan(output)
        // 三条合法记录；空行、`find:` 的报错行、目录之外的那条都丢掉
        assertEquals(3, junk.size)
        assertEquals(TmpJunk("/data/local/tmp/NOTICE.xml.gz", 907025L, 1786421955L), junk[0])
        assertEquals(TmpJunk("/data/local/tmp/my file (1).apk", 12L, 1786421955L), junk[1])
        assertEquals(TmpJunk("/data/local/tmp/other", 5L, 1786421955L), junk[2])
    }

    @Test
    fun `解析扫描输出_没有可删的就给空表`() {
        assertTrue(parseTmpScan("").isEmpty())
        assertTrue(parseTmpScan("\n\n").isEmpty())
    }

    @Test
    fun `删除命令只删列出来的路径_逐个引号包住`() {
        val command = tmpDeleteCommand(listOf("/data/local/tmp/a.apk", "/data/local/tmp/it's.log"))
        assertEquals("rm -f -- '/data/local/tmp/a.apk' '/data/local/tmp/it'\\''s.log'", command)
        assertFalse("不重新 find（用户确认的是看到的那一批）", command.contains("find"))
    }

    @Test
    fun `root 安装固定装到 0 号用户`() {
        assertEquals(
            "pm install -r --user 0 -S 907025 < '/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/a.apk'",
            rootInstallCommand("/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/a.apk", 907025L),
        )
    }

    @Test
    fun `root 安装走流式_路径只出现在重定向里_带单引号也包住`() {
        val command = rootInstallCommand("/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/it's a.apk", 12L)
        assertEquals("pm install -r --user 0 -S 12 < '/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/it'\\''s a.apk'", command)
        // 包不作为 `pm` 的参数出现（按路径交给 system_server 会被 SELinux 拒，见 rootInstallCommand 的注释）
        assertFalse("路径不能作为 pm 的参数", command.contains("0 '/storage"))
        assertFalse("路径不能作为 pm 的参数", command.contains("0 \"/storage"))
    }
}
