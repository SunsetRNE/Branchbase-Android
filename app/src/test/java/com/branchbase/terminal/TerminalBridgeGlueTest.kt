package com.branchbase.terminal

import android.content.Context
import com.branchbase.BuildConfig
import com.branchbase.ui.profile.parseRepos
import com.branchbase.ui.repository.parseIssueDetail
import com.branchbase.ui.repository.parseIssues
import com.branchbase.ui.repository.parsePullDetail
import com.branchbase.ui.repository.parsePulls
import com.branchbase.ui.repository.parseRepoInfo
import com.branchbase.ui.task.TaskKind
import com.branchbase.ui.task.TaskRecord
import com.branchbase.ui.task.TaskStatus
import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力桥的壳侧接线（`app/src/terminal/java`）：引擎失败串 → 桥的错误码、界面模型 → 桥的行、接线类真的编进了变体。
 *
 * 取数本身（`RustBridge`）不在这里验；这里钉的是「同一批解析器的结果怎么变成命令的输出」。
 */
class TerminalBridgeGlueTest {

    private fun failureOf(raw: String?): TerminalBridgeException =
        runCatching { bridgeEngineResult(raw) }.exceptionOrNull() as TerminalBridgeException

    // ───────────────── 引擎返回 ─────────────────

    @Test
    fun engineJsonPassesThrough() {
        assertEquals("[]", bridgeEngineResult("[]"))
        assertEquals("""{"a":1}""", bridgeEngineResult("""{"a":1}"""))
    }

    @Test
    fun engineFailuresMapToBridgeCodes() {
        val notFound = failureOf("""ERROR:HTTP_404:{"message":"Not Found"}""")
        assertEquals(TerminalBridgeErrorCode.NOT_FOUND, notFound.code)
        assertEquals(TerminalBridgeExit.NOT_FOUND, notFound.exitCode)

        val unauthorized = failureOf("""ERROR:HTTP_401:{"message":"Bad credentials"}""")
        assertEquals(TerminalBridgeErrorCode.UNAUTHORIZED, unauthorized.code)
        assertEquals(TerminalBridgeExit.AUTH, unauthorized.exitCode)

        val forbidden = failureOf("""ERROR:HTTP_403:{"message":"API rate limit exceeded"}""")
        assertEquals(TerminalBridgeErrorCode.FORBIDDEN, forbidden.code)
        assertEquals(TerminalBridgeExit.FAILED, forbidden.exitCode)

        assertEquals(TerminalBridgeErrorCode.RATE_LIMITED, failureOf("ERROR:HTTP_429:").code)
        assertEquals(TerminalBridgeErrorCode.ENGINE, failureOf("ERROR:HTTP_500:oops").code)
        assertEquals("GitHub returned HTTP 500", failureOf("ERROR:HTTP_500:oops").message)

        assertEquals(TerminalBridgeErrorCode.NETWORK, failureOf("ERROR:NETWORK:dns").code)
        assertEquals(TerminalBridgeErrorCode.ENGINE, failureOf("ERROR:ENGINE_UNAVAILABLE").code)

        val unknown = failureOf("ERROR:WEIRD:boom")
        assertEquals(TerminalBridgeErrorCode.ENGINE, unknown.code)
        assertEquals("the engine failed: WEIRD:boom", unknown.message)

        val silent = failureOf(null)
        assertEquals(TerminalBridgeErrorCode.ENGINE, silent.code)
    }

    @Test
    fun engineFailureMessagesStayShortAndCarryNoRawBodies() {
        val long = "x".repeat(500)
        val failure = failureOf("ERROR:WEIRD:$long")
        assertTrue(failure.message.orEmpty().length <= "the engine failed: ".length + 160)
        assertTrue(failureOf("""ERROR:HTTP_404:{"message":"Not Found"}""").message.orEmpty().contains("404"))
    }

    // ───────────────── 模型 → 行 ─────────────────

    @Test
    fun repoItemsMapToBridgeRows() {
        val json = """
            [
              {"name":"a","full_name":"o/a","description":"d","language":"Kotlin","stargazers_count":5,"forks_count":1,
               "pushed_at":"2026-01-02T00:00:00Z","private":false,"fork":false,"owner":{"login":"o","type":"User"}},
              {"name":"b","full_name":"o/b","description":null,"language":null,"stargazers_count":0,"forks_count":0,
               "updated_at":"2026-01-01T00:00:00Z","private":true,"fork":true,"owner":{"login":"o","type":"Organization"}}
            ]
        """.trimIndent()
        val rows = parseRepos(json, me = "o").map { it.toBridgeRepo() }
        assertEquals(BridgeRepo("o/a", "d", false, "Kotlin", 5, 1), rows[0])
        assertEquals(BridgeRepo("o/b", null, true, null, 0, 0), rows[1])
    }

    @Test
    fun repoInfoMapsToDetail() {
        val json = """
            {"full_name":"o/a","name":"a","description":"","stargazers_count":12,"forks_count":3,"subscribers_count":5,
             "license":{"spdx_id":"MIT"},"default_branch":"main","owner":{"login":"o","type":"User"},
             "permissions":{"push":true,"pull":true},"private":false,"fork":true,"parent":{"full_name":"up/a"},
             "archived":true}
        """.trimIndent()
        val detail = parseRepoInfo(json)!!.toBridgeRepoDetail("github.example.com")
        assertEquals("o/a", detail.fullName)
        assertNull("空描述是 null", detail.description)
        assertEquals("o", detail.owner)
        assertEquals("User", detail.ownerType)
        assertEquals("MIT", detail.license)
        assertEquals("main", detail.defaultBranch)
        assertEquals("up/a", detail.parent)
        assertTrue(detail.isFork)
        assertTrue(detail.archived)
        assertTrue(detail.canPush)
        assertEquals(5L, detail.watchers)
        assertEquals("https://github.example.com/o/a", detail.url)
    }

    @Test
    fun issueItemsAndDetailMap() {
        val list = """
            [
              {"number":1,"title":"issue","state":"open","user":{"login":"octocat"},"created_at":"2026-01-01T00:00:00Z",
               "labels":[{"name":"bug","color":"d73a4a"}]},
              {"number":2,"title":"a pull request","state":"open","user":{"login":"hubot"},"created_at":"2026-01-01T00:00:00Z",
               "pull_request":{"url":"https://api.github.com/repos/o/a/pulls/2"}}
            ]
        """.trimIndent()
        val rows = parseIssues(list).map { it.toBridgeIssue() }
        assertEquals(1, rows.size)
        assertEquals(BridgeIssue(1, "issue", "open", "octocat", "2026-01-01T00:00:00Z", listOf("bug")), rows[0])

        val detailJson = """
            {"number":1,"title":"issue","state":"closed","state_reason":"completed","body":"text",
             "user":{"login":"octocat"},"created_at":"2026-01-01T00:00:00Z","labels":[{"name":"bug","color":"d73a4a"}],
             "assignees":[{"login":"hubot"}],"milestone":{"title":"v1"},"comments":4}
        """.trimIndent()
        val detail = parseIssueDetail(detailJson)!!.toBridgeIssueDetail("github.com", "o", "a")
        assertEquals("completed", detail.stateReason)
        assertEquals(listOf("bug"), detail.labels)
        assertEquals(listOf("hubot"), detail.assignees)
        assertEquals("v1", detail.milestone)
        assertEquals(4, detail.comments)
        assertEquals("https://github.com/o/a/issues/1", detail.url)
    }

    @Test
    fun pullItemsShowMergedAndDetailKeepsUnknownMergeability() {
        val list = """
            [
              {"number":7,"title":"merged","state":"closed","user":{"login":"hubot"},"created_at":"2026-01-01T00:00:00Z",
               "merged_at":"2026-01-02T00:00:00Z"},
              {"number":8,"title":"closed","state":"closed","user":{"login":"hubot"},"created_at":"2026-01-01T00:00:00Z",
               "merged_at":null}
            ]
        """.trimIndent()
        val rows = parsePulls(list).map { it.toBridgePull() }
        assertEquals("merged", rows[0].state)
        assertEquals("closed", rows[1].state)

        val detailJson = """
            {"number":7,"title":"merged","state":"closed","body":"b","user":{"login":"hubot"},
             "created_at":"2026-01-01T00:00:00Z","base":{"ref":"main"},"head":{"ref":"feature","repo":{"full_name":"hubot/a"}},
             "merged":true,"mergeable":null}
        """.trimIndent()
        val detail = parsePullDetail(detailJson)!!.toBridgePullDetail("github.com", "o", "a")
        assertTrue(detail.merged)
        assertNull("GitHub 还在算时是 null", detail.mergeable)
        assertEquals("main", detail.base)
        assertEquals("feature", detail.head)
        assertEquals("hubot/a", detail.headRepo)
        assertEquals("https://github.com/o/a/pull/7", detail.url)
    }

    @Test
    fun taskRecordsMap() {
        val record = TaskRecord(3, "终端会话 1", TaskKind.TERMINAL, TaskStatus.RUNNING, 1000L, 2000L, null, -1, "已开始", true)
        assertEquals(BridgeTask(3, "终端会话 1", "TERMINAL", "RUNNING", 1000L, 2000L, null, -1, "已开始"), record.toBridgeTask())
    }

    // ───────────────── 接线 ─────────────────

    @Test
    fun taskGlueInstallsTheBridgeGlue() {
        val source = File("src/terminal/java/com/branchbase/ui/task/TerminalTaskGlue.kt")
        assertTrue("找不到接线源文件（单测工作目录应为 app 模块根）", source.exists())
        assertTrue("任务接线要顺手装上能力桥接线", source.readText().contains("TerminalBridgeGlue.install("))
    }

    @Test
    fun glueIsCompiledWithStaticInstallAndImplementsTheHost() {
        if (!BuildConfig.TERMINAL_ENABLED) return
        val clazz = Class.forName("com.branchbase.terminal.TerminalBridgeGlue", false, javaClass.classLoader)
        val install = clazz.getMethod("install", Context::class.java)
        assertTrue("install 必须是静态方法", Modifier.isStatic(install.modifiers))
        assertTrue("接线类要实现 :terminal 的 TerminalBridgeHost", TerminalBridgeHost::class.java.isAssignableFrom(clazz))
    }
}
