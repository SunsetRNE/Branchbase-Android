package com.branchbase.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * 符号栏的高度（dp）—— 页面那侧按它给栏定高，栏自己在拖动 / 吸附时改写它。
 *
 * 用 Compose 的 `State` 而不是让 View 自己 `requestLayout()`：栏高一变，上面的编辑器要跟着重新量一次，
 * 这件事得由页面那一层的布局来做；写进 `State` 后重组只动这一处。
 */
internal class SymbolBarState {

    /** 栏高（dp）。收起态起步；拖动时每一帧改写。 */
    var heightDp by mutableFloatStateOf(SymbolBarGeometry.COLLAPSED_HEIGHT_DP)
}
