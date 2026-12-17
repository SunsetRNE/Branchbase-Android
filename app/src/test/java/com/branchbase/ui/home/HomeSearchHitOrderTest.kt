package com.branchbase.ui.home

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 664 的回归钉子：首页整行搜索必须压在列表之上。
 *
 * 655 把搜索行改成 `offset` 下移之后，它的布局槽还在顶栏底下，列表的命中区从槽的下沿就开始、
 * 整段盖在搜索行上面；同层里后写的兄弟先测命中，滚动手势把搜索行的点击整个吃掉 ——
 * 真机表现是「灰色大搜索框点不进去，顶栏小卡能点」。
 *
 * `zIndex` 只管同层兄弟的先后，去掉它没有任何编译期约束，所以在这里钉住。
 */
class HomeSearchHitOrderTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")

    @Test
    fun `整行搜索的调用点在列表之前且抬到列表之上`() {
        val rowAt = home.indexOf("HomeSearchRow(")
        val listAt = home.indexOf("BranchbaseLazyColumn(")
        assertTrue("找不到 HomeSearchRow( 或 BranchbaseLazyColumn( 的调用点", rowAt >= 0 && listAt > rowAt)

        val z = Regex("""Modifier\.zIndex\(([0-9.]+)f\)""").find(home.substring(rowAt, listAt))
        assertTrue(
            "搜索行必须带 Modifier.zIndex(>0)：没有它列表先测命中、灰色大搜索框点不进去",
            z != null && z.groupValues[1].toFloat() > 0f,
        )
    }
}
