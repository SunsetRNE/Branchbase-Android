package com.branchbase.core.fonts

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 内置字体（霞鹜文楷屏幕阅读版 v1.530）的**按需下载**。
 *
 * ## 为什么不再打进 APK
 *
 * 这份 TTF 有 26,095,590 B（约 24.9 MiB）。自从 2.0.0 起它一直以 `stored` 方式进
 * 所有渠道的基础包 —— 因为 Compose 的 `Typeface` 与正文 WebView 的 `@font-face` 都希望
 * 直接 mmap 字节，不想每次解出 25MB 的临时缓冲区。代价是**每个用户都要为一份多数人
 * 不会打开的可选字体**付出 25MB 下载与安装体积（M1 门禁：APK 比 393 小 ≥ 32 MB）。
 *
 * 所以改成按需下载：字节仍然只有一份、仍然原样分发、仍然在下载后校验 SHA-256。
 * 25MB 在移动网络下也是一次明确的动作，所以**不静默下载**：由设置页里的「霞鹜文楷」行
 * 显式触发；只有构建期默认（`-PdefaultFont=wenkai`）的验证包会在启动后**后台**补一次。
 *
 * ## 存放位置与「装好了」的判据
 *
 * ```
 * filesDir/fonts/builtin/LXGWWenKaiScreen.ttf
 * ```
 *
 * 放在 `filesDir` 而不是 cache：cache 会被系统在低存储时清掉，而字体是设置里长期引用的东西。
 * 判据只看**字节数**（`file().length() == BYTES`）—— 每次启动重算 25MB 的 SHA-256
 * 会把冷启动拖慢一截，而下载路径已经做过一次完整校验，之后的字节就是 App 自己写的。
 *
 * ## 失败面
 *
 * 失败**不抛异常、不阻断启动**，只会让渲染回落系统字体（[com.branchbase.ui.settings.FontPick]
 * 的解析会把未安装的 `Wenkai` 档降级成 `System`）。稳定的原因码在 [Reason]，
 * 界面文案在 `LanguageScreen`（`font_wenkai_error_*`）。下载是**先写临时文件、
 * 校验通过才 rename**：中途被杀 / 断网不会留下半截文件被当成「已安装」。
 *
 * ## 下载宿主
 *
 * GitHub Release 资产（与 Beta / Release 产物同源，见 `THIRD-PARTY-NOTICES.md`）。
 * 这个 release 是**长期地址**，不要删除或改名 —— URL 编在 [DOWNLOAD_URL] 里。
 */
object BuiltinFont {

    /** 字体文件名（也是正文 `@font-face` URL 的末段，两处必须同名）。 */
    const val FILE_NAME: String = "LXGWWenKaiScreen.ttf"

    /** 期望字节数（v1.530 官方资产）。 */
    const val BYTES: Long = 26_095_590L

    /** 期望 SHA-256（小写十六进制；与 `docs/specs/BUILD-NOTES.md` §10.8 同一值）。 */
    const val SHA256: String = "abd13364163e3cd84372b333f2fdcee9efb848634668f1c0ce5788dcd059ee61"

    /** 下载地址：GitHub Release 资产（长期有效，勿删勿改名）。 */
    const val DOWNLOAD_URL: String =
        "https://github.com/SunsetRNE/Branchbase-Android/releases/download/" +
            "font-lxgw-wenkai-v1.530/LXGWWenKaiScreen.ttf"

    /** 随 APK 分发的许可原文（字体本体离线了，许可仍要随包 —— OFL 的义务）。 */
    const val LICENSE_ASSET: String = "fonts/OFL.txt"

    /** 下载 / 落盘的稳定失败原因（界面按它出文案）。 */
    enum class Reason {
        /** 连不上 / 超时 / 非 200 / 读流中断。 */
        NETWORK,

        /** 字节数与 [BYTES] 不一致（截断，或被中间人改写）。 */
        SIZE,

        /** 字节数对但 SHA-256 不一致。 */
        CHECKSUM,

        /** 写不进去（空间不足 / 无权限）。 */
        STORAGE,
    }

    /** 不超过这个大小的进度更新不刷新状态（25MB 会读 400 次，没必要每次都重组一行 UI）。 */
    private const val PROGRESS_STEP: Long = 256L * 1024

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private val dirName = "builtin"
    private val lock = Mutex()

    private val _status = MutableStateFlow<BuiltinFontStatus>(BuiltinFontStatus.Missing)

    /** 当前安装状态（设置页订阅它画「下载 / 下载中 xx% / 已装好」）。 */
    val status: StateFlow<BuiltinFontStatus> = _status.asStateFlow()

    // ── 路径（纯 File 版本给单测用；Context 版本给生产代码用） ──────────────────

    fun dir(filesDir: File): File = File(File(filesDir, "fonts"), dirName)

    fun file(filesDir: File): File = File(dir(filesDir), FILE_NAME)

    fun isInstalled(filesDir: File): Boolean =
        file(filesDir).let { it.isFile && it.length() == BYTES }

    fun file(context: Context): File = file(context.filesDir)

    fun isInstalled(context: Context): Boolean = isInstalled(context.filesDir)

    /**
     * 从磁盘重算一次状态（启动时、进设置页时调用；不触发网络）。
     *
     * **下载中不覆盖**：启动预取可能正在跑，进设置页时若把状态改回 [BuiltinFontStatus.Missing]，
     * 那一行会重新出现「下载」按钮，用户再点一次就会在单飞锁上排队、下载完成后又整份重下。
     */
    fun refresh(context: Context) {
        if (_status.value is BuiltinFontStatus.Downloading) return
        _status.value = if (isInstalled(context)) BuiltinFontStatus.Ready else BuiltinFontStatus.Missing
    }

    /**
     * 确保字体已安装。已有就直接返回 [BuiltinFontStatus.Ready]；没有就下载 + 校验 + 落盘。
     *
     * 单飞：并发调用（设置页连点 + 启动预取）只会真的下载一次。
     * `force = true` 用于「文件坏了想重下」这种手动重试。
     */
    suspend fun ensure(context: Context, force: Boolean = false): BuiltinFontStatus = lock.withLock {
        if (!force && isInstalled(context)) {
            _status.value = BuiltinFontStatus.Ready
            return@withLock BuiltinFontStatus.Ready
        }
        val result = download(context)
        _status.value = result
        result
    }

    private suspend fun download(context: Context): BuiltinFontStatus = withContext(Dispatchers.IO) {
        _status.value = BuiltinFontStatus.Downloading(0, BYTES)
        val cacheDir = File(context.cacheDir, "builtin-font").apply { mkdirs() }
        val temp = File(cacheDir, "$FILE_NAME.part")
        temp.delete()
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                // 不要 gzip：要按 Content-Length 对字节数，压缩后长度对不上目标字节数
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "Branchbase-Android")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                temp.delete()
                return@withContext BuiltinFontStatus.Failed(Reason.NETWORK)
            }
            val declared = connection.contentLengthLong
            val total = if (declared > 0) declared else BYTES
            var lastReported = 0L
            val outcome = installFromStream(
                input = connection.inputStream,
                temp = temp,
                target = file(context),
                expectedBytes = BYTES,
                expectedSha256 = SHA256,
                onProgress = { done, _ ->
                    if (done - lastReported >= PROGRESS_STEP || done == total) {
                        lastReported = done
                        _status.value = BuiltinFontStatus.Downloading(done, total)
                    }
                },
            )
            when (outcome) {
                InstallOutcome.Installed -> BuiltinFontStatus.Ready
                is InstallOutcome.Failed -> BuiltinFontStatus.Failed(outcome.reason)
            }
        } catch (_: IOException) {
            temp.delete()
            BuiltinFontStatus.Failed(Reason.NETWORK)
        } catch (_: SecurityException) {
            temp.delete()
            BuiltinFontStatus.Failed(Reason.NETWORK)
        } finally {
            connection?.disconnect()
            temp.delete()
        }
    }

    /**
     * 把 [input] 抄进 [temp]，边抄边算 SHA-256，全部对上才 rename 成 [target]。
     *
     * 抽成纯函数是为了单测：不需要网络，喂一小段字节就能驱动四条失败分支
     * （[Reason.NETWORK] 需在流里抛异常）。任何失败都会删掉临时文件 ——
     * 磁盘上不会留下半截 `.part` 被下次启动当成「已下载」。
     */
    internal fun installFromStream(
        input: InputStream,
        temp: File,
        target: File,
        expectedBytes: Long,
        expectedSha256: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): InstallOutcome {
        val copy = copyToTemp(input, temp, expectedBytes, onProgress)
        if (copy.failure != null) {
            temp.delete()
            return InstallOutcome.Failed(copy.failure)
        }
        if (copy.bytes != expectedBytes) {
            temp.delete()
            return InstallOutcome.Failed(Reason.SIZE)
        }
        val actual = copy.sha256
        if (!actual.equals(expectedSha256, ignoreCase = true)) {
            temp.delete()
            return InstallOutcome.Failed(Reason.CHECKSUM)
        }
        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()
        val moved = temp.renameTo(target) ||
            runCatching {
                temp.copyTo(target, overwrite = true)
                temp.delete()
                true
            }.getOrDefault(false)
        if (!moved) {
            temp.delete()
            return InstallOutcome.Failed(Reason.STORAGE)
        }
        return InstallOutcome.Installed
    }

    /** 抄流 + 算摘要；失败原因与成功时的字节数 / 摘要一起返回。 */
    private class CopyResult(
        val bytes: Long,
        val sha256: String,
        val failure: Reason?,
    )

    private fun copyToTemp(
        input: InputStream,
        temp: File,
        expectedBytes: Long,
        onProgress: (Long, Long) -> Unit,
    ): CopyResult {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var failure: Reason? = null
        try {
            FileOutputStream(temp).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = try {
                        input.read(buffer)
                    } catch (_: IOException) {
                        failure = Reason.NETWORK
                        break
                    }
                    if (read < 0) break
                    total += read
                    if (total > expectedBytes) {
                        failure = Reason.SIZE
                        break
                    }
                    digest.update(buffer, 0, read)
                    try {
                        out.write(buffer, 0, read)
                    } catch (_: IOException) {
                        failure = Reason.STORAGE
                        break
                    }
                    onProgress(total, expectedBytes)
                }
            }
        } finally {
            runCatching { input.close() }
        }
        return CopyResult(
            bytes = total,
            sha256 = digest.digest().joinToString("") { "%02x".format(it) },
            failure = failure,
        )
    }
}

/** 内置字体的安装状态（设置页订阅）。 */
sealed interface BuiltinFontStatus {

    /** 没有安装（从没下载过，或文件被清掉了）。 */
    data object Missing : BuiltinFontStatus

    /** 正在下载。`totalBytes <= 0` 表示服务端没给长度。 */
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : BuiltinFontStatus {
        /** 0f..1f；长度未知时返回 0（界面显示不确定进度）。 */
        val fraction: Float
            get() = if (totalBytes <= 0L) 0f
            else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    /** 已安装且字节数正确。 */
    data object Ready : BuiltinFontStatus

    /** 下载 / 校验失败。 */
    data class Failed(val reason: BuiltinFont.Reason) : BuiltinFontStatus
}

/** [BuiltinFont.installFromStream] 的结果。 */
internal sealed interface InstallOutcome {
    data object Installed : InstallOutcome
    data class Failed(val reason: BuiltinFont.Reason) : InstallOutcome
}
