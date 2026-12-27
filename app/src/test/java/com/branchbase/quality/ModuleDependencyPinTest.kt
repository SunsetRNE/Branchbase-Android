package com.branchbase.quality

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块依赖方向的钉子（versionCode 790）。
 *
 * 单一真源：`docs/specs/modules-design.md` §0.3 的依赖边表。这里把它与各模块 `build.gradle.kts` 的
 * `dependencies { … }` 里的 `project(":x")` 逐条核对，并钉住「单向」的两条含义：不成环、没有模块依赖 `:app`。
 *
 * 模块清单从 `settings.gradle.kts` 的 `include(":x")` 推导 —— 加模块不用改这里。
 */
class ModuleDependencyPinTest {

    private data class Edge(val from: String, val to: String, val why: String)

    private fun text(rel: String): String {
        val file = File("..", rel)
        assertTrue("找不到文件：${file.absolutePath}（单测工作目录应为 app 模块根，仓库根在 ..）", file.isFile)
        return file.readText()
    }

    private val modules: List<String> by lazy {
        Regex("""(?m)^\s*include\(":([\w-]+)"\)\s*$""")
            .findAll(text("settings.gradle.kts")).map { it.groupValues[1] }.toList()
    }

    /** 模块 [module] 在 `dependencies { … }` 里声明的 `project(":x")`。 */
    private fun declared(module: String): Set<String> {
        val build = text("$module/build.gradle.kts")
        val open = Regex("""(?m)^dependencies\s*\{""").find(build)
        assertTrue("$module/build.gradle.kts 里找不到 dependencies 块", open != null)
        var depth = 0
        var end = build.length
        for (i in open!!.range.last until build.length) {
            when (build[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        end = i
                        break
                    }
                }
            }
        }
        assertEquals("$module 的 dependencies 块没有正常闭合", 0, depth)
        val block = build.substring(open.range.last, end)
        val all = Regex("""project\s*\(""").findAll(block).count()
        val found = Regex("""project\(":([\w-]+)"\)""").findAll(block).map { it.groupValues[1] }.toList()
        assertEquals("$module 的依赖里有看不懂的 project(…) 写法（只认 project(\":x\")）", all, found.size)
        return found.toSet()
    }

    /** §0.3 表里的边（依赖方 / 被依赖方 / 为什么）。 */
    private fun documented(): List<Edge> {
        val doc = text("docs/specs/modules-design.md")
        val start = doc.indexOf("### 0.3 模块依赖边")
        assertTrue("modules-design.md 里找不到「### 0.3 模块依赖边」", start >= 0)
        val rest = doc.substring(start)
        val end = Regex("""(?m)^(#{2,3} |---)""").find(rest, 1)?.range?.first ?: rest.length
        return rest.substring(0, end).lines().filter { it.trimStart().startsWith("| `") }.map { line ->
            val cells = line.trim().trim('|').split("|").map { it.trim() }
            assertEquals("§0.3 表每行 3 格（依赖方 / 被依赖方 / 为什么）：$line", 3, cells.size)
            fun name(cell: String): String = Regex("""^`:([\w-]+)`$""").matchEntire(cell)?.groupValues?.get(1)
                ?: throw AssertionError("§0.3 表的模块名要写成 `:x`：$line")
            Edge(name(cells[0]), name(cells[1]), cells[2])
        }
    }

    @Test
    fun `依赖边表与各模块 build 文件逐条一致`() {
        val documented = documented()
        assertTrue("§0.3 表不能是空的", documented.size >= 20)
        val duplicated = documented.groupBy { it.from to it.to }.filterValues { it.size > 1 }.keys
        assertTrue("§0.3 表里有重复的边：$duplicated", duplicated.isEmpty())
        val unknown = documented.flatMap { listOf(it.from, it.to) }.filterNot { it in modules }
        assertTrue("§0.3 表里有 settings.gradle.kts 里没有的模块：$unknown", unknown.isEmpty())

        val actual = modules.flatMap { m -> declared(m).map { m to it } }.toSet()
        val table = documented.map { it.from to it.to }.toSet()
        val extra = actual - table
        val missing = table - actual
        assertTrue("build.gradle.kts 里多了表里没有的边（要加进 §0.3 并写为什么）：$extra", extra.isEmpty())
        assertTrue("§0.3 表里有 build.gradle.kts 里没有的边（删掉）：$missing", missing.isEmpty())
    }

    @Test
    fun `依赖方向单向：不成环，没有模块依赖 app`() {
        val edges = documented().map { it.from to it.to }
        assertTrue("没有模块可以依赖 :app", edges.none { it.second == "app" })
        // 拓扑排序：能排完就是无环
        val indegree = modules.associateWith { 0 }.toMutableMap()
        edges.forEach { indegree[it.second] = (indegree[it.second] ?: 0) + 1 }
        val ready = ArrayDeque(indegree.filterValues { it == 0 }.keys)
        var visited = 0
        while (ready.isNotEmpty()) {
            val node = ready.removeFirst()
            visited++
            edges.filter { it.first == node }.forEach { (_, to) ->
                indegree[to] = indegree[to]!! - 1
                if (indegree[to] == 0) ready.addLast(to)
            }
        }
        assertEquals(
            "依赖成环了（剩下的就是环上的模块）：${indegree.filterValues { it > 0 }.keys}",
            modules.size,
            visited,
        )
    }

    @Test
    fun `每条边都写了为什么`() {
        documented().forEach {
            assertTrue("${it.from} → ${it.to} 没写为什么", it.why.isNotBlank())
        }
    }

    @Test
    fun `模块设计文档的开头不再说「一律单向」`() {
        assertFalse(
            "modules-design.md 开头那句「依赖方向一律单向（`:app → :<module>`）」与实际的模块间边对不上，已改成指向 §0.3",
            text("docs/specs/modules-design.md").contains("依赖方向一律单向"),
        )
    }

    @Test
    fun `模块技能指向依赖边表`() {
        val skill = text(".agents/skills/branchbase-modules/SKILL.md")
        listOf("§0.3", "ModuleDependencyPinTest").forEach {
            assertTrue("branchbase-modules 技能里没有指向 $it", skill.contains(it))
        }
    }
}
