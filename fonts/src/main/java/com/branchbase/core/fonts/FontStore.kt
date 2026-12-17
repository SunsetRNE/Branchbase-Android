package com.branchbase.core.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * 用户导入的字体（裸 TTF/OTF 或 `.zip` 分发包）。
 *
 * ## 为什么是「复制导入」而不是长期持有 SAF 的 URI
 *
 * 字体是**设置里长期引用**的东西，而 `content://` 的读权限会随授权失效、源文件会被移动或删除。
 * 一旦读不到，整屏文字就回落成系统字体 —— 用户只会觉得「我导入的字体自己没了」。
 *
 * ## 磁盘布局
 *
 * ```
 * filesDir/fonts/index.json              # 元数据（行式文本，纯 Kotlin 编解码，见 FontIndex）
 * filesDir/fonts/<id>/font.ttf           # id = 字体内容 sha256 前 12 位
 * filesDir/fonts/<id>/LICENSE.txt        # 可选：字体自带的许可全文
 * filesDir/fonts/<id>/preview/01.png …   # 可选：分发包里的静态预览图（≤ 6 张）
 * ```
 *
 * 旧版本导入的是 `<id>.ttf`（无目录）：读取时仍兼容，删除时一并清掉。
 *
 * ## 两段式导入
 *
 * `stage()` 只做「拷到 cache + 校验 + 算哈希」，`commit()` 才落进 `filesDir` 并写索引。
 * 中间由确认浮层把字体名 / 体积 / 许可 / 版本 / 样例给用户看；取消就 `discard()`，
 * 磁盘上不留痕迹。分发包的预览图也只在确认后搬进来。
 */
object UserFonts {

    /** 最多同时保留几个导入字体（内置文楷不占额度）。 */
    const val MAX_FONTS: Int = 5

    /** 单个字体上限：60MB。内置文楷 24.9MB，正常中文字体都在这个量级以内。 */
    const val MAX_FONT_BYTES: Long = 60L * 1024 * 1024

    /** 导入字体总量上限：120MB。 */
    const val MAX_TOTAL_BYTES: Long = 120L * 1024 * 1024

    private const val DIR = "fonts"
    private const val INDEX = "index.json"
    private const val IMPORT_CACHE = "font-import"

    /** 导入失败的稳定原因（界面按它出文案）。 */
    sealed interface Failure {
        data object Unreadable : Failure
        data class TooLarge(val limitBytes: Long) : Failure
        data object TotalLimit : Failure
        data class LimitReached(val max: Int) : Failure
        data class Rejected(val problem: FontInspector.Problem) : Failure
        data class PackageRejected(val problem: FontPackage.Problem) : Failure
        data object Unsupported : Failure
        data object StoreError : Failure
    }

    /** 已通过校验、等待确认落盘的字体（临时文件在 cache）。 */
    class Staged internal constructor(
        val id: String,
        val displayName: String,
        val sizeBytes: Long,
        /** 字体自带的许可全文（`name` ID 13 或包内 LICENSE.txt）；落盘进 `LICENSE.txt`。 */
        val licenseText: String?,
        val licenseUrl: String?,
        val licenseId: String?,
        val version: String?,
        val source: String?,
        val hasBasicLatin: Boolean?,
        val previewFiles: List<File>,
        /**
         * 暂存中的字体文件（在 cache 里，还没落进 `filesDir`）。
         *
         * `internal` → **public**（versionCode 658）：`:app` 的导入确认浮层要用它渲染预览
         * （`FontFamily(Font(staged.tempFile))`），跨模块读不到 `internal`。
         */
        val tempFile: File,
        internal val workDir: File,
    )

    sealed interface StageResult {
        data class Ready(val staged: Staged) : StageResult
        data class AlreadyImported(val font: ImportedFont) : StageResult
        data class Failed(val failure: Failure) : StageResult
    }

    fun dir(context: Context): File = File(context.filesDir, DIR)

    fun indexFile(context: Context): File = File(dir(context), INDEX)

    /** 字体文件：新布局 `<id>/font.ttf`，旧布局 `<id>.ttf`。 */
    fun file(context: Context, id: String): File? {
        val modern = File(File(dir(context), id), "font.ttf")
        if (modern.isFile) return modern
        val legacy = File(dir(context), "$id.ttf")
        return legacy.takeIf { it.isFile }
    }

    /** 分发包带来的静态预览图（按文件名排序）；没有就是空列表。 */
    fun previews(context: Context, id: String): List<File> =
        File(File(dir(context), id), "preview").listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name }
            ?: emptyList()

    /** 许可全文：优先读 `LICENSE.txt`，旧条目回落到索引里存的那段文本。 */
    fun licenseText(context: Context, font: ImportedFont): String? {
        val fromFile = File(File(dir(context), font.id), "LICENSE.txt").takeIf { it.isFile }
        return fromFile?.readText() ?: font.license
    }

    /** 已导入列表；顺手清掉「索引里有、磁盘上没有」的幽灵条目。 */
    fun list(context: Context): List<ImportedFont> {
        val index = FontIndex.read(indexFile(context))
        val alive = index.filter { file(context, it.id) != null }
        if (alive.size != index.size) {
            runCatching { FontIndex.write(indexFile(context), alive) }
        }
        return alive
    }

    /**
     * 第一段：把 SAF 选中的文件拷进 cache，判断是裸字体还是 `.zip` 分发包，校验并算 id。
     *
     * 全程在 IO 线程调用（调用方负责 `withContext(Dispatchers.IO)`）。
     */
    fun stage(context: Context, uri: Uri): StageResult {
        val root = File(context.cacheDir, IMPORT_CACHE).apply { mkdirs() }
        val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        root.listFiles()?.forEach { old -> if (old.lastModified() < staleBefore) old.deleteRecursively() }

        val workDir = File(root, UUID.randomUUID().toString()).apply { mkdirs() }
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: return fail(workDir, Failure.Unreadable)

        stream.use { raw ->
            val input = PushbackInputStream(raw, 8)
            val magic = ByteArray(4)
            var read = 0
            try {
                while (read < 4) {
                    val n = input.read(magic, read, 4 - read)
                    if (n <= 0) break
                    read += n
                }
            } catch (_: Exception) {
                read = 0
            }
            if (read > 0) input.unread(magic, 0, read)
            val isZip = read == 4 && magic.contentEquals(ZIP_MAGIC)
            return if (isZip) {
                stagePackage(context, input, workDir)
            } else {
                stageBare(context, input, workDir)
            }
        }
    }

    private fun stageBare(context: Context, input: InputStream, workDir: File): StageResult {
        val temp = File(workDir, "font.bin")
        var total = 0L
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            FileOutputStream(temp).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_FONT_BYTES) return fail(workDir, Failure.TooLarge(MAX_FONT_BYTES))
                    digest.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                }
            }
        } catch (_: Exception) {
            return fail(workDir, Failure.Unreadable)
        }
        if (total <= 0L) return fail(workDir, Failure.Rejected(FontInspector.Problem.TOO_SMALL))

        val info = when (val result = FontInspector.inspect(temp)) {
            is FontInspector.Result.Bad -> return fail(workDir, Failure.Rejected(result.problem))
            is FontInspector.Result.Ok -> result.info
        }
        if (!typefaceLoadable(temp)) return fail(workDir, Failure.Unsupported)

        val id = digest.digest().joinToString("") { "%02x".format(it) }.take(12)
        return finish(context, workDir, temp, id, total, info.family, null, info.license, info.licenseUrl, null, null, info.hasBasicLatin, emptyList())
    }

    private fun stagePackage(context: Context, input: InputStream, workDir: File): StageResult {
        val packed = when (val result = FontPackage.read(input, workDir)) {
            is FontPackage.Result.Bad -> return fail(workDir, Failure.PackageRejected(result.problem))
            is FontPackage.Result.Ok -> result.packed
        }
        val info = when (val result = FontInspector.inspect(packed.fontFile)) {
            is FontInspector.Result.Bad -> return fail(workDir, Failure.Rejected(result.problem))
            is FontInspector.Result.Ok -> result.info
        }
        if (!typefaceLoadable(packed.fontFile)) return fail(workDir, Failure.Unsupported)

        val manifest = packed.manifest
        return finish(
            context = context,
            workDir = workDir,
            fontFile = packed.fontFile,
            id = packed.id,
            sizeBytes = packed.fontBytes,
            fontFamily = info.family,
            packageName = manifest.name,
            licenseText = packed.licenseText ?: info.license,
            licenseUrl = manifest.licenseUrl ?: info.licenseUrl,
            licenseId = manifest.licenseId,
            version = manifest.version,
            hasBasicLatin = info.hasBasicLatin,
            previews = packed.previewFiles,
            source = manifest.sourceRepo ?: manifest.sourceUrl,
        )
    }

    private fun finish(
        context: Context,
        workDir: File,
        fontFile: File,
        id: String,
        sizeBytes: Long,
        fontFamily: String?,
        packageName: String?,
        licenseText: String?,
        licenseUrl: String?,
        licenseId: String?,
        version: String?,
        hasBasicLatin: Boolean?,
        previews: List<File>,
        source: String? = null,
    ): StageResult {
        val existing = list(context).firstOrNull { it.id == id }
        if (existing != null) {
            discardWork(workDir)
            return StageResult.AlreadyImported(existing)
        }
        if (list(context).size >= MAX_FONTS) return fail(workDir, Failure.LimitReached(MAX_FONTS))
        if (list(context).sumOf { it.sizeBytes } + sizeBytes > MAX_TOTAL_BYTES) {
            return fail(workDir, Failure.TotalLimit)
        }
        return StageResult.Ready(
            Staged(
                id = id,
                displayName = packageName ?: fontFamily?.takeIf { it.isNotBlank() } ?: "Font $id",
                sizeBytes = sizeBytes,
                licenseText = licenseText,
                licenseUrl = licenseUrl,
                licenseId = licenseId,
                version = version,
                source = source,
                hasBasicLatin = hasBasicLatin,
                previewFiles = previews,
                tempFile = fontFile,
                workDir = workDir,
            ),
        )
    }

    /**
     * 第二段：确认导入。字体移到 `<id>/font.ttf`，许可与预览图落到同目录，再写索引。
     *
     * 顺序：先搬文件、后写索引 —— 反过来的话中途被杀会留下「索引说有、磁盘上没有」的条目。
     */
    fun commit(context: Context, staged: Staged): ImportedFont? {
        val targetDir = File(dir(context).apply { mkdirs() }, staged.id).apply { mkdirs() }
        val targetFont = File(targetDir, "font.ttf")
        val moved = runCatching {
            if (targetFont.exists()) targetFont.delete()
            if (!staged.tempFile.renameTo(targetFont)) {
                staged.tempFile.copyTo(targetFont, overwrite = true)
                staged.tempFile.delete()
            }
            targetFont.isFile
        }.getOrDefault(false)
        if (!moved) {
            discard(staged)
            return null
        }

        staged.licenseText?.let { text ->
            runCatching { File(targetDir, "LICENSE.txt").writeText(text) }
        }
        if (staged.previewFiles.isNotEmpty()) {
            val previewDir = File(targetDir, "preview").apply { mkdirs() }
            staged.previewFiles.forEachIndexed { index, file ->
                val ext = imageExtension(file) ?: "png"
                runCatching { file.copyTo(File(previewDir, "%02d.%s".format(index + 1, ext)), overwrite = true) }
            }
        }
        discardWork(staged.workDir)

        val font = ImportedFont(
            id = staged.id,
            displayName = staged.displayName,
            sizeBytes = staged.sizeBytes,
            license = null,
            licenseUrl = staged.licenseUrl,
            importedAt = System.currentTimeMillis(),
            version = staged.version,
            source = staged.source,
            licenseId = staged.licenseId,
        )
        val next = FontIndex.read(indexFile(context)).filterNot { it.id == font.id } + font
        return if (runCatching { FontIndex.write(indexFile(context), next) }.isSuccess) font else null
    }

    /** 用户取消确认：删掉 cache 里的临时目录，什么都不留。 */
    fun discard(staged: Staged) {
        discardWork(staged.workDir)
    }

    /** 删除一个导入字体（文件 + 目录 + 索引）。正在使用它时由调用方把档位切回系统默认。 */
    fun remove(context: Context, id: String): Boolean {
        val next = FontIndex.read(indexFile(context)).filterNot { it.id == id }
        val ok = runCatching { FontIndex.write(indexFile(context), next) }.isSuccess
        runCatching { File(dir(context), "$id.ttf").delete() }
        runCatching { File(dir(context), id).deleteRecursively() }
        return ok
    }

    private fun typefaceLoadable(file: File): Boolean =
        runCatching { Typeface.createFromFile(file) }.getOrNull() != null

    private fun discardWork(workDir: File) {
        runCatching { workDir.deleteRecursively() }
    }

    private fun fail(workDir: File, failure: Failure): StageResult.Failed {
        discardWork(workDir)
        return StageResult.Failed(failure)
    }

    private fun imageExtension(file: File): String? {
        val head = ByteArray(12)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 12) return null
        return when {
            head[0] == 0x89.toByte() && head[1] == 0x50.toByte() -> "png"
            head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> "jpg"
            String(head, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
            else -> null
        }
    }

    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
}

/** 一条已导入字体的元数据（只落索引，不含字节）。 */
data class ImportedFont(
    val id: String,
    val displayName: String,
    val sizeBytes: Long,
    /** 旧索引（v1）里存过许可全文；新条目改为落在 `<id>/LICENSE.txt`。 */
    val license: String?,
    val licenseUrl: String?,
    val importedAt: Long,
    val version: String? = null,
    val source: String? = null,
    val licenseId: String? = null,
)

/**
 * 索引文件（纯 Kotlin，无 Android 依赖 —— 单测直接用临时目录）。
 *
 * 为什么不用 JSON：`org.json` 在 JVM 单测里是桩实现（调用即抛），而索引的读写恰恰是
 * 「想用单测钉住」的那部分。行式文本 + 转义足够表达这几个字段，且一眼能看懂。
 *
 * ```
 * v1（历史）：id  size  importedAt  name  licenseText  licenseUrl
 * v2（当前）：id  size  importedAt  name  version  source  licenseId  licenseUrl  licenseText
 * ```
 *
 * v2 的 `licenseText` 只用于兼容旧条目；新条目把全文写进 `<id>/LICENSE.txt`，这里留空。
 */
internal object FontIndex {

    private const val HEADER_V2 = "# branchbase.user.fonts v2"
    private const val V1_COLUMNS = 6
    private const val V2_COLUMNS = 9

    fun read(file: File): List<ImportedFont> {
        if (!file.isFile) return emptyList()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        return text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                // 按列数识别版本：文件头被手改/丢失也不会把 9 列的行当成 6 列读
                when (splitEscaped(line).size) {
                    V2_COLUMNS -> parseV2(line)
                    V1_COLUMNS -> parseV1(line)
                    else -> null
                }
            }
            .toList()
    }

    fun write(file: File, fonts: List<ImportedFont>) {
        file.parentFile?.mkdirs()
        val body = buildString {
            appendLine(HEADER_V2)
            fonts.forEach { font ->
                append(escape(font.id)).append('\t')
                append(font.sizeBytes).append('\t')
                append(font.importedAt).append('\t')
                append(escape(font.displayName)).append('\t')
                append(escape(font.version.orEmpty())).append('\t')
                append(escape(font.source.orEmpty())).append('\t')
                append(escape(font.licenseId.orEmpty())).append('\t')
                append(escape(font.licenseUrl.orEmpty())).append('\t')
                append(escape(font.license.orEmpty()))
                append('\n')
            }
        }
        // 先写临时文件再 rename：写到一半被杀不会把整份索引写成半截
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(body)
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    private fun parseV1(line: String): ImportedFont? {
        val parts = splitEscaped(line)
        if (parts.size != 6) return null
        val size = parts[1].toLongOrNull() ?: return null
        val importedAt = parts[2].toLongOrNull() ?: return null
        if (parts[0].isBlank()) return null
        return ImportedFont(
            id = parts[0],
            displayName = parts[3].ifBlank { parts[0] },
            sizeBytes = size,
            license = parts[4].takeIf { it.isNotBlank() },
            licenseUrl = parts[5].takeIf { it.isNotBlank() },
            importedAt = importedAt,
        )
    }

    private fun parseV2(line: String): ImportedFont? {
        val parts = splitEscaped(line)
        if (parts.size != 9) return null
        val size = parts[1].toLongOrNull() ?: return null
        val importedAt = parts[2].toLongOrNull() ?: return null
        if (parts[0].isBlank()) return null
        return ImportedFont(
            id = parts[0],
            displayName = parts[3].ifBlank { parts[0] },
            sizeBytes = size,
            license = parts[8].takeIf { it.isNotBlank() },
            licenseUrl = parts[7].takeIf { it.isNotBlank() },
            importedAt = importedAt,
            version = parts[4].takeIf { it.isNotBlank() },
            source = parts[5].takeIf { it.isNotBlank() },
            licenseId = parts[6].takeIf { it.isNotBlank() },
        )
    }

    private fun splitEscaped(line: String): List<String> {
        val out = ArrayList<String>(9)
        val current = StringBuilder()
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> {
                    current.append(
                        when (line[i + 1]) {
                            't' -> '\t'
                            'n' -> '\n'
                            'r' -> '\r'
                            '\\' -> '\\'
                            else -> line[i + 1]
                        },
                    )
                    i += 2
                }
                c == '\t' -> {
                    out.add(current.toString())
                    current.setLength(0)
                    i++
                }
                else -> {
                    current.append(c)
                    i++
                }
            }
        }
        out.add(current.toString())
        return out
    }

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }
    }
}
