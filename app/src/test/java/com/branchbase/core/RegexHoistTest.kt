package com.branchbase.core

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 420（M2 415 重组与后台唤醒）的源码钉子：**正则常量必须在顶层声明**。
 *
 * 现场（review #4 P1-8 / P1-9）：`NotificationPreviewLoader.previewText` 每条预览都要重建
 * 15 个 `Regex`，`NotificationModels.extractNumber/extractSha` 解析每条通知各重建 2 个 ——
 * 首屏 50–200 条通知就是几百次正则编译，全部落在「进入消息页」的那一帧上。
 * 报错方式？没有：只是慢。所以和 `CacheIoSourceTest` 一样用源码扫描钉住。
 *
 * 规则：非注释代码里出现 `Regex(`，只允许是**声明形式** `[private|internal|public] val X = Regex(`；
 * 函数体里 `t.replace(Regex(...))`、`Regex(...).find(...)` 一律算回归。
 * 参数是动态字符串（依赖输入）时也请先声明成顶层 val 并在注释里写明来源 —— 编译仍只发生一次。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class RegexHoistTest {

    private val sourceRoot = File("src/main/java/com/branchbase")

    /** 扫描根：`:app` + `:core-json` + `:feature-browse`（versionCode 445 起后两者也有解析代码）+ `:messages`（510 起）。 */
    private val scanRoots = listOf(
        sourceRoot,
        File("../core-json/src/main/java/com/branchbase"),
        File("../feature-browse/src/main/java/com/branchbase"),
        File("../messages/src/main/java/com/branchbase"),
    )

    /** 去掉 Kotlin 注释（同时跳过字符串字面量，避免把字符串里的 `//` 当注释）。 */
    private fun stripComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c == '/' && src.startsWith("//", i) -> while (i < src.length && src[i] != '\n') i++
                c == '/' && src.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < src.length && depth > 0) {
                        when {
                            src.startsWith("/*", i) -> { depth++; i += 2 }
                            src.startsWith("*/", i) -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                }
                c == '"' -> {
                    out.append(c)
                    i++
                    // 三引号字符串要按三引号收尾，否则里面的引号会把状态搅乱
                    if (src.startsWith("\"\"", i)) {
                        out.append("\"\"")
                        i += 2
                    }
                    while (i < src.length) {
                        if (src[i] == '\\') {
                            out.append(src[i]); i++
                            if (i < src.length) { out.append(src[i]); i++ }
                            continue
                        }
                        if (src[i] == '"') break
                        out.append(src[i]); i++
                    }
                    if (i < src.length) { out.append(src[i]); i++ }
                }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    private val declaration = Regex("""^\s*(private |internal |public )?val [A-Za-z0-9_]+ = Regex\(""")

    /**
     * 模式串**编译期不存在**的文件：那里的正则只能由运行时读到的文本拼出来，提不到顶层。
     *
     * - `LocalIgnore.kt`：模式来自磁盘上的 `.gitignore`。规则按「文件 + 修改时间 + 长度」缓存，
     *   每个文件每个版本只编译一次（见 `LocalTree.kt` 的 `ignoreRulesOf`）。
     */
    private val dynamicPatternFiles = setOf("ui/repository/LocalIgnore.kt")

    @Test
    fun `正则常量在顶层声明，不在函数体里重建`() {
        val offenders = mutableListOf<String>()
        scanRoots
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" } }
            .sortedBy { it.path }
            .forEach { file ->
                if (dynamicPatternFiles.any { file.path.replace('\\', '/').endsWith(it) }) return@forEach
                val lines = stripComments(file.readText()).lines()
                lines.forEachIndexed { index, line ->
                    if (!line.contains("Regex(")) return@forEachIndexed
                    if (declaration.containsMatchIn(line)) return@forEachIndexed
                    offenders += "${file.relativeTo(File("."))}:${index + 1}: ${line.trim()}"
                }
            }
        assertTrue(
            "这些正则仍在函数体 / 表达式里每调用一次编译一次，请在文件顶层声明为 private val：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `通知预览与通知解析的正则已提到顶层`() {
        // M3：预览加载器与通知解析搬进了 `:messages`（`preview` / `model` 两个包）
        val preview = File("../messages/src/main/java/com/branchbase/messages/preview/NotificationPreviewLoader.kt")
        val models = File("../messages/src/main/java/com/branchbase/messages/model/Notification.kt")
        for (file in listOf(preview, models)) {
            assertTrue("找不到源码：$file", file.isFile)
        }
        // 折叠规则的主入口里不应再出现 Regex( 构造
        val previewText = preview.readText().substringAfter("fun previewText(").substringBefore("\n}")
        assertTrue(
            "previewText 里又出现 Regex( 构造了（应引用顶层 val）",
            !stripComments(previewText).contains("Regex("),
        )
        val modelsSource = stripComments(models.readText())
        assertTrue(
            "extractNumber/extractSha 又内联编译正则了",
            modelsSource.contains("SUBJECT_NUMBER.find(url)") && modelsSource.contains("SUBJECT_SHA.find(url)"),
        )
    }
}
