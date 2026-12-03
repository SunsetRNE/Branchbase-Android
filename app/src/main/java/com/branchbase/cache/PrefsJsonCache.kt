package com.branchbase.cache

import android.content.Context
import com.branchbase.core.AppPrefs
import com.branchbase.core.SessionRepository
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * **异步文件版**的设置混装缓存：放大 JSON 网络结果，替代 `SharedPreferences` 里的字符串。
 *
 * ## 为什么不是 SharedPreferences（M2 412 / versionCode 417）
 *
 * 416 真机 `branchbase.xml` 283,492 B，其中 `starred_repos` 一项 282,914 B：首页「常用仓库」
 * 把 `/user/starred?per_page=100` 的原始 JSON 直接塞进设置文件。后果有三层：
 * 1. 冷启动第一次读设置要解析整份 283 KB XML（与「主题 / 字体开关」同一个文件）；
 * 2. 每次回前台写入都会让 SharedPreferences 重写整份 XML；
 * 3. 备份白名单无法只放行设置（只能整份排除，或把 283 KB 缓存一起备份）。
 *
 * 现在大 JSON 落 `filesDir/prefs_cache/<account>/<key>.json`：
 * - **异步**：读写都在 `Dispatchers.IO`，组合期不会碰盘；
 * - **原子**：先写 `.tmp` 再 rename，读侧永远看不到半份 JSON；
 * - **TTL 5 分钟**（计划口径）：新鲜则跳过网络；过期仍可直出（stale-while-revalidate），
 *   失败时旧数据继续可用；
 * - **按账号隔离**：目录名取 `SessionRepository.cacheScope()`，切号后旧文件不再命中
 *   （与 401 的缓存库 v2 同一条规则；不碰 Room，也不改它的命名空间）。
 *
 * ## 迁移
 *
 * 文件不存在而旧 `branchbase` 里还有同名键时，**在 IO 线程**把旧值抄进文件
 * （`savedAt = 0`，视为过期，下一次网络回来覆盖）。旧键不在这里删 ——
 * 一次删一个键会触发旧文件整份重写；统一由 `StartupWork` 在首帧后一次 commit 清掉。
 */
object PrefsJsonCache {

    /** 计划口径：首页列表缓存 5 分钟。 */
    const val TTL_MS = 5 * 60 * 1000L

    /** 文件名里的非法字符（每次读写都要用，不能在函数里重建 Regex）。 */
    private val UNSAFE_FILE_NAME = Regex("[^A-Za-z0-9._-]")

    internal const val HEADER_PREFIX = "v1"

    /** 缓存条目：原始 JSON + 写入时刻（0 = 从旧 prefs 抄来的，视为过期）。 */
    internal data class Entry(val json: String, val savedAtMs: Long)

    /** 读缓存（文件不存在时尝试从旧 prefs 迁移一次）。 */
    suspend fun read(context: Context, key: String): String? = readEntry(context, key)?.json

    internal suspend fun readEntry(context: Context, key: String): Entry? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val file = fileFor(app, key)
        readFile(file)?.let { return@withContext it }

        // 升级路径：旧值还在 branchbase。读与写都在 IO；失败就当没缓存，下一次网络回来补。
        val legacy = app.getSharedPreferences(AppPrefs.LEGACY_FILE, Context.MODE_PRIVATE)
        val raw = legacy.getString(key, null) ?: return@withContext null
        if (raw.isBlank()) return@withContext null
        // 旧缓存没有时间戳：标成 0（过期但可直出），网络成功后会写新的 savedAt。
        if (writeNow(file, raw, 0L)) {
            Logger.debug(LogCategory.NETWORK, "缓存", "旧 prefs 大 JSON 已迁到文件：$key")
        }
        Entry(raw, 0L)
    }

    /** 写缓存（IO、原子）。返回是否成功；失败只影响缓存，不影响业务。 */
    suspend fun write(context: Context, key: String, json: String): Boolean =
        withContext(Dispatchers.IO) {
            writeNow(fileFor(context.applicationContext, key), json, System.currentTimeMillis())
        }

    /** 迁移专用：带显式时间戳写（`savedAt = 0` 表示旧数据，过期可直出）。 */
    internal suspend fun writeForMigration(context: Context, key: String, json: String): Boolean =
        withContext(Dispatchers.IO) {
            val file = fileFor(context.applicationContext, key)
            if (file.isFile) true else writeNow(file, json, 0L)
        }

    /** 文件路径（按账号隔离；测试与排障可直接看）。 */
    internal fun fileFor(context: Context, key: String): File {
        val scope = SessionRepository.cacheScope()
        val dir = File(File(context.applicationContext.filesDir, "prefs_cache"), sanitize(scope))
        return File(dir, "${sanitize(key)}.${Integer.toHexString(key.hashCode())}.json")
    }

    private fun readFile(file: File): Entry? {
        if (!file.isFile || file.length() <= 0L) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        val entry = decodeEntry(raw) ?: run {
            // 头坏了 / 写了一半：删掉，下一次网络成功重写。
            runCatching { file.delete() }
            return null
        }
        return entry
    }

    private fun writeNow(file: File, json: String, savedAtMs: Long): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeText(encodeEntry(savedAtMs, json))
        if (!tmp.renameTo(file)) {
            // 部分文件系统上 rename 会因目标已存在失败：先删再试一次。
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.delete()
                return false
            }
        }
        true
    }.getOrDefault(false)

    /** 编码：第一行是头（版本 + 时间戳），其余原样是 JSON —— 读的时候不需要再解析一层。 */
    internal fun encodeEntry(savedAtMs: Long, json: String): String =
        "$HEADER_PREFIX $savedAtMs\n$json"

    /** 解码；头不对返回 null（调用方按损坏处理）。 */
    internal fun decodeEntry(raw: String): Entry? {
        val nl = raw.indexOf('\n')
        if (nl <= 0) return null
        val header = raw.substring(0, nl)
        val parts = header.split(' ')
        if (parts.size != 2 || parts[0] != HEADER_PREFIX) return null
        val savedAt = parts[1].toLongOrNull() ?: return null
        val json = raw.substring(nl + 1)
        if (json.isBlank()) return null
        return Entry(json, savedAt)
    }

    /** 是否仍在 TTL 内（纯函数，单测钉住）。未来时间戳按过期处理，避免时钟回拨后永不刷新。 */
    internal fun isFresh(savedAtMs: Long, nowMs: Long, ttlMs: Long = TTL_MS): Boolean =
        savedAtMs > 0L && nowMs >= savedAtMs && nowMs - savedAtMs <= ttlMs

    private fun sanitize(name: String): String =
        name.replace(UNSAFE_FILE_NAME, "_").take(80).ifBlank { "entry" }
}
