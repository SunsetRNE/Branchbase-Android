package com.branchbase.terminal

import android.view.KeyEvent
import org.connectbot.terminal.VTermKey

/**
 * 额外按键行上的键（纯数据，不碰界面）。
 *
 * ## 为什么软键盘之外还要一行键
 *
 * 软键盘只有字符：停不掉命令（Ctrl-C）、用不了补全（Tab）、调不出历史（↑）、退不出程序（Ctrl-D）。
 * 这行键补的就是这些。
 *
 * ## 一枚键怎么变成「一次按键」
 *
 * 三种键，各走各的（落在 [ExtraKeySender] 里）：
 * - **功能键**（Esc / Tab / 方向 / Home / End / PgUp / PgDn）：[androidKeyCode] 合成 `KeyEvent`，
 *   [vtermKey]（libvterm 的键码）是兜底路径直接发给模拟器用的 —— 由模拟器按当前的终端模式
 *   （DECCKM 之类）生成字节，不自己拼转义序列；
 * - **字符键**（`-` `/` `|` `~`）：[char]。**不带 keyCode**：`|` 与 `~` 的 KEYCODE（124 / 49）是隐藏常量、
 *   不在公开 SDK 里（编译期就找不到），所以四个字符键统一走「一批字符」的 `KeyEvent`；
 * - **修饰键**（Ctrl / Alt）：[modifier]，不发字节，只改粘滞状态（见 [StickyModifiers]）。
 */
enum class ExtraKey(
    val label: String,
    /** 功能键的 Android keyCode（合成 `KeyEvent` 用）；字符键与修饰键是 [KeyEvent.KEYCODE_UNKNOWN]。 */
    val androidKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    val vtermKey: Int = NO_VTERM_KEY,
    val char: Char? = null,
    val modifier: StickyModifier? = null,
) {
    ESC("Esc", KeyEvent.KEYCODE_ESCAPE, vtermKey = VTermKey.ESCAPE),
    TAB("Tab", KeyEvent.KEYCODE_TAB, vtermKey = VTermKey.TAB),
    CTRL("Ctrl", modifier = StickyModifier.CTRL),
    ALT("Alt", modifier = StickyModifier.ALT),
    MINUS("-", char = '-'),
    SLASH("/", char = '/'),
    PIPE("|", char = '|'),
    TILDE("~", char = '~'),
    HOME("Home", KeyEvent.KEYCODE_MOVE_HOME, vtermKey = VTermKey.HOME),
    END("End", KeyEvent.KEYCODE_MOVE_END, vtermKey = VTermKey.END),
    PAGE_UP("PgUp", KeyEvent.KEYCODE_PAGE_UP, vtermKey = VTermKey.PAGEUP),
    PAGE_DOWN("PgDn", KeyEvent.KEYCODE_PAGE_DOWN, vtermKey = VTermKey.PAGEDOWN),
    UP("↑", KeyEvent.KEYCODE_DPAD_UP, vtermKey = VTermKey.UP),
    DOWN("↓", KeyEvent.KEYCODE_DPAD_DOWN, vtermKey = VTermKey.DOWN),
    LEFT("←", KeyEvent.KEYCODE_DPAD_LEFT, vtermKey = VTermKey.LEFT),
    RIGHT("→", KeyEvent.KEYCODE_DPAD_RIGHT, vtermKey = VTermKey.RIGHT),
    ;

    companion object {
        /** 不是功能键（字符键 / 修饰键）的 [vtermKey]。 */
        const val NO_VTERM_KEY = -1
    }
}

/**
 * 按键行的排布（纯数据）。什么时候用哪一套见 `TerminalKeyRow`。
 *
 * 方向键在两行里排成倒 T：`↑` 在 `↓` 正上方，`←` `→` 夹着 `↓` —— 盲按不会按错。
 */
object ExtraKeys {

    /** 两行各八键：竖屏；横屏而软键盘悬浮时也用它（靠左限宽）。 */
    val TWO_ROWS: List<List<ExtraKey>> = listOf(
        listOf(ExtraKey.ESC, ExtraKey.TAB, ExtraKey.CTRL, ExtraKey.ALT, ExtraKey.HOME, ExtraKey.UP, ExtraKey.END, ExtraKey.PAGE_UP),
        listOf(ExtraKey.MINUS, ExtraKey.SLASH, ExtraKey.PIPE, ExtraKey.TILDE, ExtraKey.LEFT, ExtraKey.DOWN, ExtraKey.RIGHT, ExtraKey.PAGE_DOWN),
    )

    /** 一行十六键：横屏而软键盘停靠时（纵向只剩一条缝）。 */
    val SINGLE_ROW: List<List<ExtraKey>> = listOf(TWO_ROWS.flatten())
}
