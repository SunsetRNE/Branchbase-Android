package com.branchbase.messages.workflow

import com.branchbase.messages.Conditional
import com.branchbase.messages.HttpResult
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessageSession
import com.branchbase.messages.source.ReadPolicy
import com.branchbase.messages.model.CheckSuiteHint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工作流 run 解析的钉子（M4：从 `NotificationScreen.resolveWorkflowRunId` 搬进模块）。
 *
 * 守的是搬动时最容易丢的三件事：
 * 1. **请求一字不差** —— `GET /repos/{o}/{r}/actions/runs?branch=<编码后的分支>&per_page=50`，分支要 URL 编码；
 * 2. **配对不上就返回 null** —— 绝不猜一个编号去开一个无关的 run（1.0.29 修过「把 check id 当 run id」）；
 * 3. **401 自愈与日志** —— 这一路以前直连引擎，撞 401 就静默退回工作流列表；现在与主列表同一份续期重试，每轮记一行。
 *
 * ⚠️ 用 `runBlocking` 的用例一律 ASCII 方法名（中文名 + lambda 在本机会写出含中文的 class 文件）。
 */
class WorkflowRunResolverTest {

    private val runs = """
        {"workflow_runs":[
          {"id":42,"name":"CI","head_branch":"main","run_attempt":1,"conclusion":"failure","updated_at":"2026-09-11T00:00:00Z"},
          {"id":43,"name":"Release","head_branch":"release/1.0","run_attempt":2,"conclusion":"success","updated_at":"2026-09-11T01:00:00Z"}
        ]}
    """.trimIndent()
    private val ciHint = CheckSuiteHint(workflowName = "CI", branch = "main", attemptNumber = null, conclusion = "failure")

    private class World(
        private val responses: List<HttpResult> = listOf(HttpResult(200, "{\"workflow_runs\":[]}")),
        private val renewed: String? = "tok-new",
        override val host: String = "github.com",
        override var token: String = "tok",
    ) : MessageHttp, MessageSession, MessageEnv {

        val paths = mutableListOf<String>()
        val tokens = mutableListOf<String>()
        val logs = mutableListOf<String>()
        var renewCalls = 0

        fun resolver(): WorkflowRunResolver = WorkflowRunResolver(
            this, this, this,
            policy = ReadPolicy(this, this, this).apply { sleep = {}; jitter = { 0L } },
        )

        override suspend fun get(path: String, conditional: Conditional): HttpResult {
            paths += path
            tokens += token
            return responses.getOrElse(paths.size - 1) { HttpResult(status = null, body = null) }
        }

        override suspend fun graphQl(query: String): HttpResult = HttpResult(200, "{}")

        override val accountKey: String = "acc-1"

        override suspend fun renew(seenToken: String): String? {
            renewCalls++
            if (renewed != null) token = renewed
            return renewed
        }

        override suspend fun scopes(): String? = null

        override fun nowMs(): Long = 0L

        override fun prefetchEnabled(): Boolean = true

        override fun log(line: String) {
            logs += line
        }
    }

    @Test
    fun matching_run_is_returned_and_the_request_is_unchanged() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, runs)))
        val runId = io.resolver().resolve("o", "r", ciHint, notifUpdatedAtMs = 0L)
        assertEquals(42L, runId)
        assertEquals(listOf("/repos/o/r/actions/runs?branch=main&per_page=50"), io.paths)
        assertTrue(io.logs.single().contains("配对上 run 42"))
    }

    @Test
    fun branch_with_a_slash_is_url_encoded() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, runs)))
        val hint = CheckSuiteHint(workflowName = "Release", branch = "release/1.0", attemptNumber = 2, conclusion = "success")
        assertEquals(43L, io.resolver().resolve("o", "r", hint, notifUpdatedAtMs = 0L))
        assertEquals(listOf("/repos/o/r/actions/runs?branch=release%2F1.0&per_page=50"), io.paths)
    }

    @Test
    fun no_match_returns_null_and_logs_the_fallback() = runBlocking {
        val io = World(responses = listOf(HttpResult(200, runs)))
        val hint = ciHint.copy(workflowName = "Nightly")
        assertNull("配对不上绝不猜编号", io.resolver().resolve("o", "r", hint, notifUpdatedAtMs = 0L))
        assertTrue(io.logs.single().contains("配对不上，退回工作流列表"))
    }

    @Test
    fun unauthorized_renews_once_and_retries_with_the_new_token() = runBlocking {
        val io = World(
            responses = listOf(HttpResult(status = 401, body = null), HttpResult(200, runs)),
            token = "tok-old",
        )
        assertEquals(42L, io.resolver().resolve("o", "r", ciHint, notifUpdatedAtMs = 0L))
        assertEquals("只续一次", 1, io.renewCalls)
        assertEquals("第二次必须用新令牌", listOf("tok-old", "tok-new"), io.tokens)
        assertTrue(io.logs.single().contains("401 → 单飞续期 → 重试成功"))
    }

    @Test
    fun failure_returns_null_without_guessing() = runBlocking {
        val io = World(responses = listOf(HttpResult(status = 403, body = null)))
        assertNull(io.resolver().resolve("o", "r", ciHint, notifUpdatedAtMs = 0L))
        assertEquals(1, io.paths.size)
        assertTrue(io.logs.single().contains("HTTP 403"))
    }

    @Test
    fun blank_credentials_never_send_a_request_and_log_one_line() = runBlocking {
        val io = World(token = "")
        assertNull(io.resolver().resolve("o", "r", ciHint, notifUpdatedAtMs = 0L))
        assertTrue(io.paths.isEmpty())
        assertTrue(io.logs.single().contains("凭据不全"))
    }
}
