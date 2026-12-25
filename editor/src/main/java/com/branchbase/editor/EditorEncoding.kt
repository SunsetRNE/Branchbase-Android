package com.branchbase.editor

import java.nio.ByteBuffer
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
