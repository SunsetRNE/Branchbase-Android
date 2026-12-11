package com.branchbase.messages

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模块边界的**源码扫描钉子**（M2 骨架；M6 起按「逻辑层 / UI 层」分目录）。
 *
 * 守的是 `docs/specs/modules-design.md` §0 第 3 条在消息模块上的落地：模块不 import 壳的任何类型、
 * 不出现实现符号 —— 取数实现一律由壳注入。
 *
 * ## M6（versionCode 513）起的分层
 *
 * 页面搬进来之后，模块不再是一条规则管到底：
 *
 * | 规则 | 范围 |
 * |---|---|
 * | 不出现实现符号（`RustBridge` / `SessionRepository` / `SearchCacheManager` / `Logger`） | **全模块** |
 * | 不 import 壳的包（`com.branchbase.ui.`）、不 import 壳的 `R`（`com.branchbase.R`） | **全模块** |
 * | 不 import Android API / Compose（`android.` / `androidx.`） | **`ui/` 以外的逻辑层**（`ui/` 是 UI 层，Compose 与 `Context` / `Toast` / 剪贴板就在那里） |
 *
 * **按字面量命中，注释里也不能出现**（KDoc 也算）：注释里写着被禁的符号名，下一次「照着注释抄」
 * 就会把它变成真的 import，而扫描钉子按字面量抓的就是这种。
 */
class MessageModuleBoundaryTest {

    private val sourceRoot = File("src/main/java")

    /** UI 层（`com.branchbase.messages.ui`）：唯一允许碰 Android API / Compose 的目录。 */
    private val uiRoot = File("src/main/java/com/branchbase/messages/ui")

    private fun ktFiles(): List<File> =
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun hits(files: List<File>, forbidden: List<String>, onImport: Boolean): List<String> =
        files.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val text = if (onImport) line.trim() else line
                forbidden.firstOrNull { text.contains(it) }
                    ?.let { "${file.name}:${index + 1} ${line.trim()}" }
            }
        }

    @Test
    fun `模块源码里不出现实现符号`() {
        val forbidden = listOf("RustBridge", "SessionRepository", "SearchCacheManager", "Logger")
        val hits = hits(ktFiles(), forbidden, onImport = false)
        assertTrue("模块里不许出现实现符号（注释也算）：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `模块不 import 壳的包与壳的 R`() {
        val forbiddenImports = listOf("import com.branchbase.ui.", "import com.branchbase.R")
        val hits = hits(ktFiles(), forbiddenImports, onImport = true)
        assertTrue("模块不许 import 壳的包或壳的 R（独占字符串读模块自己的 R）：\n" + hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun `逻辑层不 import Android_Compose`() {
        val logicFiles = ktFiles().filterNot { it.path.startsWith(uiRoot.path + File.separator) }
        val forbiddenImports = listOf("import android.", "import androidx.")
        val hits = hits(logicFiles, forbiddenImports, onImport = true)
        assertTrue(
            "逻辑层（ui/ 以外）只依赖 :core-json，不碰 Android API / Compose：\n" + hits.joinToString("\n"),
            hits.isEmpty(),
        )
    }

    @Test
    fun `扫描根不是空的`() {
        // 路径写错时上面几条会「什么也没扫到」而假绿 —— 这一条保证它们真的扫到了文件，
        // 并且 UI 层确实存在（它被排除在「逻辑层」之外，写错路径就等于把它当逻辑层扫）。
        assertTrue("扫描根 src/main/java 下没有 Kotlin 文件", ktFiles().isNotEmpty())
        assertTrue("找不到 UI 层目录：${uiRoot.absolutePath}", uiRoot.isDirectory)
        assertTrue("UI 层目录下没有 Kotlin 文件", uiRoot.walkTopDown().any { it.isFile && it.extension == "kt" })
    }
}
