package com.branchbase.cache

import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger

/**
 * 一次缓存读取的结果：内容 + **是否还在 TTL 内**。
 *
 * 列表页的「先直出再回源」需要区分两件事：
 * - 只过期一点（[fresh] = false）：先渲染旧内容，再回源；
 * - 还在 TTL 内（[fresh] = true）：渲染后**不要回源** —— 这正是 419 修掉的
 *   「每次页面重新可见都无条件发一次网络请求」。
 */
data class CachedValue(val data: String, val fresh: Boolean)

/**
 * 一条缓存的**完整行**（M5）：body + 条件请求的两列校验值 + 落库时刻。
 *
 * 消息模块的缓存端口要靠 `etag` / `lastModified` 发条件请求（`docs/specs/github-api-ports.md` §4）；
 * `SearchCacheManager` 的老方法只回 body，所以另开这一个。
 */
data class CacheRow(
    val data: String,
    val etag: String?,
    val lastModified: String?,
    val createdAt: Long,
    val expireAt: Long,
)

/**
 * 搜索缓存管理器：**两级**（进程内 L1 + Room L2）+ LRU 淘汰 + 分类型过期时间（TTL）。
 *
 * 使用方式（在协程中）：
 * ```
 * val cached = manager.get(key, type)
 * if (cached != null) { /* 命中 */ }
 * else { /* 未命中，拉远端后 manager.put(key, type, data) */ }
 * ```
 *
 * ## 两级的分工（2026-09 加的内存层）
 *
 * | 层 | 存什么 | 命中代价 | 谁受益 |
 * |----|--------|----------|--------|
 * | L1 [MemoryCache] | 同一份 JSON 字符串 | 一次哈希查找（**同帧**） | 「重进页面」这类高频动作：切 Tab、返回再进 |
 * | L2 Room | 同上，落盘 | 跨线程 + SQL + 游标 | 冷启动、跨进程 |
 *
 * ## 读路径不再写库（修掉的一处浪费）
 *
 * 原实现 `get()` 的第一行是 `dao.deleteExpired(now)` —— **每读一次缓存就写一次库**
 * （DELETE 事务）。重进一个页面往往要读好几个 key，于是「打开页面」这件事在磁盘上
 * 平白多出几笔写。现在过期清理挪到 [sweepIfDue]：**每个进程一次 + 之后每 5 分钟一次**，
 * 由写入路径触发，读路径只剩查询。
 *
 * ## 命中日志
 *
 * 四种结果都记一条 DEBUG（`缓存` tag）：`L1 命中` / `L2 命中` / `直出（含过期）` / `未命中`。
 * 「重进页面到底还付了什么」这个问题，此前只能靠猜 —— 页面自己那句 `GET /xxx → 200`
 * 无论命中与否都会打，证明不了任何事。
 */
class SearchCacheManager(
    private val dao: SearchCacheDao,
    private val memory: MemoryCache = sharedMemoryCache,
    /**
     * 缓存命名空间（当前账号 id）。空串 = 不加前缀（单测用）。
     *
     * 为什么在**这一层**加前缀而不是在每个 `PageCache.xxxKey` 里拼：key 的生成点有几十处，
     * 任何一处漏拼就是「可能读到别的账号的数据」；而读/写只有这里一组方法。前缀在这里加，
     * 上游调用方一行都不用改，也不可能漏。
     */
    private val scope: () -> String = com.branchbase.core.SessionRepository::cacheScope,
) {

    /** 实际落库/进内存的键：`<accountId>:<原始 key>`。切号后旧数据自然不再命中。 */
    private fun scoped(key: String): String {
        val ns = scope()
        return if (ns.isEmpty()) key else "$ns:$key"
    }

    companion object {
        /**
         * 最大缓存条目数（超出则 LRU 淘汰最旧）。
         *
         * 预加载会把「仓库信息 / README / 语言 / 贡献者 / 分支」一次性写入（每仓库最多 5 条），
         * 100 条只够 20 个仓库；提到 160 条可覆盖约 30 个仓库的往返，同时不至于让
         * 大 README（数百 KB）把库撑爆。
         */
        const val MAX_ENTRIES = 160

        /** 过期清理的最小间隔（进程内节流，见 [sweepIfDue]）。 */
        private const val SWEEP_INTERVAL_MS = 5 * 60 * 1000L

        /**
         * 过期之后**还能被直出多久**（[getStale] 的可用窗口），也是清扫的宽限期。
         *
         * 为什么清扫不能直接按 `expireAt <= now` 删：那删掉的正好是 [getStale]
         * （stale-while-revalidate 的「先直出」）要服务的那批行 —— 两条机制互相抵消，
         * 「先直出再回源」只剩「上一次清扫之后的 5 分钟」里成立。
         *
         * 真机日志（2026-09-22，v1.0.64）就是这个后果：`无缓存可直出 profile:…:repos`
         * 出现 5 次，而同一份数据上一场会话明明写过（`L2 直出（含过期）…（已回填 L1）`）。
         * 于是「隔一会儿再进个人主页」永远是冷启动 + 一次 `/user/repos` 往返。
         *
         * 现在改成**只删过期超过这个宽限期的行**：过期不等于没用，过期太久才是。
         * 容量另有 [MAX_ENTRIES] 的 LRU 兜着（写入路径按条数淘汰最旧），不会无限涨。
         */
        const val STALE_GRACE_MS = 24 * 60 * 60 * 1000L

        /** 上次清理时间（进程级）。0 表示本进程还没清过。 */
        @Volatile
        private var lastSweepAt = 0L

        /**
         * 该不该做一次过期清理（纯函数，便于单测）。
         *
         * 提出来是因为「节流」这件事只能靠时间判断，而时间在单测里不可控 ——
         * 判断留在 [sweepIfDue] 里就只能测「调用了几次」这种间接事实。
         */
        internal fun shouldSweep(
            now: Long,
            lastSweepAt: Long,
            intervalMs: Long = SWEEP_INTERVAL_MS,
        ): Boolean = now - lastSweepAt >= intervalMs

        /**
         * 不同类型的缓存有效期（毫秒）。
         * 代码搜索速率限制最严（10次/分钟），缓存更久。
         *
         * ⚠️ 键是**稳定内部键**，不是界面文案：
         * 搜索类走 `SearchType.cacheKey`（`code` / `repos` / …，见 `ui/search/SearchType.kt`），
         * 页面类走 `PageCache` / `PreloadStore` 里那些常量。
         * 两者都**不许**跟着界面语言变 —— 缓存是落库的，键一变旧行就全成孤儿。
         *
         * 改前这里是 7 个中文字面量在派发（`"代码"` / `"仓库"` …），其中 `"Issues"`
         * 还是个**大小写错的死分支**：搜索类型实际叫「议题」，于是议题搜索的 TTL
         * 一直落在 `else`（30 分钟），而不是它想要的 15 分钟。
         */
        fun ttlFor(type: String): Long = when (type) {
            "code" -> 60 * 60 * 1000L          // 1 小时（代码搜索速率限制最严，缓存更久）
            "repos" -> 30 * 60 * 1000L         // 30 分钟
            "分支" -> 30 * 60 * 1000L          // 30 分钟（分支列表变化不频繁）
            "README" -> 30 * 60 * 1000L        // 30 分钟（README 渲染 HTML 缓存）
            // 议题 / 拉取请求 / 用户搜索：变化快，且都有速率限制
            "issues", "pulls", "users" -> 15 * 60 * 1000L // 15 分钟
            "commits" -> 10 * 60 * 1000L       // 10 分钟（提交搜索也有速率限制）
            "topics" -> 60 * 60 * 1000L        // 1 小时（主题变化慢）
            // 仓库详情页元数据（翻仓库时最常重复拉取的部分）
            "仓库信息" -> 15 * 60 * 1000L      // 15 分钟（star 数/默认分支等变化不频繁）
            // 当前用户与仓库的关系（星标双向态 / Watch 档位 / 复刻能力）：
            // 只给 5 分钟 —— 它决定按钮点下去做什么，太旧会把「已星标」显示成「星标」。
            // 换来的是「返回上一层再进来」不再重复一次判定请求。
            "仓库关系" -> 5 * 60 * 1000L
            "仓库语言" -> 60 * 60 * 1000L      // 1 小时（语言构成几乎不变）
            "仓库贡献者" -> 30 * 60 * 1000L    // 30 分钟
            // 仓库内列表页（代码树/Issue/PR/提交/工作流/发布）：切 tab 秒开，但不能太旧
            "仓库列表" -> 5 * 60 * 1000L       // 5 分钟
            // 详情页（Issue/PR/提交/Release/工作流 run/分支列表/对比/工作流 YAML）
            "页面详情" -> 5 * 60 * 1000L       // 5 分钟（详情变化慢，返回再进应秒开）
            // 文件内容：同一文件反复查看（读代码、对照 diff）命中率最高
            "文件内容" -> 10 * 60 * 1000L      // 10 分钟
            // 首页仪表盘计数（未读通知/待评审/指派给我）
            "首页" -> 5 * 60 * 1000L           // 5 分钟
            // 通知：既要有「未读」的时效性，也要避免每次进页面都转圈
            "通知" -> 2 * 60 * 1000L           // 2 分钟
            // 个人主页（我的仓库/贡献日历/活动）
            "个人主页" -> 10 * 60 * 1000L      // 10 分钟
            else -> 30 * 60 * 1000L            // 默认 30 分钟
        }
    }

    /**
     * 查询缓存（命中返回 data，未命中/已过期返回 null）；type 参与匹配，防止跨类型误命中。
     *
     * **先 L1 再 L2**：L1 命中即同帧返回；L2 命中会**回填 L1**（下次同页重进便是同帧）。
     */
    suspend fun get(key: String, type: String): String? {
        val now = System.currentTimeMillis()
        val k = scoped(key)
        memory.get(k, type, now)?.let {
            Logger.debug(LogCategory.NETWORK, "缓存", "L1 命中 $k")
            return it.data
        }
        val row = dao.get(k, type, now)
        if (row == null) {
            Logger.debug(LogCategory.NETWORK, "缓存", "未命中 $k（type=$type）")
            return null
        }
        backfill(row)
        Logger.debug(LogCategory.NETWORK, "缓存", "L2 命中 $k（已回填 L1）")
        return row.data
    }

    /**
     * 查询缓存并**忽略 TTL**（stale-while-revalidate 用）。
     *
     * 调用方拿到值后必须立即回源刷新（[put]），否则用户会一直看到过期数据。
     * 典型用法：仓库页先直出上次的内容，再在后台拉最新。
     */
    suspend fun getStale(key: String, type: String): String? {
        val k = scoped(key)
        memory.getStale(k, type)?.let {
            Logger.debug(LogCategory.NETWORK, "缓存", "L1 直出（含过期）$k")
            return it.data
        }
        val row = dao.getStale(k, type)
        if (row == null) {
            Logger.debug(LogCategory.NETWORK, "缓存", "无缓存可直出 $k（type=$type）")
            return null
        }
        backfill(row)
        Logger.debug(LogCategory.NETWORK, "缓存", "L2 直出（含过期）$k（已回填 L1）")
        return row.data
    }

    /**
     * 与 [getStale] 一样忽略 TTL，但**同时告诉调用方这条还在不在 TTL 内**。
     *
     * 列表页用：新鲜 → 直出后跳过回源（零网络）；过期 → 直出后回源。
     * 只做一次查找（L1 → L2），不像「先 [isFresh] 再 [getStale]」那样查两遍。
     */
    suspend fun getCached(key: String, type: String): CachedValue? {
        val now = System.currentTimeMillis()
        val k = scoped(key)
        memory.getStale(k, type)?.let {
            Logger.debug(LogCategory.NETWORK, "缓存", "L1 直出（${if (it.expireAt > now) "新鲜" else "已过期"}）$k")
            return CachedValue(it.data, it.expireAt > now)
        }
        val row = dao.getStale(k, type) ?: return null
        backfill(row)
        Logger.debug(LogCategory.NETWORK, "缓存", "L2 直出（${if (row.expireAt > now) "新鲜" else "已过期"}）$k（已回填 L1）")
        return CachedValue(row.data, row.expireAt > now)
    }

    /** 缓存是否存在且未过期（决定是否需要回源 / 是否值得预取）。 */
    suspend fun isFresh(key: String, type: String): Boolean {
        val now = System.currentTimeMillis()
        val k = scoped(key)
        if (memory.get(k, type, now) != null) return true
        val row = dao.get(k, type, now) ?: return false
        backfill(row)
        return true
    }

    /** 写入缓存：L1 与 L2 同时写，并按需做 LRU 淘汰 / 过期清理。 */
    suspend fun put(key: String, type: String, data: String, etag: String? = null, lastModified: String? = null) {
        val now = System.currentTimeMillis()
        val expireAt = now + ttlFor(type)
        val k = scoped(key)
        memory.put(k, type, data, expireAt, etag, lastModified, now)
        // 写入 + 计数 + 淘汰在 DAO 的 @Transaction 里一次完成（419：此前是三次独立事务）
        dao.insertAndTrim(
            SearchCacheEntity(
                key = k,
                type = type,
                data = data,
                createdAt = now,
                expireAt = expireAt,
                etag = etag,
                lastModified = lastModified,
            ),
            MAX_ENTRIES,
        )
        sweepIfDue(now)
    }

    /**
     * 读一条**完整行**（含 `etag` / `lastModified` / `createdAt`）：L1 → L2，L2 命中回填 L1。
     *
     * @param freshOnly `true` = 只要未过期的（等同 [get]）；`false` = 忽略 TTL（等同 [getStale]）。
     */
    suspend fun entry(key: String, type: String, freshOnly: Boolean = false): CacheRow? {
        val now = System.currentTimeMillis()
        val k = scoped(key)
        val cached = if (freshOnly) memory.get(k, type, now) else memory.getStale(k, type)
        if (cached != null) {
            return CacheRow(cached.data, cached.etag, cached.lastModified, cached.createdAt, cached.expireAt)
        }
        val row = (if (freshOnly) dao.get(k, type, now) else dao.getStale(k, type)) ?: return null
        backfill(row)
        return CacheRow(row.data, row.etag, row.lastModified, row.createdAt, row.expireAt)
    }

    /**
     * 304 续期：把这一条的 TTL 窗口推到 `now + ttlFor(type)`，**body 与两列校验值不动**。
     *
     * 条目已被淘汰时什么也不做（调用方把 304 当 miss 重新无条件取一次）。
     */
    suspend fun touch(key: String, type: String, now: Long = System.currentTimeMillis()) {
        val k = scoped(key)
        val cached = memory.getStale(k, type)
        val expireAt = now + ttlFor(type)
        if (cached != null) {
            memory.put(k, type, cached.data, expireAt, cached.etag, cached.lastModified, now)
            dao.touch(k, type, now, expireAt)
            return
        }
        val row = dao.getStale(k, type) ?: return
        memory.put(k, type, row.data, expireAt, row.etag, row.lastModified, now)
        dao.touch(k, type, now, expireAt)
    }

    /** L2 命中后回填 L1（校验值与落库时刻一并带上，否则 L1 会把条件请求的校验值弄丢）。 */
    private fun backfill(row: SearchCacheEntity) {
        memory.put(row.key, row.type, row.data, row.expireAt, row.etag, row.lastModified, row.createdAt)
    }

    /**
     * 删除指定 key 的缓存（bypass：强制刷新时清除）。
     *
     * **两层一起删**：只删 L2 的话，下一次 [getStale] 会把 L1 里的旧值又直出回来。
     */
    suspend fun delete(key: String) {
        val k = scoped(key)
        memory.delete(k)
        dao.delete(k)
    }

    /**
     * 过期清理的**节流闸门**：每个进程一次，之后每 [SWEEP_INTERVAL_MS] 一次，由写入路径触发。
     *
     * 为什么不在读路径做：那是「每读一次缓存就写一次库」（历史实现就在 `get()` 第一行）。
     * 真正的清理在 [sweepNow]（单测直接调它，不受进程级节流影响）。
     */
    private suspend fun sweepIfDue(now: Long) {
        if (!shouldSweep(now, lastSweepAt)) return
        synchronized(this::class.java) {
            if (!shouldSweep(System.currentTimeMillis(), lastSweepAt)) return
            lastSweepAt = now
        }
        sweepNow(now)
    }

    /**
     * 立刻清一次库里的「死条目」，返回删掉的条数。
     *
     * **删的是「过期超过 [STALE_GRACE_MS]」的行，不是「已过期」的行**：后者正是
     * [getStale]（先直出再回源）要服务的那批，按 `now` 删会让整条
     * stale-while-revalidate 路径形同不存在（详见 [STALE_GRACE_MS]）。
     *
     * `internal` 是为了单测能绕开进程级节流直接验证口径 —— 节流是 [shouldSweep] 的事，
     * 两者分开才测得动。
     */
    internal suspend fun sweepNow(now: Long = System.currentTimeMillis()): Int {
        val removed = dao.deleteExpired(now - STALE_GRACE_MS)
        if (removed > 0) {
            Logger.debug(
                LogCategory.LOCAL_TASK,
                "缓存",
                "清理过期条目 $removed 条（过期超过 ${STALE_GRACE_MS / 3_600_000}h 才算没救）",
            )
        }
        return removed
    }
}
