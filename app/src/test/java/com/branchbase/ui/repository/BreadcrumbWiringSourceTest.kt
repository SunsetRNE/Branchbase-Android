package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 面包屑的**接线**钉子：列表页的 `BreadcrumbBar` 只收 `path`（不再收 `owner`/`repo`），
 * 折行交给纯函数和自定义 [androidx.compose.ui.layout.Layout]，且每一层的文字都是 `maxLines = 1`
 * （这行代码就是「不再竖排成窄列」的钉子）。
 *
 * ## B3 的拆分
 *
 * 原 `BreadcrumbPathTest` 里 14 条**纯函数**断言（`breadcrumbLayers` / `wrapCrumbs` / `crumbRows`）
 * 随代码搬进 `:feature-browse`（现 `feature-browse/src/test/.../BreadcrumbPathTest.kt`）。
 * 本文件只留**按路径扫源码**的 4 条 —— 它们钉的是接线，留在 `:app`。
 *
 * ## B6b（versionCode 458）的拆分
 *
 * `BreadcrumbBar` / `CrumbFlow` 随列表行卡搬进了 `:feature-browse` 的 `ListRows.kt`（壳里的
 * `RepositoryListScreens.kt` 只剩「调用它」那一行）。所以这 4 条改成读模块源码，调用点那条仍读壳；
 * 与 B1 / B2a / B2b / B3 的先例一致：测试留在 `:app`，路径改读模块。
 */
class BreadcrumbWiringSourceTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val moduleDir = "../feature-browse/src/main/java/com/branchbase/ui/repository"
    private val rows = "$moduleDir/ListRows.kt"
    private val shell = "src/main/java/com/branchbase/ui/repository/RepositoryListScreens.kt"

    @Test
    fun `面包屑不再收 owner repo`() {
        val list = source(rows)
        assertTrue(
            "BreadcrumbBar 只该收 path（仓库名在顶栏，不在这条路径里）",
            list.contains("fun BreadcrumbBar(path: String, onNavigate: (String) -> Unit)"),
        )
        assertFalse("不该再收 owner", list.contains("fun BreadcrumbBar(owner: String"))
        assertTrue("拆层走纯函数", list.contains("remember(path) { breadcrumbLayers(path) }"))
        val shellSrc = source(shell)
        assertFalse("旧的调用点也不该还在", shellSrc.contains("BreadcrumbBar(owner, repo, path"))
        assertTrue("调用点同步", shellSrc.contains("BreadcrumbBar(path, onNavigate)"))
    }

    @Test
    fun `折行交给自定义 Layout 与纯函数`() {
        val list = source(rows)
        assertTrue("要用 Layout 自己量自己摆（Row 会把目录名压成竖排）", list.contains("private fun CrumbFlow("))
        assertTrue("折行方案走纯函数", list.contains("wrapCrumbs(layerWidths.toList()"))
        assertTrue("折行处行尾挂省略号", list.contains("crumbRows("))
        assertFalse("「…」的位子计数只许待在纯函数里", list.contains("slot++"))
        assertTrue("同一层里已量的宽度要扣掉（否则整层超出被裁）", list.contains("Constraints(maxWidth = room)"))
        assertTrue("每层都点得回自己那一级", list.contains("onNavigate(target)"))
        assertTrue("分隔符与「当前目录」的配色要分开", list.contains("target == null"))
        assertTrue("当前目录加粗", list.contains("if (crumb.current) FontWeight.SemiBold"))
    }

    @Test
    fun `每个可能的折行点各备一枚省略号`() {
        val list = source(rows)
        // B3 起纯函数搬进 :feature-browse（与 B1 / B2a / B2b 的先例一致：测试留在 :app，路径改读模块）
        val models = source("$moduleDir/BreadcrumbPath.kt")
        val start = list.indexOf("private fun CrumbFlow(")
        assertTrue("找不到 CrumbFlow", start >= 0)
        val body = list.substring(start).substringBefore("\n}\n")
        assertTrue(
            "折行最多 layers.size - 1 次，位子得备够",
            list.contains("val breaks = (layers.size - 1).coerceAtLeast(0)"),
        )
        assertTrue("位子先占掉前 breaks 个子项", body.contains("repeat(breaks) {"))
        assertTrue("前 breaks 个子项不属于任何层", body.contains("var child = breaks"))
        assertTrue("摆哪些子项、用哪枚「…」交给纯函数", body.contains("val rows = crumbRows(layers.map { it.crumbs.size }, lines)"))
        assertTrue("落位表怎么说就怎么摆", body.contains("row.children.forEach { ci ->"))
        assertTrue("行尾的「…」从落位表里取位子", body.contains("row.ellipsisSlot?.let { slot ->"))
        assertTrue("一枚 placeable 只能摆一次：按顺序取位子", body.contains("placeables[slot].place(ellipsisX, y)"))
        assertTrue("用掉的位子往下顺延（在纯函数里）", models.contains("CrumbRow(children, if (line.continued) slot++ else null)"))
        assertTrue(
            "单层就超宽的那一行已经自带框架裁出的「…」，别再叠一枚、也别溢到屏幕外",
            body.contains("ellipsisX + placeables[slot].width <= maxPx"),
        )
        assertFalse(
            "共用一枚「…」时第二次摆放是把它挪走，前面几行会空一块",
            body.contains("placeables[0].place("),
        )
        assertTrue(
            "只有一层时没有位子，也就不能去摸 0 号 placeable",
            body.contains("if (breaks > 0) (placeables[0].width + gapPx).toFloat() else 0f"),
        )
    }

    @Test
    fun `每枚目录名的文字都是单行`() {
        val list = source(rows)
        val start = list.indexOf("private fun CrumbFlow(")
        assertTrue("找不到 CrumbFlow", start >= 0)
        val body = list.substring(start).substringBefore("\n}\n")
        assertTrue("一层就是一枚不可再折的 token：不许竖排成窄列", body.contains("maxLines = 1"))
        assertTrue("超长目录名按行宽裁切而不是挤扁", body.contains("overflow = TextOverflow.Ellipsis"))
        assertFalse("旧的 Row 版容器会把每段压成竖排", body.contains("\n    Row(\n"))
    }
}
