package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「父类构造期间就被调到的回调」的结构性钉子（versionCode 736，源码级）。
 *
 * 735 的包在真机上一点「编辑」就闪退：`TextView` 的构造函数里会 `setText("")`，这会触发一次选区变化，
 * `CodeEditText` 覆写的 `onSelectionChanged` / `onTextChanged` 那时就被调到了；而 Kotlin 的字段初始化
 * 排在父类构造之后，回调里用到的 `bracketSpans` 还是 null。
 *
 * JVM 单测不实例化 Android View，这类问题只能钉在源码上：凡是会在父类构造期间被调到的回调，
 * 它碰到的字段必须经得起「还没初始化」。
 */
class EditorConstructorSafetyTest {

    private fun source(name: String): String {
        val file = File("src/main/java/com/branchbase/editor/$name")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `括号配对的容器可空并在开头早退`() {
        val edit = source("CodeEditText.kt")
        assertTrue(
            "bracketSpans 必须可空：父类构造期间它还是 null",
            edit.contains("private var bracketSpans: ArrayList<BackgroundColorSpan>? = null"),
        )
        assertTrue(
            "updateBracketHighlight 必须在碰任何东西之前先判空早退",
            edit.contains("val spans = bracketSpans ?: return"),
        )
    }

    @Test
    fun `父类构造期间会触发的回调不碰还没初始化的字段`() {
        val edit = source("CodeEditText.kt")
        // 这两个回调在 TextView 的构造函数里就会被调到
        listOf("override fun onSelectionChanged", "override fun onTextChanged").forEach {
            assertTrue("CodeEditText 应覆写 $it（钉住这条前提）", edit.contains(it))
        }
        // 本类的私有字段逐个过一遍：父类构造期间，引用类型的字段都还是 null
        val declared = Regex("""^\s+private (?:val|var) (\w+)\s*(?::\s*([\w<>?.]+))?\s*=\s*(.+)$""", RegexOption.MULTILINE)
            .findAll(edit)
            .map { Triple(it.groupValues[1], it.groupValues[2], it.groupValues[3].trim()) }
            .toList()
        assertTrue("应扫到本类的私有字段（实际 ${declared.size} 个）", declared.size >= 4)
        assertTrue("应扫到 bracketSpans 的声明", declared.any { it.first == "bracketSpans" })
        declared.forEach { (name, type, initializer) ->
            val safe = when {
                // 写了类型：基本类型天生是 0 / false；可空类型要靠早退
                type.isNotEmpty() -> type.endsWith("?") || type in PRIMITIVE_TYPES
                // 没写类型：初始化式是小写开头（字面量）就是基本类型；大写开头的是对象
                else -> initializer.first().isLowerCase() || name in USED_ONLY_AFTER_CONSTRUCTION
            }
            assertTrue(
                "$name（$type = $initializer）在父类构造期间还是 null：它要么声明成可空并早退，要么只能用在触摸 / 绘制里",
                safe,
            )
        }
    }

    private companion object {
        val PRIMITIVE_TYPES = setOf("Boolean", "Int", "Long", "Float")

        /** 只在 `onTouchEvent`（含它调用的 `dragScroll`）/ `computeScroll` 里用，构造期间不会被调到。 */
        val USED_ONLY_AFTER_CONSTRUCTION = setOf("flingScroller", "dragGuard")
    }
}
