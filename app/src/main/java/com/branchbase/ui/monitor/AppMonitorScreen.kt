package com.branchbase.ui.monitor

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.branchbase.BuildConfig
import com.branchbase.R
import com.branchbase.ui.log.FrameWatch
import com.branchbase.ui.log.HangWatch
import com.branchbase.ui.log.LogLevel
import com.branchbase.ui.log.LogManager
import com.branchbase.ui.log.Logger
import com.branchbase.ui.profile.SubPageHeader
import com.branchbase.ui.settings.setFrameWatchEnabled
import com.branchbase.ui.theme.Primer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * 应用监控：一页只回答「这个 App 现在健康吗」。
 *
 * 版式对应 `design/app-monitor/runtime-panel.html`（方向 D，借 dir-2 的仪器语言）：
 * 8 段通道条 → 60 秒超预算柱 + 10% 阈值 → 2×2 指针方块（数字 + sparkline + 增量）→ 事件 → 出口。
 *
 * 三条硬约束：
 * - **只在 RESUMED 采样**（退后台即停，不给 420 的「零周期唤醒」门禁添账）；
 * - 快照全部是**只读**（FrameWatch / HangWatch / LogManager 不从这里被写）；
 * - 时间序列是**面板会话数据**（60 点、离开即丢、不落盘、不新增 SettingsKeys）。
 */
@Composable
fun AppMonitorScreen(onBack: () -> Unit, onOpenLog: () -> Unit) {
    LaunchedEffect(Unit) { Logger.ui("进入应用监控面板", "Compose") }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    val columns = tileColumns(configuration.screenWidthDp, fontScale)

    var paused by remember { mutableStateOf(false) }
    var frameEnabled by remember { mutableStateOf(FrameWatch.isEnabled()) }
    var snapshot by remember { mutableStateOf(FrameWatch.snapshot()) }
    var live by remember { mutableStateOf<LiveFacts?>(null) }
    var ticks by remember { mutableIntStateOf(0) }
    var memSeries by remember { mutableStateOf(FloatArray(60)) }
    var threadSeries by remember { mutableStateOf(FloatArray(60)) }
    var errorSeries by remember { mutableStateOf(FloatArray(60)) }
    var hangSeries by remember { mutableStateOf(FloatArray(60)) }
    val events = remember { LogManager.all().filter { it.level == LogLevel.WARN || it.level == LogLevel.ERROR }.take(5) }

    LaunchedEffect(paused) {
        if (paused) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var first = true
            while (isActive) {
                snapshot = FrameWatch.snapshot()
                val facts = withContext(Dispatchers.IO) { readFacts(context) }
                live = facts
                val pssMb = facts.pssKb / 1024f
                val threads = facts.threads.toFloat()
                val errors = facts.errors.toFloat()
                val hang = if (facts.hangMs > 0) 1f else 0f
                memSeries = if (first) FloatArray(60) { pssMb } else push(memSeries, pssMb)
                threadSeries = if (first) FloatArray(60) { threads } else push(threadSeries, threads)
                errorSeries = if (first) FloatArray(60) { errors } else push(errorSeries, errors)
                hangSeries = if (first) FloatArray(60) { hang } else push(hangSeries, hang)
                first = false
                ticks++
                delay(1_000)
            }
        }
    }

    val loading = ticks == 0
    Column(
        Modifier.fillMaxSize().background(Primer.BackgroundPrimary).statusBarsPadding().navigationBarsPadding(),
    ) {
        SubPageHeader(
            title = stringResource(R.string.nav_app_monitor),
            onBack = onBack,
            trailing = {
                TextButton(onClick = { paused = !paused }) {
                    Text(
                        stringResource(if (paused) R.string.action_monitor_resume else R.string.action_monitor_pause),
                        fontSize = 12.sp,
                        color = Primer.Blue500,
                    )
                }
            },
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        ) {
            LiveRow(
                paused = paused,
                frameEnabled = frameEnabled,
                loading = loading,
            )
            ChannelStrip(snapshot.parts, frameEnabled)

            FrameCard(
                snapshot = snapshot,
                frameEnabled = frameEnabled,
                loading = loading,
                onEnableFrame = {
                    frameEnabled = true
                    setFrameWatchEnabled(context, true)
                    FrameWatch.setEnabled(true)
                },
            )

            val facts = live
            if (columns == 2) {
                Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = stringResource(R.string.label_monitor_memory),
                        value = facts?.let { formatMemoryKb(it.pssKb) } ?: "—",
                        unit = "",
                        delta = facts?.let { memDelta(it.pssKb, memSeries) },
                        deltaTone = MonitorTone.WARN,
                        series = memSeries,
                        foot = facts?.let {
                            stringResource(R.string.label_monitor_avail, formatGb(it.availBytes))
                        } ?: stringResource(R.string.state_monitor_unchecked),
                        loading = loading,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = stringResource(R.string.label_monitor_main_thread),
                        value = facts?.let { if (it.hangMs > 0) formatOneDecimal(it.hangMs / 1000.0) + " s" else stringResource(R.string.value_no_hang) } ?: "—",
                        unit = "",
                        delta = facts?.let { if (it.hangCount > 0) "${it.hangCount} 次" else "0 次" },
                        deltaTone = if ((facts?.hangCount ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        series = hangSeries,
                        foot = facts?.let {
                            stringResource(if (it.hangMs > 0) R.string.label_monitor_last_hang else R.string.label_monitor_this_process)
                        } ?: stringResource(R.string.state_monitor_unchecked),
                        loading = loading,
                        tone = if ((facts?.hangMs ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = stringResource(R.string.label_monitor_threads),
                        value = facts?.threads?.toString() ?: "—",
                        unit = "",
                        delta = facts?.let { threadDelta(it.threads, threadSeries) },
                        deltaTone = MonitorTone.OK,
                        series = threadSeries,
                        foot = stringResource(R.string.label_monitor_java_threads),
                        loading = loading,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = stringResource(R.string.label_monitor_errors),
                        value = facts?.errors?.toString() ?: "—",
                        unit = stringResource(R.string.unit_tiao),
                        delta = facts?.let { "+${it.errors}" },
                        deltaTone = if ((facts?.errors ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        series = errorSeries,
                        foot = stringResource(R.string.label_monitor_error_level),
                        loading = loading,
                        tone = if ((facts?.errors ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = stringResource(R.string.label_monitor_memory),
                        value = facts?.let { formatMemoryKb(it.pssKb) } ?: "—",
                        unit = "",
                        delta = facts?.let { memDelta(it.pssKb, memSeries) },
                        deltaTone = MonitorTone.WARN,
                        series = memSeries,
                        foot = facts?.let { stringResource(R.string.label_monitor_avail, formatGb(it.availBytes)) }
                            ?: stringResource(R.string.state_monitor_unchecked),
                        loading = loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetricTile(
                        label = stringResource(R.string.label_monitor_main_thread),
                        value = facts?.let { if (it.hangMs > 0) formatOneDecimal(it.hangMs / 1000.0) + " s" else stringResource(R.string.value_no_hang) } ?: "—",
                        unit = "",
                        delta = facts?.let { if (it.hangCount > 0) "${it.hangCount} 次" else "0 次" },
                        deltaTone = if ((facts?.hangCount ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        series = hangSeries,
                        foot = facts?.let {
                            stringResource(if (it.hangMs > 0) R.string.label_monitor_last_hang else R.string.label_monitor_this_process)
                        } ?: stringResource(R.string.state_monitor_unchecked),
                        loading = loading,
                        tone = if ((facts?.hangMs ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetricTile(
                        label = stringResource(R.string.label_monitor_threads),
                        value = facts?.threads?.toString() ?: "—",
                        unit = "",
                        delta = facts?.let { threadDelta(it.threads, threadSeries) },
                        deltaTone = MonitorTone.OK,
                        series = threadSeries,
                        foot = stringResource(R.string.label_monitor_java_threads),
                        loading = loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetricTile(
                        label = stringResource(R.string.label_monitor_errors),
                        value = facts?.errors?.toString() ?: "—",
                        unit = stringResource(R.string.unit_tiao),
                        delta = facts?.let { "+${it.errors}" },
                        deltaTone = if ((facts?.errors ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        series = errorSeries,
                        foot = stringResource(R.string.label_monitor_error_level),
                        loading = loading,
                        tone = if ((facts?.errors ?: 0) > 0) MonitorTone.BAD else MonitorTone.OK,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            EventsCard(events = events, onOpenLog = onOpenLog)
            ExitCard(
                onOpenLog = onOpenLog,
                onCopy = {
                    val digest = buildDigest(snapshot, live)
                    clipboard.setText(AnnotatedString(digest))
                    Toast.makeText(context, context.getString(R.string.toast_diagnostics_copied), Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

// ───────────────────────── 取数 ─────────────────────────

private data class LiveFacts(
    val pssKb: Long,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val availBytes: Long,
    val totalBytes: Long,
    val threads: Int,
    val errors: Int,
    val hangMs: Long,
    val hangCount: Int,
)

private fun readFacts(context: Context): LiveFacts {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    runCatching { am.getMemoryInfo(mem) }
    val dbg = Debug.MemoryInfo()
    runCatching { Debug.getMemoryInfo(dbg) }
    val runtime = Runtime.getRuntime()
    val hang = HangWatch.snapshot()
    return LiveFacts(
        pssKb = dbg.totalPss.toLong(),
        heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L),
        heapMaxMb = runtime.maxMemory() / (1024L * 1024L),
        availBytes = mem.availMem,
        totalBytes = mem.totalMem,
        threads = readThreadCount(),
        errors = runCatching { LogManager.count(LogLevel.ERROR) }.getOrDefault(0),
        hangMs = hang.lastStuckMs,
        hangCount = hang.count,
    )
}

private fun readThreadCount(): Int = runCatching {
    java.io.File("/proc/self/status").useLines { lines ->
        lines.firstOrNull { it.startsWith("Threads:") }
            ?.substringAfter(':')?.trim()?.toIntOrNull()
    }
}.getOrNull() ?: Thread.activeCount()

private fun push(series: FloatArray, value: Float): FloatArray {
    val out = FloatArray(series.size)
    System.arraycopy(series, 1, out, 0, series.size - 1)
    out[series.size - 1] = value
    return out
}

private fun memDelta(pssKb: Long, series: FloatArray): String {
    val current = pssKb / 1024f
    val base = series.firstOrNull { it > 0f } ?: current
    val rounded = (current - base).toInt()
    return if (rounded == 0) "0 MB" else (if (rounded > 0) "+" else "") + "$rounded MB"
}

private fun threadDelta(threads: Int, series: FloatArray): String {
    val base = series.firstOrNull { it > 0f } ?: threads.toFloat()
    val delta = (threads - base).toInt()
    return (if (delta > 0) "+" else "") + delta
}

private fun buildDigest(snapshot: FrameWatch.FrameSnapshot, live: LiveFacts?): String {
    val percent = overBudgetPercent(snapshot.overBudget, snapshot.frames)
    val dominantIndex = dominantPartIndex(snapshot.parts)
    val names = arrayOf("等待", "输入", "动画", "布局", "绘制", "上传", "下发", "交换")
    val dominant = if (dominantIndex >= 0) {
        names[dominantIndex] + " " + formatOneDecimal(snapshot.parts!![dominantIndex]) + "ms"
    } else {
        null
    }
    return diagnosticsDigest(
        DigestFacts(
            version = "${BuildConfig.ENGINEERING_VERSION} (${BuildConfig.STANDARD_VERSION})",
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            hz = snapshot.hz,
            percent = percent,
            worstMs = snapshot.worstMs,
            dominant = dominant,
            pssKb = live?.pssKb ?: 0L,
            heapUsedMb = live?.heapUsedMb ?: 0L,
            heapMaxMb = live?.heapMaxMb ?: 0L,
            availGb = (live?.availBytes ?: 0L) / 1024.0 / 1024.0 / 1024.0,
            totalGb = (live?.totalBytes ?: 0L) / 1024.0 / 1024.0 / 1024.0,
            threads = live?.threads ?: 0,
            hangMs = live?.hangMs ?: 0L,
            errors = live?.errors ?: 0,
            firstFrameMs = snapshot.firstFrameMs,
        ),
    )
}

// ───────────────────────── 界面 ─────────────────────────

@Composable
private fun LiveRow(paused: Boolean, frameEnabled: Boolean, loading: Boolean) {
    val dot = when {
        paused -> Primer.Gray500
        !frameEnabled -> Primer.DangerText
        loading -> Primer.WarningText
        else -> Primer.SuccessTextStrong
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(dot))
        Spacer(Modifier.width(7.dp))
        Text(
            stringResource(
                when {
                    paused -> R.string.state_monitor_paused
                    !frameEnabled -> R.string.state_monitor_off
                    loading -> R.string.state_monitor_sampling
                    else -> R.string.state_monitor_live
                },
            ),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(
                when {
                    paused -> R.string.state_monitor_paused
                    !frameEnabled -> R.string.state_monitor_off
                    loading -> R.string.state_monitor_sampling
                    else -> R.string.label_monitor_window
                },
            ),
            fontSize = 12.sp,
            color = Primer.TextTertiary,
        )
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun ChannelStrip(parts: DoubleArray?, frameEnabled: Boolean) {
    val names = stringArrayResource(R.array.monitor_stage_names)
    val max = if (parts == null) -1 else dominantPartIndex(parts)
    val maxValue = parts?.maxOrNull() ?: 0.0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .border(1.dp, Primer.Border, RoundedCornerShape(8.dp))
            .background(Primer.BackgroundSecondary, RoundedCornerShape(8.dp)),
    ) {
        names.forEachIndexed { i, name ->
            val value = parts?.getOrNull(i) ?: 0.0
            val active = frameEnabled && parts != null
            val isMax = i == max
            Column(
                Modifier.weight(1f).padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    name,
                    fontSize = 10.sp,
                    color = if (isMax && active) Primer.WarningText else Primer.TextTertiary,
                    maxLines = 1,
                )
                Text(
                    if (active) formatOneDecimal(value) else "—",
                    fontSize = 11.sp,
                    color = if (isMax && active) Primer.WarningText else Primer.TextSecondary,
                    maxLines = 1,
                )
                Box(
                    Modifier.width(18.dp).height(18.dp).padding(top = 4.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val h = if (maxValue > 0) (value / maxValue * 14.0).coerceAtLeast(2.0).toFloat() else 2f
                    Box(
                        Modifier.width(12.dp).height(h.dp)
                            .background(
                                when {
                                    !active -> Primer.Gray200
                                    isMax -> Primer.Orange500
                                    else -> Primer.Gray300
                                },
                                RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp),
                            ),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun FrameCard(
    snapshot: FrameWatch.FrameSnapshot,
    frameEnabled: Boolean,
    loading: Boolean,
    onEnableFrame: () -> Unit,
) {
    val percent = overBudgetPercent(snapshot.overBudget, snapshot.frames)
    val tone = percentTone(percent)
    val dominant = dominantPartIndex(snapshot.parts)
    val names = stringArrayResource(R.array.monitor_stage_names)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .border(1.dp, Primer.Border, RoundedCornerShape(8.dp))
            .background(Primer.BackgroundSecondary, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (!frameEnabled) {
            Text(
                stringResource(R.string.state_monitor_unchecked),
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.note_monitor_frame_off),
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                )
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = false,
                    onCheckedChange = { onEnableFrame() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Primer.Blue500),
                )
            }
        } else if (loading) {
            Box(Modifier.fillMaxWidth().height(20.dp).background(Primer.Gray100, RoundedCornerShape(4.dp)))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(64.dp).background(Primer.Gray100, RoundedCornerShape(4.dp)))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(160.dp).height(12.dp).background(Primer.Gray100, RoundedCornerShape(4.dp)))
        } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                formatPercent(percent),
                fontSize = 34.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                color = when (tone) {
                    MonitorTone.BAD -> Primer.DangerText
                    MonitorTone.WARN -> Primer.WarningText
                    MonitorTone.OK -> Primer.TextPrimary
                },
            )
            Text("%", fontSize = 15.sp, color = Primer.TextSecondary, modifier = Modifier.padding(bottom = 2.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.label_monitor_over_budget),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                modifier = Modifier.padding(bottom = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(R.string.label_monitor_threshold, 10),
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                )
                Text(
                    stringResource(
                        R.string.label_monitor_budget_hz,
                        formatOneDecimal(snapshot.hz),
                        formatOneDecimal(snapshot.budgetMs),
                    ),
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        SeriesChart(
            series = snapshot.overSeries,
            threshold = 10f,
            modifier = Modifier.fillMaxWidth().height(64.dp),
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.label_monitor_worst),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                formatOneDecimal(snapshot.worstMs) + " ms",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Primer.TextPrimary,
            )
            if (!snapshot.worstPage.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "/ ${snapshot.worstPage}",
                    fontSize = 12.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (snapshot.parts != null && dominant >= 0) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.label_monitor_parts),
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                )
                Spacer(Modifier.width(8.dp))
                Row(Modifier.weight(1f).height(6.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    snapshot.parts.forEachIndexed { i, v ->
                        Box(
                            Modifier.weight(v.toFloat().coerceAtLeast(0.5f)).fillMaxSize()
                                .background(if (i == dominant) Primer.Orange500 else Primer.Gray200),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "${names[dominant]} ${formatOneDecimal(snapshot.parts[dominant])}",
                    fontSize = 11.sp,
                    color = Primer.TextTertiary,
                    maxLines = 1,
                )
            }
        }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    unit: String,
    delta: String?,
    deltaTone: MonitorTone,
    series: FloatArray,
    foot: String,
    loading: Boolean,
    modifier: Modifier = Modifier,
    tone: MonitorTone = MonitorTone.OK,
) {
    Column(
        modifier.heightIn(min = 112.dp)
            .border(1.dp, Primer.Border, RoundedCornerShape(8.dp))
            .background(Primer.BackgroundSecondary, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, color = Primer.TextTertiary, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (delta != null) {
                Text(
                    delta,
                    fontSize = 11.sp,
                    color = when (deltaTone) {
                        MonitorTone.BAD -> Primer.DangerText
                        MonitorTone.WARN -> Primer.WarningText
                        MonitorTone.OK -> Primer.TextTertiary
                    },
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (loading) {
            Box(Modifier.width(64.dp).height(22.dp).background(Primer.Gray100, RoundedCornerShape(4.dp)))
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when (tone) {
                        MonitorTone.BAD -> Primer.DangerText
                        MonitorTone.WARN -> Primer.WarningText
                        MonitorTone.OK -> Primer.TextPrimary
                    },
                    maxLines = 1,
                )
                if (unit.isNotBlank()) {
                    Text(unit, fontSize = 12.sp, color = Primer.TextSecondary, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Sparkline(
            series = series,
            color = if (tone == MonitorTone.BAD) Primer.DangerText else Primer.Gray500,
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            foot,
            fontSize = 11.sp,
            color = Primer.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Sparkline(series: FloatArray, color: Color, modifier: Modifier) {
    val grid = Primer.Gray200
    Canvas(modifier) {
        val values = series.filter { !it.isNaN() }
        if (values.size < 2) return@Canvas
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 0f
        val span = (max - min).coerceAtLeast(0.001f)
        val w = size.width
        val h = size.height
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * (w / (values.size - 1))
            val y = h - 2.dp.toPx() - ((v - min) / span) * (h - 4.dp.toPx())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()))
        // 基线：让「零」有参照，不然平线看起来像没有数据
        drawLine(grid, androidx.compose.ui.geometry.Offset(0f, h - 1.dp.toPx()), androidx.compose.ui.geometry.Offset(w, h - 1.dp.toPx()), strokeWidth = 1.dp.toPx())
    }
}

@Composable
private fun SeriesChart(series: FloatArray, threshold: Float, modifier: Modifier) {
    val normal = Primer.Gray300
    val over = Primer.DangerText
    val warning = Primer.Orange500
    val grid = Primer.Border
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val max = maxOf(threshold * 2f, series.maxOrNull() ?: 0f, 1f)
        val barW = w / series.size
        drawLine(grid, androidx.compose.ui.geometry.Offset(0f, h - 1f), androidx.compose.ui.geometry.Offset(w, h - 1f), 1.dp.toPx())
        val lineY = h - (threshold / max) * (h - 6.dp.toPx())
        series.forEachIndexed { i, v ->
            val bh = if (v <= 0f) 0f else (v / max) * (h - 6.dp.toPx())
            if (bh > 0f) {
                drawRect(
                    color = when {
                        v >= threshold -> over
                        v > 0f -> normal
                        else -> Color.Transparent
                    },
                    topLeft = androidx.compose.ui.geometry.Offset(i * barW + 0.6f, h - 1.dp.toPx() - bh),
                    size = androidx.compose.ui.geometry.Size((barW - 1.2f).coerceAtLeast(1f), bh),
                )
            }
        }
        // 阈值线：10% 虚线（与原型一致）
        drawLine(
            warning,
            androidx.compose.ui.geometry.Offset(0f, lineY),
            androidx.compose.ui.geometry.Offset(w, lineY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
        )
    }
}

@Composable
private fun EventsCard(events: List<com.branchbase.ui.log.LogEntry>, onOpenLog: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .border(1.dp, Primer.Border, RoundedCornerShape(8.dp))
            .background(Primer.BackgroundSecondary, RoundedCornerShape(8.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.label_monitor_events), fontSize = 12.sp, color = Primer.TextTertiary)
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.label_monitor_event_count, events.size),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenLog) {
                Text(stringResource(R.string.label_monitor_logs), fontSize = 12.sp, color = Primer.Blue500)
            }
        }
        if (events.isEmpty()) {
            Text(
                stringResource(R.string.state_monitor_no_events),
                fontSize = 12.sp,
                color = Primer.TextTertiary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            )
        } else {
            events.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier.padding(top = 5.dp).size(5.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (e.level == LogLevel.ERROR) Primer.DangerText else Primer.WarningText),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.message.lineSequence().firstOrNull().orEmpty(),
                            fontSize = 12.sp,
                            color = Primer.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            timeOf(e.time) + "，" + e.tag,
                            fontSize = 11.sp,
                            color = Primer.TextTertiary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ExitCard(onOpenLog: () -> Unit, onCopy: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .border(1.dp, Primer.Border, RoundedCornerShape(8.dp))
            .background(Primer.BackgroundSecondary, RoundedCornerShape(8.dp)),
    ) {
        TextButton(onClick = onOpenLog, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.label_monitor_logs), fontSize = 12.sp, color = Primer.TextSecondary)
        }
        Box(Modifier.width(1.dp).height(24.dp).background(Primer.Border).align(Alignment.CenterVertically))
        TextButton(onClick = onCopy, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.action_copy_diagnostics), fontSize = 12.sp, color = Primer.TextSecondary)
        }
    }
}

private fun timeOf(ms: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
