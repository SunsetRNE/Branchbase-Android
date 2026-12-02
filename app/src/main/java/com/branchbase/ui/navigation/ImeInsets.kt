package com.branchbase.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity

/**
 * 全仓的 IME（软键盘）收口（issue #3 P0-3）。
 *
 * ## 原来为什么 0 遮挡做不到
 *
 * `android:windowSoftInputMode` 全仓 0 处、`imePadding`/`WindowInsets.ime` 全仓 0 处，
 * targetSdk 35 在 Android 15+ 被系统强制走 edge-to-edge —— 窗口**不再**给键盘让位，
 * 而应用又没有任何一处消费 IME insets。于是输入框一聚焦，键盘直接盖住页面下半部分：
 * 底部按钮（确认 / 保存 / 继续）和输入框本身都可能落在键盘后面。
 *
 * ## 为什么收在**一处**（而不是每个输入页各写一遍）
 *
 * 输入页有 22 个文件、35 处输入框，分散在主界面 / 仓库页 / 个人页 / 决策页 / 搜索页。
 * 逐个页面补 `imePadding()` 有三个必须重复答对的问题：页面根是谁、有没有 `navigationBarsPadding`
 * 会跟着叠加、底栏（占位 / 悬浮玻璃）占掉的高度要不要再让。答错一处就是某页多一截空白
 * 或仍被盖住。这里在 `setContent` 的根上统一收：
 *
 * 1. `imePadding()` 把**整个窗口内容**抬到键盘上沿（含底部导航栏，栏由
 *    [NavigationShell] 在键盘可见时自己收起，见下）；
 * 2. 键盘可见时同时 `consumeWindowInsets(WindowInsets.navigationBars)`：IME inset 从屏幕底算起，
 *    已经把系统手势条那块包含在内；全仓 61 处 `navigationBarsPadding()`（另有 49 处 `statusBarsPadding()`）若再补一次，
 *    键盘上方就会多出一条手势条高度的空白。键盘收起时这条消费撤销，页面恢复原样。
 *
 * IME 的 padding 由 `imePadding()` 在**布局阶段**读取（`windowInsetsPadding` 内部只读
 * snapshot state，不触发组合），所以键盘升降动画期间不会重组整棵树。
 *
 * ## 唯一在组合期读 IME 的地方 [rememberImeVisible]
 *
 * 「键盘可见 → 收底栏」是一个二值决策，必须进组合。直接写
 * `WindowInsets.ime.getBottom(density) > 0` 会让读它的 composable 在键盘升起/落下的
 * **每一帧**都重组（inset 高度逐帧变化）。这里用 `derivedStateOf` 把依赖收窄成
 * 一个 Boolean：只有可见性真的翻转时才重组一次。
 */
@Composable
fun rememberImeVisible(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val visible by remember(ime, density) {
        // 只把「底边 > 0」暴露出去；中间值全部留在 derivedStateOf 内部。
        derivedStateOf { ime.getBottom(density) > 0 }
    }
    return visible
}

/**
 * 底栏是否应该出现在屏幕上：**调用方要不要显示** 与 **键盘是否可见** 的合成。
 *
 * 抽成纯函数是为了能在 JVM 单测里钉住真值表（`ImeInsetsTest`）：
 * - 调用方说「不显示」（进了全屏详情页）→ 永远不显示，与键盘无关；
 * - 调用方说「显示」但键盘弹起 → 收起（键盘自己占着底部，栏再压上去只会挡住输入框
 *   与页面的底部按钮）；
 * - 都安静 → 显示。
 */
internal fun navigationBarVisible(barVisible: Boolean, imeVisible: Boolean): Boolean =
    barVisible && !imeVisible

/**
 * 应用根部的 IME 宿主：**全仓只有这一处**对 Activity 窗口做 IME padding。
 *
 * 放在 `ProvideAdaptiveLayout` 之内、所有页面之外：自适应断点按**窗口**尺寸算，
 * 不随键盘升降跳档；页面（含登录流程、翻译悬浮球）都在这层 padding 之内。
 *
 * 对话框是独立窗口，拿不到这里的 padding —— `CardDrawer` / `RepoRelationSheets`
 * 这类自绘对话框在各自窗口里再补一次 `imePadding()`（见两处注释）。
 */
@Composable
fun ImeContentHost(content: @Composable () -> Unit) {
    val imeVisible = rememberImeVisible()
    Box(
        Modifier
            .fillMaxSize()
            // 布局期读取 IME inset 并消费：子页面再写 imePadding() 不会叠第二次。
            .imePadding()
            .then(
                if (imeVisible) {
                    // 键盘占住底部时，手势条那块已经被 IME 高度包含：不再让页面补一次。
                    Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}
