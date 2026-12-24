package com.branchbase.editor

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.style.LeadingMarginSpan

/**
 * 续拍缩进（versionCode 745）：逻辑行的第一拍不缩，自动换行折出来的续拍整体往右让出一枚箭头的位置。
 *
 * 框架按「这一拍是不是段落的第一拍」逐拍来问 [getLeadingMargin]，所以同一个 span 挂在整段正文上就够：
 * 第一拍拿 0，续拍拿 [indent]。不换行档不挂这个 span。
 */
internal class WrapIndentSpan(private val indent: Int) : LeadingMarginSpan {

    override fun getLeadingMargin(first: Boolean): Int = if (first) 0 else indent

    override fun drawLeadingMargin(
        canvas: Canvas,
        paint: Paint,
        x: Int,
        dir: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        first: Boolean,
        layout: Layout,
    ) = Unit
}
