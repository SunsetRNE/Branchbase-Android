package com.branchbase.terminal

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 观测主线程「正在处理消息 / 处理完了」，转达给各个会话的 [OutputGate]。
 *
 * 做法是给主 Looper 装一个 `Printer`（`Looper.setMessageLogging`）：每条消息分发前后各回调一次，
 * 主线程的全部工作（输入、每一帧的重组 / 布局 / 绘制、尺寸变化、按键）都落在这两个回调之间。
 *
 * 装上之后不再卸。别的组件若再装一个 Printer 会把它顶掉，那时闸门等不到「处理完」，
 * 输出会停在原地（不会写坏画面）。
 *
 * 装完立刻自检（连发三条消息，看起止有没有各回调一次）；没通过就保持 [idleDetection] 为假，
 * 闸门退回「主线程喂」的兜底。
 */
internal object MainDispatchMonitor {
    private const val TAG = "Terminal"

    private val gates = CopyOnWriteArrayList<OutputGate>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var installed = false

    /** 主线程消息的起止能不能被观测到（自检通过后为真，之后不再变）。 */
    @Volatile
    var idleDetection = false
        private set

    /** 登记一个闸门（第一次登记时装上 Printer 并自检）。 */
    fun register(gate: OutputGate) {
        install()
        gates.add(gate)
    }

    /** 注销一个闸门（会话结束）。 */
    fun unregister(gate: OutputGate) {
        gates.remove(gate)
    }

    @Suppress("DEPRECATION")
    private fun install() {
        if (installed) return
        installed = true
        var depth = 0
        try {
            Looper.getMainLooper().setMessageLogging { line ->
                when (line.firstOrNull()) {
                    '>' -> {
                        depth++
                        for (gate in gates) {
                            if (!gate.onDispatchBegin()) {
                                Log.w(TAG, "写线程没在上限时间内喂完手上这一小块，主线程不再等")
                            }
                        }
                    }
                    '<' -> {
                        if (depth > 0) depth--
                        for (gate in gates) gate.onDispatchEnd()
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "主线程消息观测装不上，终端输出退回主线程喂", e)
            return
        }
        // 自检：第一条消息开始时深度应 ≥ 1，第二条开始时回到同一个值（第一条的「处理完」也回调了）。
        var begin = -1
        var next = -1
        mainHandler.post { begin = depth }
        mainHandler.post { next = depth }
        mainHandler.post {
            idleDetection = begin >= 1 && next == begin
            if (idleDetection) {
                Log.i(TAG, "主线程消息观测可用：终端输出在主线程空闲时喂")
            } else {
                Log.w(TAG, "主线程消息观测不可用：终端输出退回主线程喂")
            }
        }
    }
}
