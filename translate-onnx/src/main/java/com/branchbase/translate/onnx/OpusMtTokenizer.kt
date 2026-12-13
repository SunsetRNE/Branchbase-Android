package com.branchbase.translate.onnx

import org.json.JSONObject

/**
 * opus-mt 的分词 / 解码（纯 Kotlin，可 JVM 单测）。
 *
 * ## 口径（B0 实测，踩过两个坑）
 *
 * 1. **编码**：`source.spm` 出 piece（[SentencePieceModel]）→ **`vocab.json` 查 id**，末尾补 `</s>`。
 *    **不能用 `source.spm` 自己的 id**：源 / 目标 SPM 的 id→piece 有 31996 / 32000 条不一致，
 *    用错时所有量化档都输出乱码。
 * 2. **解码**：`vocab.json` 反查 piece，跳过 `</s>` / `<pad>` / `<unk>`，`▁` 换成空格后 trim。
 * 3. `tokenizer.json` **不能用**：它是 Unigram 模型且 `normalizer.precompiled_charsmap = null`，
 *    HF `tokenizers` 加载时直接 panic。
 *
 * `vocab.json` 是「piece → id」的扁平对象（约 65001 条）。
 */
class OpusMtTokenizer(
    private val spm: SentencePieceModel,
    vocabJson: String,
) {

    private val pieceToId: Map<String, Long>
    private val idToPiece: Array<String>

    /** 未知件 id（词表里的 `<unk>`；与 SPM 自己的 unk id 不是一回事）。 */
    val unkId: Long

    /** 结束符 id（`</s>`）。 */
    val eosId: Long

    /** 起始符 id（Marian 的 `decoder_start_token_id` = `<pad>`）。 */
    val startId: Long

    init {
        val obj = JSONObject(vocabJson)
        val map = HashMap<String, Long>(obj.length() * 2)
        var maxId = 0L
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val id = obj.getLong(k)
            map[k] = id
            if (id > maxId) maxId = id
        }
        pieceToId = map
        idToPiece = Array(maxId.toInt() + 1) { "" }
        for ((piece, id) in map) idToPiece[id.toInt()] = piece
        unkId = map[KEY_UNK] ?: error("vocab.json 缺 $KEY_UNK")
        eosId = map[KEY_EOS] ?: error("vocab.json 缺 $KEY_EOS")
        startId = map[KEY_PAD] ?: map[KEY_BOS] ?: error("vocab.json 缺 $KEY_PAD / $KEY_BOS")
    }

    /** 词表大小（给解码器输出做上界检查）。 */
    val vocabSize: Int get() = idToPiece.size

    /** 文本 → 输入 id（末尾补 `</s>`）。 */
    fun encode(text: String): LongArray {
        val pieces = spm.encodeToPieces(text)
        val ids = LongArray(pieces.size + 1)
        for (i in pieces.indices) ids[i] = pieceToId[pieces[i]] ?: unkId
        ids[pieces.size] = eosId
        return ids
    }

    /** 文本 → piece 列表（测试与调试用；与 `sentencepiece` 的 `encode(out_type=str)` 同口径）。 */
    fun encodeToPieces(text: String): List<String> = spm.encodeToPieces(text)

    /** 输出 id → 译文。跳过 `</s>` / `<pad>` / `<unk>`；`▁` 换成空格后 trim。 */
    fun decode(ids: List<Long>): String {
        val sb = StringBuilder()
        for (id in ids) {
            if (id == eosId || id == startId || id == unkId) continue
            val i = id.toInt()
            if (i < 0 || i >= idToPiece.size) continue
            sb.append(idToPiece[i])
        }
        return sb.toString().replace(SentencePieceModel.SPACE_MARK, " ").trim()
    }

    private companion object {
        const val KEY_UNK = "<unk>"
        const val KEY_EOS = "</s>"
        const val KEY_PAD = "<pad>"
        const val KEY_BOS = "<s>"
    }
}
