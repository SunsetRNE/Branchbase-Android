package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.messages.MessageShell
import com.branchbase.messages.model.Notification
import com.branchbase.messages.state.ArchivedThread

/**
 * 消息本地状态（已读 / 已丢弃 / 归档）的**壳薄封装**（M3）：实现搬进 `:messages` 的
 * `state/NotifLocalState.kt`（`object` → `class`，`Context` → `MessagePrefs` 端口），这里只转手。
 *
 * 文件名不叫 `NotifLocalState.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过）。
 *
 * 落盘文件与键名一个字没改：壳给这三份接的是 `notif_state`（`NotifPrefs.get`），
 * 键仍是 `notif_read_order` / `notif_read_ids` / `notif_archive` / `notif_discarded`。
 * 「筛选与视图」（`NotifFilterStore`）落在 `branchbase`、依赖壳里的六个 UI 枚举，留在 `NotifFilterStore.kt`。
 */

/** 本地「已读」thread 集合。 */
object NotifReadStore {

    fun ids(context: Context): Set<String> = MessageShell.sources(context).readStore.ids()

    fun add(context: Context, ids: Collection<String>): Set<String> =
        MessageShell.sources(context).readStore.add(ids)

    fun remove(context: Context, ids: Collection<String>): Set<String> =
        MessageShell.sources(context).readStore.remove(ids)

    /** 把远端结果按本地已读集合覆盖一遍（页面与预取器共用同一口径）。 */
    fun apply(context: Context, list: List<Notification>): List<Notification> =
        MessageShell.sources(context).readStore.apply(list)
}

/** 本地「已丢弃」thread 集合（键 `notif_discarded`）。 */
object NotifDiscard {

    fun ids(context: Context): Set<String> = MessageShell.sources(context).discard.ids()

    fun add(context: Context, ids: Collection<String>): Set<String> =
        MessageShell.sources(context).discard.add(ids)

    fun remove(context: Context, ids: Collection<String>): Set<String> =
        MessageShell.sources(context).discard.remove(ids)

    /** 撤销路径：整表替换回操作前的集合。 */
    fun replace(context: Context, ids: Set<String>) = MessageShell.sources(context).discard.replace(ids)
}

/** 「过往 Issue / 已完成」本地归档（键 `notif_archive`，LRU 300 条）。 */
object NotifArchive {

    fun entries(context: Context): List<ArchivedThread> = MessageShell.sources(context).archive.entries()

    /** 批量写入（同 id 覆盖：done 优先于 read）。 */
    fun put(context: Context, list: List<ArchivedThread>) = MessageShell.sources(context).archive.put(list)

    /** 由通知列表生成归档条目。 */
    fun of(list: List<Notification>, state: String, nowMs: Long = System.currentTimeMillis()): List<ArchivedThread> =
        MessageShell.sources().archive.of(list, state, nowMs)

    /** 移除并返回（恢复未读）。 */
    fun take(context: Context, id: String): ArchivedThread? = MessageShell.sources(context).archive.take(id)

    fun remove(context: Context, ids: Collection<String>) = MessageShell.sources(context).archive.remove(ids)

    /** 替换整表（撤销用：回到操作前的归档状态）。 */
    fun replace(context: Context, list: List<ArchivedThread>) = MessageShell.sources(context).archive.replace(list)
}
