package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `TintRole` 两个映射（`color()` / `textColor()`）的对比度钉子（489）。
 *
 * ## 为什么有这个文件
 *
 * `TintRole.kt` 的 KDoc 一直写着「实测（`TintRoleContrastTest`，阈值 4.5 / 图形 3.0，浅深两套都跑）」，
 * 但仓库里**从来没有这个测试** —— 注释指向一个不存在的文件，而那组数字是整张 `textColor()` 映射表的依据：
 * 色板一改就悄悄失效。489 把它补成真的，并按可复算的口径更正了 KDoc 里的数字。
 *
 * ## 口径（全部解析源码，不硬编码映射）
 *
 * - 色板：`ThemePalette.kt` 的 `LightPrimerPalette` / `DarkPrimerPalette`（只取顶层 `Color(0xFF…)` 字段）；
 * - 门面：`Color.kt` 里 `Primer.X` → `LocalPrimerPalette.current.<角色>`（所以映射表改名 / 换角色，这里自动跟）；
 * - 角色表：`TintRole.kt` 的 `fun TintRole.color()` / `fun TintRole.textColor()` 两个 `when`；
 * - 对比度：WCAG 2.x 相对亮度；「12% 底」= 该色 × 12% 叠在 `canvas` 上（与 `TintChip` 的 `ChipTintAlpha` 同一算法）。
 *
 * ## 钉住的三条（浅深两套都跑）
 *
 * 1. 两个 `when` **覆盖全部枚举项**（新增角色不许漏映射）；
 * 2. **文字**：`textColor()` 压 `canvas` ≥ **4.5**（WCAG AA 正文）；
 * 3. **图形**：`color()`（填充色，当图标 / 圆点 / 进度条）压 `canvas` ≥ **3.0**（WCAG 1.4.11 非文本对比度）。
 *
 * 「压自己的 12% 底」**不钉**：那是 `textColor()` 存在的理由（填充色压上去过不了 AA），
 * 不是要守住的目标 —— 把填充色调深到过 AA 会让品牌色与危险色分不开。
 * 实测值抄录在 `TintRole.kt` 的 KDoc 表里；其中浅色下 `LINK` / `SUCCESS` / `NEUTRAL_SUBTLE` 的
 * `textColor()` 压自己 12% 底只有 4.38 / 4.30 / 4.39（低于 4.5），已在那边登记为**待裁决**。
 */
class TintRoleContrastTest {

    private val themeApiDir = "../theme-api/src/main/java/com/branchbase/theme"
    private val palettePath = "$themeApiDir/ThemePalette.kt"
    private val colorPath = "$themeApiDir/Color.kt"
    private val tintRolePath = "$themeApiDir/TintRole.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** `enum class TintRole { … }` 的全部枚举项（只认「四个空格 + 全大写标识符 + 可选逗号」的行）。 */
    private fun roles(): List<String> {
        val src = source(tintRolePath)
        val from = src.indexOf("enum class TintRole")
        assertTrue("TintRole.kt 里找不到 enum class TintRole", from >= 0)
        val to = src.indexOf("}", from)
        val roles = Regex("^\\s{4}([A-Z][A-Z_]*),?$", RegexOption.MULTILINE)
            .findAll(src.substring(from, to))
            .map { it.groupValues[1] }
            .toList()
        assertTrue("解析不出任何 TintRole 枚举项（正则或缩进变了）", roles.isNotEmpty())
        return roles
    }

    /** `fun TintRole.<fn>` 那个 `when` 的分支：角色 → `Primer.X`。 */
    private fun mapping(fn: String): Map<String, String> {
        val src = source(tintRolePath)
        val from = src.indexOf("fun TintRole.$fn")
        assertTrue("TintRole.kt 里找不到 fun TintRole.$fn", from >= 0)
        val to = src.indexOf("\n}", from)
        return Regex("TintRole\\.(\\w+) -> Primer\\.(\\w+)")
            .findAll(src.substring(from, to))
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** `Primer.X` → 色板角色名（解析 `Color.kt`；固定色值如 `Gray000` 不在表里，映射表也没用它）。 */
    private fun primerRoles(): Map<String, String> =
        Regex("val (\\w+): Color[^\\n]*?LocalPrimerPalette\\.current\\.(\\w+)")
            .findAll(source(colorPath))
            .associate { it.groupValues[1] to it.groupValues[2] }

    /** 从 `LightPrimerPalette` / `DarkPrimerPalette` 里取出 `角色名 → RGB`（不取嵌套的 code / contribution）。 */
    private fun paletteBetween(startMarker: String, endMarker: String): Map<String, Int> {
        val src = source(palettePath)
        val from = src.indexOf(startMarker)
        assertTrue("$palettePath 里找不到 $startMarker", from >= 0)
        val to = src.indexOf(endMarker, from + 1)
        val seg = src.substring(from, if (to < 0) src.length else to)
        val out = mutableMapOf<String, Int>()
        var inNested = false
        seg.lines().forEach { line ->
            if (Regex("(code|contribution) = \\w+Palette\\(").containsMatchIn(line)) { inNested = true; return@forEach }
            if (inNested) {
                if (line.trim() in setOf("),", ")")) inNested = false
                return@forEach
            }
            Regex("(\\w+) = Color\\(0xFF([0-9A-Fa-f]{6})\\)").find(line)?.let { m ->
                out[m.groupValues[1]] = m.groupValues[2].toInt(16)
            }
        }
        return out
    }

    private fun lightPalette(): Map<String, Int> = paletteBetween("val LightPrimerPalette", "val DarkPrimerPalette")
    private fun darkPalette(): Map<String, Int> = paletteBetween("val DarkPrimerPalette", "\u0000-never-matches")

    /** WCAG 相对亮度。 */
    private fun luminance(rgb: Int): Double {
        fun ch(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    /** WCAG 对比度。 */
    private fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun resolve(palette: Map<String, Int>, primer: Map<String, String>, name: String): Int {
        val role = primer[name]
        assertTrue("Color.kt 里 Primer.$name 不是色板角色（映射表却用了它）", role != null)
        val value = palette[role!!]
        assertTrue("色板里缺角色 $role（Primer.$name）", value != null)
        return value!!
    }

    // ── 一、两个 when 覆盖全部枚举项 ────────────────────────────────────────

    @Test
    fun `color 与 textColor 覆盖全部 TintRole 枚举项`() {
        val roles = roles()
        listOf("color()" to mapping("color()"), "textColor()" to mapping("textColor()")).forEach { (fn, map) ->
            val missing = roles.filter { it !in map }
            assertTrue(
                "TintRole.$fn 漏了这些角色：$missing（新增枚举项时两个 when 都要补）",
                missing.isEmpty(),
            )
        }
    }

    // ── 二、文字角色压页面底过 AA（4.5） ───────────────────────────────────

    @Test
    fun `textColor 压 canvas 在浅深两套都过 AA`() {
        val primer = primerRoles()
        val text = mapping("textColor()")
        listOf("浅色" to lightPalette(), "深色" to darkPalette()).forEach { (mode, palette) ->
            val canvas = palette["canvas"]
            assertTrue("$mode 板缺角色：canvas", canvas != null)
            roles().forEach { role ->
                val name = text[role]
                assertTrue("textColor() 里没有 $role", name != null)
                val rgb = resolve(palette, primer, name!!)
                val r = ratio(rgb, canvas!!)
                assertTrue(
                    "$mode 下 $role 的 textColor（Primer.$name）压 canvas 只有 %.2f，低于 4.5".format(r),
                    r >= 4.5,
                )
            }
        }
    }

    // ── 三、填充色当图形压页面底过 3:1（1.4.11） ───────────────────────────

    @Test
    fun `color 压 canvas 在浅深两套都过 3 比 1`() {
        val primer = primerRoles()
        val fill = mapping("color()")
        listOf("浅色" to lightPalette(), "深色" to darkPalette()).forEach { (mode, palette) ->
            val canvas = palette["canvas"]
            assertTrue("$mode 板缺角色：canvas", canvas != null)
            roles().forEach { role ->
                val name = fill[role]
                assertTrue("color() 里没有 $role", name != null)
                val rgb = resolve(palette, primer, name!!)
                val r = ratio(rgb, canvas!!)
                assertTrue(
                    "$mode 下 $role 的填充色（Primer.$name）压 canvas 只有 %.2f，低于 3.0（图标 / 圆点 / 进度条要过 1.4.11）".format(r),
                    r >= 3.0,
                )
            }
        }
    }
}
