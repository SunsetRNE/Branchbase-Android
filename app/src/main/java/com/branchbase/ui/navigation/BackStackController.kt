package com.branchbase.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * 页面**返回栈**（back stack）的唯一真源。
 *
 * ## 它解决什么
 *
 * 之前每一层导航都用一个 `remember { mutableStateOf(...) }` 记「当前在哪」，
 * 于是「从哪来」这件事从来没有被记住：
 *
 * - 仓库 A 里点开仓库 B（README 链接 / 复刻结果）会**替换**宿主的路由。
 *   在 B 上按返回，状态被清空 → 直接回到首页，而不是 A。
 * - 设置 → 提交模式 → Git 代理：每个二级页的返回目标都被写死成「设置」。
 *   从 Git 代理返回会**跳层**回设置，而不是回到刚才的提交模式页。
 *
 * 这类缺陷的共同点是：页面本身没错，错的是「上一层是谁」没有数据。
 * 现在把「当前页 + 历史」收进一个栈里，返回就是 `pop()`，前进就是 `push()`；
 * 宿主不再需要为每一对页面手写一个返回目标。
 *
 * ## 为什么不是 Compose Navigation
 *
 * 这个 App 的导航是「状态 + AnimatedContent」，页面路由是各文件里的 `private sealed interface`
 * （见 [PageLevel]），没有 NavController；为一两个返回栈引入整套 Navigation 只会多一层
 * 与现有 PageSwitcher 平行的真源。这里只补「栈」这一件事。
 *
 * ## 可恢复
 *
 * 栈本身可以通过 [saver] 交给 `rememberSaveable`：Activity 被系统回收后重建、
 * 或页面离开组合再回来，栈都能恢复（单条路由的 `Saver` 由调用方给，见 `RepoDeepLinkSaver`）。
 * **只存路由，不存页面数据** —— 页面里的网络结果/大对象本来就不该进 Bundle。
 *
 * @param T 路由类型。必须是**可比较的稳定值**（枚举 / data class），
 *   连续 `push` 同一个值不会产生重复层（见 [push]）。
 */
@Stable
class BackStackController<T : Any>(
    initial: List<T> = emptyList(),
) {

    /**
     * 栈底到栈顶。用 `SnapshotStateList`：`current` / `depth` 在组合期读取时，
     * push / pop 会正常触发重组（页面内容跟着换）。
     */
    private val entries: SnapshotStateList<T> = mutableStateListOf<T>().also { it.addAll(initial) }

    /** 栈顶（当前页）；空栈 = 没有打开任何页面（宿主显示自己的根内容）。 */
    val current: T? get() = entries.lastOrNull()

    /** 栈深：0 = 空栈，1 = 只有根页。 */
    val depth: Int get() = entries.size

    val isEmpty: Boolean get() = entries.isEmpty()

    /**
     * 压入一个新页面。
     *
     * 与栈顶相同则**不重复压栈**：仓库里点自己的链接（或复刻列表刷新后重复回调）
     * 不应该让用户按两次返回才退出去。不同页面即使相等也只会合并相邻项，
     * 与浏览器「点同一个链接会再加一条历史」不同 —— 这里的行为更接近页面栈而不是 URL 历史。
     *
     * @return 是否真的压入了新的一层
     */
    fun push(entry: T): Boolean {
        if (entries.lastOrNull() == entry) return false
        entries.add(entry)
        return true
    }

    /**
     * 弹出栈顶，返回**弹出后**的栈顶（空栈返回 `null`）。
     *
     * 返回新栈顶而不是被弹掉的页面：调用方通常要判断「退到哪一页」，直接拿结果即可。
     */
    fun pop(): T? {
        if (entries.isNotEmpty()) entries.removeAt(entries.lastIndex)
        return current
    }

    /**
     * 清空历史，只留 [entry] 作为新的根页。
     *
     * 宿主从「首页 / 搜索 / 通知」这类**外部入口**打开页面时用它：
     * 用户不是从上一个仓库进来的，返回不该回到上一个仓库。
     */
    fun resetTo(entry: T) {
        resetTo(listOf(entry))
    }

    /** 用一整条路径替换历史（深链接 / 一次性落点用）。 */
    fun resetTo(newEntries: List<T>) {
        entries.clear()
        entries.addAll(newEntries)
    }

    /** 回到宿主根内容（没有任何打开的页面）。 */
    fun clear() {
        entries.clear()
    }

    /**
     * 连续弹出，直到栈顶满足 [predicate]；返回是否真的找到了目标。
     *
     * 找不到时**不做任何事**（返回 false），由调用方决定退回一层还是回根 ——
     * 这里不替调用方猜「找不到就清空」，否则一个过期路由能把整条历史吃掉。
     */
    fun popUntil(predicate: (T) -> Boolean): Boolean {
        if (entries.none(predicate)) return false
        while (entries.isNotEmpty() && !predicate(entries.last())) {
            entries.removeAt(entries.lastIndex)
        }
        return true
    }

    /** 快照（只读）：供 Saver 与调试使用，外部改不到内部状态。 */
    internal fun snapshot(): List<T> = entries.toList()

    companion object {

        /**
         * 生成一个可交给 `rememberSaveable` 的 [Saver]。
         *
         * 每一层路由用调用方给的 [itemSaver] 序列化；任何一层存不下（`save` 返回 `null`）
         * 就整条不保存 —— 宁可重建后回到根，也不要把半条历史恢复成「栈顶缺一层」的错状态。
         */
        fun <T : Any> saver(itemSaver: Saver<T, Any>): Saver<BackStackController<T>, Any> =
            Saver(
                save = { controller ->
                    // `Saver.save` 的签名是 `SaverScope.save(value)`（扩展接收者是 SaverScope），
                    // 在嵌套的 map 里要显式把当前 scope 传回去。
                    val scope = this
                    val saved = controller.snapshot().map { item -> with(itemSaver) { scope.save(item) } }
                    // save 的返回值类型是 List<Any?>；只要有一层存不下就整体放弃
                    if (saved.any { it == null }) null else saved
                },
                restore = { saved ->
                    val list = saved as? List<*> ?: return@Saver null
                    val restored = list.map { item -> item?.let { itemSaver.restore(it) } }
                    if (restored.any { it == null }) {
                        null
                    } else {
                        BackStackController(restored.filterNotNull())
                    }
                },
            )
    }
}
