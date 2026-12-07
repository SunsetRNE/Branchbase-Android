package com.branchbase.translate

import com.branchbase.translate.rail.CODE_GUARD_RATIO
import com.branchbase.translate.rail.COMPONENT_ACTIONS
import com.branchbase.translate.rail.COMPONENT_CODE_GUARD
import com.branchbase.translate.rail.COMPONENT_DATA
import com.branchbase.translate.rail.COMPONENT_IMAGES
import com.branchbase.translate.rail.COMPONENT_SETTINGS
import com.branchbase.translate.rail.COMPONENT_SHARDS
import com.branchbase.translate.rail.PAGE_ISSUE
import com.branchbase.translate.rail.PAGE_PULL
import com.branchbase.translate.rail.PAGE_README
import com.branchbase.translate.rail.PAGE_RELEASE
import com.branchbase.translate.rail.PAGE_RELEASE_PREVIEW
import com.branchbase.translate.rail.translateRailComponentIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 侧栏 ② 组件段的**声明纯函数**单测（481）。
 *
 * 组件段「按页面声明 + 按快照增减 + 缺席不留痕」这三条是纯函数，JVM 里钉得住；
 * 画出来对不对（选中态 / 错峰 / 滚动）归容器与真机。
 */
class TranslateRailComponentsTest {

    private fun snapshot(
        on: Boolean = true,
        images: Int = 0,
        codeRatio: Float = 0f,
        longPage: Boolean = false,
    ) = TranslatePageSnapshot(
        on = on,
        images = images,
        codeRatio = codeRatio,
        longPage = longPage,
    )

    @Test
    fun `正文三页声明数据_设置_操作三枚`() {
        listOf(PAGE_README, PAGE_ISSUE, PAGE_PULL).forEach { page ->
            assertEquals(
                "$page 的起步集应为三枚",
                listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS),
                translateRailComponentIds(page, snapshot()),
            )
        }
    }

    @Test
    fun `发布说明只声明数据`() {
        listOf(PAGE_RELEASE, PAGE_RELEASE_PREVIEW).forEach { page ->
            assertEquals(
                "$page 是短页：设置与操作没有收益（modules-design §1）",
                listOf(COMPONENT_DATA),
                translateRailComponentIds(page, snapshot()),
            )
        }
    }

    @Test
    fun `未知页面按不按页面类型增减处理`() {
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS),
            translateRailComponentIds(null, snapshot()),
        )
    }

    @Test
    fun `条件件按快照增减且缺席不留痕`() {
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS, COMPONENT_IMAGES),
            translateRailComponentIds(PAGE_README, snapshot(images = 3)),
        )
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS, COMPONENT_CODE_GUARD),
            translateRailComponentIds(PAGE_README, snapshot(codeRatio = CODE_GUARD_RATIO)),
        )
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS, COMPONENT_SHARDS),
            translateRailComponentIds(PAGE_README, snapshot(longPage = true)),
        )
        // 三个条件同时成立：追加在列尾，顺序稳定（§4.10「新声明的组件出现在列尾」）
        assertEquals(
            listOf(
                COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS,
                COMPONENT_IMAGES, COMPONENT_CODE_GUARD, COMPONENT_SHARDS,
            ),
            translateRailComponentIds(
                PAGE_README,
                snapshot(images = 1, codeRatio = 0.9f, longPage = true),
            ),
        )
    }

    @Test
    fun `条件不成立时一枚都不声明`() {
        val ids = translateRailComponentIds(PAGE_README, snapshot(images = 0, codeRatio = 0.1f))
        assertFalse(ids.contains(COMPONENT_IMAGES))
        assertFalse(ids.contains(COMPONENT_CODE_GUARD))
        assertFalse(ids.contains(COMPONENT_SHARDS))
        assertTrue(ids.contains(COMPONENT_DATA))
    }

    @Test
    fun `发布说明上条件件照样追加`() {
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_IMAGES),
            translateRailComponentIds(PAGE_RELEASE, snapshot(images = 2)),
        )
    }

    /**
     * 484 §6：本页翻译关掉时宿主**仍在场**，基础件恒声明（界面侧置灰 + 给原因）。
     *
     * 条件件不看 `on`：关着时页面推上来的快照本来就没数据（图片 0 / 代码占比 0 / 非长文），
     * 一枚都不声明 —— 那是内容条件，不是功能开关。
     */
    @Test
    fun `翻译关着时基础件照样声明`() {
        val ids = translateRailComponentIds(PAGE_README, snapshot(on = false))
        assertEquals(
            listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS),
            ids,
        )
        assertFalse(ids.contains(COMPONENT_IMAGES))
        assertFalse(ids.contains(COMPONENT_CODE_GUARD))
        assertFalse(ids.contains(COMPONENT_SHARDS))
    }
}
