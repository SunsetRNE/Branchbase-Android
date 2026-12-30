package com.branchbase.terminal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 能粘滞的修饰键。Shift 不给：软键盘出的字符本来就已经是按过 Shift 的。 */
enum class StickyModifier { CTRL, ALT }

/**
 * 粘滞修饰键的状态（纯 Kotlin）。
 *
 * 软键盘没有 Ctrl / Alt，所以按键行上这两枚键是「粘」的：
 * - **点一下** = [Phase.ONE_SHOT]：只对下一次按键生效，发完自动清掉（termlib 的键盘处理在每次发键后调
 *   [clearTransients]）；再点一下取消；
 * - **长按** = [Phase.LOCKED]：一直生效，直到再点一下（或再长按一次）关掉。
 *
 * 状态是一个不可变的 [State]（界面 collect 的是整份，不存在「读到一半被改」）。
 */
class StickyModifiers {

    enum class Phase { OFF, ONE_SHOT, LOCKED }

    data class State(
        val ctrl: Phase = Phase.OFF,
        val alt: Phase = Phase.OFF,
    ) {
        fun phase(modifier: StickyModifier): Phase = when (modifier) {
            StickyModifier.CTRL -> ctrl
            StickyModifier.ALT -> alt
        }

        fun isActive(modifier: StickyModifier): Boolean = phase(modifier) != Phase.OFF

        /** libvterm 的修饰位：Shift = 1、Alt = 2、Ctrl = 4（本类只管后两位）。 */
        fun mask(): Int = (if (isActive(StickyModifier.CTRL)) MASK_CTRL else 0) or
            (if (isActive(StickyModifier.ALT)) MASK_ALT else 0)

        internal fun with(modifier: StickyModifier, phase: Phase): State = when (modifier) {
            StickyModifier.CTRL -> copy(ctrl = phase)
            StickyModifier.ALT -> copy(alt = phase)
        }
    }

    private val _state = MutableStateFlow(State())

    val state: StateFlow<State> = _state.asStateFlow()

    /** 点一下：关着就生效一次，已经生效（一次或锁定）就关掉。 */
    fun tap(modifier: StickyModifier) {
        _state.update { current ->
            val next = if (current.phase(modifier) == Phase.OFF) Phase.ONE_SHOT else Phase.OFF
            current.with(modifier, next)
        }
    }

    /** 长按：锁定；已经锁着就关掉。 */
    fun longPress(modifier: StickyModifier) {
        _state.update { current ->
            val next = if (current.phase(modifier) == Phase.LOCKED) Phase.OFF else Phase.LOCKED
            current.with(modifier, next)
        }
    }

    /** 一次按键发完之后：清掉「只生效一次」的，锁定的留着。 */
    fun clearTransients() {
        _state.update { current ->
            if (current.ctrl != Phase.ONE_SHOT && current.alt != Phase.ONE_SHOT) {
                current
            } else {
                current.copy(
                    ctrl = if (current.ctrl == Phase.ONE_SHOT) Phase.OFF else current.ctrl,
                    alt = if (current.alt == Phase.ONE_SHOT) Phase.OFF else current.alt,
                )
            }
        }
    }

    companion object {
        const val MASK_SHIFT = 1
        const val MASK_ALT = 2
        const val MASK_CTRL = 4
    }
}
