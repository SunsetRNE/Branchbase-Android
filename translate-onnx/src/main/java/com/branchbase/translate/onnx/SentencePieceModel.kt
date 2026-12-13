package com.branchbase.translate.onnx

/**
 * SentencePiece 模型（`.spm`）的**最小读取器** + unigram Viterbi 分词（纯 Kotlin，可 JVM 单测）。
 *
 * ## 为什么自己实现
 *
 * 工程没有 SentencePiece 的 Android 端依赖（`sentencepiece` 的官方产物是 C++，Android 侧要编 `.so`，
 * 而本机不能编）。B0 的结论是「`source.spm` 出 piece → `vocab.json` 查 id」，所以只需要
 * 「把文本切成 piece」这一件事 —— 一个 protobuf 读取器加一段 Viterbi 就够，不必引入整个库。
 *
 * ## 口径（B0 实测，见 `review/local-mt-spike-2026-12-13.md`）
 *
 * - **预处理**：先 **NFKC**（模型的 `normalizer_spec.name = "nmt_nfkc"`；实测其输出与
 *   `java.text.Normalizer` 的 NFKC 一致：全角括号 / 冒号 / 逗号折成半角），再折叠空白
 *   （首尾去掉、连续空白并成一个空格）、开头补 `▁`、空格换成 `▁`；全空白输入得到空串（`encode` 返回空列表）。
 * - **匹配**按 Unicode 码位（不是字节），所以 emoji 这类增补平面字符是一个 piece。
 * - **未知**：每个位置都放一个「单个码位」的节点，分数 = 最低 piece 分 − 10（SentencePiece 的
 *   `kUnkPenalty`）—— 不是「没有 piece 匹配才放」，否则与官方实现会分叉。未知节点产出的 piece 是
 *   **原字符本身**（`encode(out_type=str)` 的口径；`<unk>` 只是它的 id），所以分词结果里看不到 `<unk>`，
 *   查 `vocab.json` 时再按「查不到 → unk id」兜底（见 [OpusMtTokenizer]）。**连续的未知字符并成一片**
 *   （"a && b" → `▁a` / `▁` / `&&` / `▁b`）。
 * - 控制件（`<s>` / `</s>`）、未用件、字节件不参与匹配；本模型没有字节件（`byte_fallback` 关），
 *   词表外的字符一律 `<unk>`。
 *
 * 钉子：`SentencePieceModelTest`（合成模型）＋ `OpusMtTokenizerTest`（有真实模型目录时与
 * Python `sentencepiece` 的输出逐条比对，见那个测试的说明）。
 */
class SentencePieceModel private constructor(
    private val pieces: Array<String>,
    private val scores: FloatArray,
    private val byPiece: Map<String, Int>,
    private val maxPieceLen: Int,
    private val unkScore: Float,
) {

    /** 可参与匹配的 piece 数（不含控制件）。 */
    val size: Int get() = pieces.size

    /** 第 [index] 个可匹配 piece（调试 / 测试用）。 */
    fun pieceAt(index: Int): String = pieces[index]

    /**
     * 把文本切成 piece 列表（与 `sentencepiece` 的 `encode(text, out_type=str)` 同口径）。
     */
    fun encodeToPieces(text: String): List<String> {
        val prepared = preprocess(text)
        if (prepared.isEmpty()) return emptyList()
        val cps = prepared.codePoints().toArray()
        val n = cps.size
        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val backLen = IntArray(n + 1)
        val backPiece = IntArray(n + 1) { -1 }
        best[0] = 0f
        for (i in 0 until n) {
            val from = best[i]
            if (from == Float.NEGATIVE_INFINITY) continue
            // 未知节点：任何位置都放一个（官方实现的口径）
            val unk = from + unkScore
            if (unk > best[i + 1]) {
                best[i + 1] = unk
                backLen[i + 1] = 1
                backPiece[i + 1] = -1
            }
            val maxLen = minOf(maxPieceLen, n - i)
            for (len in 1..maxLen) {
                val idx = byPiece[substring(cps, i, len)] ?: continue
                val cand = from + scores[idx]
                if (cand > best[i + len]) {
                    best[i + len] = cand
                    backLen[i + len] = len
                    backPiece[i + len] = idx
                }
            }
        }
        // 回溯
        val out = ArrayList<String>()
        var pendingUnknown: StringBuilder? = null
        var pos = n
        while (pos > 0) {
            val len = backLen[pos]
            if (len == 0) return emptyList() // 理论上不会发生（未知节点兜住了每个位置）
            val idx = backPiece[pos]
            if (idx >= 0) {
                // 回溯是倒着走的：先遇到的是靠右的片段，所以未知的合并段要先于它左边的已知件进 `out`
                pendingUnknown?.let { out.add(it.toString()) }
                pendingUnknown = null
                out.add(pieces[idx])
            } else {
                // 未知节点：产出原字符；**连续的未知节点并成一个**（SentencePiece 的 Viterbi 就是这么给的：
                // "a && b" 的分词结果是 … ▁ / && / ▁ …，两个 & 是一片未知）
                val sb = pendingUnknown ?: StringBuilder().also { pendingUnknown = it }
                sb.insert(0, String(Character.toChars(cps[pos - len])))
            }
            pos -= len
        }
        pendingUnknown?.let { out.add(it.toString()) }
        return out.asReversed()
    }

    companion object {

        /** 未知件在 `vocab.json` 里的键名（SentencePiece 的默认 `unk_piece`）。 */
        const val UNK: String = "<unk>"

        /** 未知节点的罚分（SentencePiece 的 `kUnkPenalty`）。 */
        private const val UNK_PENALTY = 10.0f

        private const val SPACE = 0x20

        /**
         * 哪些码位算空白（折叠成 `▁`）。
         *
         * **按真实模型实测**（不是照抄 Unicode `White_Space`）：逐个码位喂 `a<c>b`，
         * SentencePiece 给出 `▁a` / `▁b` 的就是空白。实测结果 = Unicode 空白里**去掉** `U+000B`（垂直制表）
         * 与 `U+0085`（NEL）、**加上** `U+FEFF`（BOM）。NFKC 之后 `U+00A0` / `U+1680` / `U+2000–U+200A` /
         * `U+202F` / `U+205F` / `U+3000` 都已经是普通空格，剩下要单列的只有 `U+2028` / `U+2029` / `U+FEFF`。
         * 钉子：`OpusMtTokenizerTest` 的真实模型比对。
         */
        private fun isSpace(cp: Int): Boolean = when (cp) {
            0x09, 0x0A, 0x0C, 0x0D, SPACE,
            0xA0, 0x1680,
            0x2028, 0x2029, 0x202F, 0x205F, 0x3000, 0xFEFF,
            -> true

            else -> cp in 0x2000..0x200A
        }

        /** 预处理：NFKC → 折叠空白 → 补 `▁` 前缀 → 空格换成 `▁`。 */
        internal fun preprocess(text: String): String {
            val normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
            val sb = StringBuilder(normalized.length + 1)
            var pendingSpace = false
            var started = false
            var i = 0
            while (i < normalized.length) {
                val cp = normalized.codePointAt(i)
                i += Character.charCount(cp)
                if (isSpace(cp)) {
                    if (started) pendingSpace = true
                    continue
                }
                if (pendingSpace) {
                    sb.append(SPACE_MARK)
                    pendingSpace = false
                }
                sb.appendCodePoint(cp)
                started = true
            }
            if (!started) return ""
            return SPACE_MARK + sb.toString()
        }

        /** SentencePiece 的空白转义符 `▁`（U+2581）。 */
        const val SPACE_MARK: String = "▁"

        private fun substring(cps: IntArray, start: Int, len: Int): String {
            val sb = StringBuilder(len)
            for (k in start until start + len) sb.appendCodePoint(cps[k])
            return sb.toString()
        }

        /**
         * 解析 `.spm`（`sentencepiece::ModelProto`）。只读 `pieces`（字段 1），其余字段跳过。
         *
         * @throws IllegalArgumentException 模型里一个可匹配 piece 都没有
         */
        fun parse(bytes: ByteArray): SentencePieceModel {
            val reader = ProtoReader(bytes)
            val pieces = ArrayList<String>()
            val scores = ArrayList<Float>()
            val byPiece = HashMap<String, Int>()
            var minScore = Float.POSITIVE_INFINITY
            var maxLen = 1
            while (reader.hasMore()) {
                val tag = reader.readVarint().toInt()
                val field = tag ushr 3
                val wire = tag and 0x7
                if (field == 1 && wire == 2) {
                    val body = reader.readBytes(reader.readVarint().toInt())
                    val piece = ProtoReader(body)
                    var text: String? = null
                    var score = 0f
                    var type = TYPE_NORMAL
                    while (piece.hasMore()) {
                        val t = piece.readVarint().toInt()
                        when (t ushr 3) {
                            1 -> text = piece.readString(piece.readVarint().toInt())
                            2 -> score = piece.readFixed32()
                            3 -> type = piece.readVarint().toInt()
                            else -> piece.skip(t and 0x7)
                        }
                    }
                    when (type) {
                        TYPE_NORMAL, TYPE_USER_DEFINED -> {
                            val s = text ?: continue
                            if (byPiece.putIfAbsent(s, pieces.size) == null) {
                                pieces.add(s)
                                scores.add(score)
                                if (score < minScore) minScore = score
                                val len = s.codePointCount(0, s.length)
                                if (len > maxLen) maxLen = len
                            }
                        }
                        // 控制件 / 未用件 / 字节件：不参与文本匹配（字节件 = byte_fallback，本模型没有）
                        else -> Unit
                    }
                } else {
                    reader.skip(wire)
                }
            }
            require(pieces.isNotEmpty()) { "SentencePiece 模型里没有可匹配的 piece" }
            return SentencePieceModel(
                pieces = pieces.toTypedArray(),
                scores = scores.toFloatArray(),
                byPiece = byPiece,
                maxPieceLen = maxLen,
                unkScore = minScore - UNK_PENALTY,
            )
        }

        private const val TYPE_NORMAL = 1
        private const val TYPE_UNKNOWN = 2
        private const val TYPE_USER_DEFINED = 4

        /** 够用的 protobuf 读取器（varint / 定长 / 长度前缀 / 跳过）。 */
        private class ProtoReader(private val buf: ByteArray) {
            private var pos = 0

            fun hasMore(): Boolean = pos < buf.size

            fun readVarint(): Long {
                var result = 0L
                var shift = 0
                while (true) {
                    require(pos < buf.size) { "protobuf 越界" }
                    val b = buf[pos++].toLong() and 0xFF
                    result = result or ((b and 0x7F) shl shift)
                    if (b and 0x80 == 0L) return result
                    shift += 7
                    require(shift < 64) { "varint 过长" }
                }
            }

            fun readBytes(len: Int): ByteArray {
                require(len >= 0 && pos + len <= buf.size) { "protobuf 长度越界" }
                return buf.copyOfRange(pos, pos + len).also { pos += len }
            }

            fun readString(len: Int): String = String(readBytes(len), Charsets.UTF_8)

            /** wire type 5：4 个小端字节（**不是** varint）。 */
            fun readFixed32(): Float {
                require(pos + 4 <= buf.size) { "protobuf 定长越界" }
                var bits = 0
                for (i in 0 until 4) bits = bits or ((buf[pos + i].toInt() and 0xFF) shl (8 * i))
                pos += 4
                return Float.fromBits(bits)
            }

            fun skip(wire: Int) {
                when (wire) {
                    0 -> readVarint()
                    1 -> pos += 8
                    2 -> readBytes(readVarint().toInt())
                    5 -> pos += 4
                    else -> throw IllegalArgumentException("不认识的 wire type：$wire")
                }
                require(pos <= buf.size) { "protobuf 跳过越界" }
            }
        }
    }
}
