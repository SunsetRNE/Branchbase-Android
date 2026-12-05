package com.branchbase.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * **共享键**的解析器：key → 壳自己的资源（versionCode 446 / B4a）。
 *
 * ## 只剩一个方法（versionCode 456 / B5c 起；457 / B6a 加回一个复数方法）
 *
 * 搬之前这里有三个重载（`text(key)` / `text(key, vararg args)` / `text(text: BrowseText)`），
 * B5c 之后：
 *
 * - 独占键（62 个）的字符串搬进了模块自己的 `res`，模块读自己的 `R` —— 不再经过壳；
 * - 模型层文案（`BrowseText`）里被模块渲染的那些键全是独占键，由模块的 `browseText(text)` 解析；
 * - 所以壳只需要回答「共享键是哪一句」，模块的读文案入口 `browseText` 统一按 `vararg` 调用。
 *
 * 没有调用方的重载按规格 §6 删掉（不留空壳）。B6a 搬概览页时贡献者行要复数（`1 commit` /
 * `2 commits`），所以补了 [plural] 这一个方法 —— 它有调用方，不是预留。
 *
 * ## 为什么是 CompositionLocal 而不是给每个组合函数加参数
 *
 * 加参数会改公开签名，`:app` 的调用点逐个要改，而且每个页面都要**记得传** ——
 * 忘了就是运行期少一句话。放进根组合（`:app` 的 `MainActivity`，在主题层**之外**）provide 一次，
 * 模块里所有组合函数都能读到，签名与调用点零改动。
 *
 * ## 为什么默认值是 `error(...)` 而不是「返回 key 名」
 *
 * 漏 provide 时宁可当场崩，也不要静默显示成 `STATE_COMPLETED` 这种英文 key ——
 * 后者只在真机上肉眼能发现。壳侧的接线由 `:app` 的 `BrowseStringsWiringTest` 钉住。
 */
interface BrowseStrings {

    /**
     * [key] 对应的当前语言文案（壳侧映射成自己的资源）。
     *
     * 带参数的文案参数顺序与壳资源里的 `%1$s` / `%2$d` 对应 —— 页面层有不少「一句话里嵌变量」的文案
     * （`加载更多失败：%1$s`），语序由资源决定，模块不能自己拼字符串（英文语序会错）。
     */
    @Composable
    fun text(key: BrowseTextKey, vararg args: Any): String

    /**
     * [key] 对应的当前语言**复数**文案（壳侧映射成自己的 `R.plurals`）。
     *
     * versionCode 457 / B6a 起：概览页的贡献者行要显示「N 次提交」—— 中文只有 `other`，
     * 英文有 `one` / `other`，模块不能自己拼。
     */
    @Composable
    fun plural(key: BrowsePluralKey, quantity: Int, vararg args: Any): String
}

/** 共享键的解析入口；壳必须在根组合里 provide（见 [BrowseStrings]）。 */
val LocalBrowseStrings = staticCompositionLocalOf<BrowseStrings> {
    error("LocalBrowseStrings 没有被 provide：壳必须在根组合里提供共享键 → 自己 R.string 的映射")
}
