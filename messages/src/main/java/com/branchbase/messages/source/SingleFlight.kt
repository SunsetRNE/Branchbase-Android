package com.branchbase.messages.source

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * 按 key 单飞（规格 `docs/specs/messages-module-design.md` §4「单飞」）。
 *
 * ## 为什么不是一把布尔锁
 *
 * M3 之前只有首页那一路有 `inFlight` 布尔：它只回答「首页那一批在不在跑」，
 * 回答不了「**这一条**在不在跑」。于是同一个路径会被叠上第二批 —— 首页首屏与消息页首屏同时要
 * `/notifications`、滚动里同一条预览被两批预取同时要、同一批 PR 的富化被两个重组各发一次。
 * 规格的口径是**按 key**（路径 / 线程 id）单飞：列表 / 预览 / 富化各自合并在飞的同一请求，
 * 不同 key 互不阻塞。
 *
 * ## 边界
 *
 * - 合并的是**同一 key 的并发**：后来者等先到者的结果，不重复发请求；
 * - 先到者失败 / 被取消时，后来者**自己重跑一趟**（不把别人的取消当成自己的）——
 *   所以这里永远只有「谁先发」的区别，没有「谁的结果被丢掉」；
 * - 不做结果缓存：缓存是 [com.branchbase.messages.MessageCache] 的事，单飞只管「在飞的那一份」。
 */
internal class SingleFlight<T> {

    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<T>>()

    /**
     * @return 值 + 这一轮是不是**搭了别人的在飞请求**（`true` = 自己一个请求都没发）。
     */
    suspend fun run(key: String, block: suspend () -> T): Pair<T, Boolean> {
        while (true) {
            val mine = CompletableDeferred<T>()
            val other = inFlight.putIfAbsent(key, mine)
            if (other == null) {
                try {
                    val value = block()
                    mine.complete(value)
                    return value to false
                } catch (e: Throwable) {
                    mine.completeExceptionally(e)
                    throw e
                } finally {
                    inFlight.remove(key, mine)
                }
            }
            val merged = runCatching { other.await() }
            merged.getOrNull()?.let { return it to true }
            val failure = merged.exceptionOrNull() ?: continue
            // 别人的那一趟被取消：只有**我自己**也被取消了才跟着取消，否则自己重跑一趟。
            if (failure is CancellationException && !currentCoroutineContext().isActive) throw failure
        }
    }

    /** 在飞的条数（钉子用；生产代码不读）。 */
    internal fun inFlightCount(): Int = inFlight.size
}
