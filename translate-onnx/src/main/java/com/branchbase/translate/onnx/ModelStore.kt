package com.branchbase.translate.onnx

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 模型清单（`models.json`）与模型仓库（下载 / 断点续传 / SHA-256 校验 / 删除）。
 *
 * 规格 `docs/specs/local-translation-editions-design.md` §5.3：
 * - **D10 托管点**：本仓库的 GitHub Releases（独立 tag，如 `models-onnx-v1`，不标 latest）；
 *   清单给出每个文件的 URL、字节数、SHA-256；引擎按**镜像列表**依次尝试（首版只有主地址）。
 * - **D9 下载**：`HttpURLConnection` + `Range` 续传（工程没有 Kotlin 侧 HTTP 客户端，不为此新增 OkHttp）；
 *   应用内下载、设置页可见进度；**不做前台服务**。
 * - 权重由本项目从 Helsinki-NLP 基座导出（`tools/models/export-opus-mt.py`），不转发 Xenova 的文件；
 *   导出脚本、`models.json` 与 `NOTICE` 落地前不开 `publish`。
 *
 * 落盘布局：`filesDir/translate/models/onnx/<模型 id>/<文件名>`，下载中的文件是 `<文件名>.part`；
 * 全部校验通过后写 `.ready`（内容是清单里的指纹）。
 */
class ModelStore(
    private val root: File,
    private val manifestUrl: String,
    /** 打开连接的出口（单测注入本地 HTTP 服务器）。 */
    private val open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
) {

    @Volatile
    private var manifest: ModelManifest? = null

    /** 已载入的清单（没拉过为 null）。 */
    fun manifest(): ModelManifest? = manifest

    /** 拉清单（GET + 解析）。失败不抛，返回 [Result]。 */
    suspend fun refreshManifest(): Result<ModelManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = open(manifestUrl)
            try {
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                require(conn.responseCode == HttpURLConnection.HTTP_OK) { "清单请求失败：HTTP ${conn.responseCode}" }
                val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                ModelManifest.parse(body).also { manifest = it }
            } finally {
                conn.disconnect()
            }
        }
    }

    /** 模型目录。 */
    fun directoryOf(id: String): File = File(root, id)

    /** 清单里的条目（没有清单 / 不认识这个 id 时为 null）。 */
    fun entryOf(id: String): ModelEntry? = manifest?.models?.firstOrNull { it.id == id }

    /**
     * 模型是否可用：清单里有它、清单列的文件都在且字节数对得上、`.ready` 里的指纹与清单一致。
     * 指纹对不上说明文件是旧清单下的（换过权重），要重下。
     */
    fun isReady(id: String): Boolean {
        val entry = entryOf(id) ?: return false
        val dir = directoryOf(id)
        if (entry.files.any { !File(dir, it.name).isFile || File(dir, it.name).length() != it.bytes }) return false
        return File(dir, READY_MARKER).takeIf { it.isFile }?.readText(Charsets.UTF_8) == fingerprintOf(entry)
    }

    /**
     * 缓存变体里的模型指纹：**模型 id + 量化档 + 权重 SHA-256 前 8 位**（规格 §4.4）。
     * 清单不在时返回 `none` —— 那时模型必然没就绪，翻译会先 `NOT_READY`。
     */
    fun fingerprint(id: String): String = entryOf(id)?.let { fingerprintOf(it) } ?: "none"

    private fun fingerprintOf(entry: ModelEntry): String {
        val sha = entry.files.firstOrNull()?.sha256?.take(8).orEmpty()
        return "${entry.id}|${entry.quant}|$sha"
    }

    /**
     * 下载一个模型的全部文件（断点续传 + 逐个校验）。
     *
     * @param onProgress 已完成字节 / 总字节（**每写完一块**回调一次；从 IO 线程回调，界面侧自己节流）
     *
     * **取消**（B3 第二刀）：调用方取消协程后，最多再写完当前这一块（64 KB）就在下一块之前停下，
     * 已下的部分留在 `.part` 里等下次续传。取消**不会**被折成 `Result.failure` —— `CancellationException`
     * 原样抛出（`runCatching` 会把它吞掉，所以这里不用它）。
     */
    suspend fun download(id: String, onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }): Result<Unit> =
        withContext(Dispatchers.IO) {
            val context = currentCoroutineContext()
            try {
                Result.success(
                    run {
                        val entry = entryOf(id) ?: error("清单里没有模型 $id（先刷新清单）")
                        val dir = directoryOf(id).apply { mkdirs() }
                        val total = entry.files.sumOf { it.bytes }
                        var done = 0L
                        for (file in entry.files) {
                            context.ensureActive()
                            val target = File(dir, file.name)
                            val part = File(dir, file.name + PART_SUFFIX)
                            if (target.isFile && target.length() == file.bytes && sha256(target) == file.sha256) {
                                done += file.bytes
                                onProgress(done, total)
                                continue
                            }
                            target.delete()
                            fetch(
                                file,
                                part,
                                checkCancelled = { context.ensureActive() },
                                // 续传时 part 里已有的字节也算进度；与 total 取小是因为服务器可能不理 Range（从头写）
                                onWritten = { written -> onProgress((done + written).coerceAtMost(total), total) },
                            )
                            context.ensureActive()
                            val actual = sha256(part)
                            if (actual != file.sha256) {
                                part.delete()
                                error("${file.name} 校验失败：期望 ${file.sha256.take(12)}…，实际 ${actual.take(12)}…")
                            }
                            check(part.renameTo(target)) { "${file.name} 改名失败" }
                            done += file.bytes
                            onProgress(done, total)
                        }
                        File(dir, READY_MARKER).writeText(fingerprintOf(entry), Charsets.UTF_8)
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** 删除一个模型（含 `.part` 与 `.ready`）。 */
    fun delete(id: String) {
        directoryOf(id).deleteRecursively()
    }

    /**
     * 把一个文件下到 [part]（从已有的长度续传）。
     *
     * @param checkCancelled 每读一块之前查一次协程是否已取消（阻塞的 `read` 本身没法被打断）
     * @param onWritten part 文件当前的字节数（每写完一块回调一次）
     */
    private fun fetch(file: ModelFile, part: File, checkCancelled: () -> Unit, onWritten: (Long) -> Unit) {
        val have = if (part.isFile) part.length() else 0L
        if (have > file.bytes) part.delete()
        val from = if (part.isFile) part.length() else 0L
        if (from == file.bytes) return
        val usable = part.parentFile?.usableSpace ?: Long.MAX_VALUE
        if (usable < file.bytes - from + SPACE_MARGIN) {
            error("存储不足：还差 ${file.bytes - from} 字节，可用 $usable")
        }
        var lastError: String? = null
        for (url in file.urls) {
            val conn = open(url)
            try {
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                if (from > 0) conn.setRequestProperty("Range", "bytes=$from-")
                val code = conn.responseCode
                when (code) {
                    HttpURLConnection.HTTP_PARTIAL -> Unit // 续传：接着写
                    HttpURLConnection.HTTP_OK -> if (from > 0) part.delete() // 服务器不理 Range：从头写
                    else -> {
                        lastError = "HTTP $code"
                        continue
                    }
                }
                conn.inputStream.use { input ->
                    // 206 = 接着写（追加模式）；200 = 服务器不理 Range，part 已删，从头写
                    val append = code == HttpURLConnection.HTTP_PARTIAL
                    java.io.FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(BUFFER)
                        var written = if (append) from else 0L
                        while (true) {
                            checkCancelled()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            onWritten(written)
                        }
                    }
                }
                return
            } catch (e: CancellationException) {
                // 取消不是「这个地址不可用」：换镜像重试只会把用户叫停的下载接着下完
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: e::class.java.simpleName
            } finally {
                conn.disconnect()
            }
        }
        error("${file.name} 下载失败：${lastError ?: "没有可用地址"}（已下载的部分保留，下次续传）")
    }

    companion object {
        private const val PART_SUFFIX = ".part"
        private const val READY_MARKER = ".ready"
        private const val BUFFER = 64 * 1024
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        /** 留一点余量，别把私有目录写满。 */
        private const val SPACE_MARGIN = 64L * 1024 * 1024

        /** 文件的 SHA-256（小写十六进制）。 */
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** 清单里的一个文件。 */
data class ModelFile(
    val name: String,
    val bytes: Long,
    val sha256: String,
    /** 镜像列表：按顺序尝试（首版只有主地址）。 */
    val urls: List<String>,
)

/** 清单里的一个模型（一个方向）。 */
data class ModelEntry(
    val id: String,
    val from: String,
    val to: String,
    /** 量化档（`int8`）。 */
    val quant: String,
    val files: List<ModelFile>,
)

/** `models.json` 的解析结果。 */
data class ModelManifest(val models: List<ModelEntry>) {

    companion object {
        /** 解析清单；形状不对时抛 [IllegalArgumentException]。 */
        fun parse(json: String): ModelManifest {
            val root = JSONObject(json)
            val arr = root.getJSONArray("models")
            val models = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val filesArr = o.getJSONArray("files")
                val files = (0 until filesArr.length()).map { k ->
                    val f = filesArr.getJSONObject(k)
                    val urls = f.getJSONArray("urls")
                    ModelFile(
                        name = f.getString("name"),
                        bytes = f.getLong("bytes"),
                        sha256 = f.getString("sha256").lowercase(),
                        urls = (0 until urls.length()).map { urls.getString(it) },
                    )
                }
                require(files.isNotEmpty()) { "模型 ${o.optString("id")} 没有文件" }
                ModelEntry(
                    id = o.getString("id"),
                    from = o.getString("from"),
                    to = o.getString("to"),
                    quant = o.optString("quant", "int8"),
                    files = files,
                )
            }
            require(models.isNotEmpty()) { "清单里没有模型" }
            return ModelManifest(models)
        }
    }
}
