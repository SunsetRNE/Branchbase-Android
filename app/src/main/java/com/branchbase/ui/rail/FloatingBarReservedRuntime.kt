package com.branchbase.ui.rail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import com.branchbase.ui.navigation.FloatingBarReservedHeight

/**
 * 进程级的「悬浮底栏占掉多高」（481 / 侧边工作栏挂根层）。
 *
 * ## 为什么需要它
 *
 * 侧栏挂在**应用根层**（组件页的遮罩要盖住悬浮底栏，`docs/specs/side-rail-design.md` §2.6），
 * 而 `LocalFloatingBarReservedHeight` 的 Provider 在 `FloatingNavigationShell` **内部** ——
 * 根层在它之外，读到的恒是默认 `0.dp`。写死 dp 是明确禁止的（§4.9：让位值是量出来的）。
 *
 * ## 定稿做法（不搬声明、不搬壳内那行 `provides`）
 *
 * 1. `LocalFloatingBarReservedHeight` 的**声明**与壳内那行
 *    `provides if (imeVisible) 0.dp else reservedBottom` **一个字不动**（三支源码级钉子因此一支都不撞）；
 * 2. 壳内在当前页活跃时把**同一个合成值**写进这里（照 `LiveBackdropGate` 的先例）；
 * 3. 根层另下发一份同名 local（`MainActivity`：`LocalFloatingBarReservedHeight provides
 *    FloatingBarReservedRuntime.reserved`），初值 = 名义值 [FloatingBarReservedHeight]，首帧不读 0；
 * 4. 侧栏宿主在根层读它，作为 `bottomReserved` 传给容器。
 */
object FloatingBarReservedRuntime {

    /** 当前生效的让位高度；壳子每帧（值变化时）写一次，根层读它。 */
    var reserved: Dp by mutableStateOf(FloatingBarReservedHeight)
}
