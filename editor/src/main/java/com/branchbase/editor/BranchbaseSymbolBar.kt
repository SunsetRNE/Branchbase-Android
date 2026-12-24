package com.branchbase.editor

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * 快捷功能栏（底部符号栏，versionCode 734）—— 贴着键盘上沿的一栏符号键。
 *
 * ## 两档
 *
 * - 收起态：一排 7 个键 `→ / + - * = <`。
 * - 展开态：标签栏（「默认」）+ 三排 18 个键。
 *
 * 在栏上按住上下拖，栏顶跟手走、夹在两档之间；松手后停在离得近的那一档。拖动期间按键有按下高亮，
 * 但**不插入字符**。标签页、可编辑与总开关是后续批次的事（清单 §3.5、§7.5）。
 *
 * 栏的高度由它自己写进一个 `remember` 的状态里，页面按这个高度给它定高 —— 栏长高时上面的编辑器跟着让位。
 * 展开态最高只占窗口高度的三成：横屏时键盘本来就占掉大半屏，栏再撑满编辑器就没地方看了。
 *
 * @param controller 页面拿在手里的编辑器句柄：按下某个键经它把内容插进正文。
 * @param tabLabel 标签栏上的名字（出厂页是「默认」）。
 * @param darkTheme 是否深色。默认跟随系统；App 有「跟随系统 / 浅色 / 深色」三档时，
 *   调用方应传自己的生效值（如 `LocalIsDarkTheme.current`），否则用户在设置里锁定浅色、
 *   而系统是深色时，符号栏会与页面其它部分不一致。
 */
@Composable
fun BranchbaseSymbolBar(
    controller: EditorController,
    tabLabel: String,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val state = remember { SymbolBarState() }
    val windowHeight = LocalConfiguration.current.screenHeightDp
    val maxHeight = remember(windowHeight) { (windowHeight * MAX_HEIGHT_FRACTION).dp }
    AndroidView(
        modifier = modifier.height(state.heightDp.dp.coerceAtMost(maxHeight)),
        factory = { ctx ->
            SymbolBarView(ctx).apply {
                this.state = state
                this.tabLabel = tabLabel
                this.onKey = { controller.insertSymbol(it) }
                applyPalette(darkTheme)
            }
        },
        update = { view ->
            view.state = state
            view.tabLabel = tabLabel
            view.onKey = { controller.insertSymbol(it) }
            if (view.appliedDark != darkTheme) view.applyPalette(darkTheme)
        },
        onRelease = { view -> view.release() },
    )
}

/** 展开态最多占窗口高度的几成（横屏时键盘已占掉大半屏）。 */
private const val MAX_HEIGHT_FRACTION = 0.3f
