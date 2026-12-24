package com.branchbase.editor

/**
 * 符号栏上的一个键（versionCode 734）。
 *
 * @param label 键面上显示的文字（`→`、`()`、`...`）
 * @param insert 插进正文的内容
 * @param paired 成对键：[insert] 的前后两半是一对（`()` `[]` `{}`）。没有选区时插一对、光标落在中间；
 *   有选区时把选中的那段包起来。
 */
data class SymbolKey(val label: String, val insert: String, val paired: Boolean = false)
