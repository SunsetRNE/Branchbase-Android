package com.branchbase.translate

/**
 * 标准版**没有**端侧后端的文案（规格 `docs/specs/local-translation-editions-design.md` §4.5）。
 *
 * 主源集的映射表（`ui/translate/TranslateBackendText.kt`）把本地键交给这里，
 * 真正的映射在 `app/src/onnx/` / `app/src/mlkit/` 的同名函数里。
 * 标准版注册表里没有本地后端，所以这里永远不该被调到 —— 真被调到说明注册表与源集分家了，当场崩比静默显示成别的后端好。
 */
internal fun localTextRes(key: TranslateTextKey): Int =
    error("标准版没有本地后端的文案：$key")
