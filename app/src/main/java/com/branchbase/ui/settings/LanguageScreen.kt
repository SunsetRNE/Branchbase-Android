package com.branchbase.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.fonts.BuiltinFont
import com.branchbase.core.fonts.BuiltinFontStatus
import com.branchbase.core.fonts.FontInspector
import com.branchbase.core.fonts.FontPackage
import com.branchbase.core.fonts.ImportedFont
import com.branchbase.core.fonts.UserFonts
import com.branchbase.ui.log.Logger
import com.branchbase.ui.navigation.PageBackHandler
import com.branchbase.ui.profile.ModeOptionRow
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.theme.Primer
import com.branchbase.ui.theme.composeFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 语言（设置 → 外观 → 语言）—— 二级页，**两组**：界面语言 + 正文字体。
 *
 * ## 界面语言这一组存在的条件
 *
 * 只有 [languagePickerAvailable] 为真时才有这一组：API 33+ 且清单里至少两种语言。
 * 条件不满足时**这一组不出卡片**（不是置灰）—— 规范 §3.2.1 对「仓库凭据」用的是同一条道理：
 * 禁用行必须给「怎么才能开」的出路，而这里的出路是换一台新系统的手机，设置页代办不了。
 *
 * ⚠️ 1.4.x 时代不满足条件时**整页不可达**（设置主页那一行也不出现）。加字体卡之后这条变了：
 * 字体与 LocaleManager 无关，任何系统版本都该能换，所以设置主页的「语言」行**始终出现**，
 * 进来后旧系统只看到字体卡。行名仍是「语言」—— 字体是**文字呈现**的一种，与语言同属
 * 「文本」这个对象，不另开一行去挤主页。
 *
 * ## 字体组
 *
 * 三档：系统默认 / 内置霞鹜文楷 / 导入项（数量不定）。导入走系统文件选择器（SAF），
 * 选完先弹**确认浮层**（字体名 / 体积 / 许可 / 图标字体警告 / 用该字体渲染的样例），
 * 确认后才落盘 —— 选错文件的成本是一次「取消」，而不是把整屏文字变成方块。
 *
 * ## 为什么切换不重建 Activity
 *
 * `MainActivity` 声明了 `configChanges="locale|layoutDirection"`，框架把新 Configuration
 * 应用到 Activity 的 Resources，Compose 的 `LocalConfiguration` 跟着更新 ——
 * 整棵树在同一帧里用新语言重组。不会白闪，也不会丢掉导航记忆、各页取数状态、WebView 滚动位置。
 */
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入语言设置页", "Compose") }
    val context = LocalContext.current

    // 当前**界面**语言：用来给每种语言算「用你现在看得懂的话怎么说」（见 languageOptionDesc）。
    // 它跟着配置走，所以切换语言后这个值会变，说明文案会跟着换成新语言 —— 这正是想要的。
    val uiLocale = LocalConfiguration.current.locales[0]

    // 清单与当前值只在进入页面时读一次：两者都是系统状态，本页不订阅任何变化源
    val supported = remember { supportedAppLanguages(context) }
    var selected by remember { mutableStateOf(currentAppLanguageTag(context)) }
    // 旧系统 / 单语言构建里这一组整组不出现（字体卡仍然在）
    val languageAvailable = remember(uiLocale) { languagePickerAvailable(context) }

    // 字体档位走运行时状态：切换后整棵树立刻重组（主题里的 Typography 订阅同一个 StateFlow）
    val fontPick by FontRuntime.pick.collectAsState()

    // 导入列表只在进入 / 增删时读盘；不在组合期裸读（`UserFonts.list` 会做 N 次 stat + 读索引）
    var imported by remember { mutableStateOf<List<ImportedFont>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var staged by remember { mutableStateOf<UserFonts.Staged?>(null) }
    var failure by remember { mutableStateOf<UserFonts.Failure?>(null) }
    var confirmDelete by remember { mutableStateOf<ImportedFont?>(null) }
    // 内置文楷按需下载：状态来自进程级 StateFlow（启动预取 / 本页触发共用一个单飞口）
    val builtinStatus by BuiltinFont.status.collectAsState()
    var builtinFailure by remember { mutableStateOf<BuiltinFont.Reason?>(null) }
    // 预览/详情是这一页的二级页：本地状态切换，返回键也回卡片（见 PageBackHandler）
    var showPreview by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            imported = withContext(Dispatchers.IO) { UserFonts.list(context) }
        }
    }

    /**
     * 下载内置文楷并启用。
     *
     * `force = true`：这里只会在「没装好」或「刚失败」时被调用，语义是明确的「现在下载」，
     * 不需要 `ensure` 再猜一次文件是否完整。并发由 [BuiltinFont] 的 Mutex 收口。
     */
    fun downloadBuiltin() {
        if (builtinStatus is BuiltinFontStatus.Downloading) return
        // 失败过才 force（整份重下）；「还没下过」走普通 ensure —— 与启动预取并发时只下载一次
        scope.launch {
            when (val result = BuiltinFont.ensure(context, force = builtinStatus is BuiltinFontStatus.Failed)) {
                BuiltinFontStatus.Ready -> FontRuntime.set(context, FontPick.Wenkai)
                is BuiltinFontStatus.Failed -> builtinFailure = result.reason
                else -> Unit
            }
        }
    }

    LaunchedEffect(Unit) {
        // 死引用自愈：存的导入项已被删掉 → 回落到系统默认（否则卡片上没有任何一行是选中态）
        val current = FontRuntime.pick.value
        if (current is FontPick.Imported && UserFonts.file(context, current.id) == null) {
            FontRuntime.set(context, FontPick.System)
        }
        BuiltinFont.refresh(context)
        refresh()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { UserFonts.stage(context, uri) }
                busy = false
                when (result) {
                    is UserFonts.StageResult.Ready -> staged = result.staged
                    is UserFonts.StageResult.AlreadyImported -> {
                        // 同一份字节已经导入过：直接选中它，不再存第二份
                        FontRuntime.set(context, FontPick.Imported(result.font.id))
                        Toast.makeText(
                            context,
                            context.getString(R.string.font_import_exists),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                    is UserFonts.StageResult.Failed -> failure = result.failure
                }
            }
        }
    }

    PageBackHandler(enabled = showPreview) { showPreview = false }
    if (showPreview) {
        FontPreviewPage(fontPick, imported, onBack = { showPreview = false })
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.settings_language), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {

                // 语言组不写分组标签：页头是「语言」，组内容就是它的选项（规范 §3.2 禁止分组名与页头重复）。
                // 字体组**有**标签"字体"：页头是对象，组名是维度 —— 与主题页「主题 / 主题模式」同构。
                if (languageAvailable) {
                    SettingsSection {
                        ModeOptionRow(
                            label = stringResource(R.string.language_follow_system),
                            // 说明给的是「系统现在是什么语言」这个**增量信息**，不是复述名称
                            desc = stringResource(
                                R.string.language_follow_system_desc,
                                systemLanguage(context).getDisplayName(uiLocale),
                            ),
                            selected = selected == LANGUAGE_FOLLOW_SYSTEM,
                            divider = supported.isNotEmpty(),
                            onClick = {
                                if (setAppLanguage(context, LANGUAGE_FOLLOW_SYSTEM)) {
                                    selected = LANGUAGE_FOLLOW_SYSTEM
                                }
                            },
                        )

                        supported.forEachIndexed { index, locale ->
                            val tag = locale.toLanguageTag()
                            ModeOptionRow(
                                // 名称用该语言的**母语自称**（English / 中文）：界面已经是看不懂的语言时，
                                // 用户也得能认出自己那一行
                                label = languageOptionName(locale),
                                // 说明用当前界面语言的**他称**；两者相同时为 null（规范 §6.2 禁止复述名称）
                                desc = languageOptionDesc(locale, uiLocale),
                                selected = selected == tag,
                                divider = index != supported.lastIndex,
                                onClick = { if (setAppLanguage(context, tag)) selected = tag },
                            )
                        }
                    }
                }

                // 字体卡：内置两档 + 用户导入项 + 导入入口 + 预览/来源。
                SettingsSection(stringResource(R.string.font_section)) {
                    ModeOptionRow(
                        label = stringResource(R.string.font_system),
                        desc = stringResource(R.string.font_system_desc),
                        descMaxLines = 1,
                        selected = fontPick == FontPick.System,
                        divider = false,
                        onClick = { FontRuntime.set(context, FontPick.System) },
                    )
                    val downloading = builtinStatus as? BuiltinFontStatus.Downloading
                    val wenkaiInstalled = builtinStatus == BuiltinFontStatus.Ready
                    ModeOptionRow(
                        label = stringResource(R.string.font_wenkai),
                        desc = when {
                            downloading != null -> stringResource(
                                R.string.font_wenkai_downloading,
                                (downloading.fraction * 100f).toInt(),
                            )
                            wenkaiInstalled -> stringResource(R.string.font_wenkai_desc)
                            else -> stringResource(
                                R.string.font_wenkai_desc_download,
                                formatFontSize(context, BuiltinFont.BYTES),
                            )
                        },
                        descMaxLines = 1,
                        selected = fontPick == FontPick.Wenkai,
                        divider = true,
                        // 未装好时行尾给一个显式入口：25MB 不是小数目，不能靠「点一下行」去赌用户知道会联网
                        trailing = if (!wenkaiInstalled) {
                            {
                                TextButton(
                                    onClick = { downloadBuiltin() },
                                    enabled = downloading == null,
                                ) {
                                    Text(
                                        if (downloading != null) {
                                            stringResource(R.string.font_wenkai_download_busy)
                                        } else {
                                            stringResource(R.string.font_wenkai_download)
                                        },
                                        fontSize = 12.sp,
                                        color = if (downloading == null) Primer.Blue500 else Primer.TextTertiary,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        onClick = {
                            if (wenkaiInstalled) FontRuntime.set(context, FontPick.Wenkai) else downloadBuiltin()
                        },
                    )
                    imported.forEachIndexed { index, font ->
                        ModeOptionRow(
                            label = font.displayName,
                            // 只留「导入 · 体积」一行：许可全文在「预览与详情」页（字体自带的
                            // `name` ID 13 常是整段 OFL，铺在列表里会把一行撑成十几行）
                            desc = stringResource(
                                R.string.font_imported_desc,
                                formatFontSize(context, font.sizeBytes),
                            ),
                            descMaxLines = 1,
                            selected = fontPick == FontPick.Imported(font.id),
                            divider = true,
                            // 行尾删除是**独立命中区**（不是选中态的一部分）：点行是选字体，点删除才是删
                            trailing = {
                                TextButton(onClick = { confirmDelete = font }) {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        fontSize = 12.sp,
                                        color = Primer.DangerText,
                                    )
                                }
                            },
                            onClick = { FontRuntime.set(context, FontPick.Imported(font.id)) },
                        )
                    }
                    SettingsDivider()
                    ImportRow(
                        busy = busy,
                        onClick = {
                            if (!busy) {
                                // 用 `*/*` 而不是只列 font/*：各家 ROM / 文件提供方对字体的 MIME 报得五花八门
                                //（application/octet-stream、font/ttf、application/x-font-ttf…）。
                                // 选错了也有一条校验链兜底（见 `FontInspector`），比「文件被置灰选不中」好。
                                picker.launch(arrayOf("*/*"))
                            }
                        },
                    )
                    SettingsDivider()
                    PreviewRow(onClick = { showPreview = true })
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    staged?.let { pending ->
        FontImportDialog(
            staged = pending,
            onDismiss = {
                UserFonts.discard(pending)
                staged = null
            },
            onConfirm = {
                busy = true
                scope.launch {
                    val font = withContext(Dispatchers.IO) { UserFonts.commit(context, pending) }
                    busy = false
                    staged = null
                    if (font != null) {
                        FontRuntime.set(context, FontPick.Imported(font.id))
                        refresh()
                    } else {
                        failure = UserFonts.Failure.StoreError
                    }
                }
            },
        )
    }

    failure?.let { failed ->
        AlertDialog(
            onDismissRequest = { failure = null },
            title = {
                Text(
                    stringResource(R.string.font_import_failed_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    importFailureText(failed, context),
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { failure = null }) {
                    Text(stringResource(R.string.action_ok), color = Primer.Blue500)
                }
            },
        )
    }

    builtinFailure?.let { reason ->
        AlertDialog(
            onDismissRequest = { builtinFailure = null },
            title = {
                Text(
                    stringResource(R.string.font_wenkai_error_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    builtinFailureText(reason),
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        builtinFailure = null
                        downloadBuiltin()
                    },
                ) { Text(stringResource(R.string.action_retry), color = Primer.Blue500) }
            },
            dismissButton = {
                TextButton(onClick = { builtinFailure = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = {
                Text(
                    stringResource(R.string.font_delete_title, target.displayName),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
            },
            text = {
                Text(
                    stringResource(R.string.font_delete_body),
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 18.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val removing = target
                        confirmDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) { UserFonts.remove(context, removing.id) }
                            if (FontRuntime.pick.value == FontPick.Imported(removing.id)) {
                                FontRuntime.set(context, FontPick.System)
                            }
                            refresh()
                        }
                    },
                ) { Text(stringResource(R.string.action_delete), color = Primer.DangerText) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** 「预览与详情」行：进二级页看样例 / 来源 / 许可（字体卡里不再展开这些）。 */
@Composable
private fun PreviewRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.font_preview_open),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = Primer.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text("›", fontSize = 15.sp, color = Primer.TextTertiary)
    }
}

/** 「导入字体…」行：与单选行同一套内边距，但没有选中圆点（它不是档位，是一个动作）。 */
@Composable
private fun ImportRow(busy: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (busy) R.string.font_import_reading else R.string.font_import_action),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (busy) Primer.TextTertiary else Primer.Blue500,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.font_import_hint, UserFonts.MAX_FONTS),
            fontSize = 11.sp,
            color = Primer.TextTertiary,
        )
    }
}

/**
 * 导入确认浮层。
 *
 * 这一层存在的理由：字体选错的代价是**整屏文字变形/变方块**，而用户往往只记得文件名叫
 * `font.ttf`。所以在落盘前把「字体里自称的名字 + 体积 + 许可 + 真字形样例」摆出来。
 * 预览用 `staged` 的临时文件渲染（还没进 `filesDir`），取消时文件会被删掉。
 */
@Composable
private fun FontImportDialog(
    staged: UserFonts.Staged,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val previewFamily = remember(staged.id) { FontFamily(Font(staged.tempFile)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.font_import_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Primer.TextPrimary,
            )
        },
        text = {
            Column {
                Text(
                    staged.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        R.string.font_import_meta,
                        formatFontSize(context, staged.sizeBytes),
                        // 字体自带的许可常常是整段 OFL 全文：确认页只给「有/无」，全文在详情页
                        if (staged.licenseText != null) {
                            stringResource(R.string.font_import_license_present)
                        } else {
                            stringResource(R.string.font_license_unknown)
                        },
                    ),
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                )
                staged.version?.let { version ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.font_import_version_line, version),
                        fontSize = 11.sp,
                        color = Primer.TextTertiary,
                    )
                }
                staged.source?.let { source ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.font_import_source_line, source),
                        fontSize = 11.sp,
                        color = Primer.TextTertiary,
                    )
                }
                if (staged.previewFiles.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.font_import_previews, staged.previewFiles.size),
                        fontSize = 11.sp,
                        color = Primer.TextTertiary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.font_preview_text),
                    fontFamily = previewFamily,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    color = Primer.TextPrimary,
                )
                if (staged.hasBasicLatin == false) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.font_import_warn_icon),
                        fontSize = 11.sp,
                        color = Primer.DangerText,
                        lineHeight = 16.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.font_import_confirm), color = Primer.Blue500)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}


/** 内置字体下载失败原因 → 可读文案（每类都说明「文件已删 / 可重试」，不写「下载失败」）。 */
@Composable
private fun builtinFailureText(reason: BuiltinFont.Reason): String = when (reason) {
    BuiltinFont.Reason.NETWORK -> stringResource(R.string.font_wenkai_error_network)
    BuiltinFont.Reason.SIZE -> stringResource(R.string.font_wenkai_error_size)
    BuiltinFont.Reason.CHECKSUM -> stringResource(R.string.font_wenkai_error_checksum)
    BuiltinFont.Reason.STORAGE -> stringResource(R.string.font_wenkai_error_storage)
}

/** 失败原因 → 可读文案（每类给一句能指导下一步的话，不写「导入失败」）。 */
@Composable
private fun importFailureText(failure: UserFonts.Failure, context: android.content.Context): String = when (failure) {
    UserFonts.Failure.Unreadable -> stringResource(R.string.font_error_unreadable)
    is UserFonts.Failure.TooLarge -> stringResource(
        R.string.font_error_too_large,
        formatFontSize(context, failure.limitBytes),
    )
    UserFonts.Failure.TotalLimit -> stringResource(
        R.string.font_error_total,
        formatFontSize(context, UserFonts.MAX_TOTAL_BYTES),
    )
    is UserFonts.Failure.LimitReached -> stringResource(R.string.font_error_limit, failure.max)
    UserFonts.Failure.Unsupported -> stringResource(R.string.font_error_unsupported)
    UserFonts.Failure.StoreError -> stringResource(R.string.font_error_store)
    is UserFonts.Failure.PackageRejected -> when (failure.problem) {
        FontPackage.Problem.NOT_ZIP -> stringResource(R.string.font_pkg_not_zip)
        FontPackage.Problem.ENCRYPTED -> stringResource(R.string.font_pkg_encrypted)
        FontPackage.Problem.TOO_MANY_ENTRIES ->
            stringResource(R.string.font_pkg_too_many_entries, FontPackage.MAX_ENTRIES)
        FontPackage.Problem.ENTRY_NOT_ALLOWED -> stringResource(R.string.font_pkg_entry_not_allowed)
        FontPackage.Problem.ENTRY_TOO_LARGE -> stringResource(R.string.font_pkg_entry_too_large)
        FontPackage.Problem.TOTAL_TOO_LARGE -> stringResource(
            R.string.font_pkg_total_too_large,
            formatFontSize(context, FontPackage.MAX_TOTAL_BYTES),
        )
        FontPackage.Problem.MANIFEST_MISSING -> stringResource(R.string.font_pkg_manifest_missing)
        FontPackage.Problem.MANIFEST_TOO_LARGE -> stringResource(R.string.font_pkg_manifest_invalid, "size")
        FontPackage.Problem.MANIFEST_INVALID -> stringResource(
            R.string.font_pkg_manifest_invalid,
            "manifest.json",
        )
        FontPackage.Problem.SCHEMA_UNSUPPORTED -> stringResource(R.string.font_pkg_schema)
        FontPackage.Problem.FONT_MISSING -> stringResource(R.string.font_pkg_font_missing)
        FontPackage.Problem.HASH_MISMATCH, FontPackage.Problem.SIZE_MISMATCH ->
            stringResource(R.string.font_pkg_hash)
        FontPackage.Problem.PREVIEW_INVALID -> stringResource(R.string.font_pkg_preview)
        FontPackage.Problem.LICENSE_TOO_LARGE -> stringResource(R.string.font_pkg_license_too_large)
    }
    is UserFonts.Failure.Rejected -> when (failure.problem) {
        FontInspector.Problem.WOFF -> stringResource(R.string.font_error_woff)
        FontInspector.Problem.COLLECTION -> stringResource(R.string.font_error_collection)
        FontInspector.Problem.TOO_SMALL,
        FontInspector.Problem.NOT_SFNT,
        FontInspector.Problem.BAD_TABLE_DIR,
        FontInspector.Problem.MISSING_TABLE,
        FontInspector.Problem.NO_GLYPHS,
        -> stringResource(R.string.font_error_broken, failure.problem.name)
    }
}
