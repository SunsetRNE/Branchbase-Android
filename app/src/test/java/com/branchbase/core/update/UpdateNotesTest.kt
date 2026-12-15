package com.branchbase.core.update

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 弹窗正文取「提交列表」、链接文字规整与发布时间格式化的钉子（规格 §5.1）。
 */
class UpdateNotesTest {

    // 提交列表每一条都是「[`哈希`](提交页) 标题」的形状：哈希带反引号，渲染器会漏成原文。
    private val notes = """
        > 上面的英文区与这里的中文区各自完整；中文是权威正文，两边由同一份数据生成。

        **Branchbase** — Android 上的第三方 GitHub 客户端。

        | 渠道 | 包名 |
        |---|---|
        | 正式版 | com.branchbase |

        ### 代码变更引用

        - **完整对比**：[`v1` → `v2`](https://example.com/compare)

        ### 代码提交描述引用

        > 每条都链接到完整提交正文；这里只引用标题，便于扫读。

        - [`6f56648`](https://example.com/commit/6f56648) chore(update): 实验性测试更新
        - [`cd4ff23`](https://example.com/commit/cd4ff23) feat(update): 更新清单 App 侧

        ### 贡献者

        - @SunsetRNE —— 2 个提交
    """.trimIndent()

    private val list = "- [6f56648](https://example.com/commit/6f56648) chore(update): 实验性测试更新\n" +
        "- [cd4ff23](https://example.com/commit/cd4ff23) feat(update): 更新清单 App 侧"

    @Test
    fun `只留提交列表一节`() {
        assertEquals(list, changelogSection(notes))
    }

    @Test
    fun `英文区的标题也认`() {
        val en = """
            ### Code change references

            - **Full diff**: [`v1` → `v2`](https://example.com/compare)

            ### Commit description references

            - [`6f56648`](https://example.com/commit/6f56648) chore(update): test build

            ### Contributors

            - @SunsetRNE — 1 commit
        """.trimIndent()
        assertEquals("- [6f56648](https://example.com/commit/6f56648) chore(update): test build", changelogSection(en))
    }

    @Test
    fun `没有贡献者一节时取到末尾`() {
        val noTail = "### 代码提交描述引用\n\n- 第一条\n- 第二条\n"
        assertEquals("- 第一条\n- 第二条", changelogSection(noTail))
    }

    @Test
    fun `没有提交列表标题时整段原样返回`() {
        val plain = "## 维护\n\n- 修复了一处崩溃"
        assertEquals(plain, changelogSection(plain))
        assertEquals("", changelogSection(""))
    }

    @Test
    fun `标题下面没有列表项时整段原样返回`() {
        val empty = "### 代码提交描述引用\n\n（本次没有提交）"
        assertEquals(empty, changelogSection(empty))
    }

    @Test
    fun `链接文字里的反引号去掉`() {
        assertEquals(
            "- [bda1dca](https://example.com/commit/bda1dca) fix(update): 更新弹窗\n" +
                "- **完整对比**：[v1 → v2](https://example.com/compare)",
            plainLinkLabels(
                "- [`bda1dca`](https://example.com/commit/bda1dca) fix(update): 更新弹窗\n" +
                    "- **完整对比**：[`v1` → `v2`](https://example.com/compare)",
            ),
        )
    }

    @Test
    fun `普通链接与代码段不动`() {
        val raw = "见 [说明](https://example.com/a) 与 `code` 和 [README](https://example.com/r)"
        assertEquals(raw, plainLinkLabels(raw))
    }

    @Test
    fun `发布时间换算到给定时区`() {
        assertEquals("2026-12-16 04:02", formatPublishedAt("2026-12-15T20:02:29Z", ZoneId.of("UTC+8")))
        assertEquals("2026-12-15 20:02", formatPublishedAt("2026-12-15T20:02:29Z", ZoneId.of("UTC")))
        assertEquals("2026-12-16 04:02", formatPublishedAt("2026-12-16T04:02:29+08:00", ZoneId.of("UTC+8")))
    }

    @Test
    fun `发布时间解析不了返回 null`() {
        assertNull(formatPublishedAt("", ZoneId.of("UTC")))
        assertNull(formatPublishedAt("2026-12-15", ZoneId.of("UTC")))
        assertNull(formatPublishedAt("nope", ZoneId.of("UTC")))
    }
}
