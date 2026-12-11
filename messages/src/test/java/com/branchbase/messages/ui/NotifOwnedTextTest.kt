package com.branchbase.messages.ui

import com.branchbase.messages.NotifOwnedKey
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 独占键的**模块侧**钉子（versionCode 513 / M6；与 `:feature-browse` 的 `BrowseOwnedTextTest` 同一套）。
 *
 * 114 个独占键的字符串搬进了模块自己的 `res`，模块读自己的 `R`。两件事单测钉得住：
 *
 * 1. 每个独占键在映射表（`NotifTextResolve.kt`）里都有一行 `NotifOwnedKey.X -> R.string.x`
 *    —— 映射是穷尽 `when`（漏一个编译不过），但「映射到哪个资源」写错不会崩，
 *    只会让英文界面里冒出另一句话；按命名口径（枚举名小写 = 资源键）逐个对；
 * 2. 每个独占键的资源在模块的 `values` / `values-en` 里都存在、中英值不同（漏译 / 复制中文忘改），
 *    而且模块的 `res` 里**只有**这些键（共享键不许复制进来 —— 共享键只保留一份）。
 *
 * 资源 ID 本身在 JVM 单测里不可靠（库模块的 `R` 字段不是 final），所以这里按名字对 XML，不比 ID。
 */
class NotifOwnedTextTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `每个独占键在映射表里都有一行`() {
        val map = source("src/main/java/com/branchbase/messages/ui/NotifTextResolve.kt")
        val missing = NotifOwnedKey.entries
            .filterNot { map.contains("NotifOwnedKey.${it.name} -> R.string.${it.name.lowercase()}") }
            .map { it.name }
        assertTrue("映射表里缺这些独占键（或资源名与枚举名对不上）：$missing", missing.isEmpty())
    }

    @Test
    fun `模块 res 里只有独占键且中英都齐`() {
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun value(xml: String, name: String): String? =
            Regex("""<string name="$name"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)

        fun names(xml: String): Set<String> =
            Regex("""<string name="([a-z0-9_]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

        val owned = NotifOwnedKey.entries.map { it.name.lowercase() }.toSet()
        // 中英**本来就该一样**的两条（不是漏译）：`PR` 这个缩写两种语言都这么写；
        // 「工作流名 · 分支」是纯格式串，没有一个词要翻。其余键中英值必须不同。
        val languageNeutral = setOf("notif_type_short_pr", "notification_ci_title")
        val bad = mutableListOf<String>()
        owned.forEach { name ->
            val z = value(zh, name)
            val e = value(en, name)
            if (z == null) bad += "$name 在模块的 values/ 里不存在"
            if (e == null) bad += "$name 在模块的 values-en/ 里不存在"
            if (z != null && z == e && name !in languageNeutral) bad += "$name 中英值相同（八成漏译）"
        }
        listOf("values" to zh, "values-en" to en).forEach { (label, xml) ->
            val extra = names(xml) - owned
            if (extra.isNotEmpty()) bad += "模块的 $label/ 里有枚举之外的键：$extra"
        }
        assertTrue("模块 res 与独占键对不上：\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun `模块的页面文件不直接碰资源`() {
        // 读文案只有两个入口：`notifText(...)`（组合期）与 `strings.resolve(context, …)`（回调里）；
        // 别的文件再出现 `R.string.` 就是有人把资源直接写回了页面。
        val root = File("src/main/java/com/branchbase/messages")
        assertTrue("找不到模块源码目录：${root.absolutePath}", root.isDirectory)
        // 只看代码行：KDoc 里写着 `R.string.<键>` 是在解释分族判据，不是在引用资源。
        fun codeOf(file: File): String = file.readLines()
            .filterNot { line ->
                val t = line.trimStart()
                t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
            }
            .joinToString("\n")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "NotifTextResolve.kt" }
            .filter { codeOf(it).contains("R.string.") || codeOf(it).contains("R.plurals.") }
            .map { it.path }
            .toList()
        assertTrue("模块里除了 NotifTextResolve.kt 之外不许直接引用资源：$hits", hits.isEmpty())
    }
}
