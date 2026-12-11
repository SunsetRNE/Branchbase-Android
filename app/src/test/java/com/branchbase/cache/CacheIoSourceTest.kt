package com.branchbase.cache

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 419（M2 414 缓存与 IO）的源码钉子。
 *
 * 这一单修的都是「不报错、只是慢」的路径：缓存新鲜仍回源、组合期遍历目录、
 * 三张表没有索引 / 写入拆三次事务、内存缓存无上限。运行期很难把这些写成断言，
 * 所以和 `CardShadowSourceTest` / `ImeInsetsTest` 一样扫源码，防止以后被顺手改回去。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class CacheIoSourceTest {

    private val root = File("src/main/java/com/branchbase")

    /**
     * B2b：`CardSurface` 搬进 `:ui-kit`（单测工作目录是 `app/`，所以要往上一级），
     * 与 B1 / B2a 的先例一致 —— 测试留在 `:app`，只改读取路径，条数不变。
     */
    private val uiKitRoot = File("../ui-kit/src/main/java/com/branchbase")

    private fun read(relative: String): String {
        val file = File(root, relative)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    /** M3：通知的富化缓存与快照搬进了 `:messages`（单测工作目录是 `app/`，所以要往上一级）。 */
    private val messagesRoot = File("../messages/src/main/java/com/branchbase/messages")

    private fun readMessages(relative: String): String {
        val file = File(messagesRoot, relative)
        assertTrue("找不到 :messages 源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private fun readUiKit(relative: String): String {
        val file = File(uiKitRoot, relative)
        assertTrue("找不到 :ui-kit 源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `缓存表补 expireAt 与 createdAt 索引`() {
        val source = read("cache/SearchCacheEntity.kt")
        assertTrue(
            "deleteExpired 按 expireAt、deleteOldest 按 createdAt，两个索引都要有",
            source.contains("Index(value = [\"expireAt\"])") &&
                source.contains("Index(value = [\"createdAt\"])"),
        )
    }

    @Test
    fun `写入与 LRU 淘汰在同一个事务里`() {
        val dao = read("cache/SearchCacheDao.kt")
        assertTrue("DAO 要有 @Transaction 默认方法", dao.contains("@Transaction"))
        assertTrue("方法名要是 insertAndTrim", dao.contains("fun insertAndTrim("))

        val manager = read("cache/SearchCacheManager.kt")
        assertTrue("put 必须一次调用 insertAndTrim", manager.contains("insertAndTrim("))
        assertFalse(
            "put 里不许再出现独立 count()/deleteOldest()（419 之前是三次独立事务）",
            manager.contains("dao.count()") || manager.contains("dao.deleteOldest("),
        )
    }

    @Test
    fun `缓存库 2 到 3 迁移建索引且仍是显式账号前缀`() {
        val source = read("cache/SearchCacheDatabase.kt")
        assertTrue("版本必须抬到 4", source.contains("version = 4"))
        assertTrue("2→3 要有显式迁移", source.contains("Migration(2, 3)"))
        assertTrue(
            "索引名必须与 Room 默认名一致",
            source.contains("`index_search_cache_expireAt`") &&
                source.contains("`index_search_cache_createdAt`"),
        )
        // 401 的账号命名空间不在这个迁移里改动
        assertFalse("2→3 不许改 account 前缀逻辑", source.contains("accountId:"))

        val manager = read("cache/SearchCacheManager.kt")
        assertTrue("账号命名空间仍在 scoped() 里加前缀", manager.contains("private fun scoped("))
    }

    /**
     * M1（`docs/specs/github-api-ports.md` §4）：条件请求的校验值要有地方落。
     *
     * 钉两件事：迁移是**显式**的（3→4 不清库），列名 / 类型与 Room 从实体推导的一致
     * —— 写成别的类型或漏一列，打开数据库时 schema 校验直接抛异常，而这件事在单测里
     * 不会发生（单测不建真库），只会在真机升级时炸。
     */
    @Test
    fun `缓存库 3 到 4 迁移加条件请求的两列`() {
        val source = read("cache/SearchCacheDatabase.kt")
        assertTrue("3→4 要有显式迁移", source.contains("Migration(3, 4)"))
        assertTrue(
            "两列都要加，类型必须是 TEXT（与实体推导一致）",
            source.contains("ADD COLUMN `etag` TEXT") &&
                source.contains("ADD COLUMN `lastModified` TEXT"),
        )
        assertTrue("迁移要真的注册进 builder", source.contains("addMigrations(MIGRATION_2_3, MIGRATION_3_4)"))

        val entity = read("cache/SearchCacheEntity.kt")
        assertTrue(
            "实体要有这两列（可空，旧行是 NULL）",
            entity.contains("val etag: String? = null") &&
                entity.contains("val lastModified: String? = null"),
        )
    }

    @Test
    fun `六个列表在缓存新鲜时不再回源`() {
        val source = read("ui/repository/RepositoryListScreens.kt")
        val cacheReads = Regex("ListCache\\.readCached\\(").findAll(source).count()
        assertTrue("6 个列表都要用 readCached 判断新鲜度，实际 $cacheReads", cacheReads >= 6)
        assertFalse(
            "不许再回到「只 readStale 然后无条件 GET」",
            source.contains("ListCache.readStale("),
        )
        assertTrue(
            "新鲜缓存必须有提前返回",
            source.contains("if (cached.fresh) return@PageResumeEffect"),
        )
        assertFalse(
            "refreshTick 只增不减，不能拿 == 0 当永久 force",
            source.contains("refreshTick == 0 && retryTick == 0"),
        )
        assertTrue("force 必须只在计数器变化那一次生效", source.contains("class ListForceGate"))
    }

    @Test
    fun `草稿目录遍历离开组合期`() {
        val source = read("ui/repository/RepositoryListScreens.kt")
        assertTrue("pendingDraftPaths 必须是挂起函数", source.contains("internal suspend fun pendingDraftPaths("))
        assertTrue(
            "遍历要在 IO 上跑",
            source.contains("kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO)"),
        )
        assertFalse(
            "初值不许在组合期同步算（remember 里直接调 pendingDraftPaths）",
            source.contains("mutableStateOf(pendingDraftPaths("),
        )
    }

    @Test
    fun `待提交草稿扫描也在 IO 上`() {
        val source = read("ui/repository/RepositoryFileViewer.kt")
        assertTrue("collectStagedFiles 要挂起", source.contains("suspend fun collectStagedFiles("))
        assertTrue("遍历要切 IO", source.contains("withContext(Dispatchers.IO)"))
        assertTrue(
            "调用点要先拿到 IO 结果再切页",
            source.contains("val files = collectStagedFiles()"),
        )
    }

    @Test
    fun `卡片面不再重复 clip`() {
        val source = readUiKit("uikit/CardSurface.kt")
        assertFalse(
            "cardShadow 默认已经 clip(shape)，再写一次就是重复裁剪",
            source.contains(".clip(shape)"),
        )
        assertTrue(source.contains("cardShadow(level, shape).background("))
    }

    @Test
    fun `内存缓存有容量上限且串行化`() {
        val notif = readMessages("review/NotifReviewFetcher.kt")
        assertTrue("NotifPrMetaStore 要有上限", notif.contains("const val MAX_ENTRIES"))
        assertTrue("多线程读写要串行化", notif.contains("@Synchronized"))

        val profile = read("ui/profile/SubPageScreens.kt")
        assertTrue("ProfileCache 要有上限", profile.contains("private const val MAX_ENTRIES"))
        assertTrue("ProfileCache 用可淘汰的 LinkedHashMap", profile.contains("java.util.LinkedHashMap"))

        val snapshot = readMessages("state/MessageSnapshot.kt")
        assertTrue("previews 要有上限", snapshot.contains("private const val MAX_PREVIEWS"))
        assertTrue("putPreview 要串行化", snapshot.contains("@Synchronized\n    fun putPreview("))
    }
}
