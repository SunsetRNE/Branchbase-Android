package com.branchbase.editor

/**
 * 工具弹窗里的行操作（versionCode 733）。
 *
 * 都作用于**选中的各行**；没有选区时作用于当前行。名字与清单 §3.4 一一对应
 * （「替换行」清单里没写明确切语义，按「换成剪贴板里的文本」做，versionCode 834）。
 */
enum class LineOp {
    /** 复制行：选中的各行写进剪贴板，文本不动。 */
    COPY_LINE,

    /** 剪切行：写进剪贴板并删掉这些行。 */
    CUT_LINE,

    /** 删除行：删掉这些行（连同一个换行符）。 */
    DELETE_LINE,

    /** 清空行：删掉内容、保留空行。 */
    CLEAR_LINE,

    /** 替换行（versionCode 834）：把选中的各行换成剪贴板里的文本；剪贴板里没有文本时什么都不做。 */
    REPLACE_LINE,

    /** 切换注释（versionCode 835）：给选中的各行加 / 去注释；注释符按语种认（[CommentToggle]），语种不支持时没有这一项。 */
    TOGGLE_COMMENT,

    /** 重复行：在下面插一份一样的。 */
    DUPLICATE_LINE,

    /** 转为大写。 */
    UPPERCASE,

    /** 转为小写。 */
    LOWERCASE,

    /** 增加缩进：每行前面加四个空格。 */
    INDENT,

    /** 减小缩进：每行前面去掉最多四个空格（有一个制表符就去掉它）。 */
    OUTDENT,
}
