package com.branchbase.core.fonts

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * `.zip` 字体分发包读取器（**静态检查，零执行**）。
 *
 * 规范见 `docs/specs/font-formats-and-packages.md`。实现只做三件事：
 * 按白名单把包内条目读成**数据**（字体 / manifest / 许可 / 预览图），逐项核对
 * 大小与 `sha256`，然后把数据交给上层（`UserFonts.stage`）走与裸字体相同的校验与确认流程。
 *
 * ## 为什么整包拒绝而不是「忽略不认识的条目」
 *
 * 包里出现 `.html` / `.js` / `.svg` 这类**可解释内容**时，最危险的不是「它现在没用上」，
 * 而是「以后某处顺手渲染了它」。整包拒绝让这条路径永远不存在 —— 规范里也写了这一条。
 *
 * ## 临时文件
 *
 * 全部落在调用方给的 `workDir`（cache 下），失败时整目录删除；成功后字体文件与预览图
 * 由上层决定是否搬进 `filesDir`。这里**不解析字体结构**（那是 `FontInspector` 的事），
 * 也不把任何东西写到固定路径。
 */
object FontPackage {

    const val KIND: String = "branchbase.fontpack"
    const val SCHEMA: Int = 1

    const val MAX_ENTRIES: Int = 40
    const val MAX_TOTAL_BYTES: Long = 72L * 1024 * 1024
    const val MAX_FONT_BYTES: Long = 60L * 1024 * 1024
    const val MAX_MANIFEST_BYTES: Int = 64 * 1024
    const val MAX_LICENSE_BYTES: Int = 256 * 1024
    const val MAX_PREVIEWS: Int = 6
    const val MAX_PREVIEW_BYTES: Long = 4L * 1024 * 1024
    const val MAX_PREVIEW_TOTAL: Long = 12L * 1024 * 1024

    private const val MAX_NAME_CHARS = 80
    private const val MAX_VERSION_CHARS = 32
    private const val MAX_LICENSE_ID_CHARS = 32
    private const val MAX_URL_CHARS = 512
    private const val MAX_REPO_CHARS = 80
    private const val MAX_TAG_CHARS = 40

    private val FONT_PATH = Regex("^font/[A-Za-z0-9._-]+\\.(ttf|otf)$")
    private val PREVIEW_PATH = Regex("^preview/[A-Za-z0-9._-]+\\.(png|jpg|jpeg|webp)$")

    /** 稳定原因码（界面按它出文案；不解析 [Bad.detail]）。 */
    enum class Problem {
        NOT_ZIP,
        ENCRYPTED,
        TOO_MANY_ENTRIES,
        ENTRY_NOT_ALLOWED,
        ENTRY_TOO_LARGE,
        TOTAL_TOO_LARGE,
        MANIFEST_MISSING,
        MANIFEST_TOO_LARGE,
        MANIFEST_INVALID,
        SCHEMA_UNSUPPORTED,
        FONT_MISSING,
        HASH_MISMATCH,
        SIZE_MISMATCH,
        PREVIEW_INVALID,
        LICENSE_TOO_LARGE,
    }

    data class PreviewRef(val path: String, val bytes: Long, val sha256: String)

    data class Manifest(
        val name: String?,
        val version: String?,
        val licenseId: String?,
        val licenseUrl: String?,
        val licenseFile: String?,
        val sourceRepo: String?,
        val sourceTag: String?,
        val sourceUrl: String?,
        val fontPath: String,
        val fontBytes: Long,
        val fontSha256: String,
        val previews: List<PreviewRef>,
    )

    /** 通过静态检查的包：字体与预览图在 [workDir] 里，等上层确认后搬走。 */
    class Packed internal constructor(
        val manifest: Manifest,
        val fontFile: File,
        val licenseText: String?,
        val previewFiles: List<File>,
        val fontSha256: String,
        val fontBytes: Long,
    ) {
        /** 内容哈希前 12 位（与裸字体导入的 id 规则一致）。 */
        val id: String get() = fontSha256.take(12)
    }

    sealed interface Result {
        data class Ok(val packed: Packed) : Result
        data class Bad(val problem: Problem, val detail: String = "") : Result
    }

    fun read(input: InputStream, workDir: File): Result {
        workDir.mkdirs()

        var manifestBytes: ByteArray? = null
        var fontFile: File? = null
        var fontName: String? = null
        var fontBytes = 0L
        val fontDigest = MessageDigest.getInstance("SHA-256")
        var licenseText: String? = null
        val previewEntries = ArrayList<Pair<String, File>>()
        val previewDigests = HashMap<String, String>()
        var previewTotal = 0L
        var total = 0L
        var count = 0
        val seen = HashSet<String>()

        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (!seen.add(name)) return fail(workDir, Problem.ENTRY_NOT_ALLOWED, "duplicate $name")
                    count++
                    if (count > MAX_ENTRIES) return fail(workDir, Problem.TOO_MANY_ENTRIES)

                    if (entry.isDirectory) {
                        if (name != "font/" && name != "preview/") {
                            return fail(workDir, Problem.ENTRY_NOT_ALLOWED, name)
                        }
                        continue
                    }
                    if (!isSafePath(name)) return fail(workDir, Problem.ENTRY_NOT_ALLOWED, name)

                    when {
                        name == "manifest.json" -> {
                            val bytes = readLimited(zip, MAX_MANIFEST_BYTES.toLong())
                                ?: return fail(workDir, Problem.MANIFEST_TOO_LARGE)
                            manifestBytes = bytes
                            total += bytes.size
                        }

                        FONT_PATH.matches(name) -> {
                            if (fontFile != null) return fail(workDir, Problem.ENTRY_NOT_ALLOWED, "multiple fonts")
                            val temp = File(workDir, "font.bin")
                            val written = pump(zip, temp, MAX_FONT_BYTES, fontDigest)
                                ?: return fail(workDir, Problem.ENTRY_TOO_LARGE, name)
                            fontBytes = written
                            fontFile = temp
                            fontName = name
                            total += written
                        }

                        name == "LICENSE.txt" -> {
                            val bytes = readLimited(zip, MAX_LICENSE_BYTES.toLong())
                                ?: return fail(workDir, Problem.LICENSE_TOO_LARGE)
                            licenseText = String(bytes, Charsets.UTF_8)
                            total += bytes.size
                        }

                        PREVIEW_PATH.matches(name) -> {
                            if (previewEntries.size >= MAX_PREVIEWS) {
                                return fail(workDir, Problem.ENTRY_NOT_ALLOWED, "too many previews")
                            }
                            val temp = File(workDir, "preview-${previewEntries.size}.bin")
                            val digest = MessageDigest.getInstance("SHA-256")
                            val written = pump(zip, temp, MAX_PREVIEW_BYTES, digest)
                                ?: return fail(workDir, Problem.ENTRY_TOO_LARGE, name)
                            previewTotal += written
                            if (previewTotal > MAX_PREVIEW_TOTAL) {
                                return fail(workDir, Problem.TOTAL_TOO_LARGE, "previews")
                            }
                            total += written
                            if (!isKnownImage(temp)) return fail(workDir, Problem.PREVIEW_INVALID, name)
                            previewEntries += name to temp
                            previewDigests[name] = hex(digest.digest())
                        }

                        else -> return fail(workDir, Problem.ENTRY_NOT_ALLOWED, name)
                    }
                    if (total > MAX_TOTAL_BYTES) return fail(workDir, Problem.TOTAL_TOO_LARGE)
                }
            }
        } catch (_: ZipException) {
            return fail(workDir, Problem.NOT_ZIP)
        } catch (_: Exception) {
            return fail(workDir, Problem.NOT_ZIP)
        }

        val manifestRaw = manifestBytes ?: return fail(workDir, Problem.MANIFEST_MISSING)
        val font = fontFile ?: return fail(workDir, Problem.FONT_MISSING)
        val actualFontName = fontName ?: return fail(workDir, Problem.FONT_MISSING)

        val manifest = when (val parsed = parseManifest(manifestRaw, actualFontName)) {
            is ManifestResult.Bad -> return fail(workDir, parsed.problem, parsed.detail)
            is ManifestResult.Ok -> parsed.manifest
        }

        if (manifest.fontBytes != fontBytes) return fail(workDir, Problem.SIZE_MISMATCH)
        if (manifest.fontSha256 != hex(fontDigest.digest())) return fail(workDir, Problem.HASH_MISMATCH)
        if (manifest.licenseFile != null && licenseText == null) {
            return fail(workDir, Problem.MANIFEST_INVALID, "license.file")
        }

        // 预览：manifest 列的必须对上；包里多出来的预览条目也算不合规（白名单是**双向**的）
        val listed = manifest.previews.associateBy { it.path }
        if (listed.size != manifest.previews.size) return fail(workDir, Problem.MANIFEST_INVALID, "previews")
        if (listed.keys != previewEntries.map { it.first }.toSet()) {
            return fail(workDir, Problem.PREVIEW_INVALID, "previews")
        }
        val previewFiles = ArrayList<File>(previewEntries.size)
        manifest.previews.forEach { ref ->
            val file = previewEntries.first { it.first == ref.path }.second
            if (file.length() != ref.bytes) return fail(workDir, Problem.PREVIEW_INVALID, ref.path)
            if (previewDigests[ref.path] != ref.sha256) return fail(workDir, Problem.PREVIEW_INVALID, ref.path)
            previewFiles += file
        }

        return Result.Ok(
            Packed(
                manifest = manifest,
                fontFile = font,
                licenseText = licenseText,
                previewFiles = previewFiles,
                fontSha256 = manifest.fontSha256,
                fontBytes = fontBytes,
            ),
        )
    }

    // ───────────────────────── manifest ─────────────────────────

    private sealed interface ManifestResult {
        data class Ok(val manifest: Manifest) : ManifestResult
        data class Bad(val problem: Problem, val detail: String = "") : ManifestResult
    }

    private fun parseManifest(bytes: ByteArray, actualFontPath: String): ManifestResult {
        val text = String(bytes, Charsets.UTF_8)
        val root = JsonParser.parse(text)?.asObject() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "json")

        val schema = root["schema"]?.asLong() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "schema")
        if (schema > SCHEMA) return ManifestResult.Bad(Problem.SCHEMA_UNSUPPORTED)
        if (schema != SCHEMA.toLong()) return ManifestResult.Bad(Problem.MANIFEST_INVALID, "schema")
        if (root["kind"]?.asString() != KIND) return ManifestResult.Bad(Problem.MANIFEST_INVALID, "kind")

        val fontObj = root["font"]?.asObject() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font")
        val fontPath = fontObj["path"]?.asString() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.path")
        val fontBytes = fontObj["bytes"]?.asLong() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.bytes")
        val fontSha = fontObj["sha256"]?.asString()?.lowercase()
            ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.sha256")

        if (!FONT_PATH.matches(fontPath)) return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.path")
        if (fontPath != actualFontPath) return ManifestResult.Bad(Problem.FONT_MISSING, fontPath)
        if (fontBytes <= 0) return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.bytes")
        if (!fontSha.matches(SHA256)) return ManifestResult.Bad(Problem.MANIFEST_INVALID, "font.sha256")

        val license = root["license"]?.asObject()
        val source = root["source"]?.asObject()

        val name = sanitize(root["name"]?.asString(), MAX_NAME_CHARS, "name")
        if (name is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, name.detail)
        val version = sanitize(root["version"]?.asString(), MAX_VERSION_CHARS, "version")
        if (version is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, version.detail)
        val licenseId = sanitize(license?.get("id")?.asString(), MAX_LICENSE_ID_CHARS, "license.id")
        if (licenseId is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, licenseId.detail)
        val licenseUrl = sanitize(license?.get("url")?.asString(), MAX_URL_CHARS, "license.url")
        if (licenseUrl is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, licenseUrl.detail)
        val licenseFile = license?.get("file")?.asString()
        if (licenseFile != null && licenseFile != "LICENSE.txt") {
            return ManifestResult.Bad(Problem.MANIFEST_INVALID, "license.file")
        }
        val sourceRepo = sanitize(source?.get("repo")?.asString(), MAX_REPO_CHARS, "source.repo")
        if (sourceRepo is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, sourceRepo.detail)
        val sourceTag = sanitize(source?.get("tag")?.asString(), MAX_TAG_CHARS, "source.tag")
        if (sourceTag is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, sourceTag.detail)
        val sourceUrl = sanitize(source?.get("href")?.asString(), MAX_URL_CHARS, "source.href")
        if (sourceUrl is TextResult.Bad) return ManifestResult.Bad(Problem.MANIFEST_INVALID, sourceUrl.detail)

        val previews = ArrayList<PreviewRef>()
        val previewJson = root["previews"]?.asArray()
        if (previewJson != null) {
            if (previewJson.size > MAX_PREVIEWS) {
                return ManifestResult.Bad(Problem.MANIFEST_INVALID, "previews")
            }
            previewJson.forEach { item ->
                val obj = item.asObject() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "preview")
                val path = obj["path"]?.asString() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "preview.path")
                val size = obj["bytes"]?.asLong() ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "preview.bytes")
                val sha = obj["sha256"]?.asString()?.lowercase()
                    ?: return ManifestResult.Bad(Problem.MANIFEST_INVALID, "preview.sha256")
                if (!PREVIEW_PATH.matches(path) || !sha.matches(SHA256) || size <= 0) {
                    return ManifestResult.Bad(Problem.MANIFEST_INVALID, "preview")
                }
                previews += PreviewRef(path, size, sha)
            }
        }

        return ManifestResult.Ok(
            Manifest(
                name = (name as TextResult.Ok).value,
                version = (version as TextResult.Ok).value,
                licenseId = (licenseId as TextResult.Ok).value,
                licenseUrl = (licenseUrl as TextResult.Ok).value,
                licenseFile = licenseFile,
                sourceRepo = (sourceRepo as TextResult.Ok).value,
                sourceTag = (sourceTag as TextResult.Ok).value,
                sourceUrl = (sourceUrl as TextResult.Ok).value,
                fontPath = fontPath,
                fontBytes = fontBytes,
                fontSha256 = fontSha,
                previews = previews,
            ),
        )
    }

    private sealed interface TextResult {
        data class Ok(val value: String?) : TextResult
        data class Bad(val detail: String) : TextResult
    }

    /** 去掉控制字符并卡长度；超过上限按 manifest 不合法拒绝（不静默截断）。 */
    private fun sanitize(raw: String?, max: Int, field: String): TextResult {
        if (raw == null) return TextResult.Ok(null)
        val cleaned = raw.filter { it == '\n' || it == '\t' || it.code >= 0x20 }
        if (cleaned.length > max) return TextResult.Bad(field)
        return TextResult.Ok(cleaned.takeIf { it.isNotBlank() })
    }

    // ───────────────────────── 工具 ─────────────────────────

    private val SHA256 = Regex("^[a-f0-9]{64}$")

    private fun isSafePath(name: String): Boolean {
        if (name.length > 128) return false
        if (name.any { it == '\\' || it == '\u0000' }) return false
        if (name.startsWith("/")) return false
        if (name.split('/').any { it == ".." || it == "." }) return false
        return true
    }

    private fun readLimited(input: InputStream, limit: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun pump(input: InputStream, target: File, limit: Long, digest: MessageDigest): Long? {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        FileOutputStream(target).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) return null
                digest.update(buffer, 0, read)
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    /** 图片按**魔数**认定（不看扩展名）：PNG / JPEG / WebP。 */
    private fun isKnownImage(file: File): Boolean {
        val head = ByteArray(12)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        if (read < 12) return false
        val png = head[0] == 0x89.toByte() && head[1] == 0x50.toByte() &&
            head[2] == 0x4E.toByte() && head[3] == 0x47.toByte()
        val jpeg = head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte()
        val webp = String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(head, 8, 4, Charsets.US_ASCII) == "WEBP"
        return png || jpeg || webp
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun fail(workDir: File, problem: Problem, detail: String = ""): Result.Bad {
        runCatching { workDir.deleteRecursively() }
        return Result.Bad(problem, detail)
    }
}
