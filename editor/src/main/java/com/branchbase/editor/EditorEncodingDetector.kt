package com.branchbase.editor

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.roundToInt

/**
 * 编码探测器 —— 纯 JVM 代码，不碰 Android 运行时，单测能直接钉。
 *
 * 为什么不用 ICU：安卓框架里的 `android.icu.text.CharsetDetector` 不是公开 API —— SDK 的 android.jar 里
 * 没有这个类；真机上它的方法标着 greylist-max-o、字段标着 blacklist，反射也调不到
 * （2026-12-25 在一加 12 / Android 16 上核过 `/apex/com.android.i18n/javalib/core-icu4j.jar`）。
 *
 * 办法是「先严格解码，再看像不像」：
 *
 * 1. 只看开头 [PREFIX_BYTES] 个字节，每种编码先严格解码 —— 解不出来的直接出局；
 * 2. 解得出来的，抽最多 [SAMPLE_LIMIT] 个非 ASCII 字符，按各自文字的「常用字」占比打分；
 * 3. 置信度从高到低返回，同分按 [DETECTABLE] 的顺序（GBK 排在 GB18030 前面：两者解出来一样时取窄的那个）。
 *
 * 常用字表 = 通用高频字 + 本仓 `app/src/main/res/values-<语言>/strings.xml` 语料里出现最多的 300 个字
 * （2026-12-25 生成；在本仓语料上覆盖率 88%–98%）。它只用来区分「像不像中文 / 日文 / 韩文」，
 * 认错了不致命：[EditorEncoding.guess] 拿不准会退回 UTF-8，文件页也能手动指定编码重读。
 */
object EditorEncodingDetector {

    /** 探测只看开头这么多字节：够统计，又不必为每种编码解整篇。 */
    private const val PREFIX_BYTES = 1 shl 15

    /** 每种编码最多抽这么多非 ASCII 字符打分。 */
    private const val SAMPLE_LIMIT = 4096

    /** 前缀末尾最多去掉这么多字节重试（UTF-8 / GB18030 最长 4 字节，UTF-16 一个单元 2 字节）。 */
    private const val MAX_TAIL_CUT = 3

    /** 「是这种文字、但不是常用字」的权重：别的编码碰巧解出来的汉字、假名都落在这里。 */
    private const val OTHER_SCRIPT_WEIGHT = 0.3

    /** 拿不准时给的上限：低于 [EditorEncoding.MIN_CONFIDENCE]，调用方不会采信。 */
    private const val NOT_SURE_CONFIDENCE = 20

    /** 参与自动识别的编码（顺序 = 同分时的取舍顺序）。 */
    private val DETECTABLE = listOf(
        "GBK", "Big5", "Shift_JIS", "EUC-JP", "EUC-KR", "GB18030",
        "UTF-16LE", "UTF-16BE",
        "Windows-1252", "ISO-8859-1",
        "Windows-1251", "KOI8-R", "IBM866", "ISO-8859-5",
    )


    /** 简体中文常用字（GBK / GB18030 用）。 */
    private val COMMON_ZH: Set<Char> = (
        "一三上下不与业丢两个中为主么之也了事二于些交人什仅仍从仓他代令以们件任份会传但位住体作你便保信修做停儿先入全公关" +
        "其内再写冲决几出分切列创删到制刻前力加务动勾包区十协即历原去又发取受变口只可史号合同名后向含启员和品响器回因国图" +
        "在地址型填声处备复外多大天失头女好如子字存学它安完官定实家容密对导将小就工己已布常年并库应度建开弃式引当录待很得" +
        "心志态性恢息情想意成我或所手才打找把拉拒择指按换据授接推提撤操支收改放效数整文新方无日时明是显暂更最月有服未本机" +
        "权条来果查标校样检模次正此步段民求没法流消深清游源点然照版牌状现理生用留登的目直相看着知码确示种稍稿空突立端第等" +
        "答管系索经结给络统续编网置美翻老者而能自草落行表被装要见览解认议记论设证评译试话该语说请读败账走起身载辑输过运返" +
        "还这进远退送选通道那部都配里重钥销长闭问间限除随需面页预题验高默"
    ).toSet()

    /** 繁体中文常用字（Big5 用）。 */
    private val COMMON_ZHT: Set<Char> = (
        "一三上下不並中主之也了事二些交人什介仍他令以件任但位住作你併使來便保修個們做停傳僅儲先兒入內全兩公其再出分切列刪" +
        "到則前力加動務勾匯區十協即原去參又取受只可史合同名向含命和品員問啟單器回因國圖在地址型執填增外多大天失套女好如子" +
        "字存學它安完官定家容實寫將尋對小就工己已布帳常年幾度庫建式引待很後得從復心快性息情想意態憑應成我或所手才打找把拉" +
        "拒指授接推提換撤擇操支收改放效敗整數文料新方於日明是時暫更最會月有服未本果查校案條棄業標模樣機檔檢權次正此步歷段" +
        "民求決沒法流深清游源為無然照版牌狀現理生產用留當登發的目直相看知確碼示程稍種稱稿空突立端第等答管系組結給統經網編" +
        "繼續置美翻老者而聲能自與草落著處號行衝被裝裡製複要見視覽解言訊記設試話該認語說請證譯讀變資走起路身載輯輸退送這通" +
        "連進過道遠選還那部都重金銷錄鑰長閉開間關限除隨需面頁預頭題顯驗高麼點"
    ).toSet()

    /** 日文常用字：全部假名 + 常用汉字（Shift_JIS / EUC-JP 用）。 */
    private val COMMON_JA: Set<Char> = (
        "ぁあぃいぅうぇえぉおかがきぎくぐけげこごさざしじすずせぜそぞただちぢっつづてでとどなにぬねのはばぱひびぴふぶぷへ" +
        "べぺほぼぽまみむめもゃやゅゆょよらりるれろゎわゐゑをんゔゕゖ゙゚゛゜ゝゞァアィイゥウェエォオカガキギクグケゲコゴ" +
        "サザシジスズセゼソゾタダチヂッツヅテデトドナニヌネノハバパヒビピフブプヘベペホボポマミムメモャヤュユョヨラリルレ" +
        "ロヮワヰヱヲンヴヵヶヷヸヹヺー一七万三上下不与両中丸久九乳了二五人今他付以件会位低住体作使供便保信個値停側傘備像" +
        "優元先入全八公六共内再冬冷処出分切初判別利制削前力功加効動化北区十千午南単卵原去参取受口古可右号合同名否含告味品" +
        "問噌四回囲固国在地型基報場塩士変夏外多大失奨始子字存学完定実家容密寒対封小少局届屋展履山岐川左差巴市常帽年広店府" +
        "度建弁式引弱強当形影待後得復必応思性情意態成戻所手扱折択押拒持指捗接推提換操敗数整文断新方既日早明春昨昼時晩晴暑" +
        "更書替最月有服朝期未末本村条来杯東林果枠校根桁棄森検概権橋機欄次止正歴残段毎比氏水永汁決没油法流浅海消深混添済温" +
        "港準点無照熱版牛物状狭現理生用由町画番異病百的皿目直県眼知短砂破確示社秋秒移種空端競符筒答箇管箸節範糖約紙素索細" +
        "終組経結絞統続線編置署翻考者聞肉能自致色花英茶草菜落葉行表複西要見規覧角解言計記設許訳証試話詳誌認語説読護象貼質" +
        "起超足路身車転軽較辞込近返追送途通速連週進遅過道達遠適選部郵都酒醤重野量鉄銀録鏡長閉開間関限院除際集雑雨雪雲電非" +
        "面靴響項順須類風食飯飲駅高魚麺"
    ).toSet()

    /** 韩文常用音节（EUC-KR 用）。 */
    private val COMMON_KO: Set<Char> = (
        "가각간갈감갑값강같개거건걷검것게겨격결경계고곱공과관교구국권그근글금기김까꺼꼴꽃꾸끄끔나난날남내너널네넷녁년놀누" +
        "눈눌는늘능니님다단닫달답당대댓더덟덮데델도돌동되된됨됩두둘뒤드든듣들등디따때떤떻또뛰라람랑래랜량러런레렉려력렸로" +
        "록론료루류르른를름리린릴림립마막만많말매머먹먼메며면명모목못무문물므미밋및바밖반받발밤밥방배백버번벌범벤벽변별병" +
        "보복본볼봄부분불뷰브비빠빵사삭산상새색생서선설섯성세셋션소속수술숫슈스습시식신실싫심써쓰씨아안앉않알았앞앱야약양" +
        "얕어언얼업없엇었에엔여역연열영옆예오올옵와완왜외요용우운울워원월웹위유으은을음응의이인일읽임입있자작장재저적전절" +
        "점접정제져조족존좋주준줄중즉증지직진질짐집쪽차착참찾채처철첫청체초최추출충취치친침커컬켜코콜크큰클키타태택터테템" +
        "토통트틀파팔패페편평포표푸풀프플피필하학한할함합항해했행향현형호홉화확환활회효후흘희히"
    ).toSet()


    /** 西文里常见的非 ASCII 标点（Windows-1252 的 0x80–0x9F 那一段大多在这儿）。 */
    private val LATIN_PUNCTUATION = (
        "\u00A0\u00A1\u00AB\u00B7\u00BB\u00BF\u2013\u2014\u2018\u2019\u201A\u201C\u201D\u201E" +
        "\u2020\u2021\u2022\u2026\u2030\u2039\u203A\u2032\u2033\u02C6\u02DC\u20AC\u2122"
    ).toSet()

    /** 汉字、日文里夹着的常见符号（间隔号、破折号、引号、省略号、乘除号…）。 */
    private val EXTRA_SYMBOLS = (
        "\u00A0\u00B7\u00D7\u00F7\u2013\u2014\u2018\u2019\u201C\u201D\u2026\u2022\u20AC\u2122\u00B0\u00B1"
    ).toSet()

    /** 俄语里最常见的 12 个字母（按本仓俄语语料的字母频率排序）。 */
    private const val RUSSIAN_FREQUENT = "оеитанрсвлкп"

    /** 单字节的西里尔编码：靠上面这串字母的顺序区分（解错的话常见字母的位置就乱了）。 */
    private val CYRILLIC = setOf("Windows-1251", "KOI8-R", "IBM866", "ISO-8859-5")

    /** 一次严格解码的结果：正文、非 ASCII 抽样、ASCII 字母数、全部字母数。 */
    private class Reading(
        val text: String,
        val nonAscii: CharArray,
        val size: Int,
        val asciiLetters: Int,
        val letters: Int,
    )

    /** 候选按置信度从高到低；同分按 [DETECTABLE] 的顺序。置信度 0 的不返回。 */
    fun detect(bytes: ByteArray): List<EncodingCandidate> {
        if (bytes.isEmpty()) return emptyList()
        val found = ArrayList<EncodingCandidate>()
        for (name in DETECTABLE) {
            val charset = EditorEncoding.charsetOrNull(name) ?: continue
            val reading = read(bytes, charset) ?: continue
            val confidence = confidence(reading, name)
            if (confidence > 0) found += EncodingCandidate(name, confidence)
        }
        return found.sortedByDescending { it.confidence }
    }

    private fun read(bytes: ByteArray, charset: Charset): Reading? {
        val text = decodePrefix(bytes, charset) ?: return null
        val nonAscii = CharArray(minOf(text.length, SAMPLE_LIMIT))
        var size = 0
        var asciiLetters = 0
        var letters = 0
        for (c in text) {
            if (c.code < 0x80) {
                if (c in 'a'..'z' || c in 'A'..'Z') asciiLetters++
            } else if (size < nonAscii.size) {
                nonAscii[size++] = c
            }
            if (Character.isLetter(c)) letters++
        }
        return Reading(text, nonAscii, size, asciiLetters, letters)
    }

    /**
     * 严格解码开头一段；解不出来返回 null。
     *
     * 两个坑都是实测踩到的（2026-12-25，JDK 21）：
     *
     * - 三参数的 `decode(in, out, endOfInput)` 碰到解不动的字节**不抛异常**，只是返回一个错误码 ——
     *   不看结果的话，繁体 Big5 样本按 EUC-JP 解出来只有「さぱ」两个字，却 100% 命中日文常用字；
     * - `endOfInput = false` 时解码器可以在句子中间「还要更多输入」而停下，同样不报错。
     *
     * 所以这里用 `endOfInput = true`、并且自己看返回码和输入有没有剩。代价是前缀末尾被截断的
     * 半个多字节字符会算错，所以末尾最多 [MAX_TAIL_CUT] 个字节逐个去掉再试。
     */
    private fun decodePrefix(bytes: ByteArray, charset: Charset): String? {
        val end = minOf(bytes.size, PREFIX_BYTES)
        for (cut in 0..MAX_TAIL_CUT) {
            val length = end - cut
            if (length <= 0) return null
            val text = strictDecode(bytes, length, charset)
            if (text != null) return text
        }
        return null
    }

    private fun strictDecode(bytes: ByteArray, length: Int, charset: Charset): String? = try {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val input = ByteBuffer.wrap(bytes, 0, length)
        val out = CharBuffer.allocate(length + 1)
        val result = decoder.decode(input, out, true)
        if (result.isError || input.hasRemaining()) {
            null
        } else {
            out.flip()
            out.toString()
        }
    } catch (e: CharacterCodingException) {
        null
    }

    private fun confidence(reading: Reading, name: String): Int = when (name) {
        "GBK", "GB18030" -> cjkConfidence(reading, COMMON_ZH)
        "Big5" -> cjkConfidence(reading, COMMON_ZHT)
        "Shift_JIS", "EUC-JP" -> cjkConfidence(reading, COMMON_JA)
        "EUC-KR" -> cjkConfidence(reading, COMMON_KO)
        "UTF-16LE", "UTF-16BE" -> utf16Confidence(reading)
        "Windows-1252", "ISO-8859-1" -> latinConfidence(reading)
        in CYRILLIC -> cyrillicConfidence(reading)
        else -> 0
    }

    /**
     * 中日韩的多字节编码：常用字占 1 分，「是字但不是常用字」占 [OTHER_SCRIPT_WEIGHT]，
     * 符号、控制字符、未分配码位、私用区 0 分。
     *
     * 别的编码碰巧解得出来时，得到的都是一串不相干的字 —— 常用字几乎碰不上，分数压在门槛下面。
     */
    private fun cjkConfidence(reading: Reading, common: Set<Char>): Int {
        if (reading.size == 0) return 0
        var score = 0.0
        for (i in 0 until reading.size) {
            val c = reading.nonAscii[i]
            score += when {
                c in common -> 1.0
                isPlausible(c) -> OTHER_SCRIPT_WEIGHT
                else -> 0.0
            }
        }
        return (100 * score / reading.size).roundToInt()
    }

    /** 没带 BOM 的 UTF-16：正文大半是 ASCII 才敢认（两个汉字的 GBK 也能「合法」解成 UTF-16）。 */
    private fun utf16Confidence(reading: Reading): Int {
        val total = reading.text.length
        if (total == 0) return 0
        var typical = 0
        var ascii = 0
        for (c in reading.text) {
            if (c.code in 0x20..0x7E || c == '\n' || c == '\r' || c == '\t') {
                typical++
                ascii++
            } else if (isPlausible(c)) {
                typical++
            }
        }
        val confidence = (100.0 * typical / total).roundToInt()
        return if (ascii * 2 < total) minOf(confidence, NOT_SURE_CONFIDENCE) else confidence
    }

    /**
     * 西欧的单字节编码：非 ASCII 字符是拉丁字母或常见标点才算像。
     *
     * 字母大半不在 ASCII 里时不认 —— 俄文、希腊文、阿拉伯文…的单字节编码解成 Windows-1252
     * 恰好也是一串「字母」，但它们不是拉丁字母文字，猜错了整篇都是错的。
     */
    private fun latinConfidence(reading: Reading): Int {
        if (reading.size == 0) return 0
        var score = 0.0
        for (i in 0 until reading.size) score += latinWeight(reading.nonAscii[i])
        val confidence = (100 * score / reading.size).roundToInt()
        val notLatin = reading.letters > 0 && reading.asciiLetters * 2 < reading.letters
        return if (notLatin) minOf(confidence, NOT_SURE_CONFIDENCE) else confidence
    }

    private fun latinWeight(c: Char): Double = when {
        c == '\u00D7' || c == '\u00F7' -> 0.5 // 乘号、除号不是字母
        c in '\u00C0'..'\u024F' -> 1.0
        c in LATIN_PUNCTUATION -> 1.0
        c in '\u00A0'..'\u00FF' -> 0.5
        else -> 0.0
    }

    /** 单字节的西里尔编码：非 ASCII 字符里「常见字母」占比越高越像；解错编码时常见字母的位置是乱的。 */
    private fun cyrillicConfidence(reading: Reading): Int {
        if (reading.size == 0) return 0
        var frequent = 0
        for (i in 0 until reading.size) {
            val c = reading.nonAscii[i]
            if (c in '\u0400'..'\u04FF' && c.lowercaseChar() in RUSSIAN_FREQUENT) frequent++
        }
        return (100.0 * frequent / reading.size).roundToInt()
    }

    /** 像不像正常文字：字母、数字、标点、空白算；控制字符、格式符、未分配码位、私用区、非字符不算。 */
    private fun isPlausible(c: Char): Boolean = when (Character.getType(c).toByte()) { // 这些常量是 byte
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER,
        Character.MODIFIER_LETTER, Character.OTHER_LETTER,
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
        Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.OTHER_PUNCTUATION, Character.SPACE_SEPARATOR -> true
        else -> c in EXTRA_SYMBOLS
    }
}
