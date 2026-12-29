package com.branchbase.editor

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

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
 * 代码编辑器（原生 Kotlin + EditText 打底）—— 本模块**唯一对外暴露**的组件。
 *
 * 设计意图：
 * - 主应用只依赖这个函数，不直接依赖任何编辑器内部类型 —— 换内核只改本模块；
 * - 选区手柄、放大镜、输入法（含合成）、剪贴板、滚动都是 EditText 自带的；
 *   行号栏、括号配对、滚动条由 [BranchbaseEditorView] 按 `Layout` 的行坐标自绘，不改 EditText 本身。
 *
 * ## 配色（见 [EditorPalette]）
 *
 * 亮色正文纯黑、深色纯白（换内核前的 Sora 默认正文色 `#333333` 不分深浅，浅色发灰、深色几乎看不见）。
 * **编辑态与只读预览态共用同一份配色**（[readOnly] 只影响能不能输入，不参与配色决策）。
 *
 * @param text 当前文本（受控）
 * @param onTextChange 文本变化回调（用户输入时触发；调用方主动换文本不会回调）
 * @param readOnly 只读 / **预览**模式（用于「查看」态，仍带行号；不可输入、不画光标）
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
 * @param appearance 排版（代码 / 纯文本）。**运行中切换不会重建编辑器** —— 光标与滚动位置都留着，
 *   只换字体、字号与行号。
 * @param wordWrap 自动换行（732）：`null` = 跟着排版走（代码不换行、纯文本换行）；非 null = 按调用方给的来，
 *   代码排版也能开自动换行（行号仍按逻辑行画）。切换时最上面那一行留在顶上。
 * @param fontSize 字体大小（762）：代码排版的字号（sp），纯文本按 14 : 12 跟着变；`null` = 排版自带。
 * @param lineSpacing 行距倍数（762）：1 = 排版自带；`null` = 排版自带。
 * @param lineNumbers 显示行号（762）：只在代码排版上生效；`null` = 跟着排版走（代码有、纯文本没有）。
 * @param indentGuides 显示缩进参考线（763）：每级缩进一条竖线；默认关。
 * @param scrollAnchor 滚动位置（按行）的读写口：页面切换视图时用它对齐位置（606）。不传 = 不关心。
 * @param highlightLanguage 语法高亮的语种（773）：`null` = 不高亮。语法在后台线程加载，就绪前显示无高亮的文本，
 *   就绪后原地变色；加载或分词出任何错都退回无高亮，不崩。
 * @param highlightColors 语法高亮的五种令牌色（ARGB）：`null` = 不高亮。调用方从主题给（App 的 `CodeSyntax`），
 *   明暗切换时换一组，编辑器只换主题、不重新加载语法。
 * @param bodyTypeface 正文字体（809）：纯文本 / 实时预览排版用它，`null` = 系统默认。调用方按 App 的字体档位给
 *   （内置文楷 / 导入字体按文件加载）；代码排版始终等宽，不受它影响。
 * @param livePreview 实时预览（805）：只对 [EditorLanguage.MARKDOWN] 生效 —— 把 Markdown 的标记收起来、
 *   按渲染后的样子显示，光标所在的行整行露出源码。只加样式，**不改正文**。
 * @param onHighlightAttached 高亮挂上之后的回调（主线程）：语法加载好、这一页开始按它上色。
 * @param onHighlightFailure 高亮在某一步失败（加载 / 渲染 / 卡死）。回调在**主线程**上；
 *   这一刻页面已经退回无高亮，调用方可以据此提示用户或关掉这个语种。
 * @param controller 页面拿在手里的句柄：撤销 / 重做从它调，`canUndo` / `canRedo` 供顶栏图标置灰。
 *   页面用 [rememberEditorController] 创建；不传就没人能驱动编辑栈。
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
    wordWrap: Boolean? = null,
    fontSize: Float? = null,
    lineSpacing: Float? = null,
    lineNumbers: Boolean? = null,
    indentGuides: Boolean = false,
    showWhitespace: Boolean = false,
    hideSingleSpaces: Boolean = false,
    showAsciiControls: Boolean = false,
    showUnicodeSpecials: Boolean = true,
    scrollAnchor: EditorScrollAnchor? = null,
    controller: EditorController = rememberEditorController(),
    highlightLanguage: EditorLanguage? = null,
    highlightColors: EditorHighlightColors? = null,
    bodyTypeface: Typeface? = null,
    livePreview: Boolean = false,
    commentLanguage: EditorLanguage? = null,
    onHighlightAttached: (EditorLanguage) -> Unit = {},
    onHighlightFailure: (EditorHighlightFailure) -> Unit = {},
) {
    val latestText by rememberUpdatedState(text)
    val latestOnChange by rememberUpdatedState(onTextChange)
    val latestOnAttached by rememberUpdatedState(onHighlightAttached)
    val latestOnFailure by rememberUpdatedState(onHighlightFailure)
    // 编辑器 ↔ 外部状态的同步簿记。用普通对象而不是 State：它只服务于 [AndroidView] 的
    // update/onRelease 判据，写它不该触发重组。
    val wire = remember { EditorWire() }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            BranchbaseEditorView(ctx).apply {
                onUserTextChanged = { latestOnChange(it) }
                // 加 this.：组件自己的参数与编辑器上的属性同名，不加就赋给了参数（编译直接报错）
                this.onHighlightAttached = { latestOnAttached(it) }
                this.onHighlightFailure = { latestOnFailure(it) }
                applyPalette(darkTheme, backgroundColor)
                applyHighlight(highlightLanguage, highlightColors)
                applyLivePreview(livePreview)
                applyCommentLanguage(commentLanguage)
                applyBodyTypeface(bodyTypeface)
                wire.appliedBodyTypeface = bodyTypeface
                applyAppearance(appearance, wordWrap, fontSize, lineSpacing, lineNumbers)
                wire.appliedAppearance = appearance
                wire.appliedWrap = wordWrap
                wire.appliedFontSize = fontSize
                wire.appliedLineSpacing = lineSpacing
                wire.appliedLineNumbers = lineNumbers
                applyIndentGuides(indentGuides)
                wire.appliedIndentGuides = indentGuides
                applyWhitespaceMarks(showWhitespace, hideSingleSpaces)
                wire.appliedShowWhitespace = showWhitespace
                wire.appliedHideSingleSpaces = hideSingleSpaces
                applySpecialCharMarks(showAsciiControls, showUnicodeSpecials)
                wire.appliedShowAsciiControls = showAsciiControls
                wire.appliedShowUnicodeSpecials = showUnicodeSpecials
                applyReadOnly(readOnly)
                scrollAnchor?.attach(this)
                setTextFromCaller(latestText)
                wire.appliedRevision = textRevision
                controller.attach(this)
            }
        },
        update = { editor ->
            if (editor.controller !== controller) {
                editor.controller?.detach(editor)
                controller.attach(editor)
            }
            editor.applyReadOnly(readOnly)
            // 明暗 / 表面色：整份配色重设（背景 / 正文 / 行号一起走），不能只改正文色。
            // 判据读编辑器自己记下的值：它由 AndroidView 托管，重组 / 重建后必须能从实例读回真实状态。
            if (editor.appliedDark != darkTheme || editor.appliedSurface != backgroundColor) {
                editor.applyPalette(darkTheme, backgroundColor)
            }
            // 语法高亮（773）：语种或颜色变了才动 —— 排在配色之后，明暗切换时底色与令牌色一起换
            editor.applyHighlight(highlightLanguage, highlightColors)
            // 实时预览（805）：开关变了才动 —— 开着的时候已挂的 span 全部重挂
            if (wire.appliedLivePreview != livePreview) {
                editor.applyLivePreview(livePreview)
                wire.appliedLivePreview = livePreview
            }
            // 排版（代码 ⇄ 纯文本）与自动换行：只换外观，不重建编辑器 —— 光标与滚动位置要留着
            if (wire.appliedAppearance != appearance || wire.appliedWrap != wordWrap ||
                wire.appliedFontSize != fontSize || wire.appliedLineSpacing != lineSpacing ||
                wire.appliedLineNumbers != lineNumbers
            ) {
                editor.applyAppearance(appearance, wordWrap, fontSize, lineSpacing, lineNumbers)
                wire.appliedAppearance = appearance
                wire.appliedWrap = wordWrap
                wire.appliedFontSize = fontSize
                wire.appliedLineSpacing = lineSpacing
                wire.appliedLineNumbers = lineNumbers
            }
            // 正文字体（809）：档位变了才动 —— 纯文本 / 实时预览排版跟着换字体，代码排版不受影响
            if (wire.appliedBodyTypeface !== bodyTypeface) {
                editor.applyBodyTypeface(bodyTypeface)
                wire.appliedBodyTypeface = bodyTypeface
            }
            // 缩进参考线（763）：只决定画不画，不动排版
            if (wire.appliedIndentGuides != indentGuides) {
                editor.applyIndentGuides(indentGuides)
                wire.appliedIndentGuides = indentGuides
            }
            // 空白符可视化（832）：只决定画不画，不动排版
            if (wire.appliedShowWhitespace != showWhitespace || wire.appliedHideSingleSpaces != hideSingleSpaces) {
                editor.applyWhitespaceMarks(showWhitespace, hideSingleSpaces)
                wire.appliedShowWhitespace = showWhitespace
                wire.appliedHideSingleSpaces = hideSingleSpaces
            }
            // 缩写标记（833）：只决定标不标；牌子会改宽度，开关一变编辑器自己重排
            if (wire.appliedShowAsciiControls != showAsciiControls || wire.appliedShowUnicodeSpecials != showUnicodeSpecials) {
                editor.applySpecialCharMarks(showAsciiControls, showUnicodeSpecials)
                wire.appliedShowAsciiControls = showAsciiControls
                wire.appliedShowUnicodeSpecials = showUnicodeSpecials
            }
            // 切换注释按哪个语种认注释符（835）：只是记一个值，变了不重排
            editor.applyCommentLanguage(commentLanguage)
            // 只有调用方**明确声明换过整段文本**（revision 变了）才回灌。
            // 不用「文本不一致」判：输入法合成 / 快速连打时 `text` 会暂时落后于编辑器内部
            // 文本，任何一次无关重组按文本比较回灌都会把刚打进去的字符整段抹掉（吞字）。
            if (textRevision != wire.appliedRevision) {
                editor.setTextFromCaller(latestText)
                wire.appliedRevision = textRevision
            }
        },
        // EditText 没有「释放」这回事，但监听与回调要摘干净：否则编辑器卸载后仍可能往上抛。
        onRelease = { editor ->
            controller.detach(editor)
            scrollAnchor?.attach(null)
            editor.onHighlightAttached = null
            editor.onHighlightFailure = null
            editor.release()
        },
    )
}

/** [BranchbaseCodeEditor] 与编辑器实例之间的同步簿记（见 update / onRelease 的判据）。 */
private class EditorWire {
    /** 已经回灌到编辑器里的 [BranchbaseCodeEditor.textRevision]（0 = 还没回灌过）。 */
    var appliedRevision: Int = 0

    /** 已经落到编辑器上的排版（null = 还没落过；首次在 factory 里落）。 */
    var appliedAppearance: EditorAppearance? = null

    /** 已经落到编辑器上的自动换行（null = 跟着排版走）。 */
    var appliedWrap: Boolean? = null

    /** 已经落到编辑器上的字体大小 / 行距 / 行号（762；null = 排版自带）。 */
    var appliedFontSize: Float? = null
    var appliedLineSpacing: Float? = null
    var appliedLineNumbers: Boolean? = null

    /** 已经落到编辑器上的缩进参考线开关（763）。 */
    var appliedIndentGuides: Boolean = false

    /** 已经落到编辑器上的空白符可视化两项（832）。 */
    var appliedShowWhitespace: Boolean = false
    var appliedHideSingleSpaces: Boolean = false

    /** 已经落到编辑器上的缩写标记两项（833）。 */
    var appliedShowAsciiControls: Boolean = false
    var appliedShowUnicodeSpecials: Boolean = true

    /** 已经落到编辑器上的实时预览开关（805）。 */
    var appliedLivePreview: Boolean = false

    /** 已经落到编辑器上的正文字体（809；null = 系统默认）。 */
    var appliedBodyTypeface: Typeface? = null
}
