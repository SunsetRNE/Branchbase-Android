package com.branchbase.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 符号栏标签页与键位（versionCode 837）的纯逻辑：折行、命中测试、落盘编解码（清单 §7.5 / §7.7）。
 */
class SymbolBarLayoutTest {

    private val geometry = SymbolBarGeometry(density = 1f)

    @Test
    fun `出厂布局只有一个默认页`() {
        val layout = SymbolBarLayout.default("默认")
        assertEquals(1, layout.tabs.size)
        assertEquals("默认", layout.tabs[0].name)
        assertEquals(SymbolKeys.DefaultKeys, layout.tabs[0].keys)
    }

    @Test
    fun `每排键数按七列折行且固定三排`() {
        assertEquals(listOf(0, 0, 0), SymbolBarGeometry.rowSizes(0))
        assertEquals(listOf(5, 0, 0), SymbolBarGeometry.rowSizes(5))
        assertEquals(listOf(7, 3, 0), SymbolBarGeometry.rowSizes(10))
        assertEquals(listOf(7, 7, 7), SymbolBarGeometry.rowSizes(21))
        // 超出的键不画：每页最多 21 个
        assertEquals(listOf(7, 7, 7), SymbolBarGeometry.rowSizes(25))
    }

    @Test
    fun `自定义页的排与列按该页的键数算`() {
        val sizes = SymbolBarGeometry.rowSizes(10)
        assertEquals(0, geometry.rowOf(6, sizes))
        assertEquals(6, geometry.columnOf(6, sizes))
        assertEquals(1, geometry.rowOf(7, sizes))
        assertEquals(0, geometry.columnOf(7, sizes))
        assertEquals(1, geometry.rowOf(9, sizes))
        assertEquals(2, geometry.columnOf(9, sizes))
        assertEquals(-1, geometry.rowOf(10, sizes))
        // 展开态：第 2 排只有 3 个键，第 4 个格子是空的；第 3 排整排空着
        val width = 700
        val height = geometry.expandedHeight
        val cell = geometry.cellWidth(width)
        val stackTop = geometry.stackTop(height)
        assertEquals(9, geometry.keyAt(cell * 2 + 1f, stackTop + geometry.keyHeight + 1f, width, height, sizes))
        assertEquals(-1, geometry.keyAt(cell * 3 + 1f, stackTop + geometry.keyHeight + 1f, width, height, sizes))
        assertEquals(-1, geometry.keyAt(1f, stackTop + geometry.keyHeight * 2 + 1f, width, height, sizes))
        // 出厂页不受影响
        assertEquals(17, geometry.keyAt(cell * 3 + 1f, stackTop + geometry.keyHeight * 2 + 1f, width, height))
    }

    @Test
    fun `落盘再读回来原样`() {
        val layout = SymbolBarLayout(
            listOf(
                SymbolBarTab("默认", SymbolKeys.DefaultKeys),
                SymbolBarTab("HTML", listOf(SymbolKey("<", "<", paired = true), SymbolKey("Tab", "\t"))),
                SymbolBarTab("空", emptyList()),
            ),
        )
        assertEquals(layout, SymbolBarCodec.parse(SymbolBarCodec.toJson(layout)))
    }

    @Test
    fun `读不到或不是 JSON 回落默认`() {
        listOf(null, "", "   ", "not json", "{}", "[]", "{\"schema\":1}").forEach {
            assertNull("应当回落默认：$it", SymbolBarCodec.parse(it))
        }
    }

    @Test
    fun `schema 不认识回落默认`() {
        val json = SymbolBarCodec.toJson(SymbolBarLayout.default("默认")).replace("\"schema\":1", "\"schema\":2")
        assertNull(SymbolBarCodec.parse(json))
    }

    @Test
    fun `越界的布局整份回落默认`() {
        fun tab(name: String, keyCount: Int) = SymbolBarTab(name, List(keyCount) { SymbolKey("k$it", "v") })
        listOf(
            SymbolBarLayout(List(7) { tab("页$it", 1) }),
            SymbolBarLayout(listOf(tab("默认", 22))),
            SymbolBarLayout(listOf(tab("名字太长了", 1))),
            SymbolBarLayout(listOf(tab("  ", 1))),
            SymbolBarLayout(emptyList()),
            SymbolBarLayout(listOf(SymbolBarTab("默认", listOf(SymbolKey("", "v"))))),
            SymbolBarLayout(listOf(SymbolBarTab("默认", listOf(SymbolKey("k", ""))))),
        ).forEach { layout ->
            assertNull("应当回落默认：$layout", SymbolBarCodec.parse(SymbolBarCodec.toJson(layout)))
        }
    }

    @Test
    fun `六页二十一键是上限仍可读回`() {
        val layout = SymbolBarLayout(List(6) { page -> SymbolBarTab("页$page", List(21) { SymbolKey("k$it", "v$it") }) })
        assertEquals(layout, SymbolBarCodec.parse(SymbolBarCodec.toJson(layout)))
    }
}
