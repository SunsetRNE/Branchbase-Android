package com.branchbase.terminal

import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.branchbase.uikit.PageHeaderCards
import com.branchbase.uikit.theme.BranchbaseTheme
import com.branchbase.uikit.theme.ThemeMode
import org.connectbot.terminal.Terminal

/**
 * 终端页：全屏盖在首页之上（独立页面，不进 App 的页栈）。
 *
 * `exported=false`，由 `:app` 按类名启动（`HomeScreen` 的 `openTerminal`）——
 * 壳在编译期不依赖本模块，正式版不带本模块时那段入口代码照样编得过。
 *
 * 会话随页面生灭：`onCreate` 起 shell，`onDestroy` 结束它（本批没有后台常驻）。
 */
class TerminalActivity : ComponentActivity() {

    private var session: TerminalSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val started = runCatching { TerminalSession.start(this) }
            .onFailure { Log.e("Terminal", "终端会话启动失败", it) }
        session = started.getOrNull()
        val startError = started.exceptionOrNull()
        setContent {
            TerminalPage(
                session = session,
                startError = startError?.message ?: startError?.javaClass?.simpleName,
                onClose = { finish() },
            )
        }
    }

    override fun onDestroy() {
        session?.finish()
        session = null
        super.onDestroy()
    }
}

/**
 * 页面：顶栏（统一浮层小卡）+ 终端画布。
 *
 * 终端页恒为深色底，所以顶栏固定用深色主题包装（`ThemeMode.DARK`），不跟随 App 的深浅设置 ——
 * 浅色小卡浮在黑底上会像一块补丁。
 */
@Composable
private fun TerminalPage(session: TerminalSession?, startError: String?, onClose: () -> Unit) {
    BranchbaseTheme(mode = ThemeMode.DARK) {
        val view = LocalView.current
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        // 悬浮的软键盘不给窗口留输入法边距（底部为 0）；停靠的会留。
        val floating = landscape && WindowInsets.ime.getBottom(LocalDensity.current) == 0
        // termlib 在首次组合时把 modifierManager 存进它的键盘处理里，之后不再换 ——
        // 所以这里必须是稳定的实例（按会话记住）。
        val sticky = remember(session) { StickyModifiers() }
        val modifierManager = remember(sticky) { StickyModifierManager(sticky) }
        val exitCode = session?.exitCode?.collectAsState()?.value
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                // targetSdk 35 起系统强制全面屏，内容自己让出状态栏 / 导航栏 / 输入法
                // （真机首板：顶栏小卡压在状态栏时钟上）。
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(Modifier.fillMaxSize()) {
                PageHeaderCards(
                    title = stringResource(R.string.terminal_title),
                    subtitle = when {
                        startError != null -> stringResource(R.string.terminal_start_failed, startError)
                        exitCode == null -> null
                        exitCode >= 0 -> stringResource(R.string.terminal_exited, exitCode)
                        else -> stringResource(R.string.terminal_signaled, -exitCode)
                    },
                    onBack = onClose,
                    backLabel = stringResource(R.string.terminal_close),
                )
                if (session != null) {
                    Terminal(
                        terminalEmulator = session.emulator,
                        // 上方留 24dp：选中第 0 行时「起点手柄」画在这一行之上（24dp 的白点），
                        // 不留的话它会压到顶栏小卡上（真机首板）。
                        // 裁剪放在留白之外：终端区被压到 0 高时（横屏把软键盘停靠后，这台机的键盘占了八成高度）
                        // 模拟器仍会往下画，文字会漏到按键行和键盘底下；手柄画在留白里，照常可见。
                        modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds().padding(top = 24.dp),
                        typeface = TerminalTypeface.monospace,
                        keyboardEnabled = true,
                        showSoftKeyboard = true,
                        modifierManager = modifierManager,
                        // termlib 点终端只把焦点还回去、不叫键盘：被收起之后点终端叫不回来，这里显式叫一次。
                        onTerminalTap = { showSoftKeyboard(view) },
                    )
                    if (floating) {
                        // 悬浮面板默认贴在终端区左下角：给它留出高度，终端内容不被盖住。
                        Spacer(Modifier.height(FloatingKeyPanelHeight))
                    } else {
                        // 软键盘没有的键；shell 退出后整行变灰（没有地方可发了）。
                        TerminalKeyRow(session = session, sticky = sticky, enabled = exitCode == null, floating = false)
                    }
                }
            }
            if (session != null && floating) {
                TerminalKeyRow(
                    session = session,
                    sticky = sticky,
                    enabled = exitCode == null,
                    floating = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
