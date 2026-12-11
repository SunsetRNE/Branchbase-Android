package com.branchbase.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 两级缓存管理器单测：L2 命中回填 L1、读路径不写库、清扫节流、删除要两层一起删、
 * 清扫不误伤「刚过期」的行（否则先直出再回源形同不存在）。
 *
 * 用内存版假 DAO（[SearchCacheDao] 是接口，见 [FakeSearchCacheDao]），不依赖 Room / Android ——
 * 这几条规则出错的后果都是「静默变慢」：读一次缓存写一次库、删了 L2 又被 L1 直出回来，
 * 都不会报错，只会在真机上表现为「重进页面还是慢」。
 *
 * ⚠️ **协程用例用 ASCII 方法名**：`runBlocking { }` 的 lambda 会被编译成一个匿名类，
 * 类名里带着所在方法名 —— 反引号中文方法名 + lambda 会让编译器去写一个含中文的 class 文件，
 * 在 locale 非 UTF-8 的机器上直接
 * `java.nio.file.InvalidPathException: Malformed input or input contains unmappable characters`
 * （报出来却是「Internal compiler error」，真因在 `e:` 那一行）。
 * 反引号中文名本身没问题（下面的纯函数用例就是），**别在它里面写 lambda**。
 */
class SearchCacheManagerTest {

    private fun row(key: String, type: String, data: String, expireAt: Long) =
        SearchCacheEntity(key = key, type = type, data = data, createdAt = 1L, expireAt = expireAt)

    /** L2（磁盘）命中后必须回填 L1，否则「同页重进」永远还是走磁盘那一遍。 */
    @Test
    fun l2HitBackfillsL1() = runBlocking {
        val dao = FakeSearchCacheDao()
        val memory = MemoryCache()
        val mgr = SearchCacheManager(dao, memory, scope = { "" })
        dao.rows["k"] = row("k", PageCache.TYPE_PROFILE, "JSON", expireAt = Long.MAX_VALUE)

        assertEquals("JSON", mgr.get("k", PageCache.TYPE_PROFILE))
        assertEquals("L2 命中要回填 L1", 1, memory.size)
        assertEquals("第二次应命中 L1（值一致）", "JSON", mgr.get("k", PageCache.TYPE_PROFILE))
    }

    /**
     * 读路径不许写库 —— 历史实现 `get()` 的第一行就是 `deleteExpired(now)`，
     * 于是「打开一个页面」在磁盘上平白多出几笔 DELETE 事务。
     *
     * ⚠️ 断言的是**契约**而不是「第一次 put 一定清扫」：节流状态
     * （`SearchCacheManager.lastSweepAt`）是**进程级**的，别的用例可能已经消费掉那次机会 ——
     * 按执行顺序写断言会变成随机红。
     */
    @Test
    fun readsNeverWrite() = runBlocking {
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })

        repeat(3) { mgr.get("miss$it", PageCache.TYPE_PROFILE) }
        mgr.getStale("miss-x", PageCache.TYPE_PROFILE)
        mgr.isFresh("miss-y", PageCache.TYPE_PROFILE)
        assertEquals("读路径不许写库", 0, dao.deleteExpiredCalls)

        mgr.put("k", PageCache.TYPE_PROFILE, "JSON")
        val afterFirstPut = dao.deleteExpiredCalls
        mgr.put("k2", PageCache.TYPE_PROFILE, "JSON2")
        assertEquals("连续写入之间不再重复清理（节流）", afterFirstPut, dao.deleteExpiredCalls)
        assertTrue("写入最多触发一次清扫（进程内节流）", afterFirstPut <= 1)
    }

    /** 清扫节流判定（纯函数，不受进程内共享状态影响）。 */
    @Test
    fun `清扫节流判定是纯函数`() {
        val interval = 5 * 60 * 1000L
        assertTrue("本进程还没清过（lastSweepAt=0）时要清", SearchCacheManager.shouldSweep(1_000_000L, 0L, interval))
        assertFalse(SearchCacheManager.shouldSweep(1_000_000L, 1_000_000L, interval))
        assertFalse(SearchCacheManager.shouldSweep(1_000_000L + interval - 1, 1_000_000L, interval))
        assertTrue(SearchCacheManager.shouldSweep(1_000_000L + interval, 1_000_000L, interval))
    }

    /** 删除必须两层一起删：只删 L2 的话，下一次 `getStale` 会把 L1 里的旧值又直出回来。 */
    @Test
    fun deleteClearsBothLayers() = runBlocking {
        val dao = FakeSearchCacheDao()
        val memory = MemoryCache()
        val mgr = SearchCacheManager(dao, memory, scope = { "" })
        mgr.put("k", PageCache.TYPE_NOTIFICATION, "OLD")
        assertTrue(mgr.getStale("k", PageCache.TYPE_NOTIFICATION) != null)

        mgr.delete("k")
        assertNull("L1 里不能残留", memory.getStale("k", PageCache.TYPE_NOTIFICATION))
        assertNull("L2 里也不能残留", mgr.getStale("k", PageCache.TYPE_NOTIFICATION))
    }

    /** 写入的 `expireAt` 必须由类型 TTL 决定（打错类型字符串会静默变成默认 30 分钟）。 */
    @Test
    fun putUsesTypeTtl() = runBlocking {
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })
        val before = System.currentTimeMillis()
        mgr.put("k", PageCache.TYPE_NOTIFICATION, "JSON")
        val saved = dao.rows.getValue("k")
        assertEquals(PageCache.TYPE_NOTIFICATION, saved.type)
        val expected = before + SearchCacheManager.ttlFor(PageCache.TYPE_NOTIFICATION)
        assertTrue(
            "expireAt 与类型 TTL 不符：${saved.expireAt - before}",
            abs(saved.expireAt - expected) < 5_000,
        )
    }

    /**
     * 清扫**不许**删掉「刚过期」的行 —— 那正是 [SearchCacheManager.getStale]
     * （先直出再回源）要服务的那批，按 `now` 删等于把整条 stale-while-revalidate 废掉。
     *
     * 现场（真机日志 2026-09-22，v1.0.64）：`无缓存可直出 profile:…:repos` 5 次，
     * 而同一份数据上一场会话明明写过 —— 跨会话的「先直出」一次都没生效。
     *
     * 用 [SearchCacheManager.sweepNow] 绕开进程级节流（节流本身另有纯函数用例），
     * 否则断言会随用例执行顺序变红。
     */
    @Test
    fun sweepSparesRecentlyStaleRows() = runBlocking {
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })
        val now = System.currentTimeMillis()
        dao.rows["fresh"] = row("fresh", PageCache.TYPE_PROFILE, "A", expireAt = now + 60_000)
        dao.rows["stale-1h"] = row("stale-1h", PageCache.TYPE_PROFILE, "B", expireAt = now - 3_600_000)
        dao.rows["stale-25h"] = row("stale-25h", PageCache.TYPE_PROFILE, "C", expireAt = now - 25 * 3_600_000L)

        assertEquals("只该删「过期超过宽限期」的那一条", 1, mgr.sweepNow(now))
        assertEquals(setOf("fresh", "stale-1h"), dao.rows.keys)
        // 关键一步：没被删掉的过期行仍然直得出来 —— 这才是「先直出再回源」的前提
        assertEquals("B", mgr.getStale("stale-1h", PageCache.TYPE_PROFILE))
    }

    /** 宽限期要长过一个正常的会话间隔，否则跨会话的「先直出」还是白搭。 */
    @Test
    fun `过期宽限期足够覆盖一次会话`() {
        assertTrue(
            "宽限期至少要有小时级：${SearchCacheManager.STALE_GRACE_MS}",
            SearchCacheManager.STALE_GRACE_MS >= 60 * 60 * 1000L,
        )
    }

    /**
     * 列表页要区分「新鲜」与「已过期」：新鲜时直出后不回源，过期时直出后回源。
     * 419 之前 6 个列表只读 `getStale`，每次重新可见都无条件 GET —— 缓存在请求这一层没生效。
     */
    @Test
    fun cachedValueCarriesFreshness() = runBlocking {
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })
        val now = System.currentTimeMillis()
        dao.rows["fresh"] = row("fresh", PageCache.TYPE_PROFILE, "F", expireAt = now + 60_000)
        dao.rows["stale"] = row("stale", PageCache.TYPE_PROFILE, "S", expireAt = now - 60_000)

        val fresh = mgr.getCached("fresh", PageCache.TYPE_PROFILE)
        assertEquals("F", fresh?.data)
        assertTrue("TTL 内必须标新鲜", fresh?.fresh == true)

        val stale = mgr.getCached("stale", PageCache.TYPE_PROFILE)
        assertEquals("S", stale?.data)
        assertFalse("过期数据仍要直出，但新鲜度必须是 false", stale?.fresh == true)

        assertNull("没有缓存时返回 null", mgr.getCached("miss", PageCache.TYPE_PROFILE))
    }

    /** M5：条件请求的校验值要能写进去、读出来（两层都带着），否则消息那一路永远发不出条件头。 */
    @Test
    fun validatorsRoundTripThroughBothLayers() = runBlocking {
        val dao = FakeSearchCacheDao()
        val memory = MemoryCache()
        val mgr = SearchCacheManager(dao, memory, scope = { "" })
        mgr.put("k", PageCache.TYPE_NOTIFICATION, "JSON", etag = "W/\"abc\"", lastModified = "Thu, 25 Oct 2012 15:16:27 GMT")

        val fromL2 = mgr.entry("k", PageCache.TYPE_NOTIFICATION)
        assertEquals("W/\"abc\"", fromL2?.etag)
        assertEquals("Thu, 25 Oct 2012 15:16:27 GMT", fromL2?.lastModified)
        assertEquals("JSON", fromL2?.data)
        assertTrue("落库时刻要带出来（模块的 CacheEntry.storedAtMs）", (fromL2?.createdAt ?: 0L) > 0L)

        // 第二次读走 L1：回填时不能把校验值弄丢
        val fromL1 = mgr.entry("k", PageCache.TYPE_NOTIFICATION)
        assertEquals("W/\"abc\"", fromL1?.etag)
        assertEquals("Thu, 25 Oct 2012 15:16:27 GMT", fromL1?.lastModified)

        dao.rows["old"] = row("old", PageCache.TYPE_NOTIFICATION, "OLD", expireAt = System.currentTimeMillis() - 1)
        assertNull("只要未过期的：过期条目 freshOnly 读不到", mgr.entry("old", PageCache.TYPE_NOTIFICATION, freshOnly = true))
        assertEquals("忽略 TTL 时仍读得到", "OLD", mgr.entry("old", PageCache.TYPE_NOTIFICATION)?.data)
    }

    /** M5：304 续期只推窗口，body 与两列校验值一个字都不动（否则下一轮又变成无条件请求）。 */
    @Test
    fun touchRenewsTheWindowWithoutTouchingBodyOrValidators() = runBlocking {
        val dao = FakeSearchCacheDao()
        val memory = MemoryCache()
        val mgr = SearchCacheManager(dao, memory, scope = { "" })
        val staleAt = System.currentTimeMillis() - 3_600_000L
        dao.rows["k"] = SearchCacheEntity(
            key = "k",
            type = PageCache.TYPE_NOTIFICATION,
            data = "JSON",
            createdAt = staleAt,
            expireAt = staleAt,
            etag = "W/\"abc\"",
            lastModified = "Thu, 25 Oct 2012 15:16:27 GMT",
        )

        val now = System.currentTimeMillis()
        mgr.touch("k", PageCache.TYPE_NOTIFICATION, now)

        val row = dao.rows.getValue("k")
        assertEquals("body 不动", "JSON", row.data)
        assertEquals("etag 不动", "W/\"abc\"", row.etag)
        assertEquals("lastModified 不动", "Thu, 25 Oct 2012 15:16:27 GMT", row.lastModified)
        assertEquals(now, row.createdAt)
        assertEquals(now + SearchCacheManager.ttlFor(PageCache.TYPE_NOTIFICATION), row.expireAt)
        assertEquals("L1 也要一起续期", "W/\"abc\"", memory.getStale("k", PageCache.TYPE_NOTIFICATION)?.etag)

        // 条目已被淘汰：什么也不做（调用方把 304 当 miss 重新无条件取一次）
        mgr.touch("gone", PageCache.TYPE_NOTIFICATION, now)
        assertNull(dao.rows["gone"])
    }

    /**
     * 写入 + 计数 + LRU 淘汰要落在 DAO 的同一次调用里（`@Transaction insertAndTrim`）。
     * 只断言条数：假 DAO 没有真事务，事务性由 `CacheIoSourceTest` 的源码钉子保证。
     */
    @Test
    fun putTrimsToMaxEntries() = runBlocking {
        val dao = FakeSearchCacheDao()
        val mgr = SearchCacheManager(dao, MemoryCache(), scope = { "" })
        repeat(SearchCacheManager.MAX_ENTRIES + 3) {
            mgr.put("k$it", PageCache.TYPE_PROFILE, "x$it")
        }
        assertEquals(SearchCacheManager.MAX_ENTRIES, dao.rows.size)
        assertEquals(SearchCacheManager.MAX_ENTRIES + 3, dao.insertCalls)
    }
}
