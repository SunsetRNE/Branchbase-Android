package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「把某一排滚进视口」的钉子。
 *
 * 跳到指定行与搜索跳转都走这里：算错的方向在真机上就是「跳过去之后那一行不在屏上」，
 * 编译不报、只有肉眼能看出来，所以按纯函数钉住。
 */
class EditorScrollTest {

    @Test
    fun `整排连同上下留白都在视口里就不动`() {
        assertNull(EditorScroll.revealScrollY(top = 100, bottom = 120, scrollY = 0, viewport = 500, margin = 20, maxScroll = 1000))
        // 贴着上沿、留白正好够：top - margin == scrollY 不算露不出来
        assertNull(EditorScroll.revealScrollY(top = 20, bottom = 40, scrollY = 0, viewport = 500, margin = 20, maxScroll = 1000))
        // 贴着下沿、留白正好够
        assertNull(EditorScroll.revealScrollY(top = 460, bottom = 480, scrollY = 0, viewport = 500, margin = 20, maxScroll = 1000))
    }

    @Test
    fun `上面露不出来就滚到留白下面`() {
        // 滚到 top - margin：100 - 20
        assertEquals(80, EditorScroll.revealScrollY(top = 100, bottom = 120, scrollY = 90, viewport = 500, margin = 20, maxScroll = 1000))
        // 留白比这一排的起点还高：夹到 0
        assertEquals(0, EditorScroll.revealScrollY(top = 10, bottom = 30, scrollY = 50, viewport = 500, margin = 20, maxScroll = 1000))
    }

    @Test
    fun `下面露不出来就滚到留白上面`() {
        // 滚到 bottom + margin - viewport：520 + 20 - 500
        assertEquals(40, EditorScroll.revealScrollY(top = 500, bottom = 520, scrollY = 0, viewport = 500, margin = 20, maxScroll = 1000))
    }

    @Test
    fun `这一排比视口还高就从行首看起`() {
        // 行首在视口中间、结尾在视口外：滚到行首（200 - 20），不是滚到结尾
        assertEquals(180, EditorScroll.revealScrollY(top = 200, bottom = 900, scrollY = 0, viewport = 500, margin = 20, maxScroll = 5000))
        // 已经在行首：不动（不许把行尾拉上来）
        assertNull(EditorScroll.revealScrollY(top = 200, bottom = 900, scrollY = 180, viewport = 500, margin = 20, maxScroll = 5000))
        // 停在行尾：回到行首
        assertEquals(180, EditorScroll.revealScrollY(top = 200, bottom = 900, scrollY = 420, viewport = 500, margin = 20, maxScroll = 5000))
        // 行首在 0、留白不够：夹到 0，已经在 0 就不动
        assertNull(EditorScroll.revealScrollY(top = 10, bottom = 900, scrollY = 0, viewport = 500, margin = 20, maxScroll = 5000))
    }

    @Test
    fun `结果不超过可滚范围，视口没量出来时不动`() {
        // 下面露不出来，想滚到 640（1120 + 20 - 500），可滚范围只有 100
        assertEquals(100, EditorScroll.revealScrollY(top = 1100, bottom = 1120, scrollY = 500, viewport = 500, margin = 20, maxScroll = 100))
        // 上面露不出来，想滚到 180（200 - 20），可滚范围只有 50
        assertEquals(50, EditorScroll.revealScrollY(top = 200, bottom = 220, scrollY = 300, viewport = 100, margin = 20, maxScroll = 50))
        // 视口高 0（还没布局）：没有「露不出来」这回事
        assertNull(EditorScroll.revealScrollY(top = 200, bottom = 220, scrollY = 0, viewport = 0, margin = 20, maxScroll = 100))
    }
}
