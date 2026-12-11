package com.branchbase.messages

import com.branchbase.cache.PageCache
import com.branchbase.ui.settings.SettingsKeys
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳接线的钉子（M3）：模块只认端口，**接错了不会有任何编译错误** —— 表现是缓存永不命中、
 * 用户数据换了个文件、或者凭据 / 日志锚点悄悄接空。所以按仓库里已有的套路扫源码 + 对拍字面量。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class MessageShellWiringTest {

    private fun source(path: String): String {
        val f = File(path)
        assertTrue("找不到文件：${f.absolutePath}（单测工作目录应为 app 模块根）", f.exists())
        return f.readText()
    }

    private val shell = source("src/main/java/com/branchbase/messages/MessageShell.kt")
    private val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")

    @Test
    fun `模块算的缓存键与壳的键函数逐字一致`() {
        // 换了前缀 = 升级后旧缓存全成孤儿（首页与消息页各拉各的）
        val path = "/notifications?per_page=50&all=true"
        assertEquals(PageCache.notificationKey(path), MessageKeys.notificationsKey(path))
        val url = "https://api.github.com/repos/o/r/issues/comments/9"
        assertEquals(PageCache.notificationKey("preview:$url"), MessageKeys.previewKey(url))
    }

    @Test
    fun `已丢弃的键名与设置里的常量是同一个字面量`() {
        val prefs = object : MessagePrefs {
            val writes = mutableListOf<String>()
            override fun getString(key: String): String? = null
            override fun getStringSet(key: String): Set<String>? = null
            override fun putString(key: String, value: String?) {
                writes += key
            }
        }
        com.branchbase.messages.state.NotifDiscard(prefs).add(listOf("d1"))
        assertEquals(listOf(SettingsKeys.NOTIF_DISCARDED), prefs.writes)
        assertEquals("notif_discarded", SettingsKeys.NOTIF_DISCARDED)
    }

    @Test
    fun `消息走通知类型_首页两路走首页类型`() {
        // 类型决定 TTL（通知 2 分钟 / 首页 5 分钟）；接反了首页那份缓存就丢了
        assertTrue("消息那一路要用 PageCache.TYPE_NOTIFICATION", shell.contains("PageCache.TYPE_NOTIFICATION"))
        assertTrue("首页两路要用 PageCache.TYPE_HOME", shell.contains("PageCache.TYPE_HOME"))
        assertTrue("搜索取数要由壳注入", shell.contains("search = BridgeSearch(session)"))
    }

    @Test
    fun `本地状态绑到 notif_state 且日志走消息守护`() {
        assertTrue("已读 / 归档 / 丢弃要落在 notif_state", shell.contains("NotifPrefs.get(app)"))
        assertTrue("每轮一行日志的锚点不能变", shell.contains("MessageSources.LOG_TAG"))
    }

    @Test
    fun `单例在 Application 里最先建`() {
        val init = app.indexOf("MessageShell.init(this)")
        val logs = app.indexOf("LogManager.init(this)")
        assertTrue("Application.onCreate 里要建消息单例", init >= 0)
        assertTrue("要早于启动路径上第一笔磁盘 IO（否则页面侧薄封装可能先取到未初始化的单例）", init < logs)
    }

    @Test
    fun `两份实例共用一份读策略`() {
        // 限流退避按账号全局（用户 2026-12-12 裁决「全读路退避」）：消息与首页两路各自建实例，
        // 退避窗口与能力降级必须落在同一份策略上，否则首页搜索会在通知被限流时照发请求。
        assertTrue("两个实例都要传同一份策略", shell.contains("policy = sharedPolicy(app)"))
        assertTrue("策略要按账号单例", shell.contains("private fun sharedPolicy(app: Context): ReadPolicy"))
    }

    @Test
    fun `缓存端口带上校验值与真正的续期`() {
        // M1 只加了两列 schema；M5 起条件请求靠这三处：读带校验值、写带校验值、304 只推窗口。
        assertTrue("读要带校验值与落库时刻", shell.contains("manager.entry(key, type"))
        assertTrue("写要带两列校验值", shell.contains("manager.put(key, type, entry.body, entry.etag, entry.lastModified)"))
        assertTrue("304 续期不许再靠「读旧 body 再写回」", shell.contains("manager.touch(key, type, nowMs)"))
    }

    @Test
    fun `薄封装都接到单例上而不是各自持状态`() {
        val guardian = source("src/main/java/com/branchbase/ui/notification/MessageGuardianFacade.kt")
        assertTrue(guardian.contains("MessageShell.sources(context).fetch("))
        assertTrue(guardian.contains("MessageShell.homeSearch(context).fetchSearch("))
        assertTrue("首页首屏进模块前要先做 notif_state 的一次性迁移", guardian.contains("NotifPrefs.ensureMigrated(context)"))
        assertTrue(
            "限流退避的剩余秒数要经薄封装给页面（手动刷新据此告知「约 N 秒后再试」）",
            guardian.contains("MessageShell.sources().policy.backoffRemainingSec()"),
        )

        val snapshot = source("src/main/java/com/branchbase/ui/notification/NotifSnapshotFacade.kt")
        assertTrue(snapshot.contains("MessageShell.sources().snapshot"))

        val state = source("src/main/java/com/branchbase/ui/notification/NotifStateFacade.kt")
        listOf("readStore", "discard", "archive").forEach {
            assertTrue("$it 要经单例转手", state.contains("MessageShell.sources(context).$it"))
        }

        val review = source("src/main/java/com/branchbase/ui/notification/NotifReviewFacade.kt")
        assertTrue("富化缓存要按当前账号分桶", review.contains("MessageShell.sources().session.accountKey"))

        // M4 的三个薄封装（都换了文件名，避免同包同名生成重复 facade）
        val security = source("src/main/java/com/branchbase/ui/notification/SecurityAlertFacade.kt")
        assertTrue("安全告警取数要经单例转手", security.contains("MessageShell.sources(context).security"))
        val workflow = source("src/main/java/com/branchbase/ui/notification/WorkflowRunFacade.kt")
        assertTrue("run 解析要经单例转手", workflow.contains("MessageShell.sources(context).workflow"))
        val mutation = source("src/main/java/com/branchbase/ui/notification/NotifMutationFacade.kt")
        assertTrue("写操作要经单例转手", mutation.contains("MessageShell.sources(context).mutations"))
    }
}
