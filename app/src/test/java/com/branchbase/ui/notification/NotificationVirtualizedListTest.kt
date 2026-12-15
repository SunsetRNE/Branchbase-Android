package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 420（M2 415 重组与后台唤醒）的源码钉子：消息页的**列表虚拟化**与**组合期计算**。
 *
 * 现场（review #4 P1-9）：`now` / 过滤 / 排序 / 折叠全是组合体里的普通 val —— 预览到达、
 * 勾选、展开任意一次重组都要把整份通知列表重新过滤 + 排序；分组布局又把**整组**塞进
 * 一个 `item { Column { for (…) } }`，滚动时组内每一行都跟着组合、离屏行也付钱。
 *
 * 这类问题不会报错、单测里也量不到（JVM 上没有 LazyColumn），所以和 `CacheIoSourceTest`
 * 一样扫源码钉住：
 * 1. 分组布局的组头与行必须是**各自的 item**（`item(key = "repo:…")` + `items(list, key = { it.id })`）；
 * 2. 分组结构不许在 item 注册的 lambda 里重新 `groupBy`（应 `remember` 一次）；
 * 3. 可见列表的关键计算必须进 `derivedStateOf`，且根组合里不再有 `val now = System.currentTimeMillis()`。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 *
 * M6（versionCode 513）：页面搬进了 `:messages` 的 `ui/NotificationScreen.kt`，路径跟着改。
 */
class NotificationVirtualizedListTest {

    private val path = "../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt"
    private val source = File(path).readText()

    /** 列表注册区（`LazyColumn { … }` 到分页 footer 之前；M6 起模块里用裸 `LazyColumn`）。 */
    private val listScope: String by lazy {
        val start = source.indexOf("LazyColumn(")
        val end = source.indexOf("// 分页 footer", start)
        assertTrue("找不到列表注册区", start >= 0 && end > start)
        source.substring(start, end)
    }

    @Test
    fun `分组头与每一行都是独立的 LazyColumn item`() {
        // 组头：三种分组布局四种 key 前缀
        for (key in listOf("repo:", "thread:", "l2repo:", "l2thread:")) {
            assertTrue(
                "缺少组头 item（key 前缀 $key）—— 分组头必须单独一条 item",
                listScope.contains("item(key = \"$key"),
            )
        }
        // 行：每行一个 item，稳定 key = 通知 id
        val rowItems = Regex("""items\([A-Za-z.]+, key = \{ it\.id \}\) \{ n ->""").findAll(listScope).count()
        assertTrue("分组布局的行必须逐行 items(…, key = { it.id })，实际找到 $rowItems 处", rowItems >= 3)
        assertFalse(
            "不许再出现「整组塞一个 item + Column { for (…) }」的旧写法",
            listScope.contains("for (n in list) key(n.id)"),
        )
        assertFalse("旧的 CollapsibleGroup 已被组头 item 取代", source.contains("private fun CollapsibleGroup("))
        assertTrue("组头必须有独立的组合函数", source.contains("private fun NotifGroupHeader("))
    }

    @Test
    fun `分组结构不在 item 注册区里重新 groupBy`() {
        assertFalse(
            "list 注册 lambda 里出现 groupBy —— 分组结构应在 remember(rows, layout) 里算一次",
            listScope.contains("groupBy"),
        )
        assertTrue(
            "分组结构应由 remember(rows, layout) 缓存",
            source.contains("val byRepo = remember(rows, layout)") &&
                source.contains("val byThread = remember(rows, layout)") &&
                source.contains("val byThreadInRepo = remember(byRepo, layout)"),
        )
    }

    @Test
    fun `derivedState 按捕获的普通值重建，归档与丢弃后不能停在旧集合`() {
        // doneItems / doneIds / discardedIds 是 remember(archiveVersion / discardVersion) 的普通值，
        // 闭包按值捕获；不重建 derivedState 的话「丢弃」之后列表不会消失。
        for (name in listOf("categoryBaseState", "liveItemsState", "categoryCountsState")) {
            assertTrue(
                "$name 必须按 archiveVersion / discardVersion 重建",
                source.contains("val $name = remember(archiveVersion, discardVersion)"),
            )
        }
        // 下游 derived 依赖上游 derived 对象：上游重建后下游也要重建
        assertTrue(source.contains("val dimensionedState = remember(categoryBaseState)"))
        // rowsState 另把 layout 记成 key（596）：它是普通参数、derivedStateOf 不跟踪，
        // 在抽屉里切「平铺」后不重建的话列表还是折叠的
        assertTrue(source.contains("val rowsState = remember(dimensionedState, layout)"))
        assertTrue(source.contains("val listRowsState = remember(rowsState)"))
        assertTrue(source.contains("val listRowIdsState = remember(listRowsState)"))
        assertTrue(source.contains("val focusCountBaseState = remember(categoryBaseState)"))
    }

    @Test
    fun `可见列表与计数进 derivedStateOf，而不是每次重组重算`() {
        for (name in listOf("categoryBaseState", "dimensionedState", "rowsState", "listRowsState", "categoryCountsState")) {
            assertTrue(
                "$name 必须是 remember { derivedStateOf { … } }",
                Regex("""val $name = remember\([^)]*\) \{\s*derivedStateOf \{""").containsMatchIn(source),
            )
        }
        // 根组合里不再有无状态依据的时钟（旧写法：每次重组换一个 now，过滤链跟着重算）
        assertFalse(
            "根组合里不该再有 `val now = System.currentTimeMillis()`（时间应在 derivedStateOf 内取）",
            source.contains("\n    val now = System.currentTimeMillis()"),
        )
        // 列表与计数走同一个判定
        assertTrue(
            "分类计数必须与列表共用 matchesFilters",
            source.contains("matchesFilters(it, appliedList, focus, prMeta, threadScans, labelFilter, milestoneFilter, types, cutoff)") &&
                source.contains(".count {"),
        )
    }
}
