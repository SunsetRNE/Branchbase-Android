package com.branchbase.editor

/**
 * 后台分词（versionCode 780）：把一批行交给分词器逐行算。
 *
 * 分词是纯计算（正则匹配），773 时在主线程上按 6 毫秒一片慢慢算；780 起挪到一条后台线程上，
 * 主线程只管攒批（[EditorHighlightSession.nextBatch]）与并回结果（[EditorHighlightSession.integrate]）。
 *
 * 只在一条后台线程上用：分词器归这条线程，产出的状态栈与 token 算完就交出去、不再改动。
 *
 * 三样东西由调用方给：
 *
 * - [budgetNanos]：这一片最多算这么久（每算完一行看一眼时间），到了就把剩下的留给下一批；
 * - [cancelled]：每算一行之前问一次，返回 true 就收手（结果里只带着已经算好的那几行）；
 * - [beat]：每算一行之前打一次心跳 —— 看门狗靠它判断这条线程是不是卡在某条正则里出不来了。
 */
internal class EditorHighlightWorker(syntax: EditorSyntax) {

    private val tokenizer = EditorTokenizer(syntax)

    /** 算一批。[EditorHighlightBatchResult.error] 非空 = 分词出错（调用方退回无高亮，不崩）。 */
    fun run(
        batch: EditorHighlightBatch,
        budgetNanos: Long,
        cancelled: () -> Boolean,
        beat: () -> Unit,
    ): EditorHighlightBatchResult {
        val states = ArrayList<EditorStateStack>(batch.lines.size)
        val tokens = ArrayList<List<EditorToken>>(batch.lines.size)
        var state = batch.previousState
        val started = System.nanoTime()
        try {
            for (i in batch.lines.indices) {
                beat()
                if (cancelled()) return EditorHighlightBatchResult(batch, states, tokens, complete = false, error = null)
                val result = tokenizer.tokenize(batch.lines[i], state)
                state = result.state
                states.add(state)
                tokens.add(result.tokens)
                if (System.nanoTime() - started >= budgetNanos) break
            }
        } catch (t: Throwable) {
            return EditorHighlightBatchResult(batch, states, tokens, complete = false, error = t)
        }
        return EditorHighlightBatchResult(batch, states, tokens, complete = states.size == batch.lines.size, error = null)
    }
}
