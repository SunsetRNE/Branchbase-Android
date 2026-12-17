package com.branchbase.ui.settings

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 存储占用的纯文件部分（`StorageUsage.sizeOf`）与快照初值。
 *
 * `measure` 要 Context、清理动作要删真目录，不在这里跑；这里只钉「量大小」这条最容易被改坏的：
 * 不存在的目录、空目录、嵌套子目录、传进来的是文件而不是目录。
 */
class StorageUsageTest {

    @Test
    fun `sizeOf 目录里全部普通文件的字节数`() {
        val root = Files.createTempDirectory("bb-storage").toFile()
        try {
            assertEquals("不存在的目录 = 0", 0L, StorageUsage.sizeOf(File(root, "nope")))
            assertEquals("空目录 = 0", 0L, StorageUsage.sizeOf(root))
            assertEquals("null = 0", 0L, StorageUsage.sizeOf(null))

            File(root, "a.bin").writeBytes(ByteArray(10))
            File(root, "sub").mkdirs()
            File(root, "sub/b.bin").writeBytes(ByteArray(25))
            File(root, "sub/empty").mkdirs()

            assertEquals("顶层 + 嵌套子目录里的文件", 35L, StorageUsage.sizeOf(root))
            assertEquals("只算那一层", 25L, StorageUsage.sizeOf(File(root, "sub")))
            assertEquals("传进来的是文件 = 0", 0L, StorageUsage.sizeOf(File(root, "a.bin")))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `初始快照是加载态且全零`() {
        val snapshot = StorageSnapshot()
        assertTrue("第一次量完之前是加载态（界面显示省略号而不是 0 B）", snapshot.loading)
        assertEquals(0L, snapshot.totalBytes)
        assertEquals(0, snapshot.repoCount)
        assertEquals(0L, snapshot.reposBytes)
        assertEquals(0L, snapshot.translateBytes)
        assertEquals(0L, snapshot.logsBytes)
        assertEquals(0L, snapshot.fontsBytes)
        assertEquals(0L, snapshot.cacheBytes)
        assertEquals(0L, snapshot.downloadsBytes)
    }
}
