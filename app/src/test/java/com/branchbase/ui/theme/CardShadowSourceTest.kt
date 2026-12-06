package com.branchbase.ui.theme

import com.branchbase.uikit.theme.CardShadowLevel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四参数底线的**源码钉子**：`Modifier.shadow(` 在全 App 归零。
 *
 * 为什么钉源码而不是只钉运行期：`shadow(elevation)` 是合法的 Compose API，
 * 编译器不会拦；它的问题不是崩溃，而是**静默地绕过四参数**（偏移/模糊/扩散/颜色
 * 又交回 Skia 的一个数）。这类「能编译、能跑、只是慢慢把设计底线磨掉」的写法，
 * 只能靠扫源码拦住 —— 与 `I18nUiTextTest` 钉「组合体外的中文字面量」同一个理由。
 *
 * 放行只有一条通道：在那一行写 `shadow-bypass: 理由`。目前全仓用量为 0；
 * 一旦出现，review 时先问「为什么它不能选档位」。
 */
class CardShadowSourceTest {

    /**
     * 单元测试的工作目录是模块目录（`app/`），与 `I18nUiTextTest` 的 `src/main/res/…` 一致。
     *
     * B2b 起阴影引擎（`CardShadow.kt` / `CardShadowModifier.kt`）搬进 `:ui-kit`，**两个根都要扫**：
     * 只扫 `app/` 的话 `Modifier.shadow(` 与第二种模糊语义在 `:ui-kit` 里就没人拦了，
     * 而「模糊只有一个出口」这条断言会直接变成「一个都没有」。
     */
    private val sourceRoots: List<File> = listOf(
        File("src/main/java"),
        File("../ui-kit/src/main/java"),
    )

    private fun kotlinSources(): List<File> =
        sourceRoots
            .filter { it.isDirectory }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }

    /** 去掉注释后的源码：注释里写 `Modifier.shadow` 是在解释「为什么不用它」，不能算违规。 */
    private fun stripComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        var inBlock = false
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else ' '
            when {
                inBlock -> if (c == '*' && next == '/') { inBlock = false; i += 2 } else i++
                c == '/' && next == '*' -> { inBlock = true; i += 2 }
                c == '/' && next == '/' -> {
                    while (i < src.length && src[i] != '\n') i++
                }
                c == '"' -> {
                    // 字符串字面量里的 // 不是注释
                    out.append(c); i++
                    while (i < src.length && src[i] != '"') {
                        if (src[i] == '\\' && i + 1 < src.length) { out.append(src[i]); i++ }
                        out.append(src[i]); i++
                    }
                    if (i < src.length) { out.append(src[i]); i++ }
                }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    @Test
    fun `全仓不再直接调用 Modifier shadow`() {
        assertTrue(
            "找不到源码目录：${sourceRoots.joinToString { it.absolutePath }}",
            sourceRoots.all { it.isDirectory },
        )
        val offenders = mutableListOf<String>()
        kotlinSources().forEach { file ->
            val code = stripComments(file.readText())
            code.lineSequence().forEachIndexed { index, line ->
                // 连「裸 shadow(」一起抓：`logCardSurface` 那种写法省了接收者的点，
                // 只扫 `.shadow(` 会漏掉它（真漏过一次）。
                val bare = Regex("(?<!card)shadow\\(").containsMatchIn(line)
                if (bare && !line.contains("shadow-bypass:")) {
                    offenders += "${file.path}:${index + 1}  ${line.trim()}"
                }
            }
        }
        assertEquals(
            "阴影必须走 CardShadowLevel 档位（见 docs/specs/card-shadow-baseline.md）；" +
                "确有必要绕过的，在该行写 `shadow-bypass: 理由`。违规点：\n" +
                offenders.joinToString("\n"),
            emptyList<String>(),
            offenders,
        )
    }

    @Test
    fun `模糊只有一个出口`() {
        // BlurMaskFilter 只在引擎里出现：别的地方自己糊一遍，就会出现第二种模糊语义。
        val files = kotlinSources().filter { it.readText().contains("BlurMaskFilter") }
        assertEquals(
            "BlurMaskFilter 只允许出现在 engine 里，实际出现在：${files.map { it.path }}",
            listOf("CardShadowModifier.kt"),
            files.map { it.name }.sorted(),
        )
    }

    @Test
    fun `档位表的每一档都在设计文档里有一行`() {
        // 防止「加了档位、忘了写底线文档」：文档是这套规则对外的唯一入口。
        val doc = sequenceOf(
            File("../docs/specs/card-shadow-baseline.md"),
            File("docs/specs/card-shadow-baseline.md"),
        ).firstOrNull { it.isFile }
        assertTrue("找不到 docs/specs/card-shadow-baseline.md（工作目录 ${File(".").absolutePath}）", doc != null)
        val text = doc!!.readText()
        CardShadowLevel.entries.forEach { level ->
            assertTrue(
                "文档缺档位 $level 的那一行（档位表必须与 CardShadowLevel 同步）",
                text.contains(level.name),
            )
        }
    }
}
