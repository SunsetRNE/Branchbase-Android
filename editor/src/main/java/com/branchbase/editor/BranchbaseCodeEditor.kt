package com.branchbase.editor

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.lang.EmptyLanguage
import io.github.rosemoe.sora.event.SubscriptionReceipt
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 编辑器的两种排版（versionCode 602）。
 *
 * - [CODE]：等宽 + 行号 + 不换行（代码视图，12sp / ≈16dp 行高）；
 * - [PLAIN]：比例字体 + 无行号 + 自动换行（纯文本视图，14sp / ≈22dp 行高）。
 *
 * 两者只差排版，配色与底色仍由调用方决定（[BranchbaseCodeEditor.backgroundColor]）。
 */
enum class EditorAppearance { CODE, PLAIN }

/**
 * 代码编辑器（Sora Editor 封装）—— 本模块**唯一对外暴露**的组件。
 *
 * 设计意图：
 * - 主应用只依赖这个函数，不直接依赖 Sora Editor 的任何类型 —— 换库/升级只改本模块；
 * - 移除时删本模块 + `settings.gradle.kts` 的 include + 关于页的痕迹行即可。
 *
 * ## 配色（见 [EditorPalette]）
 *
 * Sora 的默认色板 `TEXT_NORMAL` 是 `#FF333333` 且**不随明暗切换**，于是亮色下发灰、
 * 深色下几乎看不见。这里改成显式配色：亮色 = 纯黑、深色 = 纯白。
 * 配色用 `setColorScheme` 整体替换而不是只改一个字段，理由是背景/行号/选区也必须成对切换，
 * 否则深色模式下会留一块白底。
 *
 * **编辑态与只读预览态共用同一份配色**（[readOnly] 只影响 `isEditable`，不参与配色决策）：
 * 漏掉的那些颜色（选中文字、括号配对、行面板、操作窗图标……）恰恰是「只看不编辑」或
 * 「随手选中一段」时最常见的。现在「哪些 id 必须纯黑 / 纯白」由 [EditorPalette.PureTextIds]
 * 声明并由单测逐项钉住。
 *
 * ## 外观（本次修复点）
 *
 * 上一版的配色是对的，但**这份组件在 App 里一次都没被调用过**（`:editor` 只在关于页留了
 * 一行痕迹）：文件页的编辑态仍是 Material 的 `OutlinedTextField` —— 四周一圈方框、没有行号，
 * 观感反而比同一页的只读预览还差。现在外观契约由 [applyEditorAppearance] 定义：
 * **等宽 + 行号 + 无边框 + 与调用方同一块底色**，和只读预览同一种排版。
 *
 * @param text 当前文本（受控）
 * @param onTextChange 文本变化回调（编辑器内部修改时触发，程序化 setText 不会回调）
 * @param readOnly 只读 / **预览**模式（用于「查看」态，仍带行号与高亮；配色与编辑态完全一致）
 * @param darkTheme 是否深色。默认跟随系统；App 有「跟随系统 / 浅色 / 深色」三档时，
 *   调用方应传自己的生效值（如 `LocalIsDarkTheme.current`），否则用户在设置里锁定浅色、
 *   而系统是深色时，编辑器会与页面其它部分不一致。
 * @param backgroundColor 画布 / 行号栏底色（ARGB）。`null` = 用 [EditorPalette] 自带的底色；
 *   调用方（如代码文件页）把它设成自己那块代码表面的颜色，编辑器就不会在页面里
 *   「贴一块颜色不同的砖」—— 切换「查看 ↔ 编辑」时也不会闪色块。
 * @param textRevision **外部替换整段文本**的版本号。用户输入不需要动它；调用方主动换文本时
 *   （切文件 / 恢复草稿 / 放弃草稿回到原文 / 重置）把它 +1，编辑器就只在那一刻回灌 [text]。
 *   为什么不按「`text` 与编辑器内容不一致」判：输入法合成与快速连打时 `text` 会暂时**落后**于
 *   编辑器内部文本，此时任何一次无关重组按文本比较回灌都会把刚打进去的字符整段抹掉
 *   （issue #2 P1-9「反向 setText 吞字」）。版本号是唯一能同时满足「不打断输入」与
 *   「外部替换仍生效」的信号。
 * @param appearance 排版（代码 / 纯文本）。**运行中切换不会重建编辑器** —— 光标、撤销历史与
 *   滚动位置都留着，只换字体、字号、行号与换行。
 * @param language 高亮用的语种；`null` = 不高亮（扩展名认不出来 / 用户没勾这个语种 / 它本次运行出过错）。
 *   语法在**后台线程**加载，就绪之前编辑器照常显示无高亮的文本，就绪后原地变色。
 * @param highlightColors 语法令牌的颜色（调用方从主题令牌给）。`null` = 不高亮。
 * @param onHighlightAttached 高亮挂上之后的回调（主线程）。
 * @param onHighlightFailure 高亮在某一步失败（加载 / 渲染）。回调可能来自**分析线程**；
 *   之后该语种在本次运行里不再高亮，编辑器退回无高亮的样子。
 */
@Composable
fun BranchbaseCodeEditor(
    text: String,
    onTextChange: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    backgroundColor: Int? = null,
    textRevision: Int = 0,
    appearance: EditorAppearance = EditorAppearance.CODE,
    language: EditorLanguage? = null,
    highlightColors: EditorHighlightColors? = null,
    onHighlightAttached: (EditorLanguage) -> Unit = {},
    onHighlightFailure: (EditorHighlightFailure) -> Unit = {},
    /** 滚动位置（按行）的读写口：页面切换视图时用它对齐位置（606）。不传 = 不关心。 */
    scrollAnchor: EditorScrollAnchor? = null,
) {
    val context = LocalContext.current
    val latestText by rememberUpdatedState(text)
    val latestOnChange by rememberUpdatedState(onTextChange)
    val latestOnAttached by rememberUpdatedState(onHighlightAttached)
    val latestOnFailure by rememberUpdatedState(onHighlightFailure)
    // 编辑器 ↔ 外部状态的同步簿记。用普通对象而不是 State：它只服务于 [AndroidView] 的
    // update/onRelease 判据，写它不该触发重组。
    val wire = remember { EditorWire() }
    // 语法加载要拿到编辑器实例，而它由 AndroidView 托管 —— 用一个引用把两者接上。
    val editorRef = remember { AtomicReference<CodeEditor?>(null) }

    // ── 语法高亮（可选增强：任何一步失败都退回无高亮，不崩）──
    var highlighting by remember { mutableStateOf<EditorHighlighting?>(null) }
    // 渲染期出错的语种会被记成「本次运行不可用」；这个计数只为让本组件重读一次那个判据
    var degradeTick by remember { mutableIntStateOf(0) }
    val activeLanguage = if (degradeTick < 0) null else language?.takeIf { !EditorGrammarCache.isUnavailable(it) }

    DisposableEffect(highlighting) {
        // 必须先把当前这一套取出来：`onDispose` 里再读 highlighting，读到的是**此刻**的值。
        // 挂上高亮那一刻（null → H）旧 effect 先被换下，那时状态里已经是 H —— 不取出来的话，
        // 刚挂上的会话当场被 destroy()：Sora 的分析线程被打断、接收者置空，样式永远送不到，
        // 界面不报错也没有颜色（603 起就是这个写法，真机上「一直没生效」的根因）。
        val current = highlighting
        onDispose { current?.destroy() }
    }

    LaunchedEffect(activeLanguage, darkTheme, highlightColors) {
        val editor = editorRef.get() ?: return@LaunchedEffect
        if (editor.isReleased) return@LaunchedEffect
        // 换语种 / 换主题：先把上一套卸掉（置 null 后由上面的 DisposableEffect 释放）
        if (highlighting != null) {
            editor.clearHighlighting(darkTheme, backgroundColor)
            highlighting = null
        }
        val target = activeLanguage ?: return@LaunchedEffect
        val colors = highlightColors ?: return@LaunchedEffect
        // 取消可能发生在 acquire 已经返回**之后**（withContext 到返回前才检查取消）：句柄拿到手却没人
        // 接，缓存里的占用数永远减不回去，这份语法就再也淘汰不掉。先记在变量里，取消分支里还回去。
        var acquired: EditorGrammar? = null
        val grammar = try {
            withContext(Dispatchers.IO) { EditorGrammarCache.acquire(context, target).also { acquired = it } }
        } catch (c: CancellationException) {
            acquired?.let { EditorGrammarCache.release(it) }
            throw c
        } catch (t: Throwable) {
            latestOnFailure(EditorHighlightFailure(EditorHighlightStage.LOAD, target, t))
            return@LaunchedEffect
        }
        if (editorRef.get() !== editor || editor.isReleased) {
            EditorGrammarCache.release(grammar)
            return@LaunchedEffect
        }
        try {
            highlighting = EditorHighlighting.attach(editor, grammar, colors, darkTheme, backgroundColor) { error ->
                // 渲染期出错（在 Sora 的分析线程上）：记该语种本次运行不可用，重组后上面的
                // activeLanguage 变 null，本编辑器随即卸掉高亮
                EditorGrammarCache.markUnavailable(target)
                degradeTick++
                latestOnFailure(EditorHighlightFailure(EditorHighlightStage.RENDER, target, error))
            }
            latestOnAttached(target)
        } catch (t: Throwable) {
            EditorGrammarCache.release(grammar)
            EditorGrammarCache.markUnavailable(target)
            degradeTick++
            latestOnFailure(EditorHighlightFailure(EditorHighlightStage.LOAD, target, t))
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            CodeEditor(ctx).apply {
                isEditable = !readOnly
                // ⚠️ 配色与「编辑态 / 只读预览态」**无关**：两种模式共用同一份显式色板。
                //    这里是唯一一处可能被写歪的地方（例如给只读态换一套「淡一点」的色），
                //    一旦分叉，预览态就会退回 Sora 默认的 #333333（发灰）。
                applyEditorPalette(darkTheme, backgroundColor)
                applyEditorAppearance(appearance)
                wire.appliedAppearance = appearance
                editorRef.set(this)
                scrollAnchor?.attach(this)
                setText(latestText)
                wire.appliedRevision = textRevision
                // 只在「用户编辑」时回传，避免程序化 setText 触发循环
                wire.receipt = subscribeEvent(ContentChangeEvent::class.java) { event, _ ->
                    if (event.action == ContentChangeEvent.ACTION_INSERT ||
                        event.action == ContentChangeEvent.ACTION_DELETE
                    ) {
                        latestOnChange(this.text.toString())
                    }
                }
            }
        },
        update = { editor ->
            // 兜底：已释放的编辑器不再碰（release 之后 setText / 配色都不可用）
            if (!editor.isReleased) {
                editor.isEditable = !readOnly
                // 明暗切换：整份配色重设（背景 / 正文 / 行号一起走），不能只改正文色。
                // 判据用 colorScheme.isDark()（而不是记一个 flag）：编辑器实例由 AndroidView 托管，
                // 重组 / 重建后这里必须能从编辑器自身读回真实状态。
                if (editor.colorScheme.isDark() != darkTheme) {
                    editor.applyEditorPalette(darkTheme, backgroundColor)
                }
                // 排版（代码 ⇄ 纯文本）：只换外观，不重建编辑器 —— 光标与撤销历史要留着
                if (wire.appliedAppearance != appearance) {
                    editor.applyEditorAppearance(appearance)
                    wire.appliedAppearance = appearance
                }
                // 只有调用方**明确声明换过整段文本**（revision 变了）才回灌。
                // 不用「文本不一致」判：输入法合成 / 快速连打时 `text` 会暂时落后于编辑器内部
                // 文本，任何一次无关重组按文本比较回灌都会把刚打进去的字符抹掉（吞字）。
                if (textRevision != wire.appliedRevision) {
                    editor.setText(latestText)
                    wire.appliedRevision = textRevision
                }
            }
        },
        // Sora 的 `onDetachedFromWindow` 只停光标闪烁，**不释放**编辑器（language / 内容监听 /
        // 输入连接都还在）；`release()` 才是它的释放入口。以前这里是个空的 DisposableEffect
        // （注释写「无需额外释放」），于是每次进出编辑态都留下一个未释放的编辑器。
        onRelease = { editor ->
            editorRef.set(null)
            scrollAnchor?.attach(null)
            wire.receipt?.unsubscribe()
            wire.receipt = null
            if (!editor.isReleased) editor.release()
        },
    )
}

/** 卸掉高亮：回到无语言 + 显式色板（与从未高亮过是同一副样子）。 */
private fun CodeEditor.clearHighlighting(dark: Boolean, backgroundOverride: Int?) {
    setEditorLanguage(EmptyLanguage())
    setColorScheme(
        BranchbaseEditorColorScheme(dark).apply {
            backgroundOverride?.let { applySurface(it) }
        },
    )
}

/** [BranchbaseCodeEditor] 与 Sora 编辑器之间的同步簿记（见 update / onRelease 的判据）。 */
private class EditorWire {
    /** 已经回灌到编辑器里的 [BranchbaseCodeEditor.textRevision]（0 = 还没回灌过）。 */
    var appliedRevision: Int = 0

    /** 内容变更订阅凭据 —— 释放时要撤销，否则编辑器已释放仍会往上抛。 */
    var receipt: SubscriptionReceipt<ContentChangeEvent>? = null

    /** 已经落到编辑器上的排版（null = 还没落过；首次在 factory 里落）。 */
    var appliedAppearance: EditorAppearance? = null
}

/**
 * 把 [EditorPalette] 落到编辑器上（配色 + View 底色，避免切换主题时闪一下白块）。
 *
 * [backgroundOverride] 非空时把画布与行号栏一起刷成它 —— 注意**不能**把这个值塞进
 * [BranchbaseEditorColorScheme] 的构造参数再在 `applyDefault()` 里用：那是父类构造器里的回调，
 * 那一刻子类字段还没赋值，读到的是 0 / null（细节见该类注释）。
 */
private fun CodeEditor.applyEditorPalette(dark: Boolean, backgroundOverride: Int? = null) {
    val palette = EditorPalette.forDark(dark)
    val scheme = BranchbaseEditorColorScheme(dark).apply {
        backgroundOverride?.let { applySurface(it) }
    }
    setColorScheme(scheme)
    // View 自身的底色也要跟着走：只设色板时，首帧 / 滚动露白处会闪一下默认背景
    setBackgroundColor(backgroundOverride ?: palette.background)
}

/**
 * 外观契约：**无边框**，再按 [appearance] 分两种排版（排版维度，与配色维度分开）。
 *
 * 这些设置决定了编辑器「长得像不像一个代码区 / 一段正文」，写错了编译同样不报：
 * - 行号：代码排版显式再开一次并右对齐，避免以后被某处 `setLineNumberEnabled(false)` 悄悄关掉；
 *   纯文本排版关掉（正文不该有行号）；
 * - 字体：代码用等宽（行号与正文都要；默认字体在部分 ROM 上不是等宽，代码会「歪」），纯文本用比例字体；
 * - 换行：代码不换行（横向滚动），纯文本自动换行；
 * - 行号栏左侧留白：数字不贴屏幕边；
 * - **不画行号栏竖线**：只读预览是「无框」排版，编辑态再画一条竖线就等于又加了一圈边框 —— 这正是本次要修掉的观感；
 * - 关掉「当前代码块」高亮：没有语法分析器时它只会把整片文本糊上一层色，纯文本编辑器不需要；
 * - 括号配对：代码里是编辑辅助（高亮色见 EditorPalette 的 delimiters* 两项），纯文本里是噪音。
 */
private fun CodeEditor.applyEditorAppearance(appearance: EditorAppearance) {
    val code = appearance == EditorAppearance.CODE
    setLineNumberEnabled(code)
    setLineNumberAlign(Paint.Align.RIGHT)
    setTypefaceText(if (code) Typeface.MONOSPACE else Typeface.DEFAULT)
    setTypefaceLineNumber(Typeface.MONOSPACE)
    setTextSize(if (code) CODE_TEXT_SIZE_SP else PLAIN_TEXT_SIZE_SP)
    // 行距：代码与只读预览的 16sp 行高对齐（预览那边显式写 lineHeight）；纯文本对齐 22sp
    setLineSpacing(0f, if (code) CODE_LINE_SPACING_MULTIPLIER else PLAIN_LINE_SPACING_MULTIPLIER)
    setLineNumberMarginLeft(dp(GUTTER_MARGIN_DP))
    setDividerWidth(0f)
    setHighlightCurrentBlock(false)
    isWordwrap = !code
    setHighlightBracketPair(code)
    props.highlightMatchingDelimiters = code
}

/**
 * 正文字号（sp）与行距倍数。
 *
 * 代码（12 / 16）：2026-11-29 定版（行密度：12 / 16），编辑态与只读预览**用同一个字号与行高**。
 * 此前编辑 13sp、预览 12sp —— 两态切换时字与行一起跳，而「编辑要更大」并没有实测依据。
 * 行距用倍数（1.15）而不是固定 dp：不同 ROM 的等宽字体上下行高不同，倍数跟着字体走。
 *
 * 纯文本（14 / 22）：与文件页纯文本只读正文同一套字号与行高，切换「查看 ↔ 编辑」时字与行不跳。
 */
private const val CODE_TEXT_SIZE_SP = 12f
private const val CODE_LINE_SPACING_MULTIPLIER = 1.15f
private const val PLAIN_TEXT_SIZE_SP = 14f
private const val PLAIN_LINE_SPACING_MULTIPLIER = 1.35f

/** 行号栏左侧留白（dp）。 */
private const val GUTTER_MARGIN_DP = 8f

/** dp → px（Sora 的边距 API 收的都是像素）。 */
private fun CodeEditor.dp(value: Float): Float = value * resources.displayMetrics.density

/**
 * Sora 色板的「显式覆盖版」。
 *
 * 两个必须记住的点：
 * 1. **`applyDefault()` 会在父类构造器里被回调**（Sora 的设计），因此本函数只能读
 *    `isDark()`，**不能碰子类自己的字段** —— 那时子类字段还没初始化；
 * 2. `EditorColorScheme(boolean)` 是 `protected`，但 `dark` 标志只有它能设 ——
 *    直接 `EditorColorScheme()` 得到的永远是「浅色」实例，`isDark()` 会撒谎，
 *    所以这里必须以子类形式继承它。
 *
 * 覆盖项**只从 [EditorPalette.assignments] 来**（单一真源）：上一版是在这里手写十来行
 * `setColor(...)`，漏掉的那些就退回库默认的灰 / 透明，而且只在只读预览态才露出来。
 * 现在「有哪些颜色、必须是什么值」全在 [EditorPalette] 里，单测逐项钉住。
 */
internal class BranchbaseEditorColorScheme(dark: Boolean) : EditorColorScheme(dark) {

    override fun applyDefault() {
        // 先铺库的默认值（语法高亮等几十项先用它铺底），再逐项覆盖成我们的显式配色
        super.applyDefault()
        EditorPalette.forDark(isDark()).assignments().forEach { (id, color) -> setColor(id, color) }
    }

    /**
     * 把画布与行号栏刷成调用方的表面色（**两边必须同色**，否则行号栏会成一条色带）。
     *
     * 只能由外部在构造完成后调用：`applyDefault()` 是父类构造器里的回调，那一刻本类还没有
     * 任何可用字段 —— 覆盖值无论是存成构造参数还是字段，在那里读到的都是 0 / null。
     */
    fun applySurface(background: Int) {
        setColor(EditorColorScheme.WHOLE_BACKGROUND, background)
        setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, background)
    }
}

/**
 * 本模块使用的第三方库信息 —— 供「关于」页展示，作为「项目里加了什么」的痕迹。
 *
 * 改库时同步这里即可；移除模块时这行也随之消失。
 */
object EditorModuleInfo {
    const val NAME = "Sora Editor"

    /**
     * 上游版本号：来自版本目录 `libs.versions.toml` 的 `soraEditor`，
     * 经 `build.gradle.kts` 注入成 BuildConfig。**不要在这里手写版本号** ——
     * 手写副本不会随依赖升级而变，且编译/测试都发现不了，只有关于页会悄悄说谎。
     */
    val VERSION: String get() = BuildConfig.SORA_VERSION
    const val MODULE = ":editor"
    const val LICENSE = "LGPL-2.1"
    const val HOMEPAGE = "https://github.com/Rosemoe/sora-editor"
}
