package com.branchbase.core

import com.branchbase.cache.PrefsJsonCache
import com.branchbase.ui.log.HardwareTier
import com.branchbase.ui.log.hardwareTierOf
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M2 412 / versionCode 417 的「冷启动解绑」钉子。
 *
 * 本单把设置文件从 `branchbase`（283 KB，混了大 JSON）拆成 `ui_settings` + 各自独立的
 * 文件 / prefs，并把启动后台工作收进首帧后的结构化协程。这些改动大多没有可直接断言的
 * 运行时结果（共享内存里的 prefs / 文件系统），所以：
 * - **纯函数**（键白名单、文件头编解码、TTL、硬件档位）用值断言；
 * - **接线**（不许再有裸线程、不许在主线程解析大 JSON、头像必须切 IO）用源码扫描，
 *   套路同 `StartupMarkerTest` / `ImeInsetsTest`。
 */
class PrefsSplitTest {

    private fun source(path: String): String {
        val f = File(path)
        assertTrue("找不到文件：${f.absolutePath}（单测工作目录应为 app 模块根）", f.exists())
        return f.readText()
    }

    // ── ① 拆分后的文件与键归属 ──────────────────────────────────────────

    @Test
    fun `设置文件是_ui_settings_且备份白名单只放行它`() {
        assertEquals("设置文件必须是 ui_settings.xml", "ui_settings", AppPrefs.FILE)
        assertEquals("旧文件只作为迁移源", "branchbase", AppPrefs.LEGACY_FILE)
        assertEquals(
            "SettingsKeys 必须指向同一个文件名（否则设置读写分家）",
            AppPrefs.FILE,
            com.branchbase.ui.settings.SettingsKeys.PREFS,
        )
    }

    @Test
    fun `凭据与大对象都不进设置文件`() {
        // 凭据：必须留给 CredentialVault（旧明文由它迁移后删除）
        listOf("accounts", "session", "translate.deepseek.key", "git_proxy", "web_cookie:github.com").forEach {
            assertFalse("$it 是凭据，不能复制进 ui_settings", AppPrefs.shouldMigrateKey(it))
        }
        // 大 JSON 网络缓存：迁到 PrefsJsonCache
        listOf("starred_repos", "my_repos", "recent_events").forEach {
            assertFalse("$it 是大 JSON 缓存，不能复制进 ui_settings", AppPrefs.shouldMigrateKey(it))
        }
        // 通知本地状态：迁到 notif_state.xml
        listOf("notif_archive", "notif_read_order", "notif_read_ids", "notif_discarded").forEach {
            assertFalse("$it 属于通知覆盖层，不能复制进 ui_settings", AppPrefs.shouldMigrateKey(it))
        }
        // 账号维度的本地登记：各自的 local prefs
        assertFalse(AppPrefs.shouldMigrateKey("avatar.repo.SunsetRNE/x"))
        assertFalse(AppPrefs.shouldMigrateKey("issue_my_reactions"))
    }

    @Test
    fun `普通设置与标量要跟着迁移`() {
        listOf(
            "commit_mode",
            "ui.theme.mode",
            "font_choice",
            "motion_level",
            "glass_navigation",
            "notif_layout",
            "current_account",
            "commit.author.name",
            "home_frequent_repos",
            "home_todo_collapsed",
            "local_repo_basics_seen",
        ).forEach {
            assertTrue("$it 是设置 / 标量，迁移时不能漏", AppPrefs.shouldMigrateKey(it))
        }
    }

    @Test
    fun `清理旧文件时凭据键永远不删`() {
        listOf("accounts", "session", "translate.deepseek.key", "git_proxy", "web_cookie:github.com").forEach {
            assertFalse("$it 只能由 CredentialVault 迁移后删除", AppPrefs.shouldCleanLegacyKey(it))
        }
        listOf("starred_repos", "notif_archive", "commit_mode", "avatar.repo.a/b").forEach {
            assertTrue("$it 在迁移成功后应被清理", AppPrefs.shouldCleanLegacyKey(it))
        }
    }

    // ── ② 大 JSON 文件缓存（头 / TTL） ──────────────────────────────────

    @Test
    fun `文件缓存头能往返且坏头被拒绝`() {
        val raw = PrefsJsonCache.encodeEntry(1_700_000_000_000L, """[{"id":1}]""")
        val entry = PrefsJsonCache.decodeEntry(raw)
        assertEquals(1_700_000_000_000L, entry?.savedAtMs)
        assertEquals("""[{"id":1}]""", entry?.json)

        assertNull("没有换行的头是坏文件", PrefsJsonCache.decodeEntry("v1 123"))
        assertNull("版本不对必须当损坏", PrefsJsonCache.decodeEntry("v2 123\n[]"))
        assertNull("时间戳不是数字必须当损坏", PrefsJsonCache.decodeEntry("v1 abc\n[]"))
        assertNull("正文为空必须当损坏", PrefsJsonCache.decodeEntry("v1 123\n  "))
    }

    @Test
    fun `TTL_是五分钟_未来时间戳按过期处理`() {
        assertEquals("计划口径：5 分钟", 5 * 60 * 1000L, PrefsJsonCache.TTL_MS)
        val now = 1_700_000_000_000L
        assertTrue("刚写入是新鲜的", PrefsJsonCache.isFresh(now, now))
        assertTrue("差 1ms 到 5 分钟仍新鲜", PrefsJsonCache.isFresh(now - PrefsJsonCache.TTL_MS + 1, now))
        assertFalse("超过 5 分钟过期", PrefsJsonCache.isFresh(now - PrefsJsonCache.TTL_MS - 1, now))
        assertFalse("savedAt=0 是旧 prefs 抄来的，视为过期", PrefsJsonCache.isFresh(0L, now))
        assertFalse("未来时间戳（时钟回拨）不能永远新鲜", PrefsJsonCache.isFresh(now + 10, now))
    }

    // ── ③ 硬件档位（内存缓存派生） ──────────────────────────────────────

    @Test
    fun `硬件档位按内存与核数分三档`() {
        assertEquals(HardwareTier.HIGH, hardwareTierOf(12L * 1024, 8))
        assertEquals(HardwareTier.MID, hardwareTierOf(6L * 1024, 6))
        assertEquals(HardwareTier.LOW, hardwareTierOf(3L * 1024, 4))
        assertEquals("内存够但核少不算高档", HardwareTier.MID, hardwareTierOf(16L * 1024, 4))
    }

    // ── ④ 启动链接线（源码级） ──────────────────────────────────────────

    @Test
    fun `MainActivity_不再有裸线程和主线程_git_初始化`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertFalse("启动线程要收进 StartupWork，不能再写裸 Thread {", main.contains("Thread {"))
        assertFalse("启动后台工作不许 runBlocking", main.contains("runBlocking"))
        assertFalse("git CA/代理初始化已移到 RustRuntime", main.contains("gitInitSsl"))
        assertTrue("首帧后要启动 StartupWork", main.contains("StartupWork.startAfterFirstFrame(this)"))
    }

    @Test
    fun `Application_里_so_与_CA_走后台单飞`() {
        val app = source("src/main/java/com/branchbase/BranchbaseApp.kt")
        assertTrue("Rust 引擎必须在 Application 就启动（后台单飞）", app.contains("RustRuntime.start(this)"))
        assertTrue("阶段标记要跟着搬", app.contains("启动 ▸ JNI 库与 git 证书（后台单飞：loadLibrary + CA）"))
    }

    @Test
    fun `头像解码必须在_IO_线程_且保留同帧内存直出`() {
        val avatar = source("src/main/java/com/branchbase/core/AvatarMemory.kt")
        assertTrue("loadOrNull 必须切 Dispatchers.IO（issue #4 P0-4）", avatar.contains("withContext(Dispatchers.IO)"))
        assertTrue("同步 get 必须保留（首帧直出不走调度）", avatar.contains("fun get(login: String, px: Int, version: Int): Bitmap?"))
    }

    @Test
    fun `设备档案异步采集_退出上报异步且先筛后读栈`() {
        val profile = source("src/main/java/com/branchbase/ui/log/DeviceProfile.kt")
        assertTrue("DeviceProfile 要有异步入口", profile.contains("fun logAsync(activity: Activity)"))
        assertTrue("硬件档位要缓存在内存里", profile.contains("lastTier"))

        val exit = source("src/main/java/com/branchbase/ui/log/ExitReport.kt")
        assertTrue("上报必须入协程，不能同步压在 Application.onCreate", exit.contains("scope.launch"))
        assertTrue("先抄便宜字段（不读栈）", exit.contains("includeTrace = false"))
        assertTrue("只给挑中的记录回读 trace", exit.contains("info.readTraceCapped()"))
    }

    @Test
    fun `首页大_JSON_不再读写_SharedPreferences`() {
        val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")
        listOf("starred_repos", "recent_events").forEach {
            assertFalse("首页缓存 $it 不能再经 prefs 读写", home.contains("prefs.getString(\"$it\""))
        }
        assertTrue("首页要读文件缓存", home.contains("PrefsJsonCache.readEntry"))
        assertTrue("首页要写文件缓存", home.contains("PrefsJsonCache.write"))

        val frequent = source("src/main/java/com/branchbase/ui/home/FrequentReposScreen.kt")
        assertTrue(frequent.contains("PrefsJsonCache.readEntry"))
        assertTrue(frequent.contains("PrefsJsonCache.write"))
    }

    @Test
    fun `通知本地状态有独立文件且不在设置里`() {
        val notif = source("src/main/java/com/branchbase/ui/notification/NotifPrefs.kt")
        assertEquals("notif_state", readConst(notif, "FILE"))
        assertTrue("要有一次性迁移", notif.contains("suspend fun ensureMigrated"))
        assertTrue(
            "通知 Store 必须读独立文件（M3 起经 `MessagePrefs` 端口：壳的适配要绑到 `NotifPrefs.get`）",
            source("src/main/java/com/branchbase/messages/MessageShell.kt")
                .contains("NotifPrefs.get(app)"),
        )
    }

    private fun readConst(code: String, name: String): String? =
        Regex("""const val $name = "([^"]+)"""").find(code)?.groupValues?.get(1)
}
