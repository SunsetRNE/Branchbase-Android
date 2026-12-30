package com.branchbase.terminal

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                // targetSdk 35 起系统强制全面屏，内容自己让出状态栏 / 导航栏 / 输入法
                // （真机首板：顶栏小卡压在状态栏时钟上）。
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            val exitCode = session?.exitCode?.collectAsState()?.value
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
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 24.dp),
                    typeface = TerminalTypeface.monospace,
                    keyboardEnabled = true,
                    showSoftKeyboard = true,
                )
            }
        }
    }
}
