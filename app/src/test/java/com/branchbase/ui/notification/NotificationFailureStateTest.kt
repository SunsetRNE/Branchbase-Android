package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息页**失败态 / 过期兜底**的源码钉子（479 走查）。
 *
 * ## 为什么是源码钉子
 *
 * 这三处都在 `@Composable` 的页面体里（`scope.launch { … }` + Compose 状态），JVM 单测里没有
 * `LazyColumn` / `PullToRefreshBox` 可驱动；而它们恰好是「出问题时不报错、只是骗人」的那一类：
 * 失败被写成成功、失败被写成「到底了」、失败连一个字都不说。所以按仓库里已有的套路
 * （`NotificationVirtualizedListTest` / `NotificationUndoAndMarkAllTest`）扫源码钉住。
 *
 * ## 走查结论（逐项；代码级，真机未验）
 *
 * | 情形 | 478 的实现 | 479 |
 * |---|---|---|
 * | 非手动回源失败 + 有过期缓存 | 走 `STALE_FALLBACK` → 内容态 | 符合，不动 |
 * | 手动刷新失败 | 不兜底（对），但**一个信号都没有** | 补一条提示 |
 * | 缓存命中 / 过期兜底时的 `GET … → 200` 日志 | 照打（把没发请求 / 回源失败写成成功） | 只在真的回源时打 |
 * | 分页失败 | `hasMore = false` → footer 消失 = 谎称到底且无法重试 | 保持 footer（可点、可自动重试） |
 * | 「我参与的」失败 | 退回客户端近似口径（设计如此） | 符合，不动 |
 * | 加载指示器遇到异常 | 不复位（转圈转到底） | `finally` 复位 |
 * | 已读后失效 `home:unread` 键 | 478 后已无读取方（死代码） | 删除 |
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 *
 * M3：守护的实现搬进了 `:messages`（`MessageSources`），页面仍调壳的薄封装 `MessageGuardian.fetch(...)`；
 * 结局枚举 `Source` 成了模块的顶层 `FetchSource`（嵌套类型没法在薄封装里原名转出）。
 * M4：写操作后的「删列表缓存键 + 让快照失效」搬进了模块的 `mutation/NotifMutations.kt`，
 * 所以最后一条改成扫模块源码（页面不再自己删键）。
 * M6：页面本体搬进了 `:messages`（`ui/NotificationScreen.kt`），路径与几处字面量跟着改
 * （壳薄封装 `MessageGuardian.fetch` → 模块的 `sources.fetch`；`Logger.net` → `host.logNet`；`R.string` → 文案 key）。
 */
class NotificationFailureStateTest {

    private val path = "../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt"
    private val source = File(path).readText()

    private val loadBody: String by lazy {
        val body = source.substringAfter("fun load(force: Boolean = false) {")
            .substringBefore("// 加载更早的通知（`before` 游标分页）")
        assertFalse("找不到 load() 的函数体（锚点写歪了）", body.contains("fun loadMore()"))
        body
    }

    private val loadMoreBody: String by lazy {
        val body = source.substringAfter("fun loadMore() {")
            .substringBefore("/** 拉取服务端口径的「我参与的」")
        assertFalse("找不到 loadMore() 的函数体（锚点写歪了）", body.contains("fun loadParticipating()"))
        body
    }

    private val participatingBody: String by lazy {
        val body = source.substringAfter("fun loadParticipating() {")
            .substringBefore("// Tab 保活")
        assertFalse("找不到 loadParticipating() 的函数体（锚点写歪了）", body.contains("PageResumeEffect"))
        body
    }

    @Test
    fun `回源成功日志只在真的回源时打`() {
        // 缓存命中（FRESH_CACHE）与过期兜底（STALE_FALLBACK）也走「成功」分支；
        // 照记 200 会把「一个请求都没发」和「回源失败、给的是旧数据」都写成成功。
        // M5：结局判定改成 `when (fetched.source)`（304 要单记一行，不能写成 200）。
        val guard = loadBody.indexOf("when (fetched.source)")
        val log = loadBody.indexOf("host.logNet(\"GET /notifications → 200")
        assertTrue("200 那行日志必须先判结局（只认 NETWORK / RETRY_AFTER_RENEW）", guard >= 0)
        assertTrue("200 那行日志必须写在结局判定之后", log > guard)
        assertTrue(
            "401 续期后重试成功也是真的回源，要一起认",
            loadBody.contains("FetchSource.RETRY_AFTER_RENEW"),
        )
        assertTrue(
            "304 也是真的回源（请求发出去了、服务器说没变），要单记一行而不是 200",
            loadBody.contains("FetchSource.NOT_MODIFIED") &&
                loadBody.contains("host.logNet(\"GET /notifications → 304"),
        )
        assertFalse(
            "200 那行不许挂在 `else` 兜底上（缓存命中 / 兜底都要落空）",
            loadBody.contains("else -> host.logNet"),
        )
    }

    @Test
    fun `手动刷新失败要给出信号`() {
        // 规格 §5：手动刷新不兜底 ——「静默给旧数据等于骗人」。列表上还是旧内容时必须说一句。
        assertTrue(
            "手动刷新失败（手里还有内容）必须给提示，不能静默保留旧内容",
            loadBody.contains("else if (force)") &&
                loadBody.contains("NotifOwnedKey.ERROR_MESSAGES_LOAD_FAILED"),
        )
        // M5：撞上限流退避时一个请求都没发，提示要说清「约 N 秒后再试」
        assertTrue(
            "手动刷新撞限流要告知还要等多少秒",
            loadBody.contains("FetchSource.SKIPPED_BACKOFF") &&
                loadBody.contains("NotifTextKey.ERROR_MESSAGES_RATE_LIMITED"),
        )
        // 首次进入（无缓存、无快照）仍按原语义落到错误态
        assertTrue(
            "首次进入失败仍要落到错误态（带重试）",
            loadBody.contains("loadState = LoadState.Failed(strings.resolve(context, NotifOwnedKey.ERROR_MESSAGES_LOAD_FAILED))"),
        )
    }

    @Test
    fun `分页失败不把 footer 收掉`() {
        // footer 是列表里唯一承诺「还有内容」的位置：失败时收掉 = 谎称到底 + 用户没有重试入口。
        assertEquals(
            "loadMore 里只允许「真的取到空页」那一处把 hasMore 打成 false",
            1,
            Regex("""hasMore = false""").findAll(loadMoreBody).count(),
        )
        assertTrue(
            "失败分支必须留一条说明（否则下一个人会把它改回去）",
            loadMoreBody.contains("失败**不是**「没有更早的了」"),
        )
    }

    @Test
    fun `三个加载入口的指示器都在 finally 里复位`() {
        assertTrue("首屏：下拉指示器要在 finally 里收", loadBody.contains("} finally {") && loadBody.contains("refreshing = false"))
        assertTrue("分页：加载中要在 finally 里收", loadMoreBody.contains("} finally {") && loadMoreBody.contains("loadingMore = false"))
        assertTrue(
            "「我参与的」：加载中要在 finally 里收",
            participatingBody.contains("} finally {") && participatingBody.contains("participatingLoading = false"),
        )
    }

    @Test
    fun `已读失效不再删没人读的键`() {
        // 478 起首页通知那一路与消息页共用 `notifListPath()` 那个键，`home:unread` 已无读取方。
        assertFalse(
            "还在删 `home:unread`（478 之后已无读取方，是死代码）",
            source.contains("""PageCache.homeKey("unread")"""),
        )
        // M4 起「写成功后失效缓存与快照」搬进了模块的写操作层（`mutation/NotifMutations.kt`）：
        // 页面不再自己删键，模块里删的必须仍是首屏那一个键（否则回消息页直出旧数据）+ 让快照失效。
        assertFalse(
            "页面不该再自己删列表缓存键（已搬进模块）",
            source.contains("cache.delete("),
        )
        val mutations = File("../messages/src/main/java/com/branchbase/messages/mutation/NotifMutations.kt").readText()
        assertTrue(
            "消息列表的键仍要失效（否则回消息页直出旧数据）",
            mutations.contains("cache.delete(MessageKeys.notificationsKey(notifListPath()))"),
        )
        assertTrue(
            "进程内快照也要一起失效（首页徽标与消息页同源）",
            mutations.contains("snapshot.invalidate()"),
        )
    }

    @Test
    fun `消息页三处回源仍走守护`() {
        // 401 自愈 / 过期兜底 / 统一日志都在 `MessageGuardian` 里，页面不许绕开它自己发请求。
        assertEquals(
            "消息页应恰好三处走 sources.fetch（首屏 / 分页 / 我参与的）",
            3,
            Regex("""sources\.fetch\(""").findAll(source).count(),
        )
        assertTrue("首屏：手动刷新不兜底", loadBody.contains("staleOnFailure = !force"))
        assertTrue("分页：不兜底（给旧的一页只会重复条目）", loadMoreBody.contains("staleOnFailure = false"))
    }
}
