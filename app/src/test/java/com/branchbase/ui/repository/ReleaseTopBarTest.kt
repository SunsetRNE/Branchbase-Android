package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发布页顶栏右端**数量卡**的钉子（2026-12-23 用户裁决：「发布数量」显示挪到右上角，成为方块卡片）。
 *
 * 版式只在真机上看得出，JVM 单测里没有 Compose 运行时，所以形状按源码钉住；
 * 数字的压缩是纯函数，直接断言。
 */
class ReleaseTopBarTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val topBar = "src/main/java/com/branchbase/ui/repository/ReleaseTopBar.kt"
    private val list = "src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt"

    @Test
    fun `数字压成三位以内`() {
        assertEquals("0", compactReleaseCount(0))
        assertEquals("30", compactReleaseCount(30))
        assertEquals("999", compactReleaseCount(999))
        assertEquals("1.0k", compactReleaseCount(1_000))
        assertEquals("1.2k", compactReleaseCount(1_234))
        assertEquals("12k", compactReleaseCount(12_345))
        assertEquals("123k", compactReleaseCount(123_456))
    }

    @Test
    fun `数量卡是方块卡`() {
        val body = source(topBar).substringAfter("fun ReleaseCountCard(").substringBefore("\n}\n")
        assertTrue(
            "32dp 见方（与返回小卡、「新建发布」入口同一行高）",
            body.contains("defaultMinSize(minWidth = FloatCardRowHeight, minHeight = FloatCardRowHeight)"),
        )
        assertTrue("方块卡的 9dp 圆角", body.contains("shape = FloatCardShape"))
        assertTrue("小卡的 Subtle 阴影档", body.contains("level = CardShadowLevel.Subtle"))
        assertTrue("卡上只写数字", body.contains("compactReleaseCount(count)"))
        assertFalse("卡上不写「发布」二字（32dp 里放不下）", body.contains("label_releases_count"))
    }

    @Test
    fun `列表页不再画标题行`() {
        val src = source(list)
        assertFalse("「发布 · N」那一行已撤掉", src.contains("label_releases_count"))
        assertFalse("标题行组件不再出现在发布列表里", src.contains("DetailSectionTitle("))
        assertTrue("已加载的条数报给顶栏那一层", src.contains("LaunchedEffect(items.size) { onCount(items.size) }"))
    }
}
