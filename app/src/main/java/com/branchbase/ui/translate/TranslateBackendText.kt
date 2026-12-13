package com.branchbase.ui.translate

import com.branchbase.R
import com.branchbase.translate.TranslateTextKey
import com.branchbase.translate.localTextRes

/**
 * `:translate` 后端名称 / 说明的文案键 → `:app` 自己的资源（**穷尽 `when`**，漏一个 key 编译不过）。
 *
 * 与 [AppTranslateRailStrings] 同一模式：模块只出 key，不建 `res`。
 * 本地后端（B3 / B4）的键与文案随 flavor 源集走 —— 到时在 `app/src/<edition>/` 里另给一份映射，
 * 标准版不带那些字符串（规格 §4.5）。
 */
internal val TranslateTextKey.res: Int
    get() = when (this) {
        TranslateTextKey.PROVIDER_MYMEMORY_LABEL -> R.string.translate_provider_mymemory_label
        TranslateTextKey.PROVIDER_MYMEMORY_DESC -> R.string.translate_provider_mymemory_desc
        TranslateTextKey.PROVIDER_EXTERNAL_LABEL -> R.string.translate_provider_external_label
        TranslateTextKey.PROVIDER_EXTERNAL_DESC -> R.string.translate_provider_external_desc
        // 本地后端的文案归 flavor 源集（标准版没有这些字符串，也不该被调到）
        TranslateTextKey.PROVIDER_ONNX_LABEL,
        TranslateTextKey.PROVIDER_ONNX_DESC,
        -> localTextRes(this)
    }
