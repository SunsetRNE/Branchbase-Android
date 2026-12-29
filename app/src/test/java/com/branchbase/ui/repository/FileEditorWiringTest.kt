package com.branchbase.ui.repository

import androidx.compose.ui.graphics.toArgb
import com.branchbase.editor.EditorLanguage
import com.branchbase.theme.LanguageColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「文件页编辑态 = `:editor` 模块的代码编辑器」的结构性钉子（源码级，套路同 `BackConsumptionTest`：
 * 这些行为只有真机上肉眼可见，JVM 单测里没有 Compose / Android 运行时，只能把规则钉在源码上）。
 *
 * 背景（602）：`:editor` 模块写好了，但组件 `BranchbaseCodeEditor` 在 App 里**一次都没被调用过** ——
 * 文件页的编辑态用的还是 Material 的 `OutlinedTextField`：四周一圈方框、没有行号，
 * 观感比同一页的只读预览还差。这类「模块写了却没人接」的缺陷编译不报、测试不红，
 * 只有真机肉眼能看出来，所以钉两条：
 *
 * 1. 文件页必须调用 `BranchbaseCodeEditor`（`:editor` 不是摆设）；
 * 2. 编辑态的**正文**不得回退到带方框的输入框（提交信息那种单行输入不受此限）。
 *
 * 另两条是 728 换内核时从 `HighlightWiringTest` 挪过来的：纯文本留不留白、换行档是否一致，
 * 与高亮无关（那两条原先和高亮钉子写在同一个类里，高亮整套下线后类删了，钉子不能跟着丢）。
 * 740 起页面打开即编辑，「只读视图走不走编辑器」那条没有对象了（正文只有编辑器这一份）。
 */
class FileEditorWiringTest {

    private val viewerPath = "src/main/java/com/branchbase/ui/repository/RepositoryFileViewer.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去掉 import 行后再匹配，避免把 `import androidx.compose.material3.OutlinedTextField` 算进去。 */
    private fun code(path: String): String =
        source(path).lines().filterNot { it.trimStart().startsWith("import") }.joinToString("\n")

    @Test
    fun `文件页编辑态必须用模块提供的代码编辑器`() {
        assertTrue(
            "文件页必须调用 :editor 的 BranchbaseCodeEditor —— 模块只有真被接上才不是摆设（带行号、无方框）",
            code(viewerPath).contains("BranchbaseCodeEditor("),
        )
    }

    @Test
    fun `编辑态的正文不得再用带方框的输入框`() {
        // 2026-11-29（D-v）：编辑态底部整块下线 —— 提交信息搬进提交页，本页**一个都不该有**。
        // 正文若出现 OutlinedTextField，说明回退成了「一圈边框 + 没有行号」。
        val count = Regex("\\bOutlinedTextField\\s*\\(").findAll(code(viewerPath)).count()
        assertEquals(
            "文件页不该再有 OutlinedTextField：正文走代码编辑器，提交信息在提交页（当前数量：$count）",
            0,
            count,
        )
    }

    @Test
    fun `编辑器跟随三档主题与页面代码表面色`() {
        val text = code(viewerPath)
        // 深色判定必须用 App 的生效值（用户可在设置里锁定浅色 / 深色），
        // 用 isSystemInDarkTheme() 会在「锁浅色 + 系统深色」时让编辑器与页面不一致
        assertTrue(
            "编辑器必须用 LocalIsDarkTheme.current 判定明暗",
            Regex("darkTheme\\s*=\\s*LocalIsDarkTheme\\.current").containsMatchIn(text),
        )
        // 编辑器自带的默认底色（白 / #0D1117）与页面代码表面色（CodeSyntax.CodeBg）不同，
        // 不传就会在页面里贴出一块颜色不一样的砖，切「查看 ↔ 编辑」时肉眼可见。
        // 602 起底色跟着视图选项走：代码排版 = CodeSyntax.CodeBg，纯文本排版 = 白面。
        assertTrue(
            "页面代码表面色必须仍是 CodeSyntax.CodeBg",
            Regex("val codeSurface = CodeSyntax\\.CodeBg").containsMatchIn(text),
        )
        assertTrue(
            "必须把页面按选项算出的表面色传给编辑器（backgroundColor = editorSurface…），否则编辑区与只读正文色差可见",
            Regex("backgroundColor\\s*=\\s*editorSurface\\.toArgb\\(\\)").containsMatchIn(text),
        )
    }

    @Test
    fun `代码视图按勾选的语种传语种与五种令牌色`() {
        val text = code(viewerPath)
        // 语法高亮（773）：代码视图与实时预览（806）要语法，纯文本视图与 Markdown 预览不要；
        // 782 起语种按用户在编辑器设置页勾选的定（冲突的扩展名取第一个勾着的），不再无条件按扩展名；
        // 五种令牌色跟着主题走（明暗两套由 CodeSyntax 给），少传一个就少一种颜色
        assertTrue(
            "代码视图与实时预览必须按用户勾选的语种高亮",
            Regex("""if \(viewMode\.group == FileViewGroup\.EDIT\) HighlightPrefs\.languageFor\(context, path\) else null""")
                .containsMatchIn(text),
        )
        val tokens = listOf(
            "keyword" to "Keyword", "string" to "StringLit", "comment" to "Comment",
            "function" to "Function", "number" to "Number",
        )
        for ((argument, name) in tokens) {
            assertTrue(
                "令牌色 $name 没接",
                Regex("""$argument = CodeSyntax\.$name\.toArgb\(\)""").containsMatchIn(text),
            )
        }
        assertTrue("语种要传给编辑器", Regex("""highlightLanguage = highlightLanguage,""").containsMatchIn(text))
        assertTrue("令牌色要传给编辑器", Regex("""highlightColors = highlightColors,""").containsMatchIn(text))
    }

    @Test
    fun `更多列表里有语法选择入口，选法只对当前文件生效`() {
        val text = source(viewerPath)
        listOf(
            "labelRes = R.string.editor_syntax",
            "showSyntaxPicker = true",
            "FileEditorSyntaxDialog(",
            // 换文件（path 变了）回到自动：选择不进设置、不落盘
            "var syntaxChoice by remember(path) { mutableStateOf<SyntaxChoice>(SyntaxChoice.Auto) }",
            "if (viewMode.group == FileViewGroup.EDIT) syntaxChoice.resolve(autoLanguage) else null",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        val dialog = text.substringAfter("private fun FileEditorSyntaxDialog(").substringBefore("private fun SyntaxChoiceRow(")
        listOf("SyntaxChoice.Auto", "EditorLanguage.entries", "SyntaxChoice.Plain").forEach {
            assertTrue("语法选择弹窗缺一档：$it", dialog.contains(it))
        }
        assertTrue("语种那几行前面要带语言标识球（804）", dialog.contains("dot = LanguageColors.of(language.label)"))
    }

    @Test
    fun `24 个语种都有品牌色，标识球不落兜底灰`() {
        val fallback = 0xFF8B949E.toInt()
        EditorLanguage.entries.forEach { language ->
            assertNotEquals(
                "${language.label} 在 LanguageColors 里没有品牌色，标识球会落成兜底灰",
                fallback,
                LanguageColors.of(language.label).toArgb(),
            )
        }
    }

    @Test
    fun `编辑态顶栏有撤销与重做两枚图标`() {
        val text = source(viewerPath)
        listOf(
            "BranchbaseIcons.AutoMirrored.Filled.Undo",
            "BranchbaseIcons.AutoMirrored.Filled.Redo",
            // 没得可撤 / 可重做时置灰（点不动）；只读模式（830）下也置灰 —— 它们会改正文
            "val canUndo = editorController.canUndo && editable",
            "val canRedo = editorController.canRedo && editable",
            "enabled = canUndo) { editorController.undo() }",
            "enabled = canRedo) { editorController.redo() }",
            // 句柄要真的传给编辑态那个编辑器
            "controller = editorController",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `编辑器正文跟着 App 的字体档位走`() {
        // 809：系统字体被厂商换掉之后（这台机器上是 OPPO Serif），编辑器里的正文与顶栏不是一个字体。
        // 纯文本 / 实时预览排版要用 App 的字体档位（文楷 / 导入字体按文件加载），代码排版始终等宽。
        val text = source(viewerPath)
        assertTrue("文件页按档位解析出原生字体", text.contains("fontPick.androidTypeface(context)"))
        assertTrue("文件页把正文字体交给编辑器", text.contains("bodyTypeface = bodyTypeface,"))
        val fonts = source("src/main/java/com/branchbase/ui/theme/BranchbaseFonts.kt")
        listOf(
            "fun FontPick.androidTypeface(context: Context): Typeface?",
            "FontPick.System -> null",
            "FontPick.Wenkai -> typefaceOf(BuiltinFont.file(context))",
            "is FontPick.Imported -> UserFonts.file(context, id)?.let(::typefaceOf)",
            "Typeface.createFromFile(file)",
        ).forEach { assertTrue("字体档位解析漏了：$it", fonts.contains(it)) }
    }

    @Test
    fun `编辑态有行列与编码副栏`() {
        val text = source(viewerPath)
        listOf(
            "FileEditorStatusBar(",
            "line = editorController.cursorLine",
            "column = editorController.cursorColumn",
            "R.string.editor_status_line",
            "R.string.editor_status_column",
            // 编码不再是写死的 UTF-8：显示读入时猜出来的那一种（758）；字号与行高走副栏共用的 textStyle（798）
            "Text(\n            encoding,\n            style = textStyle,",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        // 底色行高砍掉一半（798）：行盒钉成 16.sp、上下不再留内边距
        val bar = text.substringAfter("private fun FileEditorStatusBar(").substringBefore("private fun FileEditorEolDialog(")
        assertTrue("副栏底色的行高没钉成 16.sp", bar.contains("themedTextStyle(fontSize = 12.sp, lineHeight = 16.sp)"))
        assertTrue(
            "副栏的字要跟着 App 的字体档位走：显式给 Text 传不带字体家族的 TextStyle 会把主题字体丢掉（810）",
            bar.contains("val textStyle = themedTextStyle("),
        )
        assertFalse("副栏底色还留着上下内边距", bar.contains("vertical = 4.dp"))
        assertTrue(
            "副栏必须排在工具顶栏之后（工具顶栏下面、编辑器上面）",
            Regex("""FileViewerToolBar\([\s\S]{0,4000}?FileEditorStatusBar\(""").containsMatchIn(text),
        )
    }

    @Test
    fun `编辑器铺到底部，不留白`() {
        val text = source(viewerPath)
        assertFalse(
            "编辑器不能带底部留白：留白把编辑器压短，底下露出一块页面底色（634）",
            Regex("""BranchbaseCodeEditor\([\s\S]{0,400}?\.padding\(bottom = """).containsMatchIn(text),
        )
    }

    @Test
    fun `自动换行开关在副栏右侧`() {
        val text = source(viewerPath)
        listOf(
            // 用户没拨过就跟着视图段走（纯文本与实时预览换行），拨过就按用户的
            "val wordWrap = wrapOverride ?: (viewMode != FileViewMode.CODE_EDIT)",
            "onToggleWrap = { wrapOverride = !wordWrap }",
            "R.string.editor_status_wrap",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertEquals(
            "正文只有编辑器这一份，换行档也只传一次",
            1,
            Regex("wordWrap = wordWrap").findAll(text).count(),
        )
    }

    @Test
    fun `编辑态顶栏的铅笔图标弹出工具弹窗`() {
        val text = source(viewerPath)
        listOf(
            "onCustomize = { page = FilePage.ToolMenu }",
            "enabled = canAct && editable,",
            "BranchbaseIcons.Filled.Edit",
            "DropdownMenu(expanded = open, onDismissRequest = { open = false })",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        // 行操作一项不少（替换行 834 起也在；「切换注释」是条件项，见 FileEditorToggleCommentTest）：836 起都在功能注册表里
        val registry = source("src/main/java/com/branchbase/ui/repository/EditorToolMenuStore.kt")
        listOf(
            "COPY_LINE", "CUT_LINE", "DELETE_LINE", "CLEAR_LINE", "REPLACE_LINE", "DUPLICATE_LINE",
            "UPPERCASE", "LOWERCASE", "INDENT", "OUTDENT",
        ).forEach { op ->
            assertTrue("工具弹窗缺 $op", registry.contains("$op -> LineOp.$op"))
        }
    }

    @Test
    fun `编辑态底部有符号栏`() {
        val text = source(viewerPath)
        listOf(
            "BranchbaseSymbolBar(",
            "controller = editorController",
            // 837：标签页与键位从仓库读（原来传一个写死的「默认」名字）
            "EditorSymbolBarStore.load(context)",
            "darkTheme = LocalIsDarkTheme.current",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        assertTrue(
            "符号栏必须排在编辑态那个编辑器之后（编辑器下面、贴着键盘上沿）",
            Regex("""BranchbaseCodeEditor\([\s\S]{0,4800}?BranchbaseSymbolBar\(""").containsMatchIn(text),
        )
        assertTrue(
            "Markdown 预览里没有输入框（编辑器被盖住、只读），符号栏不该出现；设置页里关掉了也不画（765）",
            Regex("""editable && editorSettings\.symbolBar\) \{\s*BranchbaseSymbolBar\(""").containsMatchIn(text),
        )
        assertEquals(
            "符号栏只在编辑态出现一次（查看态与合并冲突页都没有）",
            1,
            Regex("BranchbaseSymbolBar\\(").findAll(text).count(),
        )
    }

    @Test
    fun `更多列表里有统计入口，弹窗给五个数`() {
        val text = source(viewerPath)
        listOf(
            "FileViewerAction(",
            "R.string.editor_stats_title",
            "FileEditorStatsDialog(text = draft",
            "R.string.editor_stats_bytes",
            "R.string.editor_stats_characters",
            "R.string.editor_stats_words",
            "R.string.editor_stats_chinese",
            "R.string.editor_stats_lines",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        // 五个数要扫全文、按编码复制一份字节：大文件上压在主线程会卡一下
        assertTrue(
            "统计必须放到 Dispatchers.Default 上算",
            Regex("""withContext\(Dispatchers\.Default\) \{\s*EditorStats\.of\(text,""").containsMatchIn(text),
        )
        val sheet = source("src/main/java/com/branchbase/ui/repository/FileViewerViewModes.kt")
        assertTrue("「更多」列表要接动作行", sheet.contains("actions: List<FileViewerAction>"))
    }

    @Test
    fun `更多列表里有转到指定行，预览里先切到源码段再跳`() {
        val text = source(viewerPath)
        listOf(
            "R.string.editor_go_to_line",
            "FileEditorGoToLineDialog(",
            "lineCount = editorController.lineCount",
            "editorController.goToLine(line)",
            // 预览里没有行号可看
            "if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        // 弹窗只收 0-9（别的数字字符 toIntOrNull 认不出来），键盘是数字键盘
        assertTrue("行号输入只留 0-9", text.contains("it.filter { ch -> ch in '0'..'9' }"))
        assertTrue("行号输入用数字键盘", text.contains("keyboardType = KeyboardType.Number"))
    }

    @Test
    fun `更多列表里有搜索入口，搜索条接在句柄上`() {
        val text = source(viewerPath)
        listOf(
            "R.string.action_search",
            "FileEditorSearchBar(",
            "editorController.search(searchQuery, searchOptions)",
            "editorController.findNext()",
            "editorController.findPrevious()",
            "editorController.clearSearch()",
            "matchCount = editorController.matchCount",
            "currentMatch = editorController.currentMatch",
            "invalid = editorController.searchInvalid",
            // 预览里搜的是源码：先切到代码段
            "if (viewMode.group == FileViewGroup.PREVIEW) selectView(FileViewMode.CODE_EDIT)\n                    searchOpen = true",
            // 搜索条开着时返回先关搜索条
            "} else if (searchOpen) {",
            // 换文件搜索状态清掉
            "var searchOpen by remember(path)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `搜索条里有替换行，接在句柄上`() {
        val text = source(viewerPath)
        listOf(
            "R.string.editor_search_replace",
            "R.string.editor_search_replace_with",
            "R.string.editor_search_replace_all",
            "R.string.editor_search_replaced_all",
            "editorController.replaceCurrent(replaceText)",
            "editorController.replaceAll(replaceText)",
            // 预览里、或只读模式（830）下编辑器只读：不让点
            "canReplace = editable",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `更多列表里有重新加载，有改动先确认`() {
        val text = source(viewerPath)
        listOf(
            "R.string.editor_reload",
            "R.string.editor_reload_title",
            "R.string.editor_reload_discard",
            "R.string.editor_reload_done",
            // 远端绕过缓存回源；本地读工作树
            "PageCache.TYPE_FILE, force = true",
            "readLocalFileBytes(repoDir, path)",
            // 有没保存的改动先问
            "if (draft != content) showReloadConfirm = true else reload()",
            // 新文件没处可重读；加载中不重复点
            "enabled = !isNew && !loading && error == null && draftReady && !reloading",
            // 读不到就什么都不动
            "feedback = Feedback(context.getString(R.string.error_file_unreadable), ok = false)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `换行符读入时认一种、正文统一成 LF、三条提交路按所选写回`() {
        val text = source(viewerPath)
        listOf(
            // 读入的三条路 + 冲突检测 + 重新加载都过一遍
            "content = adoptBytes(local)",
            "content = adoptBytes(bytes)",
            "return parseFileBytes(json)?.let { adoptBytes(it) }",
            "readLocalFileBytes(repoDir, path)?.let { adoptBytes(it) }",
            "if (!eolTouched) eol = EditorEol.detect(raw)",
            "return EditorEol.normalize(raw)",
            // 三条提交路（760 起都先出字节：换行符 + 编码）
            "return EditorEncoding.encode(EditorEol.apply(text, eol), charset, bom)",
            "RustBridge.putContents(host, token, owner, repo, path, message, text, sha, ref)",
            "target.writeBytes(encoded.bytes)",
            "encodeForSave(it, loadEncOf(draftOnDisk) ?: \"UTF-8\", bom = false)",
            // 界面
            "R.string.editor_eol",
            "FileEditorEolDialog(",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `读入按字节走，编码猜出来显示在副栏`() {
        val text = source(viewerPath)
        listOf(
            "fun adoptBytes(bytes: ByteArray): String",
            "if (!encodingTouched) encoding = EditorEncoding.guess(bytes, EditorEncodingDetector.detect(bytes))",
            "return adopt(EditorEncoding.decode(bytes, charset))",
            "parseFileBytes(cached)",
            "val bytes = parseFileBytes(json)",
            "encoding = encoding,",
            // 统计里的字节数按这个文件的编码算
            "FileEditorStatsDialog(text = draft, encoding = encoding",
            "EditorStats.of(text, EditorEncoding.charsetOrNull(encoding)",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `指定编码要从来源重读，有改动先问`() {
        val text = source(viewerPath)
        listOf(
            // 副栏的编码可点；弹窗里「自动识别」+ 常用编码
            "modifier = Modifier.clickable { onPickEncoding() }",
            "private fun FileEditorEncodingDialog(",
            "listOf(ENCODING_AUTO) + EditorEncoding.COMMON.filter { EditorEncoding.isSupported(it) }",
            "R.string.editor_encoding",
            "R.string.editor_encoding_auto",
            "R.string.editor_encoding_note",
            // 选了就以用户的为准，并从来源重读
            "fun pickEncoding(name: String)",
            "if (draft != content) {\n            pendingEncoding = name\n            showReloadConfirm = true",
            "encoding = name\n            encodingTouched = true\n        }\n        reload()",
            "if (pendingEncoding.isNotEmpty()) applyEncoding(pendingEncoding) else reload()",
            // 新文件没处可重读、重读进行中不接
            "enabled = !isNew && !loading && error == null && draftReady && !reloading,\n                ) { showEncodingPicker = true }",
            // 手动选过的编码跟着草稿留一份
            "if (encodingTouched) draftEncFile().writeText(encoding)",
            "loadDraftEnc()?.let { restored ->",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `保存按所选编码出字节，存不下的字符先问`() {
        val text = source(viewerPath)
        listOf(
            // 源文件带 BOM 就还带
            "hadBom = EditorEncoding.bomCharset(bytes) != null",
            "return EditorEncoding.encode(EditorEol.apply(text, eol), charset, bom)",
            // 纯 UTF-8 走老路（字符串），带 BOM 或别的编码走 base64
            "if (encoded.plainUtf8) {",
            "RustBridge.putContentsB64(host, token, owner, repo, path, message, Base64.encodeToString(encoded.bytes, Base64.NO_WRAP), sha, ref)",
            "RustBridge.commitFilesB64(host, token, owner, repo, ref, message, b64)",
            "target.writeBytes(encoded.bytes)",
            // 旧 .so 没有那两个符号：给一句人话，不崩
            "if (result == RustBridge.NATIVE_MISSING) {",
            "R.string.editor_encoding_need_new_core",
            // 存不下的字符先问
            "if (encoded.unmappable > 0) {",
            "confirmLossy(encoded.unmappable, encoding) { commitSingle(message, encoded) }",
            "R.string.editor_encoding_lossy_title",
            "R.string.editor_encoding_lossy",
            "R.string.editor_encoding_lossy_save",
            // 批量里别的草稿按它自己旁挂的 .enc 存，提交成功后一并清掉
            "loadEncOf(draftOnDisk) ?: \"UTF-8\"",
            "f.sidecar(DRAFT_ENC_SUFFIX).delete()",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
    }

    @Test
    fun `更多列表里有编辑器设置入口，决策页里开着设置页`() {
        val text = source(viewerPath)
        listOf(
            "labelRes = R.string.editor_settings",
            "page = FilePage.EditorSettings",
            "data object EditorSettings : FilePage",
            "is FilePage.EditorSettings -> {",
            "EditorSettingsScreen(onBack = { page = FilePage.None })",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        val page = source("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
        listOf(
            "R.string.editor_settings_group_typography",
            "R.string.editor_settings_group_display",
            "R.string.editor_settings_group_tools",
            "R.string.editor_settings_group_syntax",
            "R.string.editor_settings_font_size",
            "R.string.editor_settings_line_spacing",
            "R.string.editor_settings_wrap_words",
            "R.string.editor_settings_line_numbers",
            "R.string.editor_settings_indent_guides",
            "R.string.editor_settings_symbol_bar",
            "R.string.editor_settings_grammar_files",
            "BranchbaseIcons.Filled.Lock",
        ).forEach { assertTrue("设置页漏接了：$it", page.contains(it)) }
    }

    @Test
    fun `字体大小、行距、行号从设置页进到编辑器`() {
        val text = source(viewerPath)
        listOf(
            "val editorSettings = remember(EditorSettingsStore.revision) { EditorSettingsStore.load(context) }",
            "fontSize = editorSettings.fontSize,",
            "lineSpacing = editorSettings.lineSpacing,",
            "lineNumbers = editorSettings.showLineNumbers,",
        ).forEach { assertTrue("文件页漏接了：$it", text.contains(it)) }
        val page = source("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
        listOf(
            "onCommit = { v -> EditorSettingsStore.update(context) { it.copy(fontSize = v) } }",
            "onCommit = { v -> EditorSettingsStore.update(context) { it.copy(lineSpacing = v) } }",
            "onChange = { v -> EditorSettingsStore.update(context) { it.copy(showLineNumbers = v) } }",
        ).forEach { assertTrue("设置页漏接了：$it", page.contains(it)) }
        val view = source("../editor/src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        listOf(
            "showLineNumbers = EditorTypography.showLineNumbers(appearance, lineNumbers)",
            "EditorTypography.textSizeSp(appearance, fontSize)",
            "EditorTypography.lineSpacingMultiplier(appearance, lineSpacing)",
        ).forEach { assertTrue("编辑器漏接了：$it", view.contains(it)) }
    }

    @Test
    fun `缩进参考线从设置页进到编辑器`() {
        val text = source(viewerPath)
        assertTrue("文件页漏接了：indentGuides", text.contains("indentGuides = editorSettings.indentGuides,"))
        val page = source("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
        assertTrue(
            "设置页漏接了：缩进参考线开关",
            page.contains("onChange = { v -> EditorSettingsStore.update(context) { it.copy(indentGuides = v) } }"),
        )
        val view = source("../editor/src/main/java/com/branchbase/editor/BranchbaseEditorView.kt")
        listOf(
            "fun applyIndentGuides(enabled: Boolean)",
            "if (indentGuides) drawIndentGuides(canvas, layout, text)",
            // 每拍的级数要缓存（746 的教训：每帧重算会卡）
            "indentGuideCache.put(row, levels)",
        ).forEach { assertTrue("编辑器漏接了：$it", view.contains(it)) }
    }

    @Test
    fun `快捷功能栏开关进到文件页，语法文件管理只提示暂未开放`() {
        val text = source(viewerPath)
        assertTrue(
            "文件页漏接了：符号栏按设置画不画",
            text.contains("if (editable && editorSettings.symbolBar) {"),
        )
        val page = source("src/main/java/com/branchbase/ui/repository/EditorSettingsScreen.kt")
        listOf(
            "onChange = { v -> EditorSettingsStore.update(context) { it.copy(symbolBar = v) } }",
            // 带锁占位：点了只提示，不进任何功能
            "Toast.makeText(context, R.string.editor_settings_grammar_locked, Toast.LENGTH_SHORT).show()",
            "BranchbaseIcons.Filled.Lock",
        ).forEach { assertTrue("设置页漏接了：$it", page.contains(it)) }
        assertFalse("占位行不许带进功能", page.contains("importGrammar") || page.contains("GrammarImport"))
    }

    @Test
    fun `远端另存失败要提示失败，不能报成功`() {
        val text = source(viewerPath)
        val start = text.indexOf("// 复制远端为新文件：本地草稿保留，远端另存一份")
        assertTrue("找不到「复制远端为新文件」分支", start >= 0)
        val branch = text.substring(start, minOf(text.length, start + 1500))
        assertTrue(
            "写失败要删掉半截的 .remote（否则下次提交会把它当成远端副本提上去）",
            Regex("""onFailure \{[\s\S]{0,260}?runCatching \{ side\.delete\(\) \}""").containsMatchIn(branch),
        )
        assertTrue(
            "写成功才报「已另存为」",
            Regex("""if \(saved\) \{[\s\S]{0,160}?state_remote_saved_as[\s\S]{0,80}?ok = true""").containsMatchIn(branch),
        )
        assertTrue(
            "写失败要报失败",
            Regex("""else \{[\s\S]{0,160}?state_remote_save_failed[\s\S]{0,80}?ok = false""").containsMatchIn(branch),
        )
    }

}
