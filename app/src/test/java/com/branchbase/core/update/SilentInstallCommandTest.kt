package com.branchbase.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 静默安装命令的拼法（纯函数；规格 `docs/specs/update-feed-design.md` §6.1 / §6.2）。
 *
 * 这条命令 root 与 Shizuku / adb 两档共用，所以钉在这里而不是某一档里：
 * 两档各拼各的，迟早又只改一档。
 */
class SilentInstallCommandTest {

    @Test
    fun `固定装到 0 号用户_包经管道交给 pm`() {
        assertEquals(
            "/system/bin/cat '/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/a.apk' | " +
                "/system/bin/pm install -r --user 0 -S 907025",
            silentInstallCommand("/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/a.apk", 907025L),
        )
    }

    @Test
    fun `路径只出现在 cat 那一侧_带单引号也包住`() {
        val command = silentInstallCommand("/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/it's a.apk", 12L)
        assertEquals(
            "/system/bin/cat '/storage/emulated/0/Android/data/com.branchbase.beta/files/downloads/it'\\''s a.apk' | " +
                "/system/bin/pm install -r --user 0 -S 12",
            command,
        )
        // 包不作为 `pm` 的参数出现（按路径交给 system_server 会被 SELinux 拒，见 silentInstallCommand 的注释）
        assertFalse("路径不能作为 pm 的参数", command.contains("0 '/storage"))
        assertFalse("路径不能作为 pm 的参数", command.contains("0 \"/storage"))
        // 也不重定向成 `pm` 的标准输入：FUSE 上的那个 fd 经 binder 交给 system_server 时同样被拒
        assertFalse("标准输入不能直接重定向到安装包", command.contains("< "))
    }
}
