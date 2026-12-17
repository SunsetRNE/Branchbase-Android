package com.branchbase.ui.settings

import android.content.Context
import com.branchbase.core.AccountStore
import com.branchbase.core.LocalRepos
import com.branchbase.downloader.DownloadPaths
import com.branchbase.downloader.DownloaderRuntime
import com.branchbase.ui.log.LogManager
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 存储页的占用快照（字节）—— 2026-12-17 用户裁决（规范 `docs/specs/settings-design.md` §二十七）。
 *
 * [totalBytes] 是 App 的**全部**私有占用（数据目录 + 外部私有目录），不等于下面六项之和：
 * 数据库、偏好存储与 WebView 数据不在任何一项里，但它们确实占盘。
 * 六项是**能看、能清**的那几类；本地仓库那一项按当前账号算（点进去看到的就是这些）。
 */
data class StorageSnapshot(
    /** 从没量过（第一次进页面那一瞬）；量好之后重新量时旧值留在界面上，不闪。 */
    val loading: Boolean = true,
    val totalBytes: Long = 0L,
    val repoCount: Int = 0,
    val reposBytes: Long = 0L,
    val translateBytes: Long = 0L,
    val logsBytes: Long = 0L,
    val fontsBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val downloadsBytes: Long = 0L,
)

/**
 * 存储占用的**运行时真源**：进页面量一次、每次清理之后再量一次。
 *
 * 目录遍历全在 IO（本地仓库可能几百 MB、几万个文件），界面只收 [state]。
 */
object StorageUsage {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(StorageSnapshot())
    val state: StateFlow<StorageSnapshot> = _state.asStateFlow()

    /** 重新量一遍（进页面 / 每次清理之后）。 */
    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { _state.value = measure(app) }
    }

    /** 量一遍（阻塞：目录遍历，调用方保证不在主线程）。 */
    fun measure(context: Context): StorageSnapshot {
        val files = context.filesDir
        val repoRoot = LocalRepos.rootFor(context, AccountStore.currentLogin(context))
        return StorageSnapshot(
            loading = false,
            totalBytes = sizeOfDataDir(context) + sizeOf(context.getExternalFilesDir(null)),
            repoCount = LocalRepos.keysIn(repoRoot).size,
            reposBytes = sizeOf(repoRoot),
            translateBytes = sizeOf(File(files, "translate")),
            logsBytes = sizeOf(File(files, "logs")),
            fontsBytes = sizeOf(File(files, "fonts")),
            cacheBytes = sizeOf(context.cacheDir) + sizeOf(File(files, "avatars")),
            downloadsBytes = sizeOf(DownloadPaths.dir(context)),
        )
    }

    /** 目录里全部普通文件的字节数；不存在或读不到 = 0。 */
    fun sizeOf(dir: File?): Long {
        if (dir == null || !dir.isDirectory) return 0L
        return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    }

    /**
     * App 的私有数据目录（`files` / `cache` / `noBackupFilesDir` / 数据库 / WebView 都在里面）。
     * 跳过顶层的 `lib` —— 它是指向 APK 里原生库的符号链接，不占这份数据。
     */
    private fun sizeOfDataDir(context: Context): Long =
        context.dataDir.listFiles()?.filter { it.name != "lib" }?.sumOf { sizeOf(it) } ?: 0L
}

/**
 * 存储页的清理动作。三类口径由用户裁决（2026-12-17）：
 * 译文缓存与临时缓存**可重建**，立即清；日志与下载包是**破坏性**动作，界面上过二次确认才调到这里。
 */
object StorageCleaner {

    /** 临时缓存：`cacheDir` 里的内容与头像缓存（`filesDir/avatars`）。删掉后各自会重建。 */
    fun clearTempCache(context: Context) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        File(context.filesDir, "avatars").deleteRecursively()
    }

    /** 日志：内存立即清、磁盘由 [LogManager.clear] 自己在后台删。 */
    fun clearLogs() {
        LogManager.clear()
    }

    /**
     * 下载目录里的全部文件。
     *
     * 已结束的下载记录一并清掉（[DownloaderRuntime.clearFinished]）—— 文件没了，记录留着只会指向空。
     * 调用方保证此刻没有下载在跑：进行中的任务靠 `.part` 断点续传，删掉就白下了。
     */
    fun clearDownloads(context: Context) {
        DownloadPaths.dir(context).listFiles()?.forEach { it.deleteRecursively() }
        DownloaderRuntime.clearFinished()
    }
}
