package com.branchbase.messages.state

import com.branchbase.core.optNonNullString
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.model.NotifCategory
import com.branchbase.messages.model.NotifFocus
import com.branchbase.messages.model.NotifList
import com.branchbase.messages.model.NotifRange
import com.branchbase.messages.model.NotifSort
import org.json.JSONArray
import org.json.JSONObject

/**
 * 消息页「筛选与视图」抽屉里那几维**筛选口径**的持久化，且**按账号分桶**（versionCode 513 / M6 从壳搬进来）。
 *
 * ## 为什么要分账号
 *
 * 同一个 App 可以登录多个 GitHub 账号（host + login 决定一份数据）。筛选是「我在这台设备上
 * 看这个账号时的习惯」—— 例如 A 号只看 `PullRequest`、B 号只看 `Release`。全局存一份的话，
 * 切账号会互相污染：A 号设的类型把 B 号的列表也筛空了，而用户在 B 号根本找不到是谁改的。
 *
 * ## 为什么只存这几维，不存「显示模式」
 *
 * 显示模式有**两个入口**（本页抽屉、设置 → 通知），真源是壳的 `NotifLayoutRuntime`（全局偏好，
 * 与账号无关）。这里再存一份就会有两个真源 —— 设置页选「平铺」、退回消息页还是分组，
 * 正是那个「设置不生效」的老 bug。所以本 store 只管抽屉里**只影响这一页**的几维，外加顶栏轨道上应用中的功能列表（它同样只影响这一页）。
 *
 * 搜索词（`query`）也不存：它是**临时动作**，下次进来还带上次的关键词会让人以为消息丢了。
 *
 * ## 落在哪个端口实例
 *
 * 与已读 / 归档 / 丢弃（`notif_state` 文件）**不是同一份**：筛选任务一直落在壳的设置偏好
 * （`SettingsKeys.prefs`，用户 2026-12-12 裁决：壳加第二个 `MessagePrefs` 实例）。
 * **键名一个都不能改**（`notif_filters:<账号>` / `notif_views:<账号>`），改了就是丢用户数据。
 */
object NotifFilterStore {

    /** 一屏筛选口径。默认值与 `NotificationScreen` 里的初始值一致。 */
    data class State(
        val category: NotifCategory = NotifCategory.UNREAD,
        /** 关注点（多选并集，空集 = 不筛）。 */
        val focus: Set<NotifFocus> = emptySet(),
        val types: Set<String> = emptySet(),
        val range: NotifRange = NotifRange.ALL,
        val sort: NotifSort = NotifSort.NEWEST,
        /** 顶栏轨道上应用中的功能列表（自带判定，与上面几维是两层）；`null` = 没有应用。 */
        val list: NotifList? = null,
        /** 顶栏轨道上应用中的**待办任务**（存下的一整套抽屉参数）的名字；`null` = 没有应用。与 [list] 互斥。 */
        val task: String? = null,
    )

    /**
     * 一条**待办任务**：把抽屉里那几维整套存下来，轨道上多一枚图标，点一下就换过去。
     *
     * 不含显示模式（`NotifLayoutRuntime` 是全局真源，见上）与搜索词（临时动作），
     * 也不含轨道上的预设列表（任务只存手动参数，应用任务会取消预设列表）。
     */
    data class SavedTask(
        val name: String,
        val category: NotifCategory,
        val focus: Set<NotifFocus>,
        val types: Set<String>,
        val range: NotifRange,
        val sort: NotifSort,
        val labels: Set<String> = emptySet(),
        val milestone: String? = null,
    )

    /** 桶键带账号：`notif_filters:github.com|octocat`（登录名可能为空，此时就是「匿名桶」）。 */
    private fun key(account: String) = "notif_filters:$account"

    fun load(prefs: MessagePrefs, account: String): State {
        val raw = prefs.getString(key(account)) ?: return State()
        return runCatching {
            val o = JSONObject(raw)
            val types = o.optJSONArray("types")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf(String::isNotBlank) }.toSet()
            } ?: emptySet()
            val focus = o.optJSONArray("focus")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optNonNullString(i).takeIf(String::isNotBlank)
                        ?.let { n -> NotifFocus.entries.firstOrNull { it.name == n } }
                }.toSet()
            } ?: emptySet()
            State(
                // 枚举按 name 存：后端 / 版本增删枚举时，认不出的值回落到默认，而不是整份设置作废
                category = o.optNonNullString("category").takeIf { it.isNotBlank() }
                    ?.let { n -> NotifCategory.entries.firstOrNull { it.name == n } }
                    ?: NotifCategory.UNREAD,
                focus = focus,
                types = types,
                range = o.optNonNullString("range").takeIf { it.isNotBlank() }
                    ?.let { n -> NotifRange.entries.firstOrNull { it.name == n } }
                    ?: NotifRange.ALL,
                sort = o.optNonNullString("sort").takeIf { it.isNotBlank() }
                    ?.let { n -> NotifSort.entries.firstOrNull { it.name == n } }
                    ?: NotifSort.NEWEST,
                // 认不出的列表名回落到「没有应用」，不整份作废
                list = o.optNonNullString("list").takeIf { it.isNotBlank() }
                    ?.let { n -> NotifList.entries.firstOrNull { it.name == n } },
                // 任务不在这里校验存不存在：存的任务被删了也只是一枚指向空任务的图标，交给页面回落
                task = o.optNonNullString("task").takeIf { it.isNotBlank() },
            )
        }.getOrDefault(State())
    }

    fun save(prefs: MessagePrefs, account: String, state: State) {
        val o = JSONObject()
            .put("category", state.category.name)
            .put("focus", JSONArray(state.focus.map { it.name }))
            .put("types", JSONArray(state.types.toList()))
            .put("range", state.range.name)
            .put("sort", state.sort.name)
            .put("list", state.list?.name)
            .put("task", state.task)
        prefs.putString(key(account), o.toString())
    }

    // ── 待办任务（同一账号桶，单独一把键；沿用旧「保存视图」的键，已存的视图会变成任务）──

    private fun tasksKey(account: String) = "notif_views:$account"

    fun tasks(prefs: MessagePrefs, account: String): List<SavedTask> {
        val raw = prefs.getString(tasksKey(account)) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> parseTask(arr.optJSONObject(i)) }
        }.getOrDefault(emptyList())
    }

    fun saveTasks(prefs: MessagePrefs, account: String, tasks: List<SavedTask>) {
        val arr = JSONArray()
        tasks.forEach { v ->
            arr.put(
                JSONObject()
                    .put("name", v.name)
                    .put("category", v.category.name)
                    .put("focus", JSONArray(v.focus.map { it.name }))
                    .put("types", JSONArray(v.types.toList()))
                    .put("range", v.range.name)
                    .put("sort", v.sort.name)
                    .put("labels", JSONArray(v.labels.toList()))
                    .put("milestone", v.milestone),
            )
        }
        prefs.putString(tasksKey(account), arr.toString())
    }

    /** 解析单条任务；名字为空或枚举认不出时**整条丢掉**（宁缺勿错，不做半份还原）。 */
    private fun parseTask(o: JSONObject?): SavedTask? {
        if (o == null) return null
        val name = o.optNonNullString("name").takeIf { it.isNotBlank() } ?: return null
        fun names(key: String): Set<String> = o.optJSONArray(key)?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf(String::isNotBlank) }.toSet()
        } ?: emptySet()
        val category = NotifCategory.entries.firstOrNull { it.name == o.optNonNullString("category") } ?: return null
        val range = NotifRange.entries.firstOrNull { it.name == o.optNonNullString("range") } ?: return null
        val sort = NotifSort.entries.firstOrNull { it.name == o.optNonNullString("sort") } ?: return null
        val focus = names("focus").mapNotNull { n -> NotifFocus.entries.firstOrNull { it.name == n } }.toSet()
        return SavedTask(
            name = name,
            category = category,
            focus = focus,
            types = names("types"),
            range = range,
            sort = sort,
            // 标签 / 里程碑是后来加的两维：旧数据里没有就当「不筛」
            labels = names("labels"),
            milestone = o.optNonNullString("milestone").takeIf { it.isNotBlank() },
        )
    }
}
