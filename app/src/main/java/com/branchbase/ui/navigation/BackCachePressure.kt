package com.branchbase.ui.navigation

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 内存吃紧时把返回缓存收到「只留紧邻上一页」（708）。
 *
 * 返回缓存每多一层就多一整页常驻（见 [BackCacheContent]）。系统发来内存压力（`onTrimMemory`）时
 * 把封顶从 [BACK_CACHE_DEPTH] 降到 1：更深的缓存页离开组合（`rememberSaveable` 的状态留在
 * `SaveableStateHolder` 里，回来时照旧恢复），紧邻的上一页不动 —— 返回仍然当帧就位。
 *
 * 系统没有「内存宽裕了」的回调，所以收紧后 [RELAX_MS] 没有新的压力信号就放宽。
 */
object BackCachePressure {

    private val _tight = mutableStateOf(false)

    /** 现在是否收紧（只留紧邻上一页）。切换器在组合期读它。 */
    val tight: State<Boolean> get() = _tight

    // 懒建：单测里只会碰纯函数 `trimIsPressure`，不该在类加载时就去要主线程调度器。
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private var relax: Job? = null

    /** 距上一次压力信号多久后放宽。 */
    private const val RELAX_MS = 60_000L

    /** `ComponentCallbacks2.onTrimMemory` 的回调入口（由 `BranchbaseApp` 接上）。 */
    fun onTrimMemory(level: Int) {
        if (!trimIsPressure(level)) return
        _tight.value = true
        relax?.cancel()
        relax = scope.launch {
            delay(RELAX_MS)
            _tight.value = false
        }
    }
}

/** `TRIM_MEMORY_RUNNING_LOW`：值与 `ComponentCallbacks2` 的一致（钉在单测里）。 */
internal const val TRIM_RUNNING_LOW = 10

/** `TRIM_MEMORY_RUNNING_CRITICAL`。 */
internal const val TRIM_RUNNING_CRITICAL = 15

/** `TRIM_MEMORY_BACKGROUND`（以及它之后的 MODERATE / COMPLETE）。 */
internal const val TRIM_BACKGROUND = 40

/**
 * 这个 `onTrimMemory` 等级算不算「内存吃紧」（纯函数，便于单测）。
 *
 * 算：`RUNNING_LOW` / `RUNNING_CRITICAL`（前台已经吃紧）与 `BACKGROUND` 及以上（进后台后系统要回收）。
 * 不算：`RUNNING_MODERATE`（5，只是提醒）与 `UI_HIDDEN`（20，界面进后台，与内存无关）。
 */
internal fun trimIsPressure(level: Int): Boolean =
    level == TRIM_RUNNING_LOW || level == TRIM_RUNNING_CRITICAL || level >= TRIM_BACKGROUND
