package com.branchbase.editor

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 编码探测器给出的一种可能：编码名与置信度（0–100）。 */
data class EncodingCandidate(val name: String, val confidence: Int)

/**
 * 读入时的编码（清单 §3.1 #4）—— **纯函数**，不碰 Android 运行时。
 *
 * 正文从来源来时是**字节**（接口给的是 base64，工作树里是文件）：先按 [guess] 挑一种编码，
 * 再按它 [decode]。挑错的后果是整篇乱码，所以宁可保守 —— 拿不准就 UTF-8。
 *
 * 探测器本身（ICU）只在 Android 运行时上有，单独放在 [EditorEncodingDetector]。
 */
object EditorEncoding {

    /**
     * 手动选编码时给的常用列表（顺序即列表顺序）。
     *
     * 后半段是探测器认不出来的单字节编码（希腊文、西里尔、阿拉伯文…那几种没法只靠结构区分），
     * 留着手动选。
     */
    val COMMON: List<String> = listOf(
        "UTF-8", "UTF-16LE", "UTF-16BE", "GBK", "GB18030", "Big5",
        "Shift_JIS", "EUC-JP", "EUC-KR",
        "Windows-1252", "ISO-8859-1", "ISO-8859-15",
        "Windows-1251", "KOI8-R", "IBM866", "ISO-8859-5",
        "Windows-1253", "ISO-8859-7", "Windows-1254", "ISO-8859-9",
        "Windows-1255", "ISO-8859-8", "Windows-1256", "ISO-8859-6",
        "Windows-1258",
    )

    /** 低于这个置信度的探测结果不采信（单字节编码对任何字节都能「匹配上」，置信度普遍很低）。 */
    const val MIN_CONFIDENCE: Int = 50

    /** 这个名字的编码本机认不认。 */
    fun isSupported(name: String): Boolean = runCatching { Charset.isSupported(name) }.getOrDefault(false)

    /** 名字 → 编码；认不出来返回 null。 */
    fun charsetOrNull(name: String?): Charset? =
        name?.takeIf { it.isNotBlank() }?.let { runCatching { Charset.forName(it) }.getOrNull() }

    /**
     * 按 [charset] 解码：解不出来的字节换成 U+FFFD（不抛异常 —— 猜错编码时正文照样要能看），
     * 开头的 BOM 去掉。
     */
    fun decode(bytes: ByteArray, charset: Charset): String = stripBom(String(bytes, charset))

    /** 编码后的字节（[encode] 的结果）。 */
    class Encoded(
        val bytes: ByteArray,
        /** 存不下、被换成了替换字节（多数编码是 `?`）的字符数。 */
        val unmappable: Int,
        /** 字节就是纯 UTF-8（不带 BOM）—— 这种正文可以当字符串走老路。 */
        val plainUtf8: Boolean,
    )

    /** 这种编码的 BOM 字节；没有 BOM 的编码返回 null。 */
    fun bomBytes(charset: Charset): ByteArray? = when (charset) {
        Charsets.UTF_8 -> byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        Charsets.UTF_16LE -> byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        Charsets.UTF_16BE -> byteArrayOf(0xFE.toByte(), 0xFF.toByte())
        else -> null
    }

    /**
     * 按 [charset] 把 [text] 编成字节（保存时用）。
     *
     * - 存不下的字符（emoji 存进 GBK 之类）不抛异常：换成该编码自己的替换字节，并数进 [Encoded.unmappable] ——
     *   调用方据此先问用户一句，别悄悄把字改掉。
     * - [bom] 为真且编码是 UTF-8 / UTF-16LE / UTF-16BE 时，开头补上对应的 BOM（源文件带，存回去还带）。
     */
    fun encode(text: String, charset: Charset, bom: Boolean = false): Encoded {
        // 数「存不下的字符」必须用「报错」的编码器：设成「替换」的话 canEncode 永远返回 true
        val probe = charset.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        var unmappable = 0
        var i = 0
        while (i < text.length) {
            val size = Character.charCount(text.codePointAt(i))
            if (!probe.canEncode(text.subSequence(i, i + size))) unmappable++
            i += size
        }
        val encoder = charset.newEncoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val out = ByteBuffer.allocate((text.length * encoder.maxBytesPerChar()).toInt() + 8)
        val result = encoder.encode(CharBuffer.wrap(text), out, true)
        check(!result.isOverflow) { "编码缓冲区不够" }
        encoder.flush(out)
        out.flip()
        val body = ByteArray(out.remaining())
        out.get(body)
        val prefix = if (bom) bomBytes(charset) else null
        return Encoded(
            bytes = if (prefix == null) body else prefix + body,
            unmappable = unmappable,
            plainUtf8 = charset == Charsets.UTF_8 && prefix == null,
        )
    }

    /** 去掉开头的 BOM（U+FEFF）。 */
    fun stripBom(text: String): String = if (text.startsWith("\uFEFF")) text.substring(1) else text

    /** 字节开头的 BOM 指向哪种编码；没有 BOM 返回 null。 */
    fun bomCharset(bytes: ByteArray): String? = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> "UTF-8"
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> "UTF-16LE"
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> "UTF-16BE"
        else -> null
    }

    /** 整篇是不是合法的 UTF-8（纯 ASCII 也算）。 */
    fun isUtf8(bytes: ByteArray): Boolean = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
        true
    } catch (e: CharacterCodingException) {
        false
    }

    /**
     * NUL 字节占了五分之一以上：多半是没带 BOM 的 UTF-16（ASCII 部分一个字符配一个 0），
     * 这种字节串恰好也是「合法 UTF-8」，所以要单独拦一下。
     */
    fun hasManyNulBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var nul = 0
        for (b in bytes) if (b == 0.toByte()) nul++
        return nul * 5 >= bytes.size
    }

    /**
     * 猜一种编码，按可靠的顺序：
     *
     * 1. 开头的 BOM（UTF-8 / UTF-16LE / UTF-16BE）；
     * 2. 合法 UTF-8 —— ASCII 是它的子集，合法 UTF-8 也很少是别的编码碰巧撞上的；
     * 3. 探测器里置信度最高、且不低于 [MIN_CONFIDENCE] 的那种；
     * 4. 都拿不准：UTF-8。
     *
     * [candidates] 是探测器给的候选（置信度从高到低）；本机不认的名字跳过。
     */
    fun guess(bytes: ByteArray, candidates: List<EncodingCandidate>): String {
        bomCharset(bytes)?.let { return it }
        if (!hasManyNulBytes(bytes) && isUtf8(bytes)) return "UTF-8"
        val best = candidates.filter { isSupported(it.name) }.maxByOrNull { it.confidence }
        return if (best != null && best.confidence >= MIN_CONFIDENCE) best.name else "UTF-8"
    }
}
