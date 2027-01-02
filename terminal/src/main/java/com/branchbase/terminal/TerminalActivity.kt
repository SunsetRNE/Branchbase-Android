package com.branchbase.terminal

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.branchbase.uikit.PageHeaderCards
import com.branchbase.uikit.theme.BranchbaseTheme
import com.branchbase.uikit.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.connectbot.terminal.Terminal

/** 终端上方留给第 0 行起点手柄的高度；留白里的触摸按 [TerminalStripForward] 转发给网格。 */
private val TerminalTopInset = 24.dp

/** 顶栏副标题给路径标签的列数（竖屏小卡里大约放得下这么多）。 */
private const val TopBarBudget = 28

/**
 * 终端页：全屏盖在首页之上（独立页面，不进 App 的页栈）。
 *
 * `exported=false`，由 `:app` 按类名启动（`HomeScreen` 的 `openTerminal`）——
 * 壳在编译期不依赖本模块，正式版不带本模块时那段入口代码照样编得过。
 *
 * 会话归 [TerminalSessionManager] 所有，**不随页面生灭**：页面只是挂上去看，关掉后会话继续跑
 * （前台服务保活、通知里可见），再打开时接回最近一条活着的会话。
 */
class TerminalActivity : ComponentActivity() {

    /** Intent 指定的会话；[NO_SESSION] = 没指定。 */
    private val requestedSessionId = mutableStateOf(NO_SESSION)

    /** 终端顶部留白的位置（窗口坐标）；终端不在页面上时为 `null`。布局时由组合写入、主线程读。 */
    private var stripForward: TerminalStripForward? = null

    /** 正在进行的那根手指是不是从留白里起手的（是的话纵坐标要夹到网格顶边）。 */
    private var forwarding = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedSessionId.value = intent.sessionId()
        // 真机验证用：可调试的包里可以让空闲自动结束提前（例如 1 分钟），正式包忽略这个键。
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            intent.getLongExtra(EXTRA_IDLE_TIMEOUT_MS, 0L).takeIf { it > 0 }
                ?.let { TerminalSessionManager.idleTimeoutOverrideMs = it }
        }
        setContent {
            TerminalPage(requestedSessionId.value, onClose = { finish() }, onStrip = { stripForward = it })
        }
    }

    /**
     * 落在终端顶部留白里的触摸转发给网格。
     *
     * 选区起点在第 0 行时，起点手柄的圆盘整个画在留白里，而 termlib 的触摸节点从网格顶边才开始 ——
     * 不转发的话按圆盘没有任何反应（真机复现）。几何见 [TerminalStripForward]。
     * 只动从留白里起手的那根手指的纵坐标，其余触摸原样交给系统。
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val strip = stripForward?.takeIf { it.isValid }
        if (strip == null) {
            forwarding = false
            return super.dispatchTouchEvent(ev)
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> forwarding = strip.contains(ev.x, ev.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!forwarding) return super.dispatchTouchEvent(ev)
                forwarding = false
                return dispatchClamped(ev, strip)
            }
        }
        if (!forwarding) return super.dispatchTouchEvent(ev)
        return dispatchClamped(ev, strip)
    }

    /**
     * 同一根手指的坐标副本：第一根手指的纵坐标夹到网格顶边。
     *
     * 单指时直接造一个不带历史点的事件（历史点没法跟着换算，`setHistorySize` 又不是公开 API）；
     * 多指时复制原事件再改第一根手指的位置，别的手指不动。
     */
    private fun MotionEvent.clampedTo(strip: TerminalStripForward): MotionEvent {
        val y = strip.mapY(getY(0))
        return if (pointerCount == 1) {
            MotionEvent.obtain(downTime, eventTime, action, getX(0), y, metaState)
        } else {
            MotionEvent.obtain(this).apply { setLocation(getX(0), y) }
        }
    }

    /** 把一根从留白里起手的手指交给系统处理（坐标夹到网格顶边），处理完回收副本。 */
    private fun dispatchClamped(ev: MotionEvent, strip: TerminalStripForward): Boolean {
        val mapped = ev.clampedTo(strip)
        return try {
            super.dispatchTouchEvent(mapped)
        } finally {
            mapped.recycle()
        }
    }

    override fun onPause() {
        forwarding = false
        super.onPause()
    }

    /** 页面已在栈顶时又收到打开请求（点通知）：切到指定会话。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedSessionId.value = intent.sessionId()
    }

    private fun Intent.sessionId(): Long = getLongExtra(EXTRA_SESSION_ID, NO_SESSION)

    companion object {
        /** 要切到哪条会话（`long`）。壳侧（任务页）用同名常量传进来，见 `TerminalContractTest`。 */
        const val EXTRA_SESSION_ID = "com.branchbase.terminal.extra.SESSION_ID"

        /** 空闲多久自动结束（毫秒）；只在可调试的包里生效。 */
        const val EXTRA_IDLE_TIMEOUT_MS = "com.branchbase.terminal.extra.IDLE_TIMEOUT_MS"

        const val NO_SESSION = -1L
    }
}

/**
 * 页面：顶栏（统一浮层小卡 + 会话入口）+ 终端画布。
 *
 * 终端页恒为深色底，所以顶栏固定用深色主题包装（`ThemeMode.DARK`），不跟随 App 的深浅设置 ——
 * 浅色小卡浮在黑底上会像一块补丁。
 */
@Composable
private fun TerminalPage(requestedSessionId: Long, onClose: () -> Unit, onStrip: (TerminalStripForward?) -> Unit) {
    val context = LocalContext.current
    val states by TerminalSessionManager.sessions.collectAsState()
    // 首帧先挂上已有的会话；没有再由下面的副作用新建 —— 组合里不做 fork 这类 IO。
    var currentId by remember { mutableStateOf(TerminalSessionManager.mostRecentLive()?.id ?: TerminalActivity.NO_SESSION) }
    var failure by remember { mutableStateOf<String?>(null) }
    var pendingEnd by remember { mutableStateOf<TerminalSession?>(null) }
    var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
    var showRationale by remember { mutableStateOf(false) }

    val create: () -> Unit = {
        runCatching { TerminalSessionManager.create(context) }
            .onSuccess {
                currentId = it.id
                failure = null
            }
            .onFailure { error ->
                failure = if (error is TerminalSessionLimitException) {
                    context.getString(R.string.terminal_session_limit, error.limit)
                } else {
                    Log.e(TAG, "终端会话启动失败", error)
                    context.getString(R.string.terminal_start_failed, error.message ?: error.javaClass.simpleName)
                }
            }
    }

    // 打开页面 / 收到新 Intent：指定的会话在就用它；没指定或已不在，就接最近一条活着的；都没有就新建。
    LaunchedEffect(requestedSessionId) {
        val existing = TerminalSessionManager.find(requestedSessionId) ?: TerminalSessionManager.mostRecentLive()
        if (existing != null) currentId = existing.id else create()
    }

    // 当前会话不在表里（面板里「移除」、已结束的会话超过保留条数被收掉，或页面刚开还没指定）：
    // 退到最近一条还活着的，没有活的就退到最近一条已结束的，都没有才显示空态。
    //
    // 纯推导、不回写状态：第一版用副作用回写 `currentId`，而副作用里读到的是**组合当时**的会话表
    // （新建会话的那一帧还是空的），把刚建好的会话编号又清成「没有」，页面一直黑着（真机首板）。
    val current = states.firstOrNull { it.id == currentId }
        ?: states.lastOrNull { it.isLive }
        ?: states.lastOrNull()
    val session = current?.session

    // 活着的会话：副标题是它此刻所在的目录（与终端提示符同一套缩写规则，见 [TerminalPathPrompt]）。
    val home = remember(context) { File(context.filesDir, "home").path }
    val cwd by remember(session) { session?.cwd ?: MutableStateFlow<String?>(null) }.collectAsState()
    val location = remember(cwd, home) { cwd?.let { TerminalPathPrompt.location(it, home, TopBarBudget).text } }

    // 通知权限（API 33+）：第一次打开终端时问一次；拒绝过就不再问，浮窗里留「开启通知」。
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        // 会话起来时还没有权限、通知没发出去：授权后立刻让服务补发。
        if (granted) refreshNotifications(context)
    }
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        // 回到前台时刷新（用户可能刚从系统设置里把通知打开）。
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val allowed = canPostNotifications(context)
                if (allowed && !notificationsAllowed) refreshNotifications(context)
                notificationsAllowed = allowed
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        if (!notificationsAllowed && !rationaleDismissed(context)) showRationale = true
    }

    BranchbaseTheme(mode = ThemeMode.DARK) {
        val view = LocalView.current
        val density = LocalDensity.current
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        // 悬浮的软键盘不给窗口留输入法边距（底部为 0）；停靠的会留。
        val floating = landscape && WindowInsets.ime.getBottom(LocalDensity.current) == 0
        // termlib 在首次组合时把 modifierManager 存进它的键盘处理里，之后不再换 ——
        // 所以这里必须是稳定的实例（按会话记住）。
        val sticky = remember(session) { StickyModifiers() }
        val modifierManager = remember(sticky) { StickyModifierManager(sticky) }
        val end = current?.end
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
                        failure != null -> failure
                        end != null -> terminalEndText(context, end)
                        else -> location
                    },
                    onBack = onClose,
                    backLabel = stringResource(R.string.terminal_close),
                    actions = {
                        SessionEntry(
                            sessions = states,
                            currentId = current?.id ?: currentId,
                            onPick = {
                                currentId = it
                                failure = null
                            },
                            onCreate = create,
                            onEnd = { pendingEnd = it },
                            onRemove = { TerminalSessionManager.remove(it) },
                            notificationsAllowed = notificationsAllowed,
                            onEnableNotifications = { openNotificationSettings(context) },
                        )
                    },
                )
                if (session != null) {
                    // 换会话要整棵子树重建：termlib 的隐形输入视图（AndroidView）只在首次组合时创建，
                    // 不跟着模拟器换；不重建的话切换后敲的字会进上一条会话。
                    key(session.id) {
                        Terminal(
                            terminalEmulator = session.emulator,
                            // 上方留 24dp：选中第 0 行时「起点手柄」画在这一行之上（24dp 的白点），
                            // 不留的话它会压到顶栏小卡上（真机首板）。
                            // 裁剪放在留白之外：终端区被压到 0 高时（横屏把软键盘停靠后，这台机的键盘占了八成高度）
                            // 模拟器仍会往下画，文字会漏到按键行和键盘底下；手柄画在留白里，照常可见。
                            // 留白里的触摸转发给网格（见 [TerminalStripForward] 与本类的 dispatchTouchEvent）。
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clipToBounds()
                                .onGloballyPositioned { coords ->
                                    val origin = coords.positionInWindow()
                                    onStrip(
                                        TerminalStripForward(
                                            left = origin.x,
                                            right = origin.x + coords.size.width,
                                            top = origin.y,
                                            bottom = origin.y + with(density) { TerminalTopInset.toPx() },
                                        ),
                                    )
                                }
                                .padding(top = TerminalTopInset),
                            typeface = TerminalTypeface.monospace,
                            keyboardEnabled = true,
                            showSoftKeyboard = true,
                            modifierManager = modifierManager,
                            // termlib 点终端只把焦点还回去、不叫键盘：被收起之后点终端叫不回来，这里显式叫一次。
                            onTerminalTap = { showSoftKeyboard(view) },
                        )
                        DisposableEffect(Unit) { onDispose { onStrip(null) } }
                        if (floating) {
                            // 悬浮面板默认贴在终端区左下角：给它留出高度，终端内容不被盖住。
                            Spacer(Modifier.height(FloatingKeyPanelHeight))
                        } else {
                            // 软键盘没有的键；shell 退出后整行变灰（没有地方可发了）。
                            TerminalKeyRow(session = session, sticky = sticky, enabled = end == null, floating = false)
                        }
                    }
                } else if (currentId != TerminalActivity.NO_SESSION && failure == null) {
                    // 当前会话被移除、也没有别的会话了。
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.terminal_session_empty),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = create) {
                                Text(stringResource(R.string.terminal_session_new))
                            }
                        }
                    }
                } else {
                    // 正在新建，或启动失败（原因在副标题里）：留黑，不画空态。
                    Spacer(Modifier.weight(1f))
                }
            }
            if (session != null && floating) {
                TerminalKeyRow(
                    session = session,
                    sticky = sticky,
                    enabled = end == null,
                    floating = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        pendingEnd?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingEnd = null },
                title = { Text(stringResource(R.string.terminal_session_end_confirm_title)) },
                text = { Text(stringResource(R.string.terminal_session_end_confirm_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            TerminalSessionManager.finish(target)
                            pendingEnd = null
                        },
                    ) { Text(stringResource(R.string.terminal_session_end), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingEnd = null }) {
                        Text(stringResource(R.string.terminal_action_cancel))
                    }
                },
            )
        }

        if (showRationale) {
            AlertDialog(
                onDismissRequest = { dismissRationale(context); showRationale = false },
                title = { Text(stringResource(R.string.terminal_notification_permission_title)) },
                text = { Text(stringResource(R.string.terminal_notification_permission_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRationale = false
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                    ) { Text(stringResource(R.string.terminal_notification_permission_allow)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            dismissRationale(context)
                            showRationale = false
                        },
                    ) { Text(stringResource(R.string.terminal_notification_permission_later)) }
                },
            )
        }
    }
}

private const val TAG = "Terminal"

/** 模块私有的落盘处（与悬浮按键面板的位置同一个文件）。 */
private const val PREFS = "terminal"
private const val PREF_RATIONALE_DISMISSED = "notification_rationale_dismissed"

/** API 33+ 通知要运行时权限；更早的系统不需要。 */
private fun canPostNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

private fun rationaleDismissed(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_RATIONALE_DISMISSED, false)

private fun dismissRationale(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putBoolean(PREF_RATIONALE_DISMISSED, true)
        .apply()
}

/** 通知权限刚到手：让服务按会话表把通知补发出去。页面在前台，拉不起来只记一条日志。 */
private fun refreshNotifications(context: Context) {
    runCatching { TerminalService.refresh(context) }
        .onFailure { Log.w(TAG, "补发终端通知失败：${it.javaClass.simpleName}") }
}

/** 打开本应用的通知设置（浮窗里的「开启通知」）。 */
private fun openNotificationSettings(context: Context) {    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Log.w(TAG, "打开通知设置失败：${it.javaClass.simpleName}") }
}
