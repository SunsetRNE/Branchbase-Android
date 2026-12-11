package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.ui.settings.SettingsKeys
import org.json.JSONArray
import org.json.JSONObject
import com.branchbase.core.optNonNullString

/**
 * 消息页的**本地状态**（三份，都落在 `branchbase` SharedPreferences：已读 / 归档 / 已丢弃）。
 *
 * 为什么必须有本地状态：
 * - GitHub 的 REST API 只有「标记已读 / 标记 done」两个写操作，**没有「标记未读」**，
 *   而「撤销」「恢复未读」是本地体验的一等公民；远端不可逆的操作必须由本地覆盖；
 * - 「已完成 / 过往 Issue」在 GitHub 侧没有对应列表（官方 App 也是本地维护 done 状态），
 *   网络返回的 `/notifications?all=true` 只区分 read/unread，不区分 done。
 *
 * 两者都是「覆盖层」：远端返回什么照旧解析，本地集合只做**额外的状态覆盖与历史留存**，
 * 因此远端语义变化（限流、失败、字段新增）不会让页面读不出东西。
 */

/** 本地「已读」thread 集合（键：`notif_read_order`，JSON 数组保序；旧键 `notif_read_ids` 仍可读）。 */
object NotifReadStore {

    private const val KEY_LEGACY = "notif_read_ids"

    /**
     * 保序键。
     *
     * 为什么不能继续用 `StringSet`：`getStringSet` 返回的是**无序**集合，
     * 「超过 500 条淘汰最早写入的」在无序集合上退化成「淘汰哈希序靠后的一批」——
     * 刚点开的那条可能当场被丢掉，下次回源又变回未读。
     */
    private const val KEY = "notif_read_order"

    /** 条数上限：读集合会随使用无限增长，超过后丢弃最早写入的一批（保留最近 500 个 thread）。 */
    private const val MAX = 500

    fun ids(context: Context): Set<String> = ordered(context).toSet()

    /** 按写入顺序读出（旧数据没有顺序信息，只能按集合原样读出）。 */
    private fun ordered(context: Context): List<String> {
        val prefs = NotifPrefs.get(context)
        prefs.getString(KEY, null)?.let { raw ->
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf { s -> s.isNotBlank() } }
            }.getOrDefault(emptyList())
        }
        return (prefs.getStringSet(KEY_LEGACY, emptySet()) ?: emptySet()).toList()
    }

    fun add(context: Context, ids: Collection<String>): Set<String> {
        // LinkedHashSet：已存在的不改变位置，新加的排在最后 → takeLast(MAX) 才是「淘汰最旧的」
        val next = LinkedHashSet(ordered(context))
        next.addAll(ids)
        val kept = if (next.size > MAX) next.toList().takeLast(MAX) else next.toList()
        write(context, kept)
        return kept.toSet()
    }

    fun remove(context: Context, ids: Collection<String>): Set<String> {
        val next = ordered(context).filterNot { it in ids.toSet() }
        write(context, next)
        return next.toSet()
    }

    fun replace(context: Context, ids: Set<String>) {
        // 撤销路径给的是集合（顺序已丢失），只能原样写回
        write(context, ids.toList())
    }

    /** 把远端结果按本地已读集合覆盖一遍（页面与预取器共用同一口径）。 */
    fun apply(context: Context, list: List<Notification>): List<Notification> {
        val read = ids(context)
        if (read.isEmpty()) return list
        return list.map { if (it.unread && it.id in read) it.copy(unread = false) else it }
    }

    private fun write(context: Context, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        NotifPrefs.get(context)
            .edit().putString(KEY, arr.toString()).apply()
    }
}

/**
 * 本地「已丢弃」thread 集合（键：[SettingsKeys.NOTIF_DISCARDED]，JSON 数组保序，上限 [MAX]）。
 *
 * 「丢弃」的语义是**不再出现在任何分类里**（含「已完成」与面板的「过往 Issue」），
 * 但**不删远端、不删归档**：
 * - 不删远端：GitHub 没有「永久隐藏」这类接口，而用户要的是「别再让我看见它」——
 *   本地覆盖层本来就承担这个职责（和「未读」「done」同一套口径）；
 * - 不删归档：撤销就是把 id 从这份集合里去掉，归档条目原样还在（删了就找不回来了）。
 *
 * ⚠️ 为什么不能靠「从归档里删掉」实现丢弃：归档只是本地留存，**远端照样返回这条通知** ——
 * 删归档之后它会从「已完成」掉回收件箱（看起来像「丢弃反而把它叫回来了」）。
 */
object NotifDiscard {

    /** 条数上限：与 [NotifReadStore] 同一口径（读集合会随使用无限增长，超了丢最早写入的）。 */
    private const val MAX = 500

    fun ids(context: Context): Set<String> = ordered(context).toSet()

    private fun ordered(context: Context): List<String> {
        val raw = NotifPrefs.get(context).getString(SettingsKeys.NOTIF_DISCARDED, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, ids: Collection<String>): Set<String> {
        if (ids.isEmpty()) return ids(context)
        // LinkedHashSet：已存在的不改变位置，新加的排在最后 → takeLast(MAX) 才是「淘汰最旧的」
        val next = LinkedHashSet(ordered(context))
        next.addAll(ids)
        val kept = if (next.size > MAX) next.toList().takeLast(MAX) else next.toList()
        write(context, kept)
        return kept.toSet()
    }

    fun remove(context: Context, ids: Collection<String>): Set<String> {
        if (ids.isEmpty()) return ids(context)
        val set = ids.toSet()
        val next = ordered(context).filterNot { it in set }
        write(context, next)
        return next.toSet()
    }

    /** 撤销路径：整表替换回操作前的集合（顺序已丢失，只能原样写回）。 */
    fun replace(context: Context, ids: Set<String>) = write(context, ids.toList())

    private fun write(context: Context, ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        NotifPrefs.get(context).edit().putString(SettingsKeys.NOTIF_DISCARDED, arr.toString()).apply()
    }
}

/**
 * 「过往 Issue / 已完成」本地归档条目。
 *
 * 只存渲染一行所需的字段（标题、仓库、编号、类型、动因、时间），
 * 回读时用 [toNotification] 还原成与网络同构的 [Notification]，
 * 这样「已完成」分类可以直接复用同一套行渲染，不需要第二套 UI。
 */
data class ArchivedThread(
    val id: String,
    val title: String,
    val repoFullName: String,
    val number: Long?,
    val subjectType: String,
    val reason: String,
    val updatedAtMs: Long,
    /** `done` = 用户显式「完成」；`read` = 读过后自动留存（用于「过往 Issue」） */
    val state: String,
    val archivedAtMs: Long,
) {
    val owner: String get() = repoFullName.substringBefore('/')
    val repo: String get() = repoFullName.substringAfter('/', "")

    val isDone: Boolean get() = state == STATE_DONE

    fun toNotification(): Notification = notificationOf(
        id = id,
        unread = false,
        reason = reason,
        subjectType = subjectType,
        title = title,
        // ⚠️ 必须补一个可解析的 URL：编号（targetNumber）是从 url 里抽出来的，
        // 归档条目只存了 number，不给 url 的话「已完成 / 过往 Issue」列表会丢掉 `#编号`，
        // 深链接也会退化成 issue #0。这里按 API 形态拼回去，让派生规则与网络解析完全一致。
        url = number?.let {
            val kind = if (subjectType == "PullRequest") "pulls" else "issues"
            "https://api.github.com/repos/$repoFullName/$kind/$it"
        }.orEmpty(),
        latestCommentUrl = null,
        repoFullName = repoFullName,
        updatedAtMs = updatedAtMs,
    )

    companion object {
        const val STATE_DONE = "done"
        const val STATE_READ = "read"
    }
}

/**
 * 归档存储（键：`notif_archive`，JSON 数组，LRU 上限 [MAX]）。
 *
 * 写入时机：
 * - 点开一条通知（已读）→ `read`，让「过往 Issue」能回看处理过的会话；
 * - 批量 / 单条「完成」→ `done`，从收件箱移出并进「已完成」；
 * - 「恢复未读」→ 从归档删除，并把该条重新插回列表顶部。
 */
object NotifArchive {

    private const val KEY = "notif_archive"
    private const val MAX = 300

    /**
     * 解析结果按**原始 JSON 字符串**记忆化。
     *
     * 这份存档最多 300 条，而消息页的 `remember(archiveVersion) { NotifArchive.entries(...) }`
     * 是在**组合期**调的，且 `TabSwitcher` 每次切 Tab 都会销毁并重建消息页 ——
     * 也就是「每次进入消息页」都要把整份 JSON 重新解析一遍，压在这一帧的主线程上。
     * 内容没变就不该重解析。
     */
    @Volatile
    private var cachedRaw: String? = null

    @Volatile
    private var cachedEntries: List<ArchivedThread> = emptyList()

    fun entries(context: Context): List<ArchivedThread> = runCatching {
        val raw = NotifPrefs.get(context)
            .getString(KEY, null) ?: return emptyList()
        if (raw == cachedRaw) return cachedEntries
        val arr = JSONArray(raw)
        val parsed = (0 until arr.length()).mapNotNull { i -> parse(arr.optJSONObject(i)) }
        // 先写结果再写 key：读侧以 key 为准，顺序反了会读到半成品
        cachedEntries = parsed
        cachedRaw = raw
        parsed
    }.getOrDefault(emptyList())

    /** 批量写入（同 id 覆盖：done 优先于 read）。 */
    fun put(context: Context, list: List<ArchivedThread>) {
        if (list.isEmpty()) return
        val byId = LinkedHashMap<String, ArchivedThread>()
        // 先放旧的（保持原顺序），再用新的覆盖
        entries(context).forEach { byId[it.id] = it }
        list.forEach { new ->
            val old = byId[new.id]
            // done 是不可降级的终态：已有 done 就不被新的 read 覆盖
            if (old != null && old.isDone && !new.isDone) return@forEach
            byId[new.id] = new
        }
        val all = byId.values.toList()
        if (all.size <= MAX) {
            write(context, all)
            return
        }
        // 容量淘汰**优先丢自动留存的 read**：done 是用户显式操作的终态，
        // 被「过往 Issue」挤掉就再也找不回来了（注释里写了 done 不可降级，淘汰路径同样要守）。
        val overflow = all.size - MAX
        val evicted = all.filterNot { it.isDone }.take(overflow).map { it.id }.toSet()
        val kept = all.filterNot { it.id in evicted }
        write(context, if (kept.size > MAX) kept.takeLast(MAX) else kept)
    }

    /** 由通知列表生成归档条目。 */
    fun of(list: List<Notification>, state: String, nowMs: Long = System.currentTimeMillis()): List<ArchivedThread> =
        list.map { n ->
            ArchivedThread(
                id = n.id,
                title = n.title,
                repoFullName = n.repoFullName,
                number = n.targetNumber,
                subjectType = n.subjectType,
                reason = n.reason,
                updatedAtMs = n.updatedAtMs,
                state = state,
                archivedAtMs = nowMs,
            )
        }

    /** 移除并返回（恢复未读）。 */
    fun take(context: Context, id: String): ArchivedThread? {
        val all = entries(context)
        val hit = all.firstOrNull { it.id == id } ?: return null
        write(context, all.filterNot { it.id == id })
        return hit
    }

    fun remove(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        write(context, entries(context).filterNot { it.id in set })
    }

    /** 替换整表（撤销用：回到操作前的归档状态）。 */
    fun replace(context: Context, list: List<ArchivedThread>) = write(context, list)

    private fun write(context: Context, list: List<ArchivedThread>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        NotifPrefs.get(context)
            .edit().putString(KEY, arr.toString()).apply()
    }

    private fun toJson(t: ArchivedThread): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("title", t.title)
        put("repo", t.repoFullName)
        put("number", t.number ?: 0L)
        put("type", t.subjectType)
        put("reason", t.reason)
        put("updatedAt", t.updatedAtMs)
        put("state", t.state)
        put("archivedAt", t.archivedAtMs)
    }

    private fun parse(o: JSONObject?): ArchivedThread? {
        if (o == null) return null
        val id = o.optNonNullString("id")
        if (id.isBlank()) return null
        return ArchivedThread(
            id = id,
            title = o.optNonNullString("title"),
            repoFullName = o.optNonNullString("repo"),
            number = o.optLong("number").takeIf { it > 0 },
            subjectType = o.optNonNullString("type", "Issue"),
            reason = o.optNonNullString("reason", "subscribed"),
            updatedAtMs = o.optLong("updatedAt"),
            state = o.optNonNullString("state", ArchivedThread.STATE_READ),
            archivedAtMs = o.optLong("archivedAt"),
        )
    }
}

/**
 * 消息页「筛选与视图」抽屉里那几维**筛选口径**的持久化，且**按账号分桶**。
 *
 * ## 为什么要分账号
 *
 * 同一个 App 可以登录多个 GitHub 账号（host + login 决定一份数据）。筛选是「我在这台设备上
 * 看这个账号时的习惯」—— 例如 A 号只看 `PullRequest`、B 号只看 `Release`。全局存一份的话，
 * 切账号会互相污染：A 号设的类型把 B 号的列表也筛空了，而用户在 B 号根本找不到是谁改的。
 *
 * ## 为什么只存这几维，不存「显示模式」
 *
 * 显示模式有**两个入口**（本页抽屉、设置 → 通知），真源是 `NotifLayoutRuntime`（全局偏好，
 * 与账号无关）。这里再存一份就会有两个真源 —— 设置页选「平铺」、退回消息页还是分组，
 * 正是那个「设置不生效」的老 bug。所以本 store 只管抽屉里**只影响这一页**的几维，外加顶栏轨道上应用中的功能列表（它同样只影响这一页）。
 *
 * 搜索词（`query`）也不存：它是**临时动作**，下次进来还带上次的关键词会让人以为消息丢了。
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

    private fun prefs(context: Context) = SettingsKeys.prefs(context)

    /** 桶键带账号：`notif_filters:github.com|octocat`（登录名可能为空，此时就是「匿名桶」）。 */
    private fun key(account: String) = "notif_filters:$account"

    fun load(context: Context, account: String): State {
        val raw = prefs(context).getString(key(account), null) ?: return State()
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

    fun save(context: Context, account: String, state: State) {
        val o = JSONObject()
            .put("category", state.category.name)
            .put("focus", JSONArray(state.focus.map { it.name }))
            .put("types", JSONArray(state.types.toList()))
            .put("range", state.range.name)
            .put("sort", state.sort.name)
            .put("list", state.list?.name)
            .put("task", state.task)
        prefs(context).edit().putString(key(account), o.toString()).apply()
    }

    // ── 待办任务（同一账号桶，单独一把键；沿用旧「保存视图」的键，已存的视图会变成任务）──

    private fun tasksKey(account: String) = "notif_views:$account"

    fun tasks(context: Context, account: String): List<SavedTask> {
        val raw = prefs(context).getString(tasksKey(account), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> parseTask(arr.optJSONObject(i)) }
        }.getOrDefault(emptyList())
    }

    fun saveTasks(context: Context, account: String, tasks: List<SavedTask>) {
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
        prefs(context).edit().putString(tasksKey(account), arr.toString()).apply()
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
