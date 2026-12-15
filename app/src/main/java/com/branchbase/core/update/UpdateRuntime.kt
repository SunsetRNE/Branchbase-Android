package com.branchbase.core.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 更新提示的进程内单一真源（规格 `docs/specs/update-feed-design.md` §4.2）。
 *
 * 设置页与宿主读的是同一份：手动「检查更新」在设置页点，结果由宿主弹出来；
 * 进主界面时的自动检查也走这里。
 */
object UpdateRuntime {

    /** 手动检查的进行态与结果（贴着「检查更新」那一行显示）。 */
    enum class ManualState { IDLE, CHECKING, UP_TO_DATE, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _dialog = MutableStateFlow<UpdateSurface.UpdatePrompt?>(null)
    val dialog: StateFlow<UpdateSurface.UpdatePrompt?> = _dialog.asStateFlow()

    private val _manual = MutableStateFlow(ManualState.IDLE)
    val manual: StateFlow<ManualState> = _manual.asStateFlow()

    /** 进主界面时调：距上次拉取已满间隔才真的去拉。 */
    fun refreshIfDue(context: Context) {
        if (!UpdateStore.due(context)) return
        scope.launch { apply(context, UpdateStore.fetch(context), manual = false) }
    }

    /** 「检查更新」：忽略间隔、忽略追更开关。 */
    fun checkNow(context: Context) {
        if (_manual.value == ManualState.CHECKING) return
        _manual.value = ManualState.CHECKING
        scope.launch { apply(context, UpdateStore.fetch(context), manual = true) }
    }

    /** 「稍后」：记下这个版本，同一版本不再弹。 */
    fun dismiss(context: Context, versionCode: Int) {
        UpdateStore.dismissVersion(context, versionCode)
        _dialog.value = null
    }

    fun closeDialog() {
        _dialog.value = null
    }

    /** 离开设置页时清掉上次手动检查的结论：回来时那一行应该是干净的。 */
    fun resetManual() {
        _manual.value = ManualState.IDLE
    }

    private fun apply(context: Context, result: UpdateStore.FetchResult, manual: Boolean) {
        val feed = when (result) {
            is UpdateStore.FetchResult.Updated -> result.feed
            UpdateStore.FetchResult.NotModified -> UpdateStore.cached(context)
            // 手动检查失败时不给旧结论：用户刚点了「检查」，拿到的必须是这一次的答案。
            // 后台拉取失败则不打扰用户（规格 §4.3）：缓存里的结论不知道放了多久，不拿它弹窗。
            is UpdateStore.FetchResult.Failed -> if (manual) null else return
        }
        val prompt = decide(feed, UpdateStore.local(context), System.currentTimeMillis(), manual)
            .filterIsInstance<UpdateSurface.UpdatePrompt>()
            .firstOrNull()
        if (prompt != null) _dialog.value = prompt
        if (manual) {
            _manual.value = when {
                prompt != null -> ManualState.IDLE
                feed == null -> ManualState.FAILED
                else -> ManualState.UP_TO_DATE
            }
        }
    }
}
