package com.branchbase.translate.onnx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分词器的合成模型钉子（不需要真实 `.spm`）。
 *
 * 真实模型上的逐条比对在 [OpusMtTokenizerTest]（有模型目录时才跑）。
 */
class SentencePieceModelTest {

    private fun varint(v: Long): ByteArray {
        val out = ArrayList<Byte>()
        var x = v
        while (true) {
            val b = (x and 0x7F).toByte()
            x = x ushr 7
            if (x == 0L) {
                out.add(b); break
            }
            out.add((b.toInt() or 0x80).toByte())
        }
        return out.toByteArray()
    }

    private fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

    private fun piece(text: String, score: Float, type: Int = 1): ByteArray {
        val body = tag(1, 2) + varint(text.toByteArray(Charsets.UTF_8).size.toLong()) + text.toByteArray(Charsets.UTF_8) +
            tag(2, 5) + java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(score).array() +
            tag(3, 0) + varint(type.toLong())
        return tag(1, 2) + varint(body.size.toLong()) + body
    }

    private fun model(vararg pieces: Triple<String, Float, Int>): SentencePieceModel =
        SentencePieceModel.parse(pieces.fold(ByteArray(0)) { acc, p -> acc + piece(p.first, p.second, p.third) })

    private val m = model(
        Triple("<unk>", 0f, 2),
        Triple("<s>", 0f, 3),
        Triple("</s>", 0f, 3),
        Triple("▁a", -1f, 1),
        Triple("b", -2f, 1),
        Triple("ab", -5f, 1),
        Triple("▁", -3f, 1),
        Triple("😀", -4f, 1),
    )

    @Test
    fun viterbi_picks_the_best_total_score_not_the_longest_match() {
        // "▁a"+"b" = -3 好过 "▁"+"ab" = -8
        assertEquals(listOf("▁a", "b"), m.encodeToPieces("ab"))
    }

    @Test
    fun dummy_prefix_and_space_escape() {
        // 模型里没有 "▁b"：空格那一段是独立的 "▁"
        assertEquals(listOf("▁a", "▁", "b"), m.encodeToPieces("a b"))
    }

    @Test
    fun whitespace_is_collapsed_and_all_space_is_empty() {
        assertEquals(listOf("▁a", "▁", "b"), m.encodeToPieces("  a \t\n b  "))
        assertEquals(emptyList<String>(), m.encodeToPieces("   "))
        assertEquals(emptyList<String>(), m.encodeToPieces(""))
        // 全角空格、不换行空格、BOM 也算空白；垂直制表不算（实测口径）
        assertEquals(listOf("▁a"), m.encodeToPieces("\u3000a"))
        assertEquals(listOf("▁a"), m.encodeToPieces("\u00A0a"))
        assertEquals(listOf("▁a"), m.encodeToPieces("\uFEFFa"))
        assertEquals(listOf("▁", "\u000B"), m.encodeToPieces("\u000B"))
    }

    @Test
    fun out_of_vocab_chars_are_unknown_nodes_per_code_point() {
        // "c" 不在词表：未知节点产出**原字符**（id 才是 <unk>）；控制件 <s> 的字面文本不参与匹配
        assertEquals(listOf("▁", "c"), m.encodeToPieces("c"))
        assertEquals(listOf("▁", "<s>"), m.encodeToPieces("<s>"))
        // 连续的未知字符并成一片
        assertEquals(listOf("▁a", "▁", "&&", "▁", "b"), m.encodeToPieces("a && b"))
    }

    @Test
    fun supplementary_plane_chars_match_by_code_point() {
        assertEquals(listOf("▁", "😀"), m.encodeToPieces("😀"))
    }

    @Test
    fun nfkc_folds_fullwidth_punctuation() {
        // 真实模型（nmt_nfkc）的口径：全角括号 / 冒号 / 逗号折成半角
        // 折完是 "a(b):,c"：b 之后到结尾的 "):,c" 全是未知字符，并成一片
        assertEquals(listOf("▁a", "(", "b", "):,c"), m.encodeToPieces("a（b）：，c"))
    }

    @Test
    fun control_pieces_never_match() {
        assertEquals(5, m.size)
        assertTrue(m.pieceAt(0) == "▁a")
    }

    @Test
    fun model_without_matchable_pieces_is_rejected() {
        val bytes = piece("<unk>", 0f, 2)
        val error = runCatching { SentencePieceModel.parse(bytes) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
