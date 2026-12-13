package com.branchbase.translate.onnx

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * opus-mt int8 ONNX 模型（encoder + merged decoder，KV cache，贪心解码）。
 *
 * 口径逐字取自 B0 的真机探针（`/root/b0-scratch/mt-probe`，输出与 Python `onnxruntime` 逐 token 一致）：
 *
 * 1. encoder：`input_ids` + `attention_mask` → `last_hidden_state`；
 * 2. decoder 第一步：`use_cache_branch = false`、四个 past 全空（形状 `[1, heads, 0, dim]`）——
 *    模型自己算 encoder 的 K/V 并吐出来（`present.*.encoder.*`）；
 * 3. 之后每步 `use_cache_branch = true`：decoder 的 past 用上一步的 `present`，encoder 的 past
 *    用第一步的 `present`（**不变**）；贪心取 argmax 并屏蔽 `pad`；
 * 4. 遇到 `</s>` 或到 [MAX_NEW_TOKENS] 停。
 *
 * 全局串行闸门在 `:translate` 的调度器里，所以这里不做并发保护（一次只有一段在推理）。
 * 推理是 CPU 密集型，调用方应在 `Dispatchers.Default` 上调。
 */
class OpusMtModel private constructor(
    private val env: OrtEnvironment,
    private val encoder: OrtSession,
    private val decoder: OrtSession,
    private val layers: Int,
    private val heads: Long,
    private val dim: Long,
    private val hidden: Long,
    private val padId: Long,
) : AutoCloseable {

    /** 翻一段（调用方保证已分好片）。异常原样抛出，由 [OnnxTranslateEngine] 归类。 */
    fun translate(tokenizer: OpusMtTokenizer, text: String, maxNewTokens: Int = MAX_NEW_TOKENS): String {
        val ids = tokenizer.encode(text)
        val seq = ids.size.toLong()
        val encOut = encoder.run(
            mapOf(
                "input_ids" to longTensor(ids, longArrayOf(1, seq)),
                "attention_mask" to longTensor(LongArray(ids.size) { 1L }, longArrayOf(1, seq)),
            ),
        )
        val encHidden = take(encOut, ENC_OUTPUT, (seq * hidden).toInt())
        encOut.close()

        val maskTensor = longTensor(LongArray(ids.size) { 1L }, longArrayOf(1, seq))
        val hiddenTensor = floatTensor(encHidden, longArrayOf(1, seq, hidden))
        val produced = ArrayList<Long>()
        val encKv = HashMap<String, FloatArray>()
        val decKv = HashMap<String, FloatArray>()
        try {
            // 第一步：past 全空，模型自己算 encoder 的 K/V
            val first = HashMap<String, OnnxTensor>()
            first["encoder_attention_mask"] = maskTensor
            first["encoder_hidden_states"] = hiddenTensor
            first["input_ids"] = longTensor(longArrayOf(tokenizer.startId), longArrayOf(1, 1))
            first["use_cache_branch"] = boolTensor(false)
            val empties = ArrayList<OnnxTensor>()
            val empty = FloatArray(0)
            for (i in 0 until layers) {
                for (k in KV_KINDS) {
                    val t = floatTensor(empty, longArrayOf(1, heads, 0, dim))
                    empties.add(t)
                    first["past_key_values.$i.$k"] = t
                }
            }
            var res = decoder.run(first)
            var next = argmax(tensor(res, "logits"))
            for (i in 0 until layers) {
                encKv["$i.encoder.key"] = take(res, "present.$i.encoder.key", (heads * seq * dim).toInt())
                encKv["$i.encoder.value"] = take(res, "present.$i.encoder.value", (heads * seq * dim).toInt())
                decKv["$i.decoder.key"] = take(res, "present.$i.decoder.key", (heads * dim).toInt())
                decKv["$i.decoder.value"] = take(res, "present.$i.decoder.value", (heads * dim).toInt())
            }
            res.close()
            first["input_ids"]!!.close()
            first["use_cache_branch"]!!.close()
            empties.forEach { it.close() }

            var steps = 1
            while (next != tokenizer.eosId && produced.size < maxNewTokens) {
                produced.add(next)
                val feed = HashMap<String, OnnxTensor>()
                feed["encoder_attention_mask"] = maskTensor
                feed["encoder_hidden_states"] = hiddenTensor
                feed["input_ids"] = longTensor(longArrayOf(next), longArrayOf(1, 1))
                feed["use_cache_branch"] = boolTensor(true)
                val perStep = ArrayList<OnnxTensor>()
                for (i in 0 until layers) {
                    val dk = floatTensor(decKv["$i.decoder.key"]!!, longArrayOf(1, heads, steps.toLong(), dim))
                    val dv = floatTensor(decKv["$i.decoder.value"]!!, longArrayOf(1, heads, steps.toLong(), dim))
                    val ek = floatTensor(encKv["$i.encoder.key"]!!, longArrayOf(1, heads, seq, dim))
                    val ev = floatTensor(encKv["$i.encoder.value"]!!, longArrayOf(1, heads, seq, dim))
                    perStep.add(dk); perStep.add(dv); perStep.add(ek); perStep.add(ev)
                    feed["past_key_values.$i.decoder.key"] = dk
                    feed["past_key_values.$i.decoder.value"] = dv
                    feed["past_key_values.$i.encoder.key"] = ek
                    feed["past_key_values.$i.encoder.value"] = ev
                }
                res = decoder.run(feed)
                next = argmax(tensor(res, "logits"))
                for (i in 0 until layers) {
                    decKv["$i.decoder.key"] = take(res, "present.$i.decoder.key", (heads * (steps + 1) * dim).toInt())
                    decKv["$i.decoder.value"] =
                        take(res, "present.$i.decoder.value", (heads * (steps + 1) * dim).toInt())
                }
                res.close()
                feed["input_ids"]!!.close()
                feed["use_cache_branch"]!!.close()
                perStep.forEach { it.close() }
                steps++
            }
        } finally {
            maskTensor.close()
            hiddenTensor.close()
        }
        return tokenizer.decode(produced)
    }

    override fun close() {
        runCatching { encoder.close() }
        runCatching { decoder.close() }
    }

    private fun longTensor(values: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape)

    private fun floatTensor(values: FloatArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(values), shape)

    private fun boolTensor(v: Boolean): OnnxTensor {
        val b = ByteBuffer.allocateDirect(1)
        b.put(0, if (v) 1.toByte() else 0.toByte())
        return OnnxTensor.createTensor(env, b, longArrayOf(1), OnnxJavaType.BOOL)
    }

    private fun tensor(res: OrtSession.Result, name: String): OnnxTensor = res.get(name).get() as OnnxTensor

    private fun take(res: OrtSession.Result, name: String, size: Int): FloatArray {
        val a = FloatArray(size)
        val b = tensor(res, name).getFloatBuffer()
        b.rewind()
        b.get(a)
        return a
    }

    /** 贪心取最后一个位置的 argmax（屏蔽 `pad`）。每步 `input_ids` 长度为 1。 */
    private fun argmax(logits: OnnxTensor): Long {
        val vocab = logits.info.shape[2].toInt()
        val fb: FloatBuffer = logits.getFloatBuffer()
        fb.rewind()
        var best = 0
        var bestV = Float.NEGATIVE_INFINITY
        for (i in 0 until vocab) {
            if (i.toLong() == padId) continue
            val v = fb.get(i)
            if (v > bestV) {
                bestV = v
                best = i
            }
        }
        return best.toLong()
    }

    companion object {

        const val ENCODER_FILE = "encoder_model_int8.onnx"
        const val DECODER_FILE = "decoder_model_merged_int8.onnx"
        const val SPM_FILE = "source.spm"
        const val VOCAB_FILE = "vocab.json"

        /** 单段最多生成多少 token（B0 探针用 120；opus-mt 上下文 512，分片上限 450 字符，留到 200）。 */
        const val MAX_NEW_TOKENS = 200

        private const val ENC_OUTPUT = "last_hidden_state"
        private val KV_KINDS = listOf("decoder.key", "decoder.value", "encoder.key", "encoder.value")

        /** 目录里四个文件齐不齐（大小不管，交给 [ModelStore] 校验）。 */
        fun filesPresent(dir: File): Boolean =
            File(dir, ENCODER_FILE).isFile && File(dir, DECODER_FILE).isFile &&
                File(dir, SPM_FILE).isFile && File(dir, VOCAB_FILE).isFile

        /** 读分词器（`source.spm` + `vocab.json`）。 */
        fun loadTokenizer(dir: File): OpusMtTokenizer = OpusMtTokenizer(
            spm = SentencePieceModel.parse(File(dir, SPM_FILE).readBytes()),
            vocabJson = File(dir, VOCAB_FILE).readText(Charsets.UTF_8),
        )

        /**
         * 载入两个 session。形状（层数 / 头数 / 头维 / 隐藏维）从模型自己的输入输出节点读，
         * 不写死 —— 换量化档或换基座时不用改代码。
         *
         * @param padId 解码时屏蔽的 pad id（取分词器的起始符，Marian 里两者同 id）
         */
        fun load(dir: File, padId: Long): OpusMtModel {
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(THREADS) }
            val encoder = env.createSession(File(dir, ENCODER_FILE).absolutePath, options)
            val decoder = env.createSession(File(dir, DECODER_FILE).absolutePath, options)
            val inputs = decoder.inputInfo
            val firstKey = inputs["past_key_values.0.decoder.key"]?.info as? TensorInfo
                ?: error("decoder 没有 past_key_values.0.decoder.key 输入")
            val shape = firstKey.shape
            require(shape.size == 4) { "past 的形状不是 [1, heads, seq, dim]：${shape.toList()}" }
            val encOut = encoder.outputInfo[ENC_OUTPUT]?.info as? TensorInfo
                ?: error("encoder 没有 $ENC_OUTPUT 输出")
            return OpusMtModel(
                env = env,
                encoder = encoder,
                decoder = decoder,
                layers = inputs.keys.count { it.endsWith(".decoder.key") },
                heads = shape[1],
                dim = shape[3],
                hidden = encOut.shape[2],
                padId = padId,
            )
        }

        /** 推理线程数（B0 真机实测 25.9 ms/token 用的是 4）。 */
        const val THREADS = 4
    }
}
