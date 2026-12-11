package com.branchbase.messages.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「这条 PR 到底卡在谁那儿」的钉子（P1 纯逻辑）。
 *
 * 这一层不接 UI、不发请求，所以每个分支都能被钉死 —— 而上层的「待我审批」是否可信，
 * 完全取决于这里的优先级顺序。最贵的错法不是算错某一格，而是**把「不知道」显示成「没有」**：
 * 用户会以为自己没有待办，而那正是这个页面的全部价值。
 */
class NotificationReviewStateTest {

    private val now = 1_800_000_000_000L

    private fun meta(
        state: String = "OPEN",
        draft: Boolean = false,
        ci: NotifCiState = NotifCiState.SUCCESS,
        myReview: NotifMyReview = NotifMyReview.NONE,
        myReviewAt: Long = 0L,
        lastCommitAt: Long = 0L,
        decision: String? = "REVIEW_REQUIRED",
        requested: Boolean = true,
        labels: List<NotifPrLabel> = emptyList(),
        milestone: String? = null,
    ) = NotifPrMeta(
        threadId = "t1",
        state = state,
        isDraft = draft,
        ci = ci,
        myReview = myReview,
        myReviewAtMs = myReviewAt,
        lastCommitAtMs = lastCommitAt,
        reviewDecision = decision,
        requestedOfMe = requested,
        labels = labels,
        milestone = milestone,
        fetchedAtMs = now,
    )

    // ── 未知 ≠ 没有 ──

    @Test
    fun `没有富化结果时是 UNKNOWN，而不是一个待办状态`() {
        assertEquals(NotifReviewStage.UNKNOWN, stageOf(null))
        assertFalse(stageOf(null).waitingOnMe)
    }

    // ── 生命周期优先于一切 ──

    @Test
    fun `已合并与已关闭先收敛为 CLOSED（即使还挂著请求或仍是草稿）`() {
        assertEquals(NotifReviewStage.CLOSED, stageOf(meta(state = "MERGED")))
        assertEquals(NotifReviewStage.CLOSED, stageOf(meta(state = "CLOSED", requested = true)))
        // 草稿 + 已关闭：关闭优先（草稿是「作者还在写」，关闭是「已经不用看了」）
        assertEquals(NotifReviewStage.CLOSED, stageOf(meta(state = "CLOSED", draft = true)))
    }

    @Test
    fun `草稿在等作者，不进待办`() {
        val stage = stageOf(meta(draft = true, requested = true))
        assertEquals(NotifReviewStage.DRAFT, stage)
        assertFalse(stage.waitingOnMe)
    }

    // ── 我打回 ──

    @Test
    fun `我打回且作者没动 → 等作者`() {
        val m = meta(myReview = NotifMyReview.CHANGES_REQUESTED, myReviewAt = now - 10_000, lastCommitAt = now - 20_000)
        assertEquals(NotifReviewStage.AWAITING_AUTHOR, stageOf(m))
    }

    @Test
    fun `我打回后作者又推了提交 → 等我复审`() {
        val m = meta(myReview = NotifMyReview.CHANGES_REQUESTED, myReviewAt = now - 20_000, lastCommitAt = now - 10_000)
        assertEquals(NotifReviewStage.WAITING_ME_AGAIN, stageOf(m))
        assertTrue(stageOf(m).waitingOnMe)
    }

    // ── 我批准 ──

    @Test
    fun `我批准且之后没有新提交 → 我已通过（等合并）`() {
        val m = meta(myReview = NotifMyReview.APPROVED, myReviewAt = now - 10_000, lastCommitAt = now - 20_000)
        assertEquals(NotifReviewStage.APPROVED_BY_ME, stageOf(m))
        assertFalse(stageOf(m).waitingOnMe)
    }

    @Test
    fun `我批准后作者又推了提交 → 审批过期，等我复审`() {
        val m = meta(myReview = NotifMyReview.APPROVED, myReviewAt = now - 20_000, lastCommitAt = now - 10_000)
        assertEquals(NotifReviewStage.WAITING_ME_AGAIN, stageOf(m))
    }

    @Test
    fun `过期判定留 1 秒余量（同一次操作的两个时间戳可能相等或轻微倒挂）`() {
        val base = now - 10_000
        // 提交比评审晚 0.5 秒：视为没有新提交（否则「刚审完」会立刻显示成过期）
        assertEquals(
            NotifReviewStage.APPROVED_BY_ME,
            stageOf(meta(myReview = NotifMyReview.APPROVED, myReviewAt = base, lastCommitAt = base + 500)),
        )
        // 晚 2 秒：真的又推了
        assertEquals(
            NotifReviewStage.WAITING_ME_AGAIN,
            stageOf(meta(myReview = NotifMyReview.APPROVED, myReviewAt = base, lastCommitAt = base + 2_000)),
        )
    }

    // ── 首次待审 / 弱证据 ──

    @Test
    fun `我被请求且还没有结论 → 首次待我审批`() {
        assertEquals(NotifReviewStage.WAITING_ME, stageOf(meta(requested = true, myReview = NotifMyReview.NONE)))
    }

    @Test
    fun `我已评论但没表态、仍被请求 → 仍算等我（评论不等于结论）`() {
        assertEquals(NotifReviewStage.WAITING_ME, stageOf(meta(requested = true, myReview = NotifMyReview.COMMENTED)))
    }

    @Test
    fun `没被请求、也没有结论 → UNKNOWN（不冒充待办）`() {
        assertEquals(NotifReviewStage.UNKNOWN, stageOf(meta(requested = false)))
    }

    @Test
    fun `只有整体结论、我什么都没做 → 不派生待办（那是别人的结论）`() {
        val m = meta(
            requested = false,
            decision = "CHANGES_REQUESTED",
            myReview = NotifMyReview.NONE,
        )
        assertEquals(NotifReviewStage.UNKNOWN, stageOf(m))
    }

    // ── CI 不参与派生 ──

    @Test
    fun `CI 红绿都不改变我的下一步`() {
        val green = meta(ci = NotifCiState.SUCCESS)
        val red = meta(ci = NotifCiState.FAILURE)
        assertEquals(stageOf(green), stageOf(red))
    }

    // ── 批量查询构造 ──

    @Test
    fun `chunkPrRefs 按 20 切分，空表与非法 size 都返回空`() {
        val refs = (1..45).map { NotifPrRef("t$it", "o", "r", it.toLong()) }
        val chunks = chunkPrRefs(refs)
        assertEquals(listOf(20, 20, 5), chunks.map { it.size })
        assertEquals(emptyList<List<NotifPrRef>>(), chunkPrRefs(emptyList()))
        assertEquals(emptyList<List<NotifPrRef>>(), chunkPrRefs(refs, size = 0))
    }

    @Test
    fun `prMetaQuery 别名与入参一一对应，且仓库名被转义`() {
        val refs = listOf(
            NotifPrRef("t1", "SunsetRNE", "DSHA-Sunset-mod", 8),
            NotifPrRef("t2", "o\"r", "r", 9),
        )
        val q = prMetaQuery(refs)
        assertTrue(q.contains("t0: repository"))
        assertTrue(q.contains("t1: repository"))
        assertTrue(q.contains("pullRequest(number: 8)"))
        assertTrue(q.contains("pullRequest(number: 9)"))
        // 引号必须被转义，否则整条查询语法错误
        assertTrue(q.contains("owner: \"o\\\"r\""))
    }

    // ── 解析 ──

    private fun response(prJson: String): String = """{"data":{"t0":{"repository":{"pullRequest":$prJson}}}}"""

    @Test
    fun `解析：完整节点 → 字段齐全（含过期判定所需的两个时间）`() {
        val ref = NotifPrRef("thread-1", "o", "r", 1)
        val json = response(
            """
            {
              "state":"OPEN","isDraft":false,"reviewDecision":"REVIEW_REQUIRED",
              "statusCheckRollup":{"state":"SUCCESS"},
              "viewerLatestReview":{"state":"APPROVED","submittedAt":"2026-11-28T10:00:00Z"},
              "reviewRequests":{"nodes":[{"requestedReviewer":{"login":"someone"}}]},
              "commits":{"nodes":[{"commit":{"committedDate":"2026-11-28T11:00:00Z"}}]},
              "labels":{"nodes":[{"name":"bug","color":"d73a4a"}]},
              "milestone":{"title":"v1.5"}
            }
            """.trimIndent(),
        )
        val meta = parsePrMeta(json, listOf(ref)).getValue("thread-1")
        assertEquals(NotifCiState.SUCCESS, meta.ci)
        assertEquals(NotifMyReview.APPROVED, meta.myReview)
        assertEquals("v1.5", meta.milestone)
        assertEquals(listOf(NotifPrLabel("bug", "d73a4a")), meta.labels)
        // 提交晚于评审 1 小时 → 审批过期
        assertEquals(NotifReviewStage.WAITING_ME_AGAIN, stageOf(meta))
    }

    @Test
    fun `解析：节点缺失时不出现在结果里（保持未知，绝不补默认值）`() {
        val refs = listOf(NotifPrRef("thread-1", "o", "r", 1), NotifPrRef("thread-2", "o", "r", 2))
        // 只有 t0，t1 缺失
        val json = response("""{"state":"OPEN","isDraft":false}""")
        val parsed = parsePrMeta(json, refs)
        assertTrue(parsed.containsKey("thread-1"))
        assertFalse(parsed.containsKey("thread-2"))
        // 缺失 → stageOf(null) → UNKNOWN
        assertEquals(NotifReviewStage.UNKNOWN, stageOf(parsed["thread-2"]))
    }

    @Test
    fun `解析：团队 reviewer（拿不到 login）不算等我`() {
        val ref = NotifPrRef("thread-1", "o", "r", 1)
        val json = response(
            """
            {"state":"OPEN","isDraft":false,
             "reviewRequests":{"nodes":[{"requestedReviewer":{"login":""}}]}}
            """.trimIndent(),
        )
        val meta = parsePrMeta(json, listOf(ref)).getValue("thread-1")
        assertFalse(meta.requestedOfMe)
        assertEquals(NotifReviewStage.UNKNOWN, stageOf(meta))
    }

    @Test
    fun `解析：ERROR 归到 FAILURE、EXPECTED 归到 PENDING、缺字段归到 NONE`() {
        fun ciOf(raw: String?): NotifCiState {
            val ref = NotifPrRef("t", "o", "r", 1)
            val rollup = if (raw == null) "null" else """{"state":"$raw"}"""
            val json = response("""{"state":"OPEN","statusCheckRollup":$rollup}""")
            return parsePrMeta(json, listOf(ref)).getValue("t").ci
        }
        assertEquals(NotifCiState.FAILURE, ciOf("ERROR"))
        assertEquals(NotifCiState.FAILURE, ciOf("FAILURE"))
        assertEquals(NotifCiState.PENDING, ciOf("EXPECTED"))
        assertEquals(NotifCiState.PENDING, ciOf("PENDING"))
        assertEquals(NotifCiState.NONE, ciOf(null))
    }

    // ── 未解决讨论（reviewThreads）──

    @Test
    fun `chunkThreadRefs 按 10 切分`() {
        val refs = (1..25).map { NotifPrRef("t$it", "o", "r", it.toLong()) }
        assertEquals(listOf(10, 10, 5), chunkThreadRefs(refs).map { it.size })
        assertEquals(emptyList<List<NotifPrRef>>(), chunkThreadRefs(refs, size = 0))
    }

    @Test
    fun `prThreadsQuery 只取 isResolved 与 hasNextPage`() {
        val q = prThreadsQuery(listOf(NotifPrRef("t1", "o", "r", 7)))
        assertTrue(q.contains("reviewThreads(first: $PR_THREAD_PAGE)"))
        assertTrue(q.contains("nodes { isResolved }"))
        assertTrue(q.contains("pageInfo { hasNextPage }"))
        assertTrue(q.contains("pullRequest(number: 7)"))
    }

    private fun threadsResponse(json: String): String =
        """{"data":{"t0":{"repository":{"pullRequest":{"reviewThreads":$json}}}}}"""

    @Test
    fun `扫描解析：统计未解决数，并区分「超过一页」的下界`() {
        val ref = NotifPrRef("thread-1", "o", "r", 1)
        val onePage = threadsResponse(
            """{"pageInfo":{"hasNextPage":false},"nodes":[
                 {"isResolved":false},{"isResolved":true},{"isResolved":false}]}""".trimIndent(),
        )
        val scan = parseThreadScans(onePage, listOf(ref)).getValue("thread-1")
        assertEquals(2, scan.unresolved)
        assertFalse(scan.truncated)

        val truncated = threadsResponse(
            """{"pageInfo":{"hasNextPage":true},"nodes":[{"isResolved":false}]}""",
        )
        val scan2 = parseThreadScans(truncated, listOf(ref)).getValue("thread-1")
        assertEquals(1, scan2.unresolved)
        assertTrue(scan2.truncated) // UI 要显示 "1+"
    }

    @Test
    fun `扫描解析：缺节点时不出现在结果里（未知，不是 0）`() {
        val refs = listOf(NotifPrRef("a", "o", "r", 1), NotifPrRef("b", "o", "r", 2))
        val scans = parseThreadScans(threadsResponse("""{"nodes":[]}"""), refs)
        assertTrue(scans.containsKey("a"))
        assertFalse(scans.containsKey("b"))
    }

    // ── 三态计数 ──

    @Test
    fun `计数区分「已核对」与「总数」：不能只看数字`() {
        val counts = reviewStageCounts(listOf(meta(), meta(requested = false), null, null))
        assertEquals(4, counts.total)
        assertEquals(2, counts.known)
        assertFalse(counts.complete) // 还有两条没核对 → 数字不可信
        assertEquals(1, counts.byStage[NotifReviewStage.WAITING_ME])
        assertEquals(1, counts.byStage[NotifReviewStage.UNKNOWN])

        val done = reviewStageCounts(listOf(meta(), meta(requested = false)))
        assertTrue(done.complete)
    }
}
