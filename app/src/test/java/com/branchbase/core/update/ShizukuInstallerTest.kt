package com.branchbase.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 静默安装的钉子（规格 `docs/specs/update-feed-design.md` §6.1）：`pm install` 的输出怎么判成功。
 */
class ShizukuInstallerTest {

    @Test
    fun `pm 成功时有一行 Success`() {
        assertTrue(pmInstallSucceeded("Success"))
        assertTrue(pmInstallSucceeded("Success\n"))
        assertTrue(pmInstallSucceeded("  Success  \n"))
    }

    @Test
    fun `失败原话不算成功`() {
        assertFalse(pmInstallSucceeded(""))
        assertFalse(pmInstallSucceeded("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]"))
        assertFalse(pmInstallSucceeded("java.io.FileNotFoundException: /storage/emulated/0/Android/data/x.apk"))
        // 失败原因里出现 Success 这个词也不算数：只认单独一行。
        assertFalse(pmInstallSucceeded("Failure [INSTALL_FAILED_OLDER_SDK: Success is not supported]"))
    }
}
