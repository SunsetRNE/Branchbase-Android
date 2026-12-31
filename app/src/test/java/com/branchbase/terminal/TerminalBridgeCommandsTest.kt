package com.branchbase.terminal

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力桥的命令层：参数、端口调用、两种输出、错误体与退出码。
 *
 * 端口用假的（记录调用 / 按需抛错），所以这里不碰网络、不碰 Android。
 */
class TerminalBridgeCommandsTest {

    // ───────────────── 假端口 ─────────────────

    private class FakeHost : TerminalBridgeHost {
        val calls = mutableListOf<String>()
        var failure: Throwable? = null
        var opened: String? = null

        val repos = listOf(
            BridgeRepo("o/a", "first repo", false, "Kotlin", 12, 3),
            BridgeRepo("o/longer-name", null, true, null, 0, 0),
        )
        val repoDetail = BridgeRepoDetail(
            fullName = "o/a",
            description = "first repo",
            owner = "o",
            ownerType = "User",
            isPrivate = false,
            isFork = false,
            archived = false,
            parent = null,
            defaultBranch = "main",
            license = "MIT",
            stars = 12,
            forks = 3,
            watchers = 5,
            canPush = true,
            url = "https://github.com/o/a",
        )
        val issues = listOf(BridgeIssue(12, "Bug\ntitle", "open", "octocat", "2026-12-30T10:00:00Z", listOf("bug", "ui")))
        val issueDetail = BridgeIssueDetail(
            number = 12,
            title = "Bug title",
            state = "closed",
            stateReason = "completed",
            body = "line one\nline two",
            author = "octocat",
            createdAt = "2026-12-30T10:00:00Z",
            labels = listOf("bug", "ui"),
            assignees = listOf("hubot"),
            milestone = "v1",
            comments = 3,
            url = "https://github.com/o/a/issues/12",
        )
        val pulls = listOf(BridgePull(7, "Add feature", "merged", "hubot", "2026-12-29T08:00:00Z"))
        val pullDetail = BridgePullDetail(
            number = 7,
            title = "Add feature",
            state = "open",
            merged = false,
            mergeable = null,
            author = "hubot",
            createdAt = "2026-12-29T08:00:00Z",
            base = "main",
            head = "feature",
            headRepo = "hubot/a",
            body = "body text",
            url = "https://github.com/o/a/pull/7",
        )
        val tasks = listOf(BridgeTask(3, "终端会话 1", "TERMINAL", "RUNNING", 1000L, 2000L, null, -1, "已开始"))

        private fun <T> record(call: String, value: T): T {
            calls += call
            failure?.let { throw it }
            return value
        }

        override suspend fun repoList(limit: Int): List<BridgeRepo> = record("repoList($limit)", repos)
        override suspend fun repoView(owner: String, name: String): BridgeRepoDetail = record("repoView($owner,$name)", repoDetail)
        override suspend fun issueList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgeIssue> =
            record("issueList($owner,$name,${state.wire},$limit)", issues)
        override suspend fun issueView(owner: String, name: String, number: Long): BridgeIssueDetail =
            record("issueView($owner,$name,$number)", issueDetail)
        override suspend fun pullList(owner: String, name: String, state: BridgeListState, limit: Int): List<BridgePull> =
            record("pullList($owner,$name,${state.wire},$limit)", pulls)
        override suspend fun pullView(owner: String, name: String, number: Long): BridgePullDetail =
            record("pullView($owner,$name,$number)", pullDetail)
        override suspend fun taskList(): List<BridgeTask> = record("taskList", tasks)
        override suspend fun open(url: String) {
            record("open", Unit)
            opened = url
        }
    }

    private class FakeLocal(
        var focused: Boolean = true,
        var clip: String? = "copied",
        var notifyAllowed: Boolean = true,
    ) : TerminalBridgeLocalActions {
        var clipSet: String? = null
        var notified: Pair<String?, String>? = null

        override fun isFocused(): Boolean = focused
        override fun focusedActivity(): android.app.Activity? = null
        override fun clipGet(): String? = clip
        override fun clipSet(text: String) {
            clipSet = text
        }

        override fun notify(title: String?, text: String): Boolean {
            notified = title to text
            return notifyAllowed
        }
    }

    private val host = FakeHost()
    private val local = FakeLocal()

    private fun run(
        command: String,
        vararg args: String,
        withHost: TerminalBridgeHost? = host,
        onLocal: TerminalBridgeLocalActions = local,
    ): TerminalBridgeReply = runBlocking { TerminalBridgeCommands.run(command, args.toList(), withHost, onLocal) }

    /** JSON 数组里的字符串（测试用的 org.json 版本没有 `JSONArray.toList()`）。 */
    private fun strings(array: org.json.JSONArray): List<String> =
        (0 until array.length()).map { array.getString(it) }

    private fun errorOf(reply: TerminalBridgeReply): JSONObject {
        assertTrue("出错时退出码不能是 0：${reply.body}", reply.exitCode != TerminalBridgeExit.OK)
        return JSONObject(reply.body).getJSONObject("error")
    }

    // ───────────────── repo ─────────────────

    @Test
    fun repoListJsonIsOneObjectPerLine() {
        val reply = run("repo", "list", "--json")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        val lines = reply.body.split("\n")
        assertEquals(2, lines.size)
        assertEquals(
            """{"full_name":"o/a","description":"first repo","private":false,"language":"Kotlin",""" +
                """"stargazers_count":12,"forks_count":3}""",
            lines[0],
        )
        val second = JSONObject(lines[1])
        assertEquals("o/longer-name", second.getString("full_name"))
        assertTrue("description 为空时是 JSON null 而不是缺键", second.isNull("description"))
        assertTrue(second.getBoolean("private"))
        assertTrue(second.isNull("language"))
        // 引擎的仓库模型不带推送时间与 fork 标记：不给这两个字段，免得输出一个恒为假的值
        assertFalse(second.has("pushed_at"))
        assertFalse(second.has("fork"))
    }

    @Test
    fun repoListTextIsAColumnTable() {
        val lines = run("repo", "list").body.split("\n")
        assertEquals(2, lines.size)
        // 名字列按最长的名字对齐（13 列），其余列定宽
        assertEquals("o/a            public       12  Kotlin        first repo", lines[0])
        assertEquals("o/longer-name  private       0  -", lines[1])
    }

    @Test
    fun repoListLimitIsValidatedAndPassedThrough() {
        run("repo", "list")
        assertEquals(listOf("repoList(30)"), host.calls)
        host.calls.clear()
        run("repo", "list", "--limit", "5")
        assertEquals(listOf("repoList(5)"), host.calls)
        host.calls.clear()
        run("repo", "list", "--limit=100")
        assertEquals(listOf("repoList(100)"), host.calls)
        listOf("0", "101", "abc", "-3", "").forEach { bad ->
            val error = errorOf(run("repo", "list", "--limit", bad))
            assertEquals("limit=$bad", TerminalBridgeErrorCode.USAGE, error.getString("code"))
            assertEquals(TerminalBridgeExit.USAGE, run("repo", "list", "--limit", bad).exitCode)
        }
    }

    @Test
    fun repoViewJsonHasEveryField() {
        val reply = run("repo", "view", "o/a", "--json")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        assertEquals(listOf("repoView(o,a)"), host.calls)
        val json = JSONObject(reply.body)
        assertEquals("o/a", json.getString("full_name"))
        assertEquals("o", json.getString("owner"))
        assertEquals("User", json.getString("owner_type"))
        assertEquals("main", json.getString("default_branch"))
        assertEquals("MIT", json.getString("license"))
        assertEquals(12L, json.getLong("stargazers_count"))
        assertEquals(5L, json.getLong("watchers_count"))
        assertTrue(json.getBoolean("push"))
        assertTrue("不是复刻时 parent 是 JSON null", json.isNull("parent"))
        assertEquals("https://github.com/o/a", json.getString("url"))
    }

    @Test
    fun repoViewTextListsFactsOnePerLine() {
        val text = run("repo", "view", "o/a").body
        val lines = text.split("\n")
        assertEquals("o/a", lines[0])
        assertEquals("first repo", lines[1])
        assertTrue(lines.contains("owner: o (User)"))
        assertTrue(lines.contains("visibility: public"))
        assertTrue(lines.contains("default branch: main"))
        assertTrue(lines.contains("license: MIT"))
        assertTrue(lines.contains("stars: 12  forks: 3  watchers: 5"))
        assertTrue(lines.contains("push access: yes"))
        assertTrue(lines.contains("https://github.com/o/a"))
    }

    @Test
    fun repoViewRejectsBadRepositoryNames() {
        listOf("oa", "o/", "/a", "o/a/b", "o a", "").forEach { bad ->
            val error = errorOf(run("repo", "view", bad))
            assertEquals("repo=$bad", TerminalBridgeErrorCode.USAGE, error.getString("code"))
        }
        assertEquals(TerminalBridgeExit.USAGE, run("repo", "view").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("repo", "view", "o/a", "extra").exitCode)
    }

    // ───────────────── issue / pr ─────────────────

    @Test
    fun issueListPassesStateAndLimit() {
        run("issue", "list", "o/a", "--state", "closed", "--limit", "2")
        assertEquals(listOf("issueList(o,a,closed,2)"), host.calls)
        host.calls.clear()
        run("issue", "list", "o/a")
        assertEquals(listOf("issueList(o,a,open,30)"), host.calls)
        host.calls.clear()
        run("issue", "list", "o/a", "--state=ALL")
        assertEquals(listOf("issueList(o,a,all,30)"), host.calls)
    }

    @Test
    fun issueListRejectsUnknownState() {
        val error = errorOf(run("issue", "list", "o/a", "--state", "merged"))
        assertEquals(TerminalBridgeErrorCode.USAGE, error.getString("code"))
        assertTrue(error.getString("message").contains("--state"))
    }

    @Test
    fun issueListTextFoldsTitlesOntoOneLine() {
        val line = run("issue", "list", "o/a").body
        assertEquals("#12  open    octocat  2026-12-30  Bug title", line)
    }

    @Test
    fun issueListJsonCarriesLabels() {
        val json = JSONObject(run("issue", "list", "o/a", "--json").body)
        assertEquals(12L, json.getLong("number"))
        assertEquals("open", json.getString("state"))
        assertEquals("octocat", json.getString("user"))
        assertEquals(listOf("bug", "ui"), strings(json.getJSONArray("labels")))
    }

    @Test
    fun issueViewJsonAndText() {
        val reply = run("issue", "view", "o/a", "12", "--json")
        assertEquals(listOf("issueView(o,a,12)"), host.calls)
        val json = JSONObject(reply.body)
        assertEquals("completed", json.getString("state_reason"))
        assertEquals("line one\nline two", json.getString("body"))
        assertEquals(listOf("hubot"), strings(json.getJSONArray("assignees")))
        assertEquals("v1", json.getString("milestone"))
        assertEquals(3, json.getInt("comments"))

        val text = run("issue", "view", "o/a", "12").body
        assertTrue(text.startsWith("#12 Bug title\n"))
        assertTrue(text.contains("\nstate: closed (completed)\n"))
        assertTrue(text.contains("\nlabels: bug, ui\n"))
        assertTrue(text.contains("\nassignees: hubot\n"))
        assertTrue(text.contains("\nmilestone: v1\n"))
        assertTrue(text.endsWith("\n\nline one\nline two"))
    }

    @Test
    fun issueViewRejectsBadNumbers() {
        listOf("0", "-1", "abc", "1.5", "").forEach { bad ->
            assertEquals("number=$bad", TerminalBridgeExit.USAGE, run("issue", "view", "o/a", bad).exitCode)
        }
        assertEquals(TerminalBridgeExit.USAGE, run("issue", "view", "o/a").exitCode)
    }

    @Test
    fun pullListShowsMergedState() {
        val json = JSONObject(run("pr", "list", "o/a", "--json").body)
        assertEquals("merged", json.getString("state"))
        assertEquals("Add feature", json.getString("title"))
        assertEquals("#7  merged  hubot  2026-12-29  Add feature", run("pr", "list", "o/a").body)
    }

    @Test
    fun pullViewKeepsUnknownMergeability() {
        val json = JSONObject(run("pr", "view", "o/a", "7", "--json").body)
        assertTrue("GitHub 还没算出来时是 null，不是 false", json.isNull("mergeable"))
        assertFalse(json.getBoolean("merged"))
        assertEquals("hubot/a", json.getString("head_repo"))
        assertEquals("https://github.com/o/a/pull/7", json.getString("url"))
        val text = run("pr", "view", "o/a", "7").body
        assertTrue(text.contains("\nmergeable: unknown\n"))
        assertTrue(text.contains("\nhead: feature (hubot/a)\n"))
    }

    // ───────────────── task ─────────────────

    @Test
    fun taskListJsonAndText() {
        val json = JSONObject(run("task", "list", "--json").body)
        assertEquals(3L, json.getLong("id"))
        assertEquals("TERMINAL", json.getString("kind"))
        assertEquals("RUNNING", json.getString("status"))
        assertEquals(1000L, json.getLong("created_at"))
        assertTrue(json.isNull("finished_at"))
        assertEquals(-1, json.getInt("progress"))
        assertEquals("3  RUNNING   TERMINAL  终端会话 1  已开始", run("task", "list").body)
        assertEquals(TerminalBridgeExit.USAGE, run("task", "view").exitCode)
    }

    @Test
    fun taskListKeepsEveryTitleOnOneLine() {
        val mixed = object : TerminalBridgeHost by host {
            override suspend fun taskList(): List<BridgeTask> = listOf(
                BridgeTask(1, "终端会话 1", "TERMINAL", "RUNNING", 0, 0, null, -1, "已开始"),
                BridgeTask(2, "ab", "PULL", "SUCCESS", 0, 0, 5, 100, "完成"),
            )
        }
        val lines = run("task", "list", withHost = mixed).body.split("\n")
        // 标题后面不补齐（竖屏只有五十来列，补齐会把原因那一列挤出去折行）
        assertEquals("1  RUNNING   TERMINAL  终端会话 1  已开始", lines[0])
        assertEquals("2  SUCCESS   PULL      ab  完成", lines[1])
    }

    // ───────────────── clip ─────────────────

    @Test
    fun clipGetPrintsTextOrJson() {
        assertEquals("copied", run("clip", "get").body)
        assertEquals("{\n  \"text\": \"copied\"\n}", run("clip", "get", "--json").body)
    }

    @Test
    fun clipGetNeedsAFocusedApp() {
        local.focused = false
        val error = errorOf(run("clip", "get"))
        assertEquals(TerminalBridgeErrorCode.NOT_FOREGROUND, error.getString("code"))
        assertEquals(TerminalBridgeExit.UNAVAILABLE, run("clip", "get").exitCode)
    }

    @Test
    fun clipGetReportsAnEmptyClipboard() {
        local.clip = null
        val error = errorOf(run("clip", "get"))
        assertEquals(TerminalBridgeErrorCode.CLIPBOARD_EMPTY, error.getString("code"))
        assertEquals(TerminalBridgeExit.FAILED, run("clip", "get").exitCode)
    }

    @Test
    fun clipSetStoresTheTextAndPrintsNothing() {
        val reply = run("clip", "set", "hello world")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        assertEquals("", reply.body)
        assertEquals("hello world", local.clipSet)
        assertEquals("""{"ok":true}""", run("clip", "set", "again", "--json").body)
        assertEquals("again", local.clipSet)
    }

    @Test
    fun clipSetAcceptsValuesThatLookLikeOptions() {
        run("clip", "set", "--", "--json")
        assertEquals("--json", local.clipSet)
        assertEquals(TerminalBridgeExit.USAGE, run("clip", "set").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("clip", "set", "a", "b").exitCode)
    }

    // ───────────────── notify / open ─────────────────

    @Test
    fun notifyJoinsWordsAndUsesTheTitle() {
        val reply = run("notify", "hello", "world", "--title", "Build")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        assertEquals("", reply.body)
        assertEquals("Build" to "hello world", local.notified)
        run("notify", "--title=Job", "done")
        assertEquals("Job" to "done", local.notified)
        run("notify", "plain")
        assertEquals(null to "plain", local.notified)
    }

    @Test
    fun notifyReportsMissingPermission() {
        local.notifyAllowed = false
        val error = errorOf(run("notify", "hi"))
        assertEquals(TerminalBridgeErrorCode.NOTIFICATION_DENIED, error.getString("code"))
        assertEquals(TerminalBridgeExit.UNAVAILABLE, run("notify", "hi").exitCode)
    }

    @Test
    fun notifyNeedsText() {
        assertEquals(TerminalBridgeExit.USAGE, run("notify").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("notify", "   ").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("notify", "--title", "T").exitCode)
    }

    @Test
    fun openHandsTheUrlToTheHost() {
        val reply = run("open", "https://example.com/x?y=1")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        assertEquals("", reply.body)
        assertEquals("https://example.com/x?y=1", host.opened)
    }

    @Test
    fun openNeedsTheAppInFront() {
        local.focused = false
        val error = errorOf(run("open", "https://example.com"))
        assertEquals(TerminalBridgeErrorCode.NOT_FOREGROUND, error.getString("code"))
        assertEquals(TerminalBridgeExit.UNAVAILABLE, run("open", "https://example.com").exitCode)
        assertNull("应用不在前台时不该去开", host.opened)
    }

    @Test
    fun openSurfacesTheHostsGuard() {
        host.failure = TerminalBridgeException(TerminalBridgeErrorCode.UNSAFE_URL, "only http(s) URLs can be opened", TerminalBridgeExit.USAGE)
        val error = errorOf(run("open", "intent://x"))
        assertEquals(TerminalBridgeErrorCode.UNSAFE_URL, error.getString("code"))
        assertEquals(TerminalBridgeExit.USAGE, run("open", "intent://x").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("open").exitCode)
    }

    // ───────────────── 失败 ─────────────────

    @Test
    fun hostFailuresKeepTheirCodeAndExitStatus() {
        host.failure = TerminalBridgeException(TerminalBridgeErrorCode.NOT_FOUND, "not found (HTTP 404)", TerminalBridgeExit.NOT_FOUND)
        val reply = run("repo", "view", "o/missing")
        assertEquals(TerminalBridgeExit.NOT_FOUND, reply.exitCode)
        val error = JSONObject(reply.body).getJSONObject("error")
        assertEquals(TerminalBridgeErrorCode.NOT_FOUND, error.getString("code"))
        assertEquals("not found (HTTP 404)", error.getString("message"))
    }

    @Test
    fun unexpectedHostExceptionsBecomeInternalErrors() {
        host.failure = IllegalStateException("boom")
        val reply = run("task", "list")
        assertEquals(TerminalBridgeExit.FAILED, reply.exitCode)
        val error = JSONObject(reply.body).getJSONObject("error")
        assertEquals(TerminalBridgeErrorCode.INTERNAL, error.getString("code"))
        assertEquals("internal error: IllegalStateException", error.getString("message"))
        assertFalse("异常原文不该漏给调用方", reply.body.contains("boom"))
    }

    @Test
    fun commandsThatNeedTheHostSaySoWhenItIsMissing() {
        val reply = run("repo", "list", withHost = null)
        assertEquals(TerminalBridgeExit.BRIDGE, reply.exitCode)
        assertEquals(TerminalBridgeErrorCode.UNAVAILABLE, errorOf(reply).getString("code"))
        assertEquals(TerminalBridgeExit.BRIDGE, run("open", "https://x", withHost = null).exitCode)
        // 本机动作与帮助不需要壳的能力
        assertEquals(TerminalBridgeExit.OK, run("clip", "get", withHost = null).exitCode)
        assertEquals(TerminalBridgeExit.OK, run("notify", "hi", withHost = null).exitCode)
        assertEquals(TerminalBridgeExit.OK, run("help", withHost = null).exitCode)
    }

    // ───────────────── 用法 ─────────────────

    @Test
    fun usageErrorsCarryTheUsageLine() {
        val unknownCommand = errorOf(run("download", "x"))
        assertEquals(TerminalBridgeErrorCode.USAGE, unknownCommand.getString("code"))
        assertTrue(unknownCommand.getString("message").contains("bridge help"))

        val unknownOption = errorOf(run("repo", "list", "--state", "open"))
        assertEquals("unknown option: --state", unknownOption.getString("message").substringBefore(" (usage:"))
        assertTrue(unknownOption.getString("message").endsWith("(usage: repo list [--limit N] [--json] | repo view <owner/name> [--json])"))

        assertEquals(TerminalBridgeExit.USAGE, run("repo").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("repo", "delete", "o/a").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("repo", "list", "--nope").exitCode)
        assertEquals(TerminalBridgeExit.USAGE, run("repo", "list", "--limit").exitCode)
    }

    @Test
    fun jsonFlagIsAcceptedAnywhere() {
        assertEquals(TerminalBridgeExit.OK, run("repo", "--json", "list").exitCode)
        assertEquals(TerminalBridgeExit.OK, run("task", "list", "--json").exitCode)
    }

    @Test
    fun helpListsEveryCommand() {
        val text = run("help").body
        TerminalBridgeScripts.COMMANDS.forEach { assertTrue("帮助里要有 $it", text.contains("\n$it ")) }
        assertTrue(text.contains("--json"))
        val json = JSONObject(run("help", "--json").body)
        assertEquals(TerminalBridgeScripts.COMMANDS.size, json.getJSONArray("commands").length())
        assertEquals("repo", json.getJSONArray("commands").getJSONObject(0).getString("name"))
    }

    @Test
    fun perCommandHelpPrintsItsUsage() {
        val reply = run("issue", "--help")
        assertEquals(TerminalBridgeExit.OK, reply.exitCode)
        assertTrue(reply.body.startsWith("usage: issue list <owner/name>"))
        assertEquals(emptyList<String>(), host.calls)
    }

    @Test
    fun emptyListsPrintNothing() {
        val empty = object : TerminalBridgeHost by host {
            override suspend fun repoList(limit: Int): List<BridgeRepo> = emptyList()
        }
        assertEquals("", run("repo", "list", withHost = empty).body)
        assertEquals("", run("repo", "list", "--json", withHost = empty).body)
    }
}
