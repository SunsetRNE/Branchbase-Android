package com.branchbase.terminal

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.terminal.ModifierManager
import org.connectbot.terminal.TerminalEmulator

/**
 * 额外按键行：软键盘没有的键（Esc / Tab / Ctrl / Alt / 方向 / Home / End / PgUp / PgDn / 几个符号）。
 *
 * 贴在终端下方、软键盘上方。shell 已退出时整行变灰、不响应。两种形态：
 *
 * - **贴底**（[floating] 为假）：竖屏两行八键铺满；横屏而软键盘停靠时纵向只剩一条缝，排成一行十六键；
 * - **悬浮面板**（[floating] 为真）：横屏而软键盘悬浮时。悬浮键盘不占窗口边距，位置还能随手拖、随手缩，
 *   应用拿不到它的边界（公开 API 只给「停靠时占了多高」），任何固定位置都可能被它盖住 ——
 *   所以按键行也做成能拖的：左侧一个把手，默认在左下角（这台机悬浮键盘默认在右侧），拖到哪儿算哪儿，位置记住。
 *
 * 键的按压与重复在 [ExtraKeyButton] 里自己认手势：
 * - 功能键 / 字符键：**按下就发**；按住 400 ms 后每 50 ms 重复一次（按住 ↑ 连续翻历史）；
 * - 修饰键：点一下生效一次、长按锁定（[StickyModifiers]）。
 *
 * 这一行的键不抢焦点（没有 `focusable`），所以点它不会把软键盘收起来。
 */
@Composable
internal fun TerminalKeyRow(
    session: TerminalSession,
    sticky: StickyModifiers,
    enabled: Boolean,
    floating: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by sticky.state.collectAsState()
    val host = LocalView.current
    val haptics = LocalHapticFeedback.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sender = remember(session, sticky) { ExtraKeySender(session.emulator, sticky) }
    if (floating) {
        FloatingKeyPanel(state, enabled, sender, host, haptics, sticky, modifier)
        return
    }
    val rows = if (landscape) ExtraKeys.SINGLE_ROW else ExtraKeys.TWO_ROWS
    Column(
        modifier
            .fillMaxWidth()
            .background(KeyRowBackground)
            // 最左 / 最右两枚键贴着屏幕边缘：从它们上面起手横滑会被系统当成「返回」手势，
            // 键已经发出去了、页面也关了。把这行从系统手势区里排出去。
            .systemGestureExclusion()
            .padding(KeyGap),
    ) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    KeyButton(key, state, enabled, sender, host, haptics, sticky, Modifier.weight(1f).height(KeyHeight))
                }
            }
        }
    }
}

/**
 * 横屏悬浮键盘时的按键面板：两行八键、靠左、占宽度的 [CompactRowFraction]，带一个拖动把手。
 *
 * [modifier] 要是铺满可用区域的容器（页面把它盖在终端区上面）。面板锚在容器左下角，
 * 偏移量按「可用范围里的比例」记进 [PrefsName]（换屏幕尺寸、开关输入法都还落在界内）。
 */
@Composable
private fun FloatingKeyPanel(
    state: StickyModifiers.State,
    enabled: Boolean,
    sender: ExtraKeySender,
    host: View,
    haptics: HapticFeedback,
    sticky: StickyModifiers,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val prefs = remember(host.context) { host.context.getSharedPreferences(PrefsName, Context.MODE_PRIVATE) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val panelWidth = maxWidth * CompactRowFraction
        val maxX = with(density) { (maxWidth - panelWidth).coerceAtLeast(0.dp).toPx() }
        val maxY = with(density) { (maxHeight - FloatingKeyPanelHeight).coerceAtLeast(0.dp).toPx() }
        // x 向右为正、y 向上为负（锚在左下角）。
        var offset by remember {
            mutableStateOf(Offset(prefs.getFloat(PrefPanelX, 0f) * maxX, -prefs.getFloat(PrefPanelY, 0f) * maxY))
        }
        fun clamp(candidate: Offset): Offset =
            Offset(candidate.x.coerceIn(0f, maxX), candidate.y.coerceIn(-maxY, 0f))

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .offset { clamp(offset).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                .width(panelWidth)
                .height(FloatingKeyPanelHeight)
                .background(KeyRowBackground)
                .systemGestureExclusion()
                .padding(KeyGap),
        ) {
            ExtraKeys.TWO_ROWS.forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    DragHandle(
                        modifier = Modifier.width(HandleWidth).height(KeyHeight),
                        onDrag = { delta -> offset = clamp(offset + delta) },
                        onDragEnd = {
                            val settled = clamp(offset)
                            prefs.edit()
                                .putFloat(PrefPanelX, if (maxX > 0f) settled.x / maxX else 0f)
                                .putFloat(PrefPanelY, if (maxY > 0f) -settled.y / maxY else 0f)
                                .apply()
                        },
                    )
                    row.forEach { key ->
                        KeyButton(key, state, enabled, sender, host, haptics, sticky, Modifier.weight(1f).height(KeyHeight))
                    }
                }
            }
        }
    }
}

/** 拖动把手：两列三点。按住拖；按下不动不会发键。 */
@Composable
private fun DragHandle(modifier: Modifier, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit) {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val description = stringResource(R.string.terminal_key_row_handle)
    Box(
        modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { currentOnDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount)
                    },
                )
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(HandleDotsWidth, HandleDotsHeight)) {
            val radius = HandleDotRadius.toPx()
            val stepX = size.width - radius * 2
            val stepY = (size.height - radius * 2) / 2
            repeat(3) { row ->
                repeat(2) { column ->
                    drawCircle(KeyText, radius, Offset(radius + column * stepX, radius + row * stepY))
                }
            }
        }
    }
}

@Composable
private fun RowScope.KeyButton(
    key: ExtraKey,
    state: StickyModifiers.State,
    enabled: Boolean,
    sender: ExtraKeySender,
    host: View,
    haptics: HapticFeedback,
    sticky: StickyModifiers,
    modifier: Modifier,
) {
    val stickyModifier = key.modifier
    ExtraKeyButton(
        key = key,
        phase = stickyModifier?.let(state::phase) ?: StickyModifiers.Phase.OFF,
        enabled = enabled,
        modifier = modifier,
        onKeyDown = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            sender.press(key, host)
        },
        onKeyRepeat = { sender.press(key, host) },
        onModifierTap = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            stickyModifier?.let(sticky::tap)
        },
        onModifierLongPress = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            stickyModifier?.let(sticky::longPress)
        },
    )
}

@Composable
private fun ExtraKeyButton(
    key: ExtraKey,
    phase: StickyModifiers.Phase,
    enabled: Boolean,
    modifier: Modifier,
    onKeyDown: () -> Unit,
    onKeyRepeat: () -> Unit,
    onModifierTap: () -> Unit,
    onModifierLongPress: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    // 手势协程只在 pointerInput 的键（key / enabled）变了才重启，捕获的回调用「最新的」那份。
    val currentKeyDown by rememberUpdatedState(onKeyDown)
    val currentKeyRepeat by rememberUpdatedState(onKeyRepeat)
    val currentModifierTap by rememberUpdatedState(onModifierTap)
    val currentModifierLongPress by rememberUpdatedState(onModifierLongPress)
    val scheme = MaterialTheme.colorScheme
    val background = when {
        !enabled -> KeyBackground
        pressed -> KeyBackgroundPressed
        phase == StickyModifiers.Phase.LOCKED -> scheme.primary
        phase == StickyModifiers.Phase.ONE_SHOT -> scheme.primaryContainer
        else -> KeyBackground
    }
    val foreground = when {
        !enabled -> KeyTextDisabled
        phase == StickyModifiers.Phase.LOCKED -> scheme.onPrimary
        phase == StickyModifiers.Phase.ONE_SHOT -> scheme.onPrimaryContainer
        else -> KeyText
    }
    Box(
        modifier = modifier
            .padding(KeyGap)
            .clip(RoundedCornerShape(KeyCorner))
            .background(background)
            .pointerInput(key, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    pressed = true
                    try {
                        if (key.modifier != null) {
                            when (awaitRelease(LongPressMillis)) {
                                Release.RELEASED -> currentModifierTap()
                                Release.TIMEOUT -> currentModifierLongPress()
                                // 手势被系统或父级收走了：什么都不做，不能当成点了一下。
                                Release.CANCELLED -> Unit
                            }
                        } else {
                            currentKeyDown()
                            if (awaitRelease(RepeatDelayMillis) == Release.TIMEOUT) {
                                while (awaitRelease(RepeatIntervalMillis) == Release.TIMEOUT) {
                                    currentKeyRepeat()
                                }
                            }
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = key.label
                onClick {
                    if (enabled) {
                        if (key.modifier != null) currentModifierTap() else currentKeyDown()
                    }
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = key.label,
            color = foreground,
            fontSize = KeyFontSize,
            fontFamily = KeyFontFamily,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** 等手指抬起（或手势被取消），最多等 [timeoutMillis]。 */
private enum class Release { RELEASED, CANCELLED, TIMEOUT }

private suspend fun AwaitPointerEventScope.awaitRelease(timeoutMillis: Long): Release {
    var outcome: Release? = null
    withTimeoutOrNull(timeoutMillis) {
        outcome = if (waitForUpOrCancellation() != null) Release.RELEASED else Release.CANCELLED
    }
    return outcome ?: Release.TIMEOUT
}

/**
 * 把按键行上的一枚键变成「一次按键」。
 *
 * ## 主路径：合成一个 `KeyEvent` 交给 termlib 自己的键盘处理
 *
 * termlib 的按键处理（`KeyboardHandler`）除了发字节，还管两件事：选区激活时方向键移选区、
 * 发完键把视口滚回底部（回滚看历史时按 ↑，屏幕得跟着回到最新一行）。按键行直接往模拟器发字节就绕过了这两件事。
 * 所以主路径是在视图树里找到 termlib 那个隐形的输入视图（`ImeInputView`），给它投一个 `KeyEvent` ——
 * 与外接键盘走同一条路。粘滞修饰位由 [StickyModifierManager] 提供，发完键它自己清「只生效一次」的。
 *
 * **不靠焦点找它**：横屏（悬浮键盘）时那个视图没有 Android 焦点（输入法仍由它服务，软键盘照样能敲），
 * 按「谁有焦点」去找会扑空、退到兜底。视图树里只有它一个 `AndroidView`，按类名找是确定的。
 *
 * ## 兜底：直接往模拟器发
 *
 * 视图树里找不到它（termlib 换了类名）或事件没人接时，直接 `dispatchKey` / `dispatchCharacter`。
 * 兜底不认选区：选区激活时方向键会直接发给 shell。
 */
internal class ExtraKeySender(
    private val emulator: TerminalEmulator,
    private val sticky: StickyModifiers,
) {

    /** [key] 是修饰键时什么都不做（它只改粘滞状态）。 */
    fun press(key: ExtraKey, host: View) {
        if (key.modifier != null) return
        val now = SystemClock.uptimeMillis()
        val event = if (key.char != null) {
            // 字符键：`| ` 与 `~` 的 KEYCODE 不在公开 SDK 里，所以字符键不走 keyCode，
            // 走「一批字符」的 ACTION_MULTIPLE 事件 —— termlib 的键盘处理认它的 characters。
            KeyEvent(now, key.char.toString(), KeyCharacterMap.VIRTUAL_KEYBOARD, 0)
        } else {
            KeyEvent(now, now, KeyEvent.ACTION_DOWN, key.androidKeyCode, 0, 0)
        }
        val handled = host.findTermlibImeView()?.dispatchKeyEvent(event) == true
        if (!handled) sendDirect(key)
    }

    private fun sendDirect(key: ExtraKey) {
        Log.d(TAG, "按键行兜底直发：${key.name}")
        val mask = sticky.state.value.mask()
        val char = key.char
        if (char != null) {
            emulator.dispatchCharacter(mask, char.code)
        } else {
            emulator.dispatchKey(mask, key.vtermKey)
        }
        sticky.clearTransients()
    }

    private companion object {
        const val TAG = "Terminal"
    }
}

/**
 * 把软键盘叫出来（点按终端时用）。
 *
 * termlib 在点按终端时只把焦点给回隐形输入视图，不会叫键盘 —— 键盘被用户明确收起过之后（返回手势、键盘上的收起键），
 * 焦点变化不会让它自己弹回来。点终端就应当能叫回来，所以这里显式叫一次（与 termlib 自己启动时同款）。
 */
@Suppress("DEPRECATION")
internal fun showSoftKeyboard(host: View) {
    val ime = host.findTermlibImeView() ?: return
    val manager = host.context.getSystemService(InputMethodManager::class.java) ?: return
    if (ime.requestFocus()) {
        manager.showSoftInput(ime, InputMethodManager.SHOW_FORCED)
    }
}

/** termlib 的 `ImeInputView` 是 internal，编译期拿不到它的类型，只能按类名认。 */
private const val TermlibImeView = "org.connectbot.terminal.ImeInputView"

private fun View.findTermlibImeView(): View? {
    if (javaClass.name == TermlibImeView) return this
    if (this is ViewGroup) {
        for (index in 0 until childCount) {
            getChildAt(index).findTermlibImeView()?.let { return it }
        }
    }
    return null
}

/**
 * 把 [StickyModifiers] 接到 termlib 的 `Terminal(modifierManager = …)` 上：
 * 软键盘与外接键盘的每一次按键都会读它、按它发的修饰位发字节。
 */
internal class StickyModifierManager(private val sticky: StickyModifiers) : ModifierManager {
    override fun isCtrlActive(): Boolean = sticky.state.value.isActive(StickyModifier.CTRL)
    override fun isAltActive(): Boolean = sticky.state.value.isActive(StickyModifier.ALT)
    override fun isShiftActive(): Boolean = false
    override fun clearTransients() = sticky.clearTransients()
}

// 终端页恒为深色底，这一行用深色色板的中性色（画布 / 描边 / 次要文字 / 禁用），强调色取主题的 primary。

private val KeyRowBackground = Color(0xFF0D1117)
private val KeyBackground = Color(0xFF21262D)
private val KeyBackgroundPressed = Color(0xFF484F58)
private val KeyText = Color(0xFFC9D1D9)
private val KeyTextDisabled = Color(0xFF484F58)

private val KeyHeight = 40.dp
private val KeyGap = 2.dp
private val KeyCorner = 6.dp
private val KeyFontSize = 13.sp

/** 悬浮面板的高度：两行各 [KeyHeight]，加三条 [KeyGap]。页面在终端区下面给它留这么高的一条。 */
internal val FloatingKeyPanelHeight = KeyHeight * 2 + KeyGap * 3

/** 横屏悬浮面板占宽度的比例（靠左；这台机悬浮键盘默认占右侧四成）。 */
private const val CompactRowFraction = 0.57f

private val HandleWidth = 26.dp
private val HandleDotsWidth = 9.dp
private val HandleDotsHeight = 21.dp
private val HandleDotRadius = 1.5.dp

/** 悬浮面板位置的落盘处（模块私有）。 */
private const val PrefsName = "terminal"
private const val PrefPanelX = "key_panel_x"
private const val PrefPanelY = "key_panel_y"

private val KeyFontFamily: FontFamily by lazy { FontFamily(TerminalTypeface.monospace) }

private const val LongPressMillis = 400L
private const val RepeatDelayMillis = 400L
private const val RepeatIntervalMillis = 50L
