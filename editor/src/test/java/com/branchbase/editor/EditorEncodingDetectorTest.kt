package com.branchbase.editor

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编码探测器的钉子。
 *
 * 探测器认错的后果是整篇乱码，而且编译不报、运行时也不报 —— 只有真机上肉眼能看出来。
 * 所以每种文字各写一段原文（自己写的，不是抄来的），编码后钉住「认得出来、且别的编码不够格」。
 */
class EditorEncodingDetectorTest {

    private val simplified =
        "今天下午我们一起讨论了项目的进展，决定先把编辑器的基础功能做完，再考虑语法高亮的事情。" +
            "大家觉得这个顺序比较合理，于是就按照这个计划继续往下做。"
    private val traditional =
        "今天下午我們一起討論了專案的進度，決定先把編輯器的基礎功能做完，再考慮語法高亮的事情。" +
            "大家覺得這個順序比較合理，於是就按照這個計畫繼續往下做。"
    private val japanese =
        "今日の午後、みんなでプロジェクトの進み具合について話し合い、エディターの基本機能を先に作り上げてから、" +
            "構文の強調表示に取りかかることに決めた。"
    private val korean =
        "오늘 오후에 우리는 프로젝트 진행 상황을 함께 논의했고, 편집기의 기본 기능을 먼저 완성한 다음에 " +
            "구문 강조 표시를 고려하기로 결정했습니다."
    private val french =
        "Après la réunion d'aujourd’hui, nous avons décidé de terminer d'abord les fonctions de base " +
            "de l'éditeur, puis de considérer la coloration syntaxique. L'équipe a trouvé cet ordre raisonnable."
    private val russian =
        "Сегодня после обеда мы обсудили ход работы над проектом и решили сначала доделать основные функции " +
            "редактора, а потом заняться подсветкой синтаксиса. Команда посчитала такой порядок разумным."

    private fun bytes(text: String, name: String): ByteArray = text.toByteArray(Charset.forName(name))

    /** 认得出来：排第一、够格、别的候选分数都更低（GB18030 是 GBK 的超集，两者同分不算）。 */
    private fun assertDetected(text: String, name: String) {
        val data = bytes(text, name)
        val candidates = EditorEncodingDetector.detect(data)
        val best = candidates.firstOrNull()
        assertEquals("$name 应排第一，实际：$candidates", name, best?.name)
        assertTrue("$name 置信度应 ≥ 50，实际：$candidates", (best?.confidence ?: 0) >= EditorEncoding.MIN_CONFIDENCE)
        assertEquals(name, EditorEncoding.guess(data, candidates))
        candidates.drop(1).filter { it.name != "GB18030" }.forEach {
            assertTrue("${it.name} 不该跟 $name 一样像：$candidates", it.confidence < best!!.confidence)
        }
    }

    @Test
    fun `空字节没有候选`() {
        assertEquals(emptyList<EncodingCandidate>(), EditorEncodingDetector.detect(ByteArray(0)))
    }

    @Test
    fun `简体中文认成 GBK`() {
        assertDetected(simplified, "GBK")
    }

    @Test
    fun `繁体中文认成 Big5`() {
        assertDetected(traditional, "Big5")
    }

    @Test
    fun `日文认成 Shift_JIS 与 EUC-JP`() {
        assertDetected(japanese, "Shift_JIS")
        assertDetected(japanese, "EUC-JP")
    }

    @Test
    fun `韩文认成 EUC-KR`() {
        assertDetected(korean, "EUC-KR")
    }

    @Test
    fun `法文认成 Windows-1252`() {
        assertDetected(french, "Windows-1252")
        // 带弯引号（0x92）的那段：ISO-8859-1 会把它解成控制字符，分数更低
        assertDetected("L’équipe a trouvé cet ordre raisonnable.", "Windows-1252")
    }

    @Test
    fun `俄文四种西里尔编码各认各的`() {
        listOf("Windows-1251", "KOI8-R", "IBM866", "ISO-8859-5").forEach { assertDetected(russian, it) }
    }

    @Test
    fun `没带 BOM 的 UTF-16 也认得出来`() {
        val text = "hello world\nval a = 1\n"
        assertDetected(text, "UTF-16LE")
        assertDetected(text, "UTF-16BE")
        // 同样的字节在 UTF-8 下也「合法」（NUL 也是合法 UTF-8），但不该被当成 UTF-8
        assertTrue(EditorEncoding.isUtf8(bytes(text, "UTF-16LE")))
        assertTrue(EditorEncoding.hasManyNulBytes(bytes(text, "UTF-16LE")))
    }

    @Test
    fun `两个汉字的 GBK 不会当成 UTF-16`() {
        val data = bytes("中文", "GBK")
        assertEquals("GBK", EditorEncoding.guess(data, EditorEncodingDetector.detect(data)))
    }

    @Test
    fun `候选按置信度从高到低`() {
        val candidates = EditorEncodingDetector.detect(bytes(simplified, "GBK"))
        assertTrue("应有候选", candidates.size > 1)
        candidates.zipWithNext().forEach { (a, b) ->
            assertTrue("${a.name}(${a.confidence}) 应不低于 ${b.name}(${b.confidence})", a.confidence >= b.confidence)
        }
        assertTrue("置信度都该在 0–100", candidates.all { it.confidence in 1..100 })
    }

    @Test
    fun `认不准的字节退回 UTF-8`() {
        // 0xA1–0xFE 循环：GBK / Big5 / EUC-KR / EUC-JP 都「解得出来」，但解出来的是一串不相干的字
        val data = ByteArray(400) { (0xA1 + it % 94).toByte() }
        val candidates = EditorEncodingDetector.detect(data)
        assertTrue("不该有够格的候选：$candidates", candidates.all { it.confidence < EditorEncoding.MIN_CONFIDENCE })
        assertEquals("UTF-8", EditorEncoding.guess(data, candidates))
    }

    @Test
    fun `纯 ASCII 没有够格的候选`() {
        val candidates = EditorEncodingDetector.detect("plain ascii\n".toByteArray(Charsets.UTF_8))
        assertTrue("不该有够格的候选：$candidates", candidates.all { it.confidence < EditorEncoding.MIN_CONFIDENCE })
    }
}
