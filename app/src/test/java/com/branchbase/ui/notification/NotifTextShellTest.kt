package com.branchbase.ui.notification

import com.branchbase.R
import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifReason
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳映射的钉子（versionCode 513 / M6；形状照 `browse/BrowseTextShellTest`）：
 * 模块的 [NotifTextKey] / [NotifPluralKey] → `:app` 的 `R.string` / `R.plurals`。
 *
 * 映射是穷尽的 `when`（漏一个共享键编译不过），但「映射到哪个资源」仍可能写错 —— 写错不会崩，
 * 只会让英文界面里冒出另一句话。所以这里钉四件事：
 *
 * 1. 每个共享键都映射到非 0 资源，且**没有两个 key 映射到同一资源**（复制粘贴漏改）；
 * 2. 每个共享键按命名口径（枚举名小写 = 资源键）在 `values` 与 `values-en` 里都存在、中英值不同
 *    （漏译 / 复制中文忘改）；
 * 3. 每个复数键映射到 `R.plurals` 且中英两边都齐；
 * 4. **独占键既不由壳映射、也不留在 `:app` 的 `res` 里**（它们的字符串搬进了模块自己的 `res` ——
 *    壳表里没有、`:app` 的两份 `strings.xml` 里也没有，不许留两套），模块的两份里都在。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class NotifTextShellTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    @Test
    fun `每个共享键都映射到非零且互不重复的资源`() {
        val seen = mutableMapOf<Int, NotifTextKey>()
        val duplicated = mutableListOf<String>()
        NotifTextKey.entries.forEach { key ->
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

        // 命名口径：枚举名小写 = 资源键（ACTION_RETRY → action_retry）
        val bad = mutableListOf<String>()
        NotifTextKey.entries.forEach { key ->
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
    fun `每个复数键都映射到 R_plurals 且中英两边都齐`() {
        val shell = source("src/main/java/com/branchbase/ui/notification/NotifTextShell.kt")
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun quantities(xml: String, name: String): String? =
            Regex("""<plurals name="$name"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.replace(Regex("""\s+"""), " ")

        val bad = mutableListOf<String>()
        NotifPluralKey.entries.forEach { key ->
            val name = key.name.lowercase()
            if (!shell.contains("NotifPluralKey.${key.name} -> R.plurals.$name")) {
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
    fun `独占键不由壳映射也不留在 app 的 res 里`() {
        val shell = source("src/main/java/com/branchbase/ui/notification/NotifTextShell.kt")
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")
        val modZh = source("../messages/src/main/res/values/strings.xml")
        val modEn = source("../messages/src/main/res/values-en/strings.xml")

        val bad = mutableListOf<String>()
        NotifOwnedKey.entries.forEach { key ->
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

    // ── 原因标签：首页「为什么找你」与消息页行上的原因标签共用同一组共享键 ──

    @Test
    fun `每个原因 key 都有文案资源`() {
        NotifReason.entries.forEach { reason ->
            assertFalse("${reason.name} 没有映射到文案资源", reasonLabelResOf(reason) == 0)
        }
        // 五个「要我动手」的原因各有各的文案，不许串
        listOf(
            NotifReason.MENTION to R.string.notif_reason_mention,
            NotifReason.TEAM_MENTION to R.string.notif_reason_team_mention,
            NotifReason.REVIEW_REQUESTED to R.string.notif_reason_review_requested,
            NotifReason.ASSIGN to R.string.notif_reason_assign,
            NotifReason.SECURITY_ALERT to R.string.notif_reason_security_alert,
        ).forEach { (reason, res) -> assertEquals(reason.name, res, reasonLabelResOf(reason)) }
    }

    @Test
    fun `认不出的 reason 与 manual 沿用订阅那句`() {
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("subscribed"))
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("manual"))
        assertEquals(R.string.notif_reason_subscribed, reasonLabelResOf("future_reason"))
        // 原始字符串入口（首页「为什么找你」）与消息页的 key 读的是同一组资源
        assertEquals(R.string.notif_reason_review_requested, reasonLabelResOf("review_requested"))
    }
}
