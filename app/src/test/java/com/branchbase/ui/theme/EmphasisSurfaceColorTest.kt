package com.branchbase.ui.theme

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 深色下「白字压在强调底上」的钉子（issue #3 P1-10 的 `Color.White` 部分）。
 *
 * ## 现场
 *
 * 两处页内浮层（消息页「撤销」条、文件查看器的状态条）用 `Primer.Gray900` 当底、
 * `Color.White` 当字。`Gray900` 是**强调填充**：浅色下是 `#17181C`（白字 16:1），
 * 深色下按语义**翻转为 `#E6EDF3`** —— 同一处白色文字在深色下对比度约 **1.1:1**，
 * 等于「浮层上只有一片白」。这不是配色偏好，是反色角色用错。
 *
 * 修法：底仍是强调底，字改 `Primer.OnEmphasis`（与底成对翻转）；浮层上的动作色另有一个
 * `Primer.InverseAccent`（浅色 `#2188FF` / 深色 `#0550AE`），因为 `accent` / `link` 任何
 * 一个都只有一边过 AA。
 *
 * 同时钉住「白色当底色」的两处：登录页进度格与任务页筛选 chip —— 深色下会变成一块白斑。
 */
class EmphasisSurfaceColorTest {

    private val ui = "src/main/java/com/branchbase/ui"

    /**
     * B1（versionCode 435）起色板搬进了 `:theme-api`（B7c 起 Kotlin 包名收敛到
     * `com.branchbase.theme`），源码钉子改读模块源码；单测工作目录仍是 app 模块根。
     */
    private val palettePath = "../theme-api/src/main/java/com/branchbase/theme/ThemePalette.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    // ── 一、反色动作角色必须成对存在，且两边都过 AA ──────────────────────

    @Test
    fun `浮层动作角色在两套板下都过 AA`() {
        val src = source(palettePath)
        assertTrue("ThemePalette 必须声明 inverseAccent", src.contains("val inverseAccent: Color"))
        listOf("LightPrimerPalette", "DarkPrimerPalette").forEach { name ->
            val seg = paletteOf(src, name)
            val bg = seg["inverseSurface"]
            val fg = seg["inverseAccent"]
            assertTrue("$name 缺 inverseSurface / inverseAccent", bg != null && fg != null)
            val r = ratio(fg!!, bg!!)
            assertTrue("$name 的 inverseAccent 压 inverseSurface 只有 %.2f，低于 4.5".format(r), r >= 4.5)
        }
    }

    @Test
    fun `强调底上的字必须成对反色`() {
        val notify = source("../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt")
        assertTrue(
            "消息页撤销条的字必须用 Primer.OnEmphasis（白色压 Gray900 在深色下不可见）",
            Regex("color = Primer\\.Gray900[\\s\\S]{0,800}?color = Primer\\.OnEmphasis").containsMatchIn(notify),
        )
        assertTrue(
            "撤销动作要用 Primer.InverseAccent（Blue400 在浅底上只有 3.4）",
            notify.contains("color = Primer.InverseAccent"),
        )

        // B6e（versionCode 461）起文件查看器的结果条搬进了 :feature-browse 的 FileViewerReadOnly.kt
        val viewer = source("../feature-browse/src/main/java/com/branchbase/ui/repository/FileViewerReadOnly.kt")
        assertTrue(
            "文件查看器的状态条字必须用 Primer.OnEmphasis",
            Regex("color = Primer\\.Gray900[\\s\\S]{0,800}?color = Primer\\.OnEmphasis").containsMatchIn(viewer),
        )

        // B5a（versionCode 454）起 Issue 详情的只读渲染搬进了 :feature-browse（IssueDetailContent.kt）
        val issue = source("../feature-browse/src/main/java/com/branchbase/ui/repository/IssueDetailContent.kt")
        assertTrue(
            "Issue 筛选 chip 的选中字必须用 Primer.OnEmphasis（底是 Gray900）",
            issue.contains("on = Primer.OnEmphasis"),
        )
    }

    // ── 二、白色不许再当「主题表面」 ────────────────────────────────────

    @Test
    fun `白色不再当底色`() {
        listOf("$ui/auth/LoginScreens.kt", "$ui/task/TaskScreen.kt").forEach { path ->
            val src = source(path)
            assertFalse(
                "$path 里有 background(Color.White)：深色下是一块白斑，请用 Primer 表面角色",
                src.contains("background(Color.White)"),
            )
        }
    }

    // ── 工具：从色板源码里取角色值 + WCAG 对比度 ────────────────────────

    private fun paletteOf(src: String, name: String): Map<String, Int> {
        val from = src.indexOf("val $name")
        assertTrue("$palettePath 里找不到 $name", from >= 0)
        val to = src.indexOf("val ", from + 1)
        val seg = src.substring(from, if (to < 0) src.length else to)
        val out = mutableMapOf<String, Int>()
        Regex("(\\w+) = Color\\(0xFF([0-9A-Fa-f]{6})\\)").findAll(seg).forEach { m ->
            out[m.groupValues[1]] = m.groupValues[2].toInt(16)
        }
        return out
    }

    private fun luminance(rgb: Int): Double {
        fun ch(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    private fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
