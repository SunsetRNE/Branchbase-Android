package com.branchbase.core.fonts

import java.io.File
import java.io.RandomAccessFile

/**
 * 字体文件的**最小结构校验 + 元数据提取**（纯 Kotlin，不碰 Android / Skia）。
 *
 * ## 为什么自己解析而不是直接 `Typeface.createFromFile`
 *
 * `Typeface` 对**不认识**的字节往往是「静默回落到默认字体」而不是抛异常 —— 用户会以为
 * 导入成功了，结果整屏还是系统字体。真正会抛异常的那一小撮（表目录越界、必需表缺失）
 * 又会以原生崩溃的形式出现。所以进入 Skia 之前先做一层 cheap 校验：
 * 容器对不对、表目录在不在文件内、必需表齐不齐、字形数为不为 0。
 *
 * ## 为什么只做「最小」校验
 *
 * 这里是**格式体检**，不是完整的 OpenType 校验器：不做 checksum、不做 glyf/loca 一致性、
 * 不做 cmap 子表全量解析。目标是挡住「选错文件 / 下载截断 / WOFF 未转换 / 字体集合」这四类
 * 最常见的事故，同时把 `name` 里的字体名与许可信息取出来给确认页用。
 *
 * 纯 JVM：没有 Android 依赖，`FontInspectorTest` 用合成字节就能跑（见测试里的 sfnt 构造器）。
 */
object FontInspector {

    /** 失败原因（稳定码，界面按它出文案，不解析 `detail`）。 */
    enum class Problem {
        /** 文件太小，连 12 字节的 sfnt 头都不够。 */
        TOO_SMALL,

        /** 不是 sfnt 容器（可能是 PDF / 压缩包 / 文本）。 */
        NOT_SFNT,

        /** WOFF / WOFF2：需要先转成 TTF/OTF，App 不做转换。 */
        WOFF,

        /** TTC / OTC 字体集合：第一版不支持（一个文件多套字体，选择语义不清）。 */
        COLLECTION,

        /** 表目录越界 / 条目数不合理。 */
        BAD_TABLE_DIR,

        /** 缺必需表（`detail` 是表名）。 */
        MISSING_TABLE,

        /** `maxp` 说字形数为 0：空壳字体。 */
        NO_GLYPHS,
    }

    data class Info(
        val numTables: Int,
        val family: String?,
        val license: String?,
        val licenseUrl: String?,
        val numGlyphs: Int,
        /**
         * 是否同时覆盖大写 `A` 与小写 `a`。
         *
         * 为什么不是「任意一个」：正文是**大小写混排**的，缺任一种就会在正文里出现方块
         * （回落字形与正文基线不一致）。小型大写字体因此会被判为可疑 —— 它当正文确实不好读，
         * 警告只是提示、不拦导入。
         *
         * `null` = 无法判定（cmap 用了没实现的子表格式）—— 这时**不报警告**：
         * 宁可漏报一个图标字体，也不要对正常字体吓唬用户。
         */
        val hasBasicLatin: Boolean?,
    )

    sealed interface Result {
        data class Ok(val info: Info) : Result
        data class Bad(val problem: Problem, val detail: String = "") : Result
    }

    private val REQUIRED_TABLES = listOf("cmap", "head", "hhea", "hmtx", "maxp", "name", "OS/2", "post")

    /** 单次解析最多扫多少张表（防御性上限，正常字体 10~40 张）。 */
    private const val MAX_TABLES = 512

    fun inspect(file: File): Result = runCatching { inspectInner(file) }
        // 解析器自身的异常也归为「坏文件」：宁可拒绝导入，也不让异常冒到调用方
        .getOrElse { Result.Bad(Problem.BAD_TABLE_DIR, "parse") }

    private fun inspectInner(file: File): Result {
        if (file.length() < 12L) return Result.Bad(Problem.TOO_SMALL)

        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(12)
            raf.readFully(head)
            val version = u32(head, 0)
            val tag = String(head, 0, 4, Charsets.US_ASCII)
            when (tag) {
                "wOFF", "wOF2" -> return Result.Bad(Problem.WOFF)
                "ttcf" -> return Result.Bad(Problem.COLLECTION)
            }
            val accepted = version == 0x00010000L || tag == "OTTO" || tag == "true"
            if (!accepted) return Result.Bad(Problem.NOT_SFNT)

            val numTables = u16(head, 4)
            if (numTables <= 0 || numTables > MAX_TABLES) return Result.Bad(Problem.BAD_TABLE_DIR)
            val dirBytes = numTables * 16L
            if (12L + dirBytes > file.length()) return Result.Bad(Problem.BAD_TABLE_DIR)

            val dir = ByteArray(dirBytes.toInt())
            raf.seek(12)
            raf.readFully(dir)

            val tables = HashMap<String, LongArray>(numTables * 2)
            for (i in 0 until numTables) {
                val base = i * 16
                val tableTag = String(dir, base, 4, Charsets.US_ASCII)
                val offset = u32(dir, base + 8)
                val length = u32(dir, base + 12)
                // 越界 / 溢出：offset+length 用 Long 算，不可能溢出，但 offset 必须在目录之后
                if (offset < 12L || offset + length > file.length()) {
                    return Result.Bad(Problem.BAD_TABLE_DIR, tableTag)
                }
                tables[tableTag] = longArrayOf(offset, length)
            }

            REQUIRED_TABLES.forEach { required ->
                if (required !in tables) return Result.Bad(Problem.MISSING_TABLE, required)
            }
            val hasOutlines = ("glyf" in tables && "loca" in tables) || "CFF " in tables || "CFF2" in tables
            if (!hasOutlines) return Result.Bad(Problem.MISSING_TABLE, "glyf/CFF")

            val maxp = tables.getValue("maxp")
            if (maxp[1] < 6L) return Result.Bad(Problem.MISSING_TABLE, "maxp")
            val numGlyphs = readU16(raf, maxp[0] + 4L)
            if (numGlyphs <= 0) return Result.Bad(Problem.NO_GLYPHS)

            val names = readNames(raf, tables.getValue("name"))
            val latin = readBasicLatin(raf, tables.getValue("cmap"))

            return Result.Ok(
                Info(
                    numTables = numTables,
                    family = names.family,
                    license = names.license,
                    licenseUrl = names.licenseUrl,
                    numGlyphs = numGlyphs,
                    hasBasicLatin = latin,
                ),
            )
        }
    }

    // ───────────────────────── name 表 ─────────────────────────

    private data class Names(val family: String?, val license: String?, val licenseUrl: String?)

    /**
     * 读 `name` 表的 family（ID 1 / 16）与许可（ID 13 / 14）。
     *
     * 优先级：Windows 英文（3,1,0x409）> Windows Unicode（3,10）> Unicode（0,*）> Mac（1,0）。
     * 中文名放在 `preferredFamily` 或本地化记录里，这一层**不猜界面语言**：拿到什么用什么，
     * 都拿不到就返回 null（调用方回落到文件名）。
     */
    private fun readNames(raf: RandomAccessFile, table: LongArray): Names {
        val (offset, length) = table
        if (length < 6L) return Names(null, null, null)
        val header = ByteArray(6)
        raf.seek(offset)
        raf.readFully(header)
        val count = u16(header, 2)
        val stringOffset = u16(header, 4)
        if (count <= 0 || count > 1024) return Names(null, null, null)
        val recordsBytes = 6L + count * 12L
        if (recordsBytes > length) return Names(null, null, null)

        val records = ByteArray(count * 12)
        raf.readFully(records)

        var bestFamily: Pair<Int, String>? = null
        var bestLicense: Pair<Int, String>? = null
        var bestLicenseUrl: Pair<Int, String>? = null

        for (i in 0 until count) {
            val base = i * 12
            val platform = u16(records, base)
            val encoding = u16(records, base + 2)
            val language = u16(records, base + 4)
            val nameId = u16(records, base + 6)
            val nameLength = u16(records, base + 8)
            val nameOffset = u16(records, base + 10)
            if (nameId !in intArrayOf(1, 13, 14, 16)) continue

            val start = offset + stringOffset + nameOffset
            if (start + nameLength > offset + length) continue
            if (nameLength == 0) continue
            val bytes = ByteArray(nameLength)
            raf.seek(start)
            raf.readFully(bytes)
            val text = decodeName(platform, encoding, bytes)?.trim()?.takeIf { it.isNotEmpty() } ?: continue

            val rank = nameRank(platform, encoding, language)
            when (nameId) {
                1, 16 -> if (bestFamily == null || rank > bestFamily!!.first) bestFamily = rank to text
                13 -> if (bestLicense == null || rank > bestLicense!!.first) bestLicense = rank to text
                14 -> if (bestLicenseUrl == null || rank > bestLicenseUrl!!.first) bestLicenseUrl = rank to text
            }
        }
        return Names(bestFamily?.second, bestLicense?.second, bestLicenseUrl?.second)
    }

    private fun nameRank(platform: Int, encoding: Int, language: Int): Int = when {
        platform == 3 && encoding == 1 && language == 0x409 -> 4
        platform == 3 && (encoding == 1 || encoding == 10) -> 3
        platform == 0 -> 2
        platform == 1 -> 1
        else -> 0
    }

    private fun decodeName(platform: Int, encoding: Int, bytes: ByteArray): String? = when {
        // Windows（3,x）与 Unicode（0,x）的 name 串是 UTF-16BE
        platform == 3 || platform == 0 -> runCatching { String(bytes, Charsets.UTF_16BE) }.getOrNull()
        // Mac Roman：只取 ASCII 可打印段，够显示名字；非 ASCII 交给上层回落文件名
        platform == 1 -> bytes.map { (it.toInt() and 0xFF).toChar() }.joinToString("")
        else -> null
    }

    // ───────────────────────── cmap 表 ─────────────────────────

    /** 基本拉丁覆盖：只判断 'A' 与 'a' 两个码位（图标字体的 cmap 里通常一个都没有）。 */
    private fun readBasicLatin(raf: RandomAccessFile, table: LongArray): Boolean? {
        val (offset, length) = table
        if (length < 4L) return null
        val header = ByteArray(4)
        raf.seek(offset)
        raf.readFully(header)
        val numSubtables = u16(header, 2)
        if (numSubtables <= 0 || numSubtables > 64) return null
        val recordsBytes = 4L + numSubtables * 8L
        if (recordsBytes > length) return null
        val records = ByteArray(numSubtables * 8)
        raf.readFully(records)

        var best: Pair<Int, Long>? = null // rank to subtable offset (relative to table)
        for (i in 0 until numSubtables) {
            val base = i * 8
            val platform = u16(records, base)
            val encoding = u16(records, base + 2)
            val subOffset = u32(records, base + 4)
            if (subOffset + 4 > length) continue
            val rank = when {
                platform == 3 && encoding == 10 -> 4
                platform == 3 && encoding == 1 -> 3
                platform == 0 -> 2
                else -> 0
            }
            if (rank == 0) continue
            if (best == null || rank > best!!.first) best = rank to subOffset
        }
        val rel = best?.second ?: return null
        return runCatching {
            val format = readU16At(raf, offset + rel)
            when (format) {
                4 -> coversBasicLatinFormat4(raf, offset, length, rel)
                12 -> coversBasicLatinFormat12(raf, offset, length, rel)
                else -> null
            }
        }.getOrNull()
    }

    private fun coversBasicLatinFormat4(raf: RandomAccessFile, tableOffset: Long, tableLength: Long, rel: Long): Boolean? {
        val base = tableOffset + rel
        if (rel + 14 > tableLength) return null
        val segX2 = readU16At(raf, base + 6)
        if (segX2 == 0 || segX2 % 2 != 0) return null
        val segCount = segX2 / 2
        val endBase = base + 14
        val startBase = endBase + segX2 + 2        // 跳过 endCode[] 与 reservedPad
        val deltaBase = startBase + segX2
        val rangeBase = deltaBase + segX2
        if (rel + 14 + segX2 * 4L + 2 > tableLength) return null

        fun glyphFor(cp: Int): Int? {
            for (i in 0 until segCount) {
                val end = readU16At(raf, endBase + i * 2L)
                if (cp > end) continue
                val start = readU16At(raf, startBase + i * 2L)
                // 段按升序排列：cp 落在这一段之前 = 没有覆盖（返回 0，而不是「无法判定」）
                if (cp < start) return 0
                val delta = readU16At(raf, deltaBase + i * 2L)
                val rangeOffset = readU16At(raf, rangeBase + i * 2L)
                if (rangeOffset == 0) return (cp + delta) and 0xFFFF
                // glyphIndex = *(idRangeOffset[i]/2 + (cp - startCode[i]) + &idRangeOffset[i])
                val addr = rangeBase + i * 2L + rangeOffset + (cp - start) * 2L
                if (addr + 2 > tableOffset + tableLength) return null
                val glyph = readU16At(raf, addr)
                return if (glyph == 0) 0 else (glyph + delta) and 0xFFFF
            }
            return 0
        }

        // 大小写都要有：缺任一种，正文里就会出方块。图标字体通常只有私用区码位
        //（或只映射小写字形名），在 `A` 上就会掉出来。
        val upper = glyphFor(0x41) ?: return null
        val lower = glyphFor(0x61) ?: return null
        return upper != 0 && lower != 0
    }

    private fun coversBasicLatinFormat12(raf: RandomAccessFile, tableOffset: Long, tableLength: Long, rel: Long): Boolean? {
        val base = tableOffset + rel
        if (rel + 16 > tableLength) return null
        val numGroups = u32(raf, base + 12)
        if (numGroups <= 0 || numGroups > 4096) return null
        val groupsBase = base + 16
        if (rel + 16 + numGroups * 12 > tableLength) return null

        fun covered(cp: Long): Boolean {
            for (i in 0 until numGroups) {
                val g = groupsBase + i * 12
                val startChar = u32(raf, g)
                val endChar = u32(raf, g + 4)
                if (cp in startChar..endChar) {
                    val startGlyph = u32(raf, g + 8)
                    return startGlyph + (cp - startChar) != 0L
                }
            }
            return false
        }
        return covered(0x41) && covered(0x61)
    }

    // ───────────────────────── 小工具 ─────────────────────────

    /**
     * 读 u16（越界返回 0）。
     *
     * 不用 `InputStream.readNBytes`：那是 Java 9 的 API，Android 上只有较新的系统才有；
     * 这个文件要跑在 minSdk 24 上。`readFully` + 捕获异常在所有版本都成立。
     */
    private fun readU16At(raf: RandomAccessFile, pos: Long): Int {
        val bytes = ByteArray(2)
        raf.seek(pos)
        return runCatching {
            raf.readFully(bytes)
            u16(bytes, 0)
        }.getOrDefault(0)
    }

    private fun readU16(raf: RandomAccessFile, pos: Long): Int {
        val b = ByteArray(2)
        raf.seek(pos)
        raf.readFully(b)
        return u16(b, 0)
    }

    private fun u32(raf: RandomAccessFile, pos: Long): Long {
        val b = ByteArray(4)
        raf.seek(pos)
        raf.readFully(b)
        return u32(b, 0)
    }

    private fun u16(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and 0xFF) shl 8) or (bytes[at + 1].toInt() and 0xFF)

    private fun u32(bytes: ByteArray, at: Int): Long =
        ((bytes[at].toLong() and 0xFF) shl 24) or
            ((bytes[at + 1].toLong() and 0xFF) shl 16) or
            ((bytes[at + 2].toLong() and 0xFF) shl 8) or
            (bytes[at + 3].toLong() and 0xFF)
}
