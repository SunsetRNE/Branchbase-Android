package com.branchbase.translate

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.branchbase.R
import com.branchbase.translate.onnx.ModelDirection
import com.branchbase.translate.onnx.ModelStore
import com.branchbase.translate.onnx.OnnxTranslateEngine
import com.branchbase.ui.settings.ActionRow
import com.branchbase.ui.settings.InfoRow
import com.branchbase.uikit.icons.BranchbaseIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 端侧后端的**模型管理块**（B3 第二刀；规格 `docs/specs/local-translation-editions-design.md` §4.5 / D9）。
 *
 * 设置页选中这个后端时展开：每个方向一行，值列是状态，行尾是当前能做的那一个动作
 * （下载 / 取消 / 删除 / 重试）—— 不写功能说明（`docs/specs/ui-design.md` §0）。
 *
 * - 下载在应用内、`HttpURLConnection` + `Range` 续传，不做前台服务；离开本页 / 切走后端会取消，
 *   已下的部分留在 `.part` 里，下次接着下。
 * - 下载完成 / 删除后调 [OnnxTranslateEngine.release] 与 [com.branchbase.translate.Translator.resetFailures]：
 *   前者放掉已载入的 session（删文件之前），后者让调度器的 `NOT_READY` 立刻重新判定，不必等用户点重试（规格 §4.3）。
 */
@Composable
internal fun OnnxModelPanel(store: ModelStore, engine: OnnxTranslateEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val translator = remember { TranslateRuntime.translator }
    var manifest by remember { mutableStateOf(store.manifest()) }
    var manifestLoading by remember { mutableStateOf(false) }
    var manifestError by remember { mutableStateOf<String?>(null) }
    // 下载完成 / 删除后 +1：「是否就绪」要读文件，只在清单或这个计数变了时重查，不在每次重组里读
    var revision by remember { mutableIntStateOf(0) }
    val ready = remember(manifest, revision) {
        ModelDirection.entries.associateWith { store.isReady(it.id) }
    }
    val phases = remember { mutableStateMapOf<ModelDirection, Phase>() }
    val jobs = remember { mutableMapOf<ModelDirection, Job>() }

    fun refreshManifest() {
        if (manifestLoading) return
        manifestLoading = true
        manifestError = null
        scope.launch {
            val result = store.refreshManifest()
            manifestLoading = false
            result.fold(
                onSuccess = { manifest = it },
                onFailure = { manifestError = it.message ?: it::class.java.simpleName },
            )
        }
    }

    fun start(direction: ModelDirection) {
        if (jobs[direction]?.isActive == true) return
        val total = store.entryOf(direction.id)?.files?.sumOf { it.bytes } ?: 0L
        phases[direction] = Phase.Downloading(0, total)
        jobs[direction] = scope.launch {
            try {
                var lastPercent = -1
                val result = store.download(direction.id) { done, all ->
                    // 每写完一块回调一次（在 IO 线程）：只有整数百分比变了才写状态，
                    // 否则整页会跟着每一块（64 KB）重组一次
                    val percent = if (all > 0) ((done * 100) / all).toInt() else 0
                    if (percent != lastPercent) {
                        lastPercent = percent
                        phases[direction] = Phase.Downloading(done, all)
                    }
                }
                val failure = result.exceptionOrNull()
                if (failure == null) {
                    engine.release()
                    translator.resetFailures()
                    phases[direction] = Phase.Idle
                    revision++
                } else {
                    phases[direction] = Phase.Failed(failure.message ?: failure::class.java.simpleName)
                }
            } catch (e: CancellationException) {
                // 用户取消 / 离开本页：已下的部分留在 `.part` 里，下次续传（规格 D9）
                phases[direction] = Phase.Idle
                throw e
            }
        }
    }

    fun remove(direction: ModelDirection) {
        // 先放掉已载入的 session，再删文件
        engine.release()
        scope.launch {
            withContext(Dispatchers.IO) { store.delete(direction.id) }
            phases[direction] = Phase.Idle
            revision++
            translator.resetFailures()
        }
    }

    LaunchedEffect(Unit) {
        if (manifest == null) refreshManifest()
    }

    ModelDirection.entries.forEach { direction ->
        val phase = phases[direction] ?: Phase.Idle
        val entry = manifest?.models?.firstOrNull { it.id == direction.id }
        val size = entry?.files?.sumOf { it.bytes } ?: 0L
        val sizeText = Formatter.formatShortFileSize(context, size)
        val name = stringResource(direction.labelRes)
        val retry = stringResource(R.string.translate_onnx_action_retry)

        when {
            // 只读行：清单还在拉，这时点行没有任何可做的事（`value` 是必填的，状态写在说明里）
            manifestLoading -> InfoRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                value = "",
                sub = stringResource(R.string.translate_onnx_manifest_loading),
            )

            manifestError != null -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = manifestError,
                hint = retry,
                onClick = ::refreshManifest,
            )

            entry == null -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = stringResource(R.string.translate_onnx_manifest_missing),
                hint = retry,
                onClick = ::refreshManifest,
            )

            phase is Phase.Downloading -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = stringResource(
                    R.string.translate_onnx_model_downloading,
                    if (phase.total > 0) ((phase.done * 100) / phase.total).toInt() else 0,
                ),
                hint = stringResource(R.string.translate_onnx_action_cancel),
                onClick = { jobs[direction]?.cancel() },
            )

            phase is Phase.Failed -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = phase.message,
                hint = retry,
                onClick = { start(direction) },
            )

            ready[direction] == true -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = stringResource(R.string.translate_onnx_model_ready, sizeText),
                hint = stringResource(R.string.translate_onnx_action_delete),
                onClick = { remove(direction) },
            )

            else -> ActionRow(
                icon = BranchbaseIcons.Filled.Language,
                name = name,
                sub = stringResource(R.string.translate_onnx_model_missing, sizeText),
                hint = stringResource(R.string.translate_onnx_action_download),
                onClick = { start(direction) },
            )
        }
    }
}

/** 一个方向当前处在哪一步（没在下载 / 正在下载 / 失败）。是否就绪由 [ModelStore.isReady] 现查。 */
private sealed interface Phase {

    data object Idle : Phase

    data class Downloading(val done: Long, val total: Long) : Phase

    data class Failed(val message: String) : Phase
}

private val ModelDirection.labelRes: Int
    get() = when (this) {
        ModelDirection.EN_ZH -> R.string.translate_onnx_model_en_zh
        ModelDirection.ZH_EN -> R.string.translate_onnx_model_zh_en
    }
