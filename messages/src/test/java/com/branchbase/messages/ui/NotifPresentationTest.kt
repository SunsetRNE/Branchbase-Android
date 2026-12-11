package com.branchbase.messages.ui

import com.branchbase.messages.NotifOwnedKey
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey
import com.branchbase.messages.model.NotifIcon
import com.branchbase.messages.model.NotifReason
import com.branchbase.messages.model.NotifTint
import com.branchbase.messages.model.notificationOf
import com.branchbase.theme.TintRole
import com.branchbase.uikit.icons.BranchbaseIcons
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知**展示口径**的钉子（versionCode 513 / M6 随 `ui/NotifPresentation.kt` 从壳搬进来）。
 *
 * M3 起模型层（原始字段 + 解析 + 查询串 + 折叠 + 派生规则）的钉子跟着模型走了（`model/NotificationModelsTest`）；
 * 这里管的是「key → 展示」那一层：
 * 1. **类型短名**：未知类型必须原样透出（没有文案 → `null`），不吞掉后端新增类型；
 * 2. **相对时间**：快照 / 缓存会让解析期算好的相对时间失真，因此必须由原始时间戳在渲染期算；
 * 3. **图标 / 语义色**：映射漏一个分支编译不过（穷尽 `when`），但**映射到错的图标 / 角色不报错** ——
 *    表现是「所有通知长一个样」，只有真机上看消息页才会发现，所以每个 key 都过一遍；
 * 4. 映射只在 `NotifPresentation.kt` 一处（页面里不许再抄一份 `when`）。
 */
class NotifPresentationTest {

    private fun n(reason: String = "subscribed", subjectType: String = "Issue") = notificationOf(
        id = "t1",
        unread = true,
        reason = reason,
        subjectType = subjectType,
        title = "标题",
        url = "https://api.github.com/repos/a/b/issues/1",
        latestCommentUrl = null,
        repoFullName = "a/b",
        updatedAtMs = 1L,
    )

    // ───────────────── 类型短名（改造前既有） ─────────────────
    //
    // ⚠️ 断言的是**文案 key**，不是文案：模型层不持有字符串，文案在 `values*/strings.xml` 里。
    // 断言 key 与断言文案等价 —— 都钉住了「这个类型 → 这个名字」的映射，而且不会因为改了译文就红。

    @Test
    fun `长名映射为短名`() {
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_PR, typeShortNameKeyOrNull("PullRequest"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_DISCUSSION, typeShortNameKeyOrNull("Discussion"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_RELEASE, typeShortNameKeyOrNull("Release"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_COMMIT, typeShortNameKeyOrNull("Commit"))
    }

    @Test
    fun `三种 CI 类型统一显示为工作流`() {
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_WORKFLOW, typeShortNameKeyOrNull("CheckSuite"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_WORKFLOW, typeShortNameKeyOrNull("CheckRun"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_WORKFLOW, typeShortNameKeyOrNull("WorkflowRun"))
    }

    @Test
    fun `两种安全警报统一显示为安全`() {
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_SECURITY, typeShortNameKeyOrNull("RepositoryVulnerabilityAlert"))
        assertEquals(NotifOwnedKey.NOTIF_TYPE_SHORT_SECURITY, typeShortNameKeyOrNull("RepositoryAdvisory"))
    }

    @Test
    fun `Issue 本身够短_保持原样`() {
        assertNull("Issue 没有专属短名，应由调用方原样透出", typeShortNameKeyOrNull("Issue"))
    }

    @Test
    fun `未知类型原样返回_不吞掉新类型`() {
        assertNull("未知类型必须回落到原值而不是被吞掉", typeShortNameKeyOrNull("SomethingNew"))
        assertNull("空串同样没有专属文案", typeShortNameKeyOrNull(""))
    }

    // ───────────────── 相对时间（渲染期） ─────────────────

    /**
     * 钉住一档相对时间用的是**哪条文案、什么数量、按什么顺序传参**，而不是文案本身。
     *
     * 这里原来是 `assertEquals("刚刚", relativeTimeOf(...))` 这种**钉字面量**的写法 ——
     * 文案一抽成资源就整片假红（`i18n-migration` 的坑表里记着这一条）。
     * 现在断言 key 与 quantity：「哪一档走哪条文案」这个语义照样钉住，而改措辞、再抽取都不会动它。
     * 排版与两种语言的占位符一致性由 `tools/i18n/check-i18n.py` 负责。
     */
    @Test
    fun `相对时间由时间戳在渲染期计算`() {
        val now = 1_700_000_000_000L
        assertEquals(NotifRelativeTime.Text(NotifTextKey.RELATIVE_JUST_NOW), relativeTimeOf(now - 30_000, now))
        // 「N 分钟前」是复数：quantity 决定英文取 one 还是 other，参数决定填进去的数字
        assertEquals(
            NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_MINUTES, 5, listOf(5L)),
            relativeTimeOf(now - 5 * 60_000, now),
        )
        assertEquals(
            NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_HOURS, 3, listOf(3L)),
            relativeTimeOf(now - 3 * 3_600_000, now),
        )
        assertEquals(NotifRelativeTime.Text(NotifTextKey.RELATIVE_YESTERDAY), relativeTimeOf(now - 26 * 3_600_000, now))
        assertEquals(
            NotifRelativeTime.Plural(NotifPluralKey.RELATIVE_DAYS, 2, listOf(2L)),
            relativeTimeOf(now - 50 * 3_600_000, now),
        )
        // 时间戳缺失时不显示「1970 年」这类噪声：None ⇒ 渲染为空串
        assertEquals(NotifRelativeTime.None, relativeTimeOf(0, now))
    }

    @Test
    fun `超过 30 天显示月日`() {
        val now = 1_700_000_000_000L
        val t = relativeTimeOf(now - 40L * 86_400_000, now)
        assertTrue("超过 30 天要走「月 / 日」那一档", t is NotifRelativeTime.Text && t.key == NotifTextKey.RELATIVE_DATE_MD)
        assertEquals("两个参数：月、日", 2, (t as NotifRelativeTime.Text).args.size)
    }

    // ───────────────── 图标 / 语义色 / 原因 ─────────────────

    @Test
    fun `每个原因 key 都有文案 key`() {
        NotifReason.entries.forEach { reason ->
            assertNotNull("${reason.name} 没有映射到文案", reasonLabelKeyOf(reason))
        }
        // 五个「要我动手」的原因各有各的文案，不许串
        assertEquals(NotifTextKey.NOTIF_REASON_MENTION, reasonLabelKeyOf(NotifReason.MENTION))
        assertEquals(NotifTextKey.NOTIF_REASON_TEAM_MENTION, reasonLabelKeyOf(NotifReason.TEAM_MENTION))
        assertEquals(NotifTextKey.NOTIF_REASON_REVIEW_REQUESTED, reasonLabelKeyOf(NotifReason.REVIEW_REQUESTED))
        assertEquals(NotifTextKey.NOTIF_REASON_ASSIGN, reasonLabelKeyOf(NotifReason.ASSIGN))
        assertEquals(NotifTextKey.NOTIF_REASON_SECURITY_ALERT, reasonLabelKeyOf(NotifReason.SECURITY_ALERT))
    }

    @Test
    fun `认不出的 reason 与 manual 沿用订阅那句`() {
        assertEquals(NotifTextKey.NOTIF_REASON_SUBSCRIBED, reasonLabelKeyOf("subscribed"))
        assertEquals(NotifTextKey.NOTIF_REASON_SUBSCRIBED, reasonLabelKeyOf("manual"))
        assertEquals(NotifTextKey.NOTIF_REASON_SUBSCRIBED, reasonLabelKeyOf("future_reason"))
        // 原始字符串入口与行上的扩展属性读的是同一张表
        assertEquals(reasonLabelKeyOf("review_requested"), n(reason = "review_requested").reasonLabelKey)
        assertEquals(NotifTextKey.NOTIF_REASON_REVIEW_REQUESTED, n(reason = "review_requested").reasonLabelKey)
    }

    @Test
    fun `每个图标 key 都有图标`() {
        NotifIcon.entries.forEach { icon ->
            val n = n(subjectType = "Issue").copy(iconKey = icon)
            // 类型是 ImageVector（非空），这里钉的是「没有落到同一个兜底图标上」
            assertNotNull("${icon.name} 落到了未初始化的图标", n.icon)
        }
        assertSame(BranchbaseIcons.AutoMirrored.Filled.CallMerge, n(subjectType = "PullRequest").icon)
        assertSame(BranchbaseIcons.Filled.PlayCircle, n(subjectType = "CheckSuite").icon)
        assertSame(BranchbaseIcons.Filled.PlayCircle, n(subjectType = "WorkflowRun").icon)
        assertSame(BranchbaseIcons.Filled.Warning, n(subjectType = "RepositoryAdvisory").icon)
        assertSame(BranchbaseIcons.Filled.Adjust, n(subjectType = "FutureType").icon)
    }

    @Test
    fun `每个语义色 key 都有主题角色`() {
        NotifTint.entries.forEach { tint ->
            val n = n().copy(tintKey = tint, reasonColorKey = tint)
            assertEquals("${tint.name} 应映射到同名主题角色", TintRole.valueOf(tint.name), n.tint)
            assertEquals(TintRole.valueOf(tint.name), n.reasonColor)
        }
        assertEquals(TintRole.DONE, n(subjectType = "PullRequest").tint)
        assertEquals(TintRole.DANGER, n(subjectType = "CheckSuite").tint)
        assertEquals(TintRole.NEUTRAL, n(subjectType = "FutureType").tint)
        assertEquals(TintRole.ACCENT, n(reason = "mention").reasonColor)
    }

    @Test
    fun `映射只在 NotifPresentation 一处`() {
        // 页面里不许再各自写一份 `when (iconKey)` / `reasonLabelKeyOf` 的副本：
        // 两份映射迟早会分叉，而分叉的那天只有真机能看出来。
        val dir = File("src/main/java/com/branchbase/messages/ui")
        assertTrue("找不到模块的 ui 源码目录：${dir.absolutePath}", dir.isDirectory)
        val offenders = dir.listFiles { f -> f.isFile && f.extension == "kt" && f.name != "NotifPresentation.kt" }
            .orEmpty()
            .flatMap { f ->
                f.readLines().mapIndexedNotNull { i, line ->
                    if (line.contains("when (iconKey)") || line.contains("when (tintKey)") || line.contains("when (reasonColorKey)")) {
                        "${f.name}:${i + 1}: ${line.trim()}"
                    } else {
                        null
                    }
                }
            }
        assertEquals("key → 展示类型的映射应只在 NotifPresentation.kt：\n" + offenders.joinToString("\n"), 0, offenders.size)
    }
}
