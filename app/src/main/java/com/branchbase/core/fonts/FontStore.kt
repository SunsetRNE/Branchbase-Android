package com.branchbase.core.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * 用户导入的字体（设置 → 语言 → 字体 → 导入字体…）。
 *
 * ## 为什么是「复制导入」而不是长期持有 SAF 的 URI
 *
 * 字体是**设置里长期引用**的东西，而 `content://` 的读权限会随授权失效、源文件会被移动或删除。
 * 一旦读不到，整屏文字就回落成系统字体 —— 用户只会觉得「导入的字体自己没了」。
 * 所以选完文件立刻复制进应用私有目录，之后只认这份拷贝。
 *
 * ## 磁盘布局
 *
 * ```
 * filesDir/fonts/index.json      # 元数据（行式文本，纯 Kotlin 解析，见 FontIndex）
 * filesDir/fonts/<id>.ttf        # id = sha256 前 12 位
 * ```
 *
 * `id` 用**内容哈希**：同一个字体重复导入自动识别（不占第二份空间）；换字体文件内容 = 换 id，
 * 正文 WebView 的 URL 里带 id，缓存不会串。
 *
 * ## 两段式导入（预览确认）
 *
 * `stage()` 只做「拷到 cache + 校验 + 算 id」，`commit()` 才落进 `filesDir` 并写索引。
 * 中间由确认浮层把字体名 / 体积 / 许可 / 图标字体警告给用户看；用户取消就 `discard()`，
 * 磁盘上不会留下任何痕迹。这样「选错文件」不会变成一次脏写入。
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
        /** 读不到 SAF 流（权限被回收 / 文件消失）。 */
        data object Unreadable : Failure

        /** 超过单文件上限。 */
        data class TooLarge(val limitBytes: Long) : Failure

        /** 超过总量上限。 */
        data object TotalLimit : Failure

        /** 数量到顶。 */
        data class LimitReached(val max: Int) : Failure

        /** 结构校验没过（见 [FontInspector.Problem]）。 */
        data class Rejected(val problem: FontInspector.Problem) : Failure

        /** `Typeface` 也解析不了（校验通过但 Skia 拒绝）。 */
        data object Unsupported : Failure

        /** 写盘失败（空间不足 / IO 错误）。 */
        data object StoreError : Failure
    }

    /** 已通过校验、等待确认落盘的字体（临时文件在 cache）。 */
    class Staged internal constructor(
        val id: String,
        val displayName: String,
        val sizeBytes: Long,
        val license: String?,
        val licenseUrl: String?,
        val hasBasicLatin: Boolean?,
        internal val tempFile: File,
    )

    sealed interface StageResult {
        data class Ready(val staged: Staged) : StageResult

        /** 这个字体已经在列表里（内容哈希相同）——直接选中它即可，不必再存一份。 */
        data class AlreadyImported(val font: ImportedFont) : StageResult

        data class Failed(val failure: Failure) : StageResult
    }

    fun dir(context: Context): File = File(context.filesDir, DIR)

    fun indexFile(context: Context): File = File(dir(context), INDEX)

    fun file(context: Context, id: String): File? =
        File(dir(context), "$id.ttf").takeIf { it.isFile }

    /** 已导入列表；顺手清掉「索引里有、磁盘上没有」的幽灵条目。 */
    fun list(context: Context): List<ImportedFont> {
        val index = FontIndex.read(indexFile(context))
        val alive = index.filter { File(dir(context), "${it.id}.ttf").isFile }
        if (alive.size != index.size) {
            runCatching { FontIndex.write(indexFile(context), alive) }
        }
        return alive
    }

    /**
     * 第一段：把 SAF 选中的文件拷进 cache，校验并算 id。
     *
     * 全程在 IO 线程调用（调用方负责 `withContext(Dispatchers.IO)`）：最大 60MB 的顺序读。
     */
    fun stage(context: Context, uri: Uri): StageResult {
        val cacheDir = File(context.cacheDir, IMPORT_CACHE).apply { mkdirs() }
        // 上次「选了文件但没确认就退出」留下的临时文件：超过一天就清掉（cache 目录本身也可能被系统清）
        val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        cacheDir.listFiles()?.forEach { old -> if (old.lastModified() < staleBefore) old.delete() }
        val temp = File(cacheDir, "${UUID.randomUUID()}.ttf")
        var total = 0L
        val digest = MessageDigest.getInstance("SHA-256")

        try {
            val input = context.contentResolver.openInputStream(uri) ?: return StageResult.Failed(Failure.Unreadable)
            input.use { stream ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        total += read
                        // 边读边卡上限：不要先落盘 500MB 再回头说「太大了」
                        if (total > MAX_FONT_BYTES) {
                            temp.delete()
                            return StageResult.Failed(Failure.TooLarge(MAX_FONT_BYTES))
                        }
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                }
            }
        } catch (_: Exception) {
            temp.delete()
            return StageResult.Failed(Failure.Unreadable)
        }

        if (total <= 0L) {
            temp.delete()
            return StageResult.Failed(Failure.Rejected(FontInspector.Problem.TOO_SMALL))
        }

        val info = when (val result = FontInspector.inspect(temp)) {
            is FontInspector.Result.Bad -> {
                temp.delete()
                return StageResult.Failed(Failure.Rejected(result.problem))
            }
            is FontInspector.Result.Ok -> result.info
        }

        // 结构对不代表 Skia 能认：真解析一次，失败就按「系统不支持」拒绝（而不是入库后才发现）
        val typeface = runCatching { Typeface.createFromFile(temp) }.getOrNull()
        if (typeface == null) {
            temp.delete()
            return StageResult.Failed(Failure.Unsupported)
        }

        val id = digest.digest().joinToString("") { byte -> "%02x".format(byte) }.take(12)
        val existing = list(context).firstOrNull { it.id == id }
        if (existing != null) {
            temp.delete()
            return StageResult.AlreadyImported(existing)
        }
        if (list(context).size >= MAX_FONTS) {
            temp.delete()
            return StageResult.Failed(Failure.LimitReached(MAX_FONTS))
        }
        if (list(context).sumOf { it.sizeBytes } + total > MAX_TOTAL_BYTES) {
            temp.delete()
            return StageResult.Failed(Failure.TotalLimit)
        }

        val name = info.family?.takeIf { it.isNotBlank() } ?: "Font $id"
        return StageResult.Ready(
            Staged(
                id = id,
                displayName = name,
                sizeBytes = total,
                license = info.license,
                licenseUrl = info.licenseUrl,
                hasBasicLatin = info.hasBasicLatin,
                tempFile = temp,
            ),
        )
    }

    /**
     * 第二段：确认导入。临时文件 `rename` 进 `filesDir/fonts/`，再写索引。
     *
     * 顺序不能反：先写索引后挪文件，中途被杀会留下「索引说有、磁盘上没有」的条目；
     * 反过来的话最坏情况是「磁盘上多一个没人引用的文件」，下次 [list] 会忽略它。
     */
    fun commit(context: Context, staged: Staged): ImportedFont? {
        val target = File(dir(context).apply { mkdirs() }, "${staged.id}.ttf")
        val moved = runCatching {
            if (target.exists()) target.delete()
            if (!staged.tempFile.renameTo(target)) {
                staged.tempFile.copyTo(target, overwrite = true)
                staged.tempFile.delete()
            }
            target.isFile
        }.getOrDefault(false)
        if (!moved) {
            staged.tempFile.delete()
            return null
        }

        val font = ImportedFont(
            id = staged.id,
            displayName = staged.displayName,
            sizeBytes = staged.sizeBytes,
            license = staged.license,
            licenseUrl = staged.licenseUrl,
            importedAt = System.currentTimeMillis(),
        )
        val next = FontIndex.read(indexFile(context)).filterNot { it.id == font.id } + font
        return if (runCatching { FontIndex.write(indexFile(context), next) }.isSuccess) font else null
    }

    /** 用户取消确认：删掉 cache 里的临时文件，什么都不留。 */
    fun discard(staged: Staged) {
        runCatching { staged.tempFile.delete() }
    }

    /** 删除一个导入字体（文件 + 索引）。正在使用它时由调用方把档位切回系统默认。 */
    fun remove(context: Context, id: String): Boolean {
        val next = FontIndex.read(indexFile(context)).filterNot { it.id == id }
        val ok = runCatching { FontIndex.write(indexFile(context), next) }.isSuccess
        runCatching { File(dir(context), "$id.ttf").delete() }
        return ok
    }
}

/** 一条已导入字体的元数据（只落索引，不含字节）。 */
data class ImportedFont(
    val id: String,
    val displayName: String,
    val sizeBytes: Long,
    val license: String?,
    val licenseUrl: String?,
    val importedAt: Long,
)

/**
 * 索引文件（纯 Kotlin，无 Android 依赖 —— 单测直接用临时目录）。
 *
 * 为什么不用 JSON：`org.json` 在 JVM 单测里是桩实现（调用即抛），而索引的读写恰恰是
 * 「想用单测钉住」的那部分。行式文本 + 转义足够表达这六个字段，且一眼能看懂。
 *
 * 格式（`\t` 分隔，`\` 转义）：
 * ```
 * # branchbase.user.fonts v1
 * <id>\t<sizeBytes>\t<importedAt>\t<name>\t<license>\t<licenseUrl>
 * ```
 */
internal object FontIndex {

    private const val HEADER = "# branchbase.user.fonts v1"

    fun read(file: File): List<ImportedFont> {
        if (!file.isFile) return emptyList()
        val text = runCatching { file.readText() }.getOrNull() ?: return emptyList()
        return text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull(::parseLine)
            .toList()
    }

    fun write(file: File, fonts: List<ImportedFont>) {
        file.parentFile?.mkdirs()
        val body = buildString {
            appendLine(HEADER)
            fonts.forEach { font ->
                append(escape(font.id)).append('\t')
                append(font.sizeBytes).append('\t')
                append(font.importedAt).append('\t')
                append(escape(font.displayName)).append('\t')
                append(escape(font.license.orEmpty())).append('\t')
                append(escape(font.licenseUrl.orEmpty()))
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

    private fun parseLine(line: String): ImportedFont? {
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

    private fun splitEscaped(line: String): List<String> {
        val out = ArrayList<String>(6)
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
