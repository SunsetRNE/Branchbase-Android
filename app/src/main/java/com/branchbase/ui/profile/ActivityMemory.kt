package com.branchbase.ui.profile

/**
 * 动态页事件流的「上次成功拉取时间」——**进程内**，按 login 分桶。
 *
 * ## 为什么不能放在页面里（`remember`）
 *
 * 375 第一版把时间戳放在 `ProfileActivity` 的 `remember` 里，想着「保活期内有效」就够了。
 * 真机日志（`review/log-2026-11-29-perf.md` 续篇，23:17–23:18 那一程）立刻打脸：
 * 一程 25 次切到动态，仍然打了 **6 次** `/users/{login}/events` —— 因为只要**离开个人页**
 * （进设置 / 项目 / 星标 / 任务），`PageSwitcher` 就把整棵个人页子树移出组合树，
 * 页面里的 `remember` 连同时间戳一起没了，下次回来又是「从没拉过」。
 *
 * TTL 的意义本来就是「跨一次离开再回来别重打」，所以它必须活在**比页面更长命**的地方。
 * 这里与 [EventSourceMemory] 同一个套路（类 + 单例 + 可注入时钟），好处是能单测、
 * 也不会把「进程级状态」散在 composable 里。
 *
 * ## 为什么按 login 分桶
 *
 * 多账号：A 号刚拉过，不代表 B 号的数据是新的。桶键用 login 而不是 sessionJson（后者含 token，
 * 变一次就全失效）。
 */
internal class ActivityMemory(private val clock: () -> Long = System::currentTimeMillis) {

    /** 一次成功的拉取：时间 + **列表本身**。 */
    private class Entry(val at: Long, val events: List<ActivityEvent>)

    private val byLogin = mutableMapOf<String, Entry>()

    /**
     * 上次拿到的列表（没有则 null）。
     *
     * **只有时间戳是不够的**（376 的教训）：重新进个人页时 `events` 从空开始，
     * `shouldReloadEvents` 的第一条判据（`existing <= 0` ⇒ 必须拉）就命中，
     * 于是 TTL 再新也照打 —— 真机上 19 次切动态仍打了 4 次、且相隔只有 5~12 秒。
     * 把列表一起记着，重进时就能**同帧直出**，判据才会真的看 TTL。
     */
    fun events(login: String): List<ActivityEvent>? = byLogin[login]?.events

    /** 这个账号上一次**成功**拉到事件流的时间；从没成功过返回 0（见 [shouldReloadEvents]）。 */
    fun lastEventsFetchAt(login: String): Long = byLogin[login]?.at ?: 0L

    /** 记一次成功（列表 + 时间）；同账号重复记只保留最近一次。 */
    fun putEvents(login: String, events: List<ActivityEvent>, now: Long = clock()) {
        byLogin[login] = Entry(now, events)
    }

    /** 只给单测用：清空全部记忆。 */
    fun resetForTest() {
        byLogin.clear()
    }
}

/** 进程级单例（与 [eventSourceMemory] 并列：一个记「哪个源坏了」，一个记「哪个号刚拉过」）。 */
internal val activityMemory = ActivityMemory()
