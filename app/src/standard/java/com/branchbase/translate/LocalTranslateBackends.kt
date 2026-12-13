package com.branchbase.translate

import android.content.Context
import com.branchbase.translate.TranslateBackend

/**
 * **标准版没有端侧后端**（B2；规格 §4.1「`app/src/standard/` 给空实现」）。
 *
 * 每个 edition 的源集都要有这一份：`onnx` / `mlkit` 两个 flavor 在 B3 / B4 各给一个本地后端，
 * 缺席不留痕 —— 少了这个文件编译不过，而不是标准版悄悄渲染出一行点了没反应的后端。
 */
fun localTranslateBackends(context: Context): List<TranslateBackend> = emptyList()
