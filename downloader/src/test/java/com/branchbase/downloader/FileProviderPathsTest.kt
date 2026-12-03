package com.branchbase.downloader

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FileProvider 的**目录白名单**钉子（另一条「两处声明」契约）。
 *
 * 配错不会编译失败、不会崩在启动，只在用户点「安装」的那一刻抛
 * `IllegalArgumentException: Failed to find configured root`，被 catch 成一句
 * 「无法读取安装包」。工作流产物解压在 `cacheDir/wf-artifact`，所以这里必须有一条
 * `<cache-path>` —— 少它，整条产物安装链路就是死的。
 */
class FileProviderPathsTest {

    @Test
    fun `下载目录与工作流产物目录都在白名单里`() {
        val xml = File("src/main/res/xml/downloader_file_paths.xml").readText()
        assertTrue("必须暴露下载目录", xml.contains("name=\"downloads\""))
        assertTrue("必须暴露 cacheDir/wf-artifact", xml.contains("<cache-path name=\"wf-artifact\" path=\"wf-artifact/\""))
    }
}
