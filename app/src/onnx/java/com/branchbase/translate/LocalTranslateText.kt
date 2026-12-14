package com.branchbase.translate

import com.branchbase.R

/**
 * `onnx` edition 的端侧后端文案（规格 `docs/specs/local-translation-editions-design.md` §4.5）。
 *
 * 主源集的映射表（`ui/translate/TranslateBackendText.kt`）把本地键交给这里；标准版的同名函数是
 * 「不该被调到」的占位，标准版也**不带**这些字符串（`app/src/onnx/res/`）。
 */
internal fun localTextRes(key: TranslateTextKey): Int = when (key) {
    TranslateTextKey.PROVIDER_ONNX_LABEL -> R.string.translate_provider_onnx_label
    TranslateTextKey.PROVIDER_ONNX_DESC -> R.string.translate_provider_onnx_desc
    // 网络两档的文案在主源集的映射表里（`TranslateTextKey.res`），永远不该走到这里 ——
    // 真被调到说明注册表与源集分家了，当场崩比静默显示成别的后端好
    else -> error("网络后端的文案不归 flavor 源集：$key")
}
