package com.branchbase.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 模块组合函数拿文案的**唯一入口**（versionCode 446 / B4a）。
 *
 * ## 为什么模型层用 [BrowseText]、组合函数用这个
 *
 * [BrowseText] 是「数据」：key + 参数，壳把它转成自己的 `LocalizedText` 再解析。
 * 但搬进模块的**组合函数**（B4a 的 `MarkdownBody`，后面 B4b / B5 / B6 的页面）不能返回
 * `BrowseText` —— 它要的是**当场可显示的字符串**（`Text(...)` / `contentDescription`）。
 * 而模块既不碰 `R`（`nonTransitiveRClass=true`），也不自带 `res`（规格 §3.2：字符串随页面批次搬），
 * 所以只能由壳注入「key → 字符串」的解析器：模块出 key，壳出自己的资源。
 *
 * ## 为什么是 CompositionLocal 而不是给每个组合函数加参数
 *
 * 加参数会改 `MarkdownBody` 的公开签名，`:app` 的 5 处调用点（B4b 起会更多）逐个要改，
 * 而且每个页面都要**记得传** —— 忘了就是运行期少一句话。放进根组合（`:app` 的
 * `BranchbaseTheme`）provide 一次，模块里所有组合函数都能读到，签名与调用点零改动。
 *
 * ## 为什么默认值是 `error(...)` 而不是「返回 key 名」
 *
 * 漏 provide 时宁可当场崩，也不要静默显示成 `STATE_COMPLETED` 这种英文 key ——
 * 后者只在真机上肉眼能发现。壳侧的接线由 `:app` 的 `BrowseStringsWiringTest` 钉住。
 */
interface BrowseStrings {

    /** [key] 对应的当前语言文案（壳侧映射成自己的资源）。 */
    @Composable
    fun text(key: BrowseTextKey): String

    /**
     * 带参数的文案（versionCode 454 / B5a 起）：参数顺序与壳资源里的 `%1$s` / `%2$d` 对应。
     *
     * 页面层有不少「一句话里嵌变量」的文案（`%s 在 %s 评论了` / `显示更早的 %d 条`），
     * 它们的语序由资源决定 —— 模块不能自己拼字符串（英文语序会错），所以参数原样交给壳。
     */
    @Composable
    fun text(key: BrowseTextKey, vararg args: Any): String

    /**
     * 模型层文案（[BrowseText]：key + 参数，参数可嵌套）→ 当前语言的一句话（B5a 起）。
     *
     * 时间线事件行渲染的就是模型层给的 [BrowseText]（`TimelineEntry.Event.text`）；
     * 解析仍在壳里（`toLocalizedText()` + `LocalizedText.resolve()`），模块不碰资源。
     */
    @Composable
    fun text(text: BrowseText): String
}

/** 模块组合函数读文案的入口；壳必须在根组合里 provide（见 [BrowseStrings]）。 */
val LocalBrowseStrings = staticCompositionLocalOf<BrowseStrings> {
    error("LocalBrowseStrings 没有被 provide：壳必须在根组合里提供 key → 自己 R.string 的映射")
}
