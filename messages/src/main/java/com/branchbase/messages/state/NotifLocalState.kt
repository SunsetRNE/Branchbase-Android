package com.branchbase.messages.state

import com.branchbase.core.optNonNullString
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.model.Notification
import com.branchbase.messages.model.notificationOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 消息页的**本地状态**（三份，都落在壳注入的 [MessagePrefs] 上：已读 / 归档 / 已丢弃）。
 *
 * ## 落在哪个文件
 *
 * 壳给这一组接的是 `notif_state`（417 起从 `branchbase` 拆出来的独立偏好文件，见壳的 `NotifPrefs`）——
 * **键名与文件都不能改**，改了就是丢用户数据 / 旧缓存全成孤儿。
 * 「筛选与视图」（`NotifFilterStore`）落在 `branchbase` 且依赖壳里的六个 UI 枚举，留在壳里（M6 与枚举一起搬）。
 *
 * 为什么必须有本地状态：
 * - GitHub 的 REST API 只有「标记已读 / 标记 done」两个写操作，**没有「标记未读」**，
 *   而「撤销」「恢复未读」是本地体验的一等公民；远端不可逆的操作必须由本地覆盖；
 * - 「已完成 / 过往 Issue」在 GitHub 侧没有对应列表（官方 App 也是本地维护 done 状态），
 *   网络返回的 `/notifications?all=true` 只区分 read/unread，不区分 done。
 *
 * 两者都是「覆盖层」：远端返回什么照旧解析，本地集合只做**额外的状态覆盖与历史留存**，
 * 因此远端语义变化（限流、失败、字段新增）不会让页面读不出东西。
 *
 * ## 为什么是 class 而不是 object
 *
 * 落盘实现由壳注入（[MessagePrefs] 端口）；记忆化缓存是实例字段 —— 壳只建一份 `MessageSources`，
 * 三份状态都是它的字段。
 */

/** 本地「已读」thread 集合（键：`notif_read_order`，JSON 数组保序；旧键 `notif_read_ids` 仍可读）。 */
class NotifReadStore(private val prefs: MessagePrefs) {

    private companion object {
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
    }

    fun ids(): Set<String> = ordered().toSet()

    /** 按写入顺序读出（旧数据没有顺序信息，只能按集合原样读出）。 */
    private fun ordered(): List<String> {
        prefs.getString(KEY)?.let { raw ->
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf { s -> s.isNotBlank() } }
            }.getOrDefault(emptyList())
        }
        return (prefs.getStringSet(KEY_LEGACY) ?: emptySet()).toList()
    }

    fun add(ids: Collection<String>): Set<String> {
        // LinkedHashSet：已存在的不改变位置，新加的排在最后 → takeLast(MAX) 才是「淘汰最旧的」
        val next = LinkedHashSet(ordered())
        next.addAll(ids)
        val kept = if (next.size > MAX) next.toList().takeLast(MAX) else next.toList()
        write(kept)
        return kept.toSet()
    }

    fun remove(ids: Collection<String>): Set<String> {
        val next = ordered().filterNot { it in ids.toSet() }
        write(next)
        return next.toSet()
    }

    fun replace(ids: Set<String>) {
        // 撤销路径给的是集合（顺序已丢失），只能原样写回
        write(ids.toList())
    }

    /** 把远端结果按本地已读集合覆盖一遍（页面与预取器共用同一口径）。 */
    fun apply(list: List<Notification>): List<Notification> {
        val read = ids()
        if (read.isEmpty()) return list
        return list.map { if (it.unread && it.id in read) it.copy(unread = false) else it }
    }

    private fun write(ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.putString(KEY, arr.toString())
    }
}

/**
 * 本地「已丢弃」thread 集合（键：`notif_discarded`，JSON 数组保序，上限 [MAX]）。
 *
 * 键名与壳的 `SettingsKeys.NOTIF_DISCARDED` 字面量一致（壳有钉子对拍）—— **不许改**。
 *
 * 「丢弃」的语义是**不再出现在任何分类里**（含「已完成」与面板的「过往 Issue」），
 * 但这份集合**只管本机**、**不删归档**：
 * - 只管本机：GitHub 没有「永久隐藏」这类接口，能表达「别再让我看见它」的只有 done（移出收件箱）——
 *   页面在撤销窗口结束后写远端（见 `NotificationScreen` 的 `pendingRemoteDone`）；远端写失败时
 *   这份集合就是兜底（和「未读」「done」同一套口径）；
 * - 不删归档：撤销就是把 id 从这份集合里去掉，归档条目原样还在（删了就找不回来了）。
 *
 * ⚠️ 为什么不能靠「从归档里删掉」实现丢弃：归档只是本地留存，**远端照样返回这条通知** ——
 * 删归档之后它会从「已完成」掉回收件箱（看起来像「丢弃反而把它叫回来了」）。
 */
class NotifDiscard(private val prefs: MessagePrefs) {

    private companion object {
        /** 条数上限：与 [NotifReadStore] 同一口径（读集合会随使用无限增长，超了丢最早写入的）。 */
        private const val MAX = 500

        /** 与壳的 `SettingsKeys.NOTIF_DISCARDED` 同一个字面量。 */
        private const val KEY = "notif_discarded"
    }

    fun ids(): Set<String> = ordered().toSet()

    private fun ordered(): List<String> {
        val raw = prefs.getString(KEY) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optNonNullString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    fun add(ids: Collection<String>): Set<String> {
        if (ids.isEmpty()) return ids()
        // LinkedHashSet：已存在的不改变位置，新加的排在最后 → takeLast(MAX) 才是「淘汰最旧的」
        val next = LinkedHashSet(ordered())
        next.addAll(ids)
        val kept = if (next.size > MAX) next.toList().takeLast(MAX) else next.toList()
        write(kept)
        return kept.toSet()
    }

    fun remove(ids: Collection<String>): Set<String> {
        if (ids.isEmpty()) return ids()
        val set = ids.toSet()
        val next = ordered().filterNot { it in set }
        write(next)
        return next.toSet()
    }

    /** 撤销路径：整表替换回操作前的集合（顺序已丢失，只能原样写回）。 */
    fun replace(ids: Set<String>) = write(ids.toList())

    private fun write(ids: List<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.putString(KEY, arr.toString())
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
class NotifArchive(private val prefs: MessagePrefs) {

    private companion object {
        private const val KEY = "notif_archive"
        private const val MAX = 300
    }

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

    fun entries(): List<ArchivedThread> = runCatching {
        val raw = prefs.getString(KEY) ?: return emptyList()
        if (raw == cachedRaw) return cachedEntries
        val arr = JSONArray(raw)
        val parsed = (0 until arr.length()).mapNotNull { i -> parse(arr.optJSONObject(i)) }
        // 先写结果再写 key：读侧以 key 为准，顺序反了会读到半成品
        cachedEntries = parsed
        cachedRaw = raw
        parsed
    }.getOrDefault(emptyList())

    /** 批量写入（同 id 覆盖：done 优先于 read）。 */
    fun put(list: List<ArchivedThread>) {
        if (list.isEmpty()) return
        val byId = LinkedHashMap<String, ArchivedThread>()
        // 先放旧的（保持原顺序），再用新的覆盖
        entries().forEach { byId[it.id] = it }
        list.forEach { new ->
            val old = byId[new.id]
            // done 是不可降级的终态：已有 done 就不被新的 read 覆盖
            if (old != null && old.isDone && !new.isDone) return@forEach
            byId[new.id] = new
        }
        val all = byId.values.toList()
        if (all.size <= MAX) {
            write(all)
            return
        }
        // 容量淘汰**优先丢自动留存的 read**：done 是用户显式操作的终态，
        // 被「过往 Issue」挤掉就再也找不回来了（注释里写了 done 不可降级，淘汰路径同样要守）。
        val overflow = all.size - MAX
        val evicted = all.filterNot { it.isDone }.take(overflow).map { it.id }.toSet()
        val kept = all.filterNot { it.id in evicted }
        write(if (kept.size > MAX) kept.takeLast(MAX) else kept)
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
    fun take(id: String): ArchivedThread? {
        val all = entries()
        val hit = all.firstOrNull { it.id == id } ?: return null
        write(all.filterNot { it.id == id })
        return hit
    }

    fun remove(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val set = ids.toSet()
        write(entries().filterNot { it.id in set })
    }

    /** 替换整表（撤销用：回到操作前的归档状态）。 */
    fun replace(list: List<ArchivedThread>) = write(list)

    private fun write(list: List<ArchivedThread>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        prefs.putString(KEY, arr.toString())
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
