package com.branchbase.browse

import com.branchbase.uikit.LocalizedText
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳映射的钉子（versionCode 445 / D6 裁决 ①；B5c / versionCode 456 起只管**共享键**）：
 * 模块的 [BrowseTextKey] → `:app` 的 `R.string`。
 *
 * 映射是穷尽的 `when`（漏一个共享键编译不过），但「映射到哪个资源」仍可能写错 —— 写错不会崩，
 * 只会让英文界面里冒出另一句话。所以这里钉四件事：
 *
 * 1. 每个共享键都映射到非 0 资源，且**没有两个 key 映射到同一资源**（复制粘贴漏改）；
 * 2. 每个共享键按命名口径（枚举名小写 = 资源键）在 `values` 与 `values-en` 里都存在、中英值不同
 *    （漏译 / 复制中文忘改）；
 * 3. [BrowseText.toLocalizedText] 的嵌套参数递归转换（参数里嵌另一句模块文案）；
 * 4. **独占键不再由壳映射**（B5c）：它们的字符串搬进了模块自己的 `res` ——
 *    壳表里没有、`:app` 的两份 `strings.xml` 里也没有（不许留两套），模块的两份里都在。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class BrowseTextShellTest {

    private fun source(path: String) = File(path).readText()

    @Test
    fun `每个共享键都映射到非零且互不重复的资源`() {
        val seen = mutableMapOf<Int, BrowseTextKey>()
        val duplicated = mutableListOf<String>()
        BrowseTextKey.entries.forEach { key ->
            val res = key.res()
            assertTrue("$key 映射到了 0（没有资源）", res != 0)
            seen.put(res, key)?.let { other -> duplicated += "$key 与 $other 映射到同一资源 $res" }
        }
        assertTrue("映射表里有重复：\n" + duplicated.joinToString("\n"), duplicated.isEmpty())
    }

    @Test
    fun `每个共享键的资源在中英两边都存在且值不同`() {
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun value(xml: String, name: String): String? =
            Regex("""<string name="$name"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)

        // 命名口径：枚举名小写 = 资源键（SEARCH_ERROR_RAW → search_error_raw）
        val bad = mutableListOf<String>()
        BrowseTextKey.entries.forEach { key ->
            val name = key.name.lowercase()
            val z = value(zh, name)
            val e = value(en, name)
            if (z == null) bad += "$key → $name 在 values/ 里不存在"
            if (e == null) bad += "$key → $name 在 values-en/ 里不存在"
            if (z != null && z == e) bad += "$key → $name 中英值相同（八成漏译）"
        }
        assertTrue("映射与资源对不上：\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun `嵌套参数递归转成 LocalizedText`() {
        // B6c（versionCode 459）起 `RESULT_COUNT_PARTIAL` 转成独占键（壳不再映射），
        // 所以这条改用两个仍是**共享**的键（分页失败那句里嵌「重试」）；断言结构不变。
        val text = BrowseText(
            BrowseTextKey.LIST_LOAD_MORE_FAILED,
            listOf(30, 1200L, BrowseText(BrowseTextKey.ACTION_RETRY)),
        )
        val localized = text.toLocalizedText()
        assertEquals(BrowseTextKey.LIST_LOAD_MORE_FAILED.res(), localized.res)
        assertEquals(3, localized.args.size)
        assertEquals(30, localized.args[0] as Int)
        assertEquals(1200L, localized.args[1] as Long)
        val unit = localized.args[2] as LocalizedText
        assertEquals(BrowseTextKey.ACTION_RETRY.res(), unit.res)
        assertFalse("单位不该被拍平成字符串", localized.args[2] is String)
    }

    @Test
    fun `每个复数键都映射到 R_plurals 且中英两边都齐`() {
        val shell = source("src/main/java/com/branchbase/browse/BrowseTextShell.kt")
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun quantities(xml: String, name: String): String? =
            Regex("""<plurals name="$name"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")

        // 命名口径同共享键：枚举名小写 = 资源键（LABEL_COMMIT_COUNT → label_commit_count）
        val bad = mutableListOf<String>()
        BrowsePluralKey.entries.forEach { key ->
            val name = key.name.lowercase()
            if (!shell.contains("BrowsePluralKey.${key.name} -> R.plurals.$name")) {
                bad += "$key → $name 没有映射到 R.plurals.$name"
            }
            val z = quantities(zh, name)
            val e = quantities(en, name)
            if (z == null) bad += "$key → $name 在 values/ 里不存在"
            if (e == null) bad += "$key → $name 在 values-en/ 里不存在"
            if (z != null && z == e) bad += "$key → $name 中英值相同（八成漏译）"
        }
        assertTrue("复数键的映射与资源对不上：\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun `独占键不再由壳映射也不留在 app 的 res 里`() {
        val shell = source("src/main/java/com/branchbase/browse/BrowseTextShell.kt")
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")
        val modZh = source("../feature-browse/src/main/res/values/strings.xml")
        val modEn = source("../feature-browse/src/main/res/values-en/strings.xml")

        val bad = mutableListOf<String>()
        BrowseOwnedKey.entries.forEach { key ->
            val name = key.name.lowercase()
            // 按整词比：独占键名可能是某个共享键名的前缀（`action_copy` / `action_copy_link`）
            if (Regex("""R\.string\.$name\b""").containsMatchIn(shell)) {
                bad += "$key → $name 还在壳映射表里（独占键该由模块读自己的 R）"
            }
            if (zh.contains("name=\"$name\"")) bad += "$key → $name 还留在 :app 的 values/ 里（不许留两套 strings.xml）"
            if (en.contains("name=\"$name\"")) bad += "$key → $name 还留在 :app 的 values-en/ 里"
            if (!modZh.contains("name=\"$name\"")) bad += "$key → $name 不在模块的 values/ 里"
            if (!modEn.contains("name=\"$name\"")) bad += "$key → $name 不在模块的 values-en/ 里"
        }
        assertTrue("独占键的归属不对：\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
