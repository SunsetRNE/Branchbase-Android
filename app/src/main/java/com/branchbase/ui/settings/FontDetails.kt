package com.branchbase.ui.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.core.fonts.ImportedFont
import com.branchbase.core.fonts.UserFonts
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.theme.Primer
import com.branchbase.ui.theme.composeFamily
import com.branchbase.core.fonts.BuiltinFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「字体预览」二级页：样例 + 详情 + 许可全文 + 分发包预览图。
 *
 * ## 为什么从字体卡里搬出来
 *
 * 卡片里那一段预览 + 来源行在**正常列表**里是噪音：用户日常只关心「现在用的是哪一档」，
 * 样例与许可全文是**核对**时才看的东西。搬到这里之后，字体卡每行只留一行说明
 * （`descMaxLines = 1`），导入字体自带的整段许可也不会再把行撑成十几行。
 *
 * ## 分发包的预览图
 *
 * 只显示**静态位图**：包内文本一律纯文本、不渲染标记；图片按魔数与大小在导入时验过，
 * 这里解码时再做一次采样与像素上限（见 `loadPreview`）。
 */
@Composable
fun FontPreviewPage(
    pick: FontPick,
    imported: List<ImportedFont>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val current = (pick as? FontPick.Imported)?.let { selected -> imported.firstOrNull { it.id == selected.id } }
    val family = pick.composeFamily(context)

    // 许可全文与预览图都要读盘：进 IO，读不到就是空
    var licenseBody by remember(current?.id) { mutableStateOf<String?>(null) }
    var previewFiles by remember(current?.id) { mutableStateOf<List<java.io.File>>(emptyList()) }
    LaunchedEffect(current?.id) {
        if (current == null) {
            licenseBody = null
            previewFiles = emptyList()
        } else {
            licenseBody = withContext(Dispatchers.IO) { UserFonts.licenseText(context, current) }
            previewFiles = withContext(Dispatchers.IO) { UserFonts.previews(context, current.id) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageScaffold(stringResource(R.string.font_preview_title), onBack) { pv ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pv)) {

                SettingsSection(stringResource(R.string.font_preview_caption)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            stringResource(R.string.font_preview_text),
                            fontFamily = family,
                            fontSize = 17.sp,
                            lineHeight = 30.sp,
                            color = Primer.TextPrimary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.font_preview_sample_small),
                            fontFamily = family,
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            color = Primer.TextTertiary,
                        )
                    }
                }

                if (previewFiles.isNotEmpty()) {
                    SettingsSection(stringResource(R.string.font_preview_shots)) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            items(previewFiles) { file ->
                                PreviewShot(file)
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    }
                }

                SettingsSection(stringResource(R.string.font_detail_section)) {
                    FontDetailRow(stringResource(R.string.font_detail_name), displayName(pick, current))
                    FontDetailRow(stringResource(R.string.font_detail_size), sizeText(context, pick, current))
                    FontDetailRow(stringResource(R.string.font_detail_source), sourceText(pick, current))
                    FontDetailRow(stringResource(R.string.font_detail_version), versionText(pick, current))
                    FontDetailRow(
                        stringResource(R.string.font_detail_license),
                        licenseLabel(pick, current, hasLicenseText = licenseBody != null),
                    )
                    if (pick is FontPick.Imported) {
                        FontDetailRow(stringResource(R.string.font_detail_id), pick.id)
                    }
                }

                if (licenseBody != null) {
                    SettingsSection(stringResource(R.string.font_license_section)) {
                        Text(
                            licenseBody!!,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            color = Primer.TextSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 一张预览图：IO 线程解码 + 采样。
 *
 * 三道限制：先读边界把 `inSampleSize` 抬到长边 ≤ 1080，再解一次，最后按宽 220dp 显示。
 * 包里的图最大 4MB，但解码后的像素可能是几千万 —— 不采样会直接 OOM。
 */
@Composable
private fun PreviewShot(file: java.io.File) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            if (bounds.outWidth.toLong() * bounds.outHeight > MAX_PREVIEW_PIXELS) return@withContext null
            var sample = 1
            while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.font_preview_shots),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 220.dp, height = 120.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Primer.BackgroundSecondary),
        )
    }
}

private const val MAX_PREVIEW_PIXELS = 16_000_000L

@Composable
private fun FontDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = Primer.TextTertiary, modifier = Modifier.width(76.dp))
        Text(value, fontSize = 13.sp, lineHeight = 19.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun displayName(pick: FontPick, current: ImportedFont?): String = when (pick) {
    FontPick.System -> stringResource(R.string.font_system)
    FontPick.Wenkai -> stringResource(R.string.font_wenkai)
    is FontPick.Imported -> current?.displayName ?: pick.id
}

@Composable
private fun sizeText(context: Context, pick: FontPick, current: ImportedFont?): String = when (pick) {
    FontPick.System -> stringResource(R.string.font_detail_none)
    FontPick.Wenkai ->
        // 字体改为按需下载后，APK 里没有资产可量：用下载规格里的字节数（v1.530 的官方大小）
        formatFontSize(context, BuiltinFont.BYTES)
    is FontPick.Imported -> current?.let { formatFontSize(context, it.sizeBytes) }
        ?: stringResource(R.string.font_detail_none)
}

@Composable
private fun sourceText(pick: FontPick, current: ImportedFont?): String = when (pick) {
    FontPick.System -> stringResource(R.string.font_detail_system_source)
    FontPick.Wenkai -> stringResource(R.string.font_detail_wenkai_source)
    is FontPick.Imported -> current?.source ?: stringResource(R.string.font_detail_local_source)
}

@Composable
private fun versionText(pick: FontPick, current: ImportedFont?): String = when (pick) {
    FontPick.System -> stringResource(R.string.font_detail_none)
    FontPick.Wenkai -> "v1.530"
    is FontPick.Imported -> current?.version ?: stringResource(R.string.font_detail_local_version)
}

@Composable
private fun licenseLabel(pick: FontPick, current: ImportedFont?, hasLicenseText: Boolean): String = when (pick) {
    FontPick.System -> stringResource(R.string.font_detail_none)
    FontPick.Wenkai -> stringResource(R.string.font_detail_wenkai_license)
    is FontPick.Imported -> current?.licenseId
        ?: if (hasLicenseText) {
            stringResource(R.string.font_detail_local_license)
        } else {
            stringResource(R.string.font_license_unknown)
        }
}

/** 字节数 → 本地化的短体积（`Formatter` 会跟系统语言变）。 */
internal fun formatFontSize(context: Context, bytes: Long): String =
    Formatter.formatShortFileSize(context, bytes)
