package com.branchbase.editor

import android.graphics.Typeface
import android.text.TextPaint
import android.text.style.MetricAffectingSpan

/**
 * 编辑器的字体（versionCode 808）。
 *
 * ## 为什么等宽不直接用 `Typeface.MONOSPACE`
 *
 * 系统字体被厂商的「字体」功能换掉之后，这台机器上 `Typeface.MONOSPACE`、`Typeface.SERIF` 与
 * `Typeface.DEFAULT` 量 `iiii` / `mmmm` / `W` 的宽度**一模一样**（2026-12-28 真机探针：64 / 212 / 66），
 * 也就是说「等宽」已经不存在了；`Typeface.create("monospace", …)` 与 `Typeface.create(tf, 400, false)`
 * 拿到的同样是这一套。行内代码与代码排版因此都退化成比例字体。
 *
 * 按文件加载 AOSP 的等宽字体（`/system/fonts/DroidSansMono.ttf`）拿到的才是真正的等宽（同一次探针：152 / 152 / 38）。
 * 文件不在的机器（极少见）回落 `Typeface.create("monospace", …)`，与改动前一致。
 */
internal object EditorTypefaces {

    /** AOSP 的等宽字体文件。 */
    private const val MONOSPACE_FILE = "/system/fonts/DroidSansMono.ttf"

    /** 等宽字体（进程内只解析一次）。 */
    val monospace: Typeface by lazy {
        runCatching { Typeface.createFromFile(MONOSPACE_FILE) }.getOrNull()
            ?: runCatching { Typeface.create("monospace", Typeface.NORMAL) }.getOrNull()
            ?: Typeface.MONOSPACE
    }
}

/**
 * 合成粗体 / 斜体（versionCode 808）。
 *
 * 框架的 `StyleSpan` 靠字体家族里**真有**粗体 / 斜体字面才看得出效果：系统字体被厂商换掉之后，
 * `Typeface.create(tf, BOLD)` 返回的还是常规字面、样式位却已经标成粗体，`StyleSpan` 于是不再补「假粗体」
 * （2026-12-28 真机探针：系统字体上 `StyleSpan(BOLD)` 不加粗，标题与 `**粗体**` 都是常规字重）。
 *
 * 这里自己把画笔的假粗体 / 倾斜打开，不看字体家族里有没有那几个字面。假粗体不改字宽，所以只换字形、不引起重排。
 */
internal class SyntheticStyleSpan(private val bold: Boolean, private val italic: Boolean) : MetricAffectingSpan() {

    override fun updateDrawState(paint: TextPaint) = apply(paint)

    override fun updateMeasureState(paint: TextPaint) = apply(paint)

    private fun apply(paint: TextPaint) {
        if (bold) paint.isFakeBoldText = true
        if (italic) paint.textSkewX = ITALIC_SKEW
    }

    private companion object {
        /** 框架合成斜体用的倾斜量（`StyleSpan` / `TextView` 都是这个值）。 */
        const val ITALIC_SKEW = -0.25f
    }
}
