package com.branchbase.messages

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块边界的**源码扫描钉子**（M2 骨架）。
 *
 * 守的是 `docs/specs/modules-design.md` §0 第 3 条在消息模块上的落地：模块不 import 壳的任何类型、
 * 不碰 Android API / Compose、不出现实现符号 —— 取数实现一律由壳注入。
 *
 * **按字面量命中，注释里也不能出现**（KDoc 也算）：注释里写着被禁的符号名，下一次「照着注释抄」
 * 就会把它变成真的 import，而扫描钉子按字面量抓的就是这种。
 */
class MessageModuleBoundaryTest {

    private val sourceRoot = File("src/main/java")

    private fun ktFiles(): List<File> =
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun `模块源码里不出现实现符号`() {
        val forbidden = listOf("RustBridge", "SessionRepository", "SearchCacheManager", "Logger")
        val hits = ktFiles().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                forbidden.firstOrNull { line.contains(it) }?.let { "${file.name}:${index + 1} 含 `$it`" }
            }
        }
        assertTrue("模块里不许出现实现符号（注释也算）：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `模块不 import Android_Compose_与壳的包`() {
        val forbiddenImports = listOf("import android.", "import androidx.", "import com.branchbase.ui.")
        val hits = ktFiles().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val trimmed = line.trim()
                forbiddenImports.firstOrNull { trimmed.startsWith(it) }
                    ?.let { "${file.name}:${index + 1} $trimmed" }
            }
        }
        assertTrue("模块只依赖 :core-json，不碰 Android API / Compose / 壳的包：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `扫描根不是空的`() {
        // 路径写错时上面两条会「什么也没扫到」而假绿 —— 这一条保证它们真的扫到了文件。
        assertTrue("扫描根 src/main/java 下没有 Kotlin 文件", ktFiles().isNotEmpty())
    }
}
