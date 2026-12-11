package com.branchbase.messages.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.branchbase.messages.NotifPluralKey
import com.branchbase.messages.NotifTextKey

/**
 * **共享键**的解析器：key → 壳自己的资源（versionCode 513 / M6）。
 *
 * ## 为什么是 CompositionLocal 而不是给每个组合函数加参数
 *
 * 与 `:feature-browse` 的 `BrowseStrings` 同一条理由：加参数会改公开签名、调用点逐个要改，
 * 而且每个页面都要**记得传** —— 忘了就是运行期少一句话。放进根组合（`:app` 的 `MainActivity`，
 * 在主题层**之外**）provide 一次，模块里所有组合函数都能读到。
 *
 * ## 为什么默认值是 `error(...)` 而不是「返回 key 名」
 *
 * 漏 provide 时宁可当场崩，也不要静默显示成 `ACTION_RETRY` 这种英文 key —— 后者只在真机上肉眼能发现。
 * 壳侧的接线由 `:app` 的 `NotifStringsWiringTest` 钉住。
 *
 * ## 为什么多一个收 `Context` 的非组合重载
 *
 * 消息页的 `toast` / 复制链接 / 外跳是**回调**（不在组合期），拿不到 `stringResource`；
 * 共享键在那几处也要能解析（`error_messages_rate_limited` / `toast_link_copied` / `error_no_browser` …）。
 * 它有真实调用方，不是预留。
 */
interface NotifStrings {

    /** [key] 对应的当前语言文案（壳侧映射成自己的资源）；参数顺序与资源里的 `%1$s` / `%2$d` 对应。 */
    @Composable
    fun text(key: NotifTextKey, vararg args: Any): String

    /** [key] 对应的当前语言**复数**文案（壳侧映射成自己的 `R.plurals`）。 */
    @Composable
    fun plural(key: NotifPluralKey, quantity: Int, vararg args: Any): String

    /** 回调里（非组合期）按 `Context` 解析同一句。 */
    fun text(context: Context, key: NotifTextKey, vararg args: Any): String
}

/** 共享键的解析入口；壳必须在根组合里 provide（见 [NotifStrings]）。 */
val LocalNotifStrings = staticCompositionLocalOf<NotifStrings> {
    error("LocalNotifStrings 没有被 provide：壳必须在根组合里提供共享键 → 自己 R.string 的映射")
}
