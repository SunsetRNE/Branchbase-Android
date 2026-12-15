package com.branchbase.ui.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.theme.Primer

/**
 * 评论正文的 Markdown 渲染（对标 github.com issue 评论的排版）。
 *
 * ## 为什么不用 WebView
 *
 * 详情页的**主帖**仍走 WebView 渲染链路（README 那套，含表格/图片/HTML 标签；
 * 它在 B4b 才搬进本模块）。但时间线里每条评论都塞一个 WebView 是不现实的：
 * 一屏 5 条评论就是 5 个 WebView 实例，滚动时内存与掉帧都很明显。评论实际用到的语法又很集中
 * （粗斜体 / 行内代码 / 代码块 / 列表 / 任务清单 / 引用 / 链接 / @提及），因此在 Compose 里原生渲染。
 *
 * ## 分层
 *
 * - [parseMarkdownBlocks]：纯函数，把 Markdown 拆成块级结构 —— 可 JVM 单测，与 UI 无关；
 * - [inlineMarkdown]：把一行文本转成 `AnnotatedString`（粗体 / 斜体 / 行内代码 / 链接 / @提及 / #编号）；
 * - [MarkdownBody]：把块级结构画出来（代码块带「复制」、任务清单可勾选）。
 *
 * ## 搬进 `:feature-browse`（versionCode 446 / B4a）
 *
 * 唯一改动的两行：原来两处直接读 `:app` 资源 ID 的写法改成读 [browseText]（模块只出 key）。
 * B5c（versionCode 456）起「复制」是独占键、读模块自己的资源；任务清单的读屏文案是共享键，仍由壳映射。
 * 其余逐字未动，`:app` 的 5 处调用点零改动。
 */

// ───────────────────────── 块级解析 ─────────────────────────

/** Markdown 块级元素（只保留 GitHub 评论里真正会用到的种类）。 */
sealed interface MdBlock {
    /** 普通段落（多行会被折成一段） */
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Ordered(val index: Int, val text: String) : MdBlock
    /**
     * 任务清单项（`- [ ] / - [x]`）。
     *
     * [line] 是它在**源码里的行号**：勾选要落库（PATCH 整段正文），
     * 没有行号就只能按顺序猜，正文里出现两个一模一样的 `- [ ]` 时必然改错行。
     */
    data class Task(val checked: Boolean, val text: String, val line: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val lang: String, val code: String) : MdBlock
    data object Divider : MdBlock
}

// 开围栏：缩进 ≤3、3 个以上反引号、info string 取第一段非空白（`c++` / `{r}` 这类都得认）
private val FENCE_OPEN = Regex("^ {0,3}(`{3,})\\s*(\\S*)\\s*$")

/**
 * 收尾围栏判定（CommonMark）：缩进 ≤3、只有反引号、且反引号**不少于**开围栏。
 *
 * 原来收尾直接复用开围栏的正则（要求顶格、不许有 info string），两头都会错：
 * - ```` ```md ```` 里嵌一段 ```` ```js ```` 的示例 → 内层被当成收尾，示例后半段被解析成普通块；
 * - 收尾围栏带点缩进（`  ``` `）→ 收不了尾，后面整篇内容被吞进代码块。
 */
private fun isFenceClose(line: String, openTicks: Int): Boolean {
    val indent = line.takeWhile { it == ' ' }.length
    if (indent > 3) return false
    val rest = line.substring(indent).trimEnd()
    val ticks = rest.takeWhile { it == '`' }.length
    return ticks >= openTicks && rest.drop(ticks).isBlank()
}
private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
// 分组：1 = 前缀（缩进 + 项目符号 + 空格），2 = 勾选状态，3 = 正文。
// 前缀必须单独成组 —— 勾选回写要按「原样替换第 2 组」重建整行，没有前缀组就会丢掉 `- `。
private val TASK = Regex("^(\\s*[-*+]\\s+)\\[([ xX])]\\s+(.*)$")
private val BULLET = Regex("^\\s*[-*+]\\s+(.*)$")
private val ORDERED = Regex("^\\s*\\d+[.)]\\s+(.*)$")
private val QUOTE = Regex("^\\s*>\\s?(.*)$")
private val DIVIDER = Regex("^\\s*(-{3,}|\\*{3,}|_{3,})\\s*$")

/**
 * 把 Markdown 源码拆成块级元素。
 *
 * 处理顺序与注意事项：
 * 1. **围栏代码块优先**：先整段抽走（含内部所有符号），否则里面的 `#`、`-`、`>` 会被当成标题/列表；
 * 2. 引用 / 任务 / 无序 / 有序 / 标题 / 分隔线逐行判定，都锚定行首，避免误伤正文中间的同名符号；
 * 3. 连续普通行合并成一个段落（GitHub 也是这么渲染的：单个换行不分段）；
 * 4. 列表项的续行（缩进行）并回上一个列表项。
 */
fun parseMarkdownBlocks(source: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val lines = source.replace("\r\n", "\n").split("\n")
    val paragraph = mutableListOf<String>()
    // 列表项续行：记录「上一次 push 的块是不是列表」，是则把缩进行并回去
    var lastListIndex = -1
    // 有序列表的当前序号：只在「上一块也是有序项」时递增（见下面 ORDERED 分支）
    var orderedIndex = 0

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            out += MdBlock.Paragraph(paragraph.joinToString(" "))
            paragraph.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val line = raw.trimEnd()

        // ① 围栏代码块
        val fence = FENCE_OPEN.find(line)
        if (fence != null) {
            flushParagraph()
            val lang = fence.groupValues[2]
            val ticks = fence.groupValues[1].length
            val body = StringBuilder()
            i++
            while (i < lines.size && !isFenceClose(lines[i].trimEnd(), ticks)) {
                body.append(lines[i]).append('\n')
                i++
            }
            out += MdBlock.Code(lang, body.toString().trimEnd('\n'))
            lastListIndex = -1
            i++ // 跳过收尾的 ```
            continue
        }

        if (line.isBlank()) {
            flushParagraph()
            lastListIndex = -1
            i++
            continue
        }

        val heading = HEADING.find(line)
        if (heading != null) {
            flushParagraph()
            out += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            lastListIndex = -1
            i++
            continue
        }

        if (DIVIDER.matches(line)) {
            flushParagraph()
            out += MdBlock.Divider
            lastListIndex = -1
            i++
            continue
        }

        val quote = QUOTE.find(line)
        if (quote != null) {
            flushParagraph()
            // 连续的 `>` 行是**同一段引用**（GitHub 也合并渲染）。
            // 逐行成块时，多行引用会被 Arrangement.spacedBy(8.dp) 撑成多根短竖条，
            // 看起来像好几段互不相干的引用。
            val parts = mutableListOf(quote.groupValues[1].trim())
            i++
            while (i < lines.size) {
                val next = QUOTE.find(lines[i].trimEnd()) ?: break
                parts += next.groupValues[1].trim()
                i++
            }
            out += MdBlock.Quote(parts.joinToString(" ").trim())
            lastListIndex = -1
            continue
        }

        val task = TASK.find(line)
        if (task != null) {
            flushParagraph()
            out += MdBlock.Task(task.groupValues[2].lowercase() == "x", task.groupValues[3].trim(), i)
            lastListIndex = out.lastIndex
            i++
            continue
        }

        val bullet = BULLET.find(line)
        if (bullet != null) {
            flushParagraph()
            out += MdBlock.Bullet(bullet.groupValues[1].trim())
            lastListIndex = out.lastIndex
            i++
            continue
        }

        val ordered = ORDERED.find(line)
        if (ordered != null) {
            flushParagraph()
            // 序号只在上一个块也是有序项时递增。原来数的是**整篇文档**里 Ordered 的总数，
            // 于是「列表 → 一段文字 → 新列表」时新列表会从 3、4 接着编号（GitHub 重新从 1 开始）。
            orderedIndex = if (out.lastOrNull() is MdBlock.Ordered) orderedIndex + 1 else 1
            out += MdBlock.Ordered(orderedIndex, ordered.groupValues[1].trim())
            lastListIndex = out.lastIndex
            i++
            continue
        }

        // 续行：并回上一个列表项（缩进 + 有前导空白）
        if (lastListIndex >= 0 && line.firstOrNull()?.isWhitespace() == true) {
            val text = line.trim()
            out[lastListIndex] = when (val b = out[lastListIndex]) {
                is MdBlock.Bullet -> b.copy(text = b.text + " " + text)
                is MdBlock.Ordered -> b.copy(text = b.text + " " + text)
                is MdBlock.Task -> b.copy(text = b.text + " " + text)
                else -> b
            }
            i++
            continue
        }

        lastListIndex = -1
        paragraph += line.trim()
        i++
    }
    flushParagraph()
    return out
}

/**
 * 把源码第 [line] 行的任务清单勾选状态改成 [checked]，返回新的源码。
 *
 * 行号越界 / 该行不是任务项时**原样返回**（不抛异常、不误改相邻行）：
 * 这个函数的输入来自 UI 点击，防御性比「相信调用方」重要。
 */
fun toggleTaskLine(source: String, line: Int, checked: Boolean): String {
    val lines = source.replace("\r\n", "\n").split("\n").toMutableList()
    if (line !in lines.indices) return source
    val m = TASK.find(lines[line]) ?: return source
    lines[line] = m.groupValues[1] + "[" + (if (checked) "x" else " ") + "] " + m.groupValues[3]
    return lines.joinToString("\n")
}

// ───────────────────────── 行内解析 ─────────────────────────

/**
 * 行内语法主正则（**单次扫描**，按优先级从高到低排列）。
 *
 * 为什么必须单次扫描：`**粗**` 与 `*斜*`、`[文字](url)` 与裸 URL 之间会互相吞并，
 * 分多轮 replace 时后一轮会改写前一轮产出的文本（`a * b * c` 被吃成斜体是典型症状）。
 * 单次扫描下每个位置只被消费一次，顺序即优先级。
 */
private val INLINE_TOKEN = Regex(
    "\\[([^]]*)]\\(([^)\\s]+)\\)" +            // 1 链接文字 / 2 链接地址
        "|\\*\\*([^*]+)\\*\\*" +                  // 3 粗体 **
        "|__([^_]+)__" +                        // 4 粗体 __
        "|\\*([^*\\n]+)\\*" +                      // 5 斜体 *
        "|(?<![A-Za-z0-9_])_([^_\\n]+)_" +          // 6 斜体 _
        "|(^|[\\s(])@([A-Za-z0-9][A-Za-z0-9-]*)" + // 7 前缀 / 8 @提及
        "|(^|[\\s(])#(\\d+)" +                     // 9 前缀 / 10 #编号
        "|(https?://[^\\s<]+)",                 // 11 裸链接
)

/**
 * 评论里链接的解析基准。
 *
 * 评论正文是本地解析的，`[文字](/相对路径)`、`@提及`、`#编号` 这些**短写法**必须自己补全；
 * 没有基准时它们只能有样式、点不动（这正是这一版修掉的缺陷：`onLinkClick` 参数一直存在，
 * 但解析器从来不产生任何可点击的 link annotation）。
 */
data class MarkdownLinkBase(val host: String, val owner: String, val repo: String, val basePath: String = "") {
    fun mention(login: String): String = "$host/$login"

    fun issue(number: String): String = "$host/$owner/$repo/issues/$number"

    /**
     * 绝对链接原样使用；相对链接按 [basePath]（默认仓库根）拼，`..` 逐级回退；
     * 页内锚点在评论里没有对应元素，返回 null。
     *
     * [basePath] 是**链接所在文件**的目录：文件页预览 `docs/guide.md` 里的 `../README.md` 要落到
     * 仓库根的 `README.md`，按仓库根硬拼会指到 `docs/../README.md` 之外的地方。
     */
    fun resolve(url: String): String? {
        val cleaned = url.trim()
        if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) return cleaned
        if (cleaned.startsWith("//")) return "https:$cleaned"
        if (cleaned.isEmpty() || cleaned.startsWith("#")) return null
        val segments = mutableListOf<String>()
        for (segment in "$basePath/$cleaned".split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments += segment
            }
        }
        return "$host/$owner/$repo/${segments.joinToString("/")}"
    }
}

/**
 * 行内标记 → `AnnotatedString`。
 *
 * 两级处理：
 * 1. **行内代码优先**：`` ` `` 分段，代码段原样输出（等宽 + 底色），其中的 `*`、`[` 一律不再解析；
 * 2. 非代码段走 [INLINE_TOKEN] 单次扫描，逐段 append 并套样式。
 *
 * 传了 [linkBase] / [onLinkClick] 时，链接 / @提及 / #编号 / 裸链接会带上
 * `LinkAnnotation`（Compose 1.7+ 的 `Text` 直接支持点击派发）。
 */
fun inlineMarkdown(
    text: String,
    linkColor: Color = Color.Unspecified,
    codeBg: Color = Color.Unspecified,
    linkBase: MarkdownLinkBase? = null,
    onLinkClick: ((String) -> Unit)? = null,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i <= text.length) {
        val open = text.indexOf('`', i)
        if (open < 0) {
            appendInlineSegment(text.substring(i), linkColor, linkBase, onLinkClick)
            break
        }
        val close = text.indexOf('`', open + 1)
        if (close < 0) {
            appendInlineSegment(text.substring(i), linkColor, linkBase, onLinkClick)
            break
        }
        if (open > i) appendInlineSegment(text.substring(i, open), linkColor, linkBase, onLinkClick)
        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 12.sp)) {
            append(text.substring(open + 1, close))
        }
        i = close + 1
    }
}

/**
 * 能点就点，点不了就只给样式。
 *
 * [target] 为空（没有链接基准 / 页内锚点）或没有回调时，退回原来的纯样式行为 ——
 * 绝不能让「链接不可点」变成「文字不显示了」。
 */
private fun AnnotatedString.Builder.linkOrStyle(
    target: String?,
    label: String,
    style: SpanStyle,
    onLinkClick: ((String) -> Unit)?,
) {
    if (target == null || onLinkClick == null) {
        withStyle(style) { append(label) }
        return
    }
    withLink(
        LinkAnnotation.Clickable(
            tag = target,
            styles = TextLinkStyles(style = style),
            linkInteractionListener = LinkInteractionListener { onLinkClick(target) },
        ),
    ) {
        append(label)
    }
}

/** 非代码段的行内样式扫描（粗体 / 斜体 / 链接 / @提及 / #编号 / 裸链接）。 */
private fun AnnotatedString.Builder.appendInlineSegment(
    segment: String,
    linkColor: Color,
    linkBase: MarkdownLinkBase?,
    onLinkClick: ((String) -> Unit)?,
) {
    var cursor = 0
    INLINE_TOKEN.findAll(segment).forEach { m ->
        if (m.range.first > cursor) append(segment.substring(cursor, m.range.first))
        val g = m.groupValues
        when {
            g[1].isNotEmpty() || (g[2].isNotEmpty() && m.value.startsWith("[")) -> {
                linkOrStyle(
                    target = linkBase?.resolve(g[2]),
                    label = g[1].ifBlank { g[2] },
                    style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    onLinkClick = onLinkClick,
                )
            }
            g[3].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[3]) }
            g[4].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[4]) }
            g[5].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[5]) }
            g[6].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[6]) }
            g[8].isNotEmpty() -> {
                append(g[7])
                linkOrStyle(
                    target = linkBase?.mention(g[8]),
                    label = "@${g[8]}",
                    style = SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold),
                    onLinkClick = onLinkClick,
                )
            }
            g[10].isNotEmpty() -> {
                append(g[9])
                linkOrStyle(
                    target = linkBase?.issue(g[10]),
                    label = "#${g[10]}",
                    style = SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold),
                    onLinkClick = onLinkClick,
                )
            }
            g[11].isNotEmpty() -> linkOrStyle(
                target = g[11],
                label = g[11],
                style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                onLinkClick = onLinkClick,
            )
            else -> append(m.value)
        }
        cursor = m.range.last + 1
    }
    if (cursor < segment.length) append(segment.substring(cursor))
}

// ───────────────────────── 渲染 ─────────────────────────

/**
 * 评论正文渲染。
 *
 * @param onLinkClick 链接 / @提及 / #编号 的点击回调（由调用方决定跳内置页还是浏览器）
 * @param linkBase 链接基准（`@提及` / `#编号` / 相对链接补全用）；null 时这些短写法只有样式、不可点
 * @param onToggleTask 任务清单勾选（只对**自己的**评论给回调；别人的任务项不可改）
 */
@Composable
fun MarkdownBody(
    source: String,
    modifier: Modifier = Modifier,
    linkBase: MarkdownLinkBase? = null,
    onLinkClick: (String) -> Unit = {},
    onCopyCode: ((String) -> Unit)? = null,
    onToggleTask: ((MdBlock.Task) -> Unit)? = null,
) {
    val blocks = remember(source) { parseMarkdownBlocks(source) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            MarkdownBlock(block, index, linkBase, onLinkClick, onCopyCode, onToggleTask)
        }
    }
}

/**
 * 单个块（[MarkdownBody] 里 `when` 的那一段）。
 *
 * 单独暴露是为了**懒加载**：文件页的预览把 [parseMarkdownBlocks] 的结果按块喂进 `LazyColumn`
 * （长 README 一次只组合看得见的那几块），画出来的与这里逐块画是同一套。
 * [index] 只被标题用来决定首块要不要额外的上边距。
 */
@Composable
fun MarkdownBlock(
    block: MdBlock,
    index: Int = 0,
    linkBase: MarkdownLinkBase? = null,
    onLinkClick: (String) -> Unit = {},
    onCopyCode: ((String) -> Unit)? = null,
    onToggleTask: ((MdBlock.Task) -> Unit)? = null,
) {
    when (block) {
            is MdBlock.Paragraph -> Text(
                inlineMarkdown(block.text, linkColor = Primer.Link, codeBg = Primer.Gray150, linkBase = linkBase, onLinkClick = onLinkClick),
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                color = Primer.TextPrimary,
            )

            is MdBlock.Heading -> Text(
                inlineMarkdown(block.text, linkColor = Primer.Link, codeBg = Primer.Gray150, linkBase = linkBase, onLinkClick = onLinkClick),
                fontSize = when (block.level) {
                    1, 2 -> 16.sp
                    3 -> 15.sp
                    else -> 13.5.sp
                },
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
                modifier = Modifier.padding(top = if (index == 0) 0.dp else 4.dp),
            )

            is MdBlock.Bullet -> BulletRow(marker = "•", content = block.text, linkBase = linkBase, onLinkClick = onLinkClick)
            is MdBlock.Ordered -> BulletRow(marker = "${block.index}.", content = block.text, linkBase = linkBase, onLinkClick = onLinkClick)

            is MdBlock.Task -> Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.5.dp, if (block.checked) Primer.Blue500 else Primer.Gray300, RoundedCornerShape(4.dp))
                        .background(if (block.checked) Primer.Blue500 else Color.Transparent)
                        .clickable(enabled = onToggleTask != null) { onToggleTask?.invoke(block) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (block.checked) {
                        Icon(
                            BranchbaseIcons.Filled.Check,
                            contentDescription = browseText(BrowseTextKey.STATE_COMPLETED),
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    inlineMarkdown(block.text, linkColor = Primer.Link, codeBg = Primer.Gray150, linkBase = linkBase, onLinkClick = onLinkClick),
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = if (block.checked) Primer.TextTertiary else Primer.TextPrimary,
                    textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                )
            }

            // 竖条高度要跟着引用内容走：固定 20dp 时多行引用只有第一行带竖条。
            is MdBlock.Quote -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(Primer.Gray200))
                Spacer(Modifier.width(10.dp))
                Text(
                    inlineMarkdown(block.text, linkColor = Primer.Link, codeBg = Primer.Gray150, linkBase = linkBase, onLinkClick = onLinkClick),
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = Primer.TextSecondary,
                )
            }

            is MdBlock.Code -> CodeBlock(block.lang, block.code, onCopyCode)

            MdBlock.Divider -> Box(Modifier.fillMaxWidth().height(1.dp).background(Primer.Gray200))
    }
}

@Composable
private fun BulletRow(
    marker: String,
    content: String,
    linkBase: MarkdownLinkBase?,
    onLinkClick: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            marker,
            fontSize = 13.5.sp,
            lineHeight = 21.sp,
            color = Primer.TextSecondary,
            // 用 min 宽度而不是固定 20dp：两位数序号（`10.`）在固定宽度里会换行成两行，
            // 序号列与正文的基线随即错位。
            modifier = Modifier.widthIn(min = 20.dp),
        )
        Text(
            inlineMarkdown(content, linkColor = Primer.Link, codeBg = Primer.Gray150, linkBase = linkBase, onLinkClick = onLinkClick),
            fontSize = 13.5.sp,
            lineHeight = 21.sp,
            color = Primer.TextPrimary,
        )
    }
}

/** 代码块：等宽字体 + 横向滚动 + 顶部工具条（语言标签 / 复制）。 */
@Composable
private fun CodeBlock(lang: String, code: String, onCopy: ((String) -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Primer.Gray100)
            .border(1.dp, Primer.Gray200, RoundedCornerShape(8.dp)),
    ) {
        // 工具条独立成行，复制按钮**不再悬浮在代码上**：
        // 覆盖式按钮会压住第一行代码（代码没为它预留右边距），横向滚动时更是永远盖着一块。
        if (lang.isNotBlank() || onCopy != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    lang,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextTertiary,
                    modifier = Modifier.weight(1f),
                )
                if (onCopy != null) {
                    Text(
                        browseText(BrowseOwnedKey.ACTION_COPY),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Primer.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Primer.BackgroundPrimary)
                            .border(1.dp, Primer.Gray200, RoundedCornerShape(6.dp))
                            .clickable { onCopy(code) }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Text(
            code,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.8.sp,
            lineHeight = 18.sp,
            color = Primer.TextPrimary,
            modifier = Modifier
                .padding(
                    start = 10.dp,
                    end = 10.dp,
                    top = if (lang.isNotBlank() || onCopy != null) 4.dp else 10.dp,
                    bottom = 10.dp,
                )
                .horizontalScroll(rememberScrollState()),
        )
    }
}
