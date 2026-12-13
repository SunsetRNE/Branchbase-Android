package com.branchbase.translate.onnx

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 分词 / 解码的钉子。
 *
 * - 合成模型：永远跑（口径：piece → `vocab.json` 查 id，末尾补 `</s>`；解码跳过 `</s>` / `<pad>` / `<unk>`）。
 * - **真实模型比对**（可选）：`-Dbranchbase.onnx.models=/目录`（或环境变量 `BRANCHBASE_ONNX_MODELS`）指向含 `opus-mt-en-zh/` 与 `opus-mt-zh-en/`
 *   的目录时，把 Kotlin 实现与 Python `sentencepiece` 的输出逐条比对（fixture 由 B0 的语料 + 边界串生成，
 *   见 `src/test/resources/onnx-tokenizer-fixture.json`）。模型不进仓库，没有目录时跳过。
 */
class OpusMtTokenizerTest {

    private val spm = SentencePieceModel.parse(
        buildModel(
            Triple("<unk>", 0f, 2),
            Triple("▁a", -1f, 1),
            Triple("b", -2f, 1),
            Triple("▁", -3f, 1),
        ),
    )

    private fun buildModel(vararg pieces: Triple<String, Float, Int>): ByteArray {
        fun varint(v: Long): ByteArray {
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

        fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())
        return pieces.fold(ByteArray(0)) { acc, p ->
            val text = p.first.toByteArray(Charsets.UTF_8)
            val body = tag(1, 2) + varint(text.size.toLong()) + text +
                tag(2, 5) + java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .putFloat(p.second).array() +
                tag(3, 0) + varint(p.third.toLong())
            acc + tag(1, 2) + varint(body.size.toLong()) + body
        }
    }

    private val tokenizer = OpusMtTokenizer(
        spm,
        """{"<unk>":1,"</s>":0,"<pad>":65000,"<s>":65000,"▁a":10,"b":11,"▁":12}""",
    )

    @Test
    fun encode_looks_up_vocab_and_appends_eos() {
        assertEquals(listOf(10L, 11L, 0L), tokenizer.encode("ab").toList())
        // 词表里没有的 piece 走 unk（这里是 <unk> 自己）
        assertEquals(listOf(12L, 1L, 0L), tokenizer.encode("z").toList())
    }

    @Test
    fun decode_skips_special_ids_and_unescapes_space() {
        assertEquals("a b", tokenizer.decode(listOf(10L, 12L, 11L, 0L, 65000L, 1L)))
        assertEquals("", tokenizer.decode(listOf(0L)))
    }

    @Test
    fun missing_special_ids_is_rejected() {
        val error = runCatching { OpusMtTokenizer(spm, """{"▁a":10}""") }.exceptionOrNull()
        assertTrue(error != null)
    }

    @Test
    fun matches_python_sentencepiece_on_real_models() {
        val root = System.getProperty("branchbase.onnx.models") ?: System.getenv("BRANCHBASE_ONNX_MODELS")
        assumeTrue("没有 branchbase.onnx.models，跳过真实模型比对", !root.isNullOrBlank())
        val fixture = JSONObject(
            javaClass.classLoader!!.getResourceAsStream("onnx-tokenizer-fixture.json")!!
                .use { it.readBytes().toString(Charsets.UTF_8) },
        )
        var compared = 0
        for (direction in listOf("en-zh", "zh-en")) {
            val dir = File(File(root!!, "opus-mt-$direction"), "")
            val sp = File(dir, "source.spm")
            val vocab = File(dir, "vocab.json")
            assumeTrue("缺 $direction 的模型文件", sp.isFile && vocab.isFile)
            val tk = OpusMtTokenizer(SentencePieceModel.parse(sp.readBytes()), vocab.readText(Charsets.UTF_8))
            val cases = fixture.getJSONObject(direction).getJSONArray("cases")
            for (i in 0 until cases.length()) {
                val c = cases.getJSONObject(i)
                val text = c.getString("text")
                val expectedPieces = (0 until c.getJSONArray("pieces").length())
                    .map { c.getJSONArray("pieces").getString(it) }
                val expectedIds = (0 until c.getJSONArray("ids").length())
                    .map { c.getJSONArray("ids").getLong(it) }
                assertEquals("[$direction] pieces：${text.take(30)}", expectedPieces, tk.encodeToPieces(text))
                assertEquals("[$direction] ids：${text.take(30)}", expectedIds + tk.eosId, tk.encode(text).toList())
                compared++
            }
        }
        assertTrue("至少要比对过几十条", compared >= 40)
    }
}
