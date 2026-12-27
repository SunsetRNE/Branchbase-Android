package com.branchbase.editor

/**
 * 高亮在哪一步出的错（versionCode 782）。
 */
enum class EditorHighlightStage {
    /**
     * 加载语法（读资产、解析 JSON）。单个语种的语法文件有问题属于这一类。
     *
     * 正则的翻译与编译**不在这一步**：分词线程上首次用到某组规则时才做（[EditorSyntax.expand] → [EditorRegex] 按变体惰性编译）。
     * 所以设备上编不过的正则不会成为 LOAD 失败 —— 要么静默变成「那条规则永不匹配」（[EditorRegex.unsupported]），要么分词时抛出、算 RENDER 失败。
     */
    LOAD,

    /** 分词或往正文上挂颜色（渲染期）。 */
    RENDER,

    /** 后台分词卡死：780 的看门狗发现心跳停了超过 5 秒，那条线程停在某条正则里出不来了。 */
    STALL,
}

/**
 * 一次高亮失败。[error] 是原始异常（`Error` 级说明是 OOM / 栈溢出这类真事故）。
 *
 * 页面已经退回无高亮；调用方拿它决定要不要提示用户、要不要把这个语种关掉。
 */
data class EditorHighlightFailure(
    val stage: EditorHighlightStage,
    val language: EditorLanguage,
    val error: Throwable,
)

/** 看门狗踩了时给的「错」：不是哪一行抛了异常，是整条分词线程停住了。 */
class EditorHighlightStallException :
    RuntimeException("后台分词卡死，看门狗已让这一页退回无高亮")
