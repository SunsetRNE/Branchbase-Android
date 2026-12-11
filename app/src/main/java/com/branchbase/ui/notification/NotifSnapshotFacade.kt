package com.branchbase.ui.notification

import com.branchbase.messages.MessageShell
import com.branchbase.messages.model.Notification
import com.branchbase.messages.preview.NotificationPreview

/**
 * 消息首屏内存快照的**壳薄封装**（M3）：实现是 `:messages` 的 `state/MessageSnapshot.kt`
 * （`object` → `class`，挂在壳只建一份的 `MessageSources` 上），这里只转手。
 *
 * 文件名不叫 `NotifSnapshot.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过）。
 *
 * 语义一个字没变：只做加速、不做事实来源；写入版本号防「回源结果覆盖刚做的本地改动」；
 * 预览表按插入序封顶 200 条。
 */
object NotifSnapshot {

    private val snapshot get() = MessageShell.sources().snapshot

    /** 当前快照（可能为空列表；调用方可用 [isFresh] 判断能不能直接直出）。 */
    val value: List<Notification> get() = snapshot.value

    /** 当前预览表（只增不减，避免「取回来的预览又消失」）。 */
    val previewMap: Map<String, NotificationPreview> get() = snapshot.previewMap

    /** 未读数（可订阅）：底栏徽标与首页「待处理」同源。 */
    val unreadFlow get() = snapshot.unreadFlow

    /** 快照能否直接用于首帧渲染。 */
    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean = snapshot.isFresh(nowMs)

    /** 快照里的未读数。 */
    fun unreadCount(): Int = snapshot.unreadCount()

    /** 写入版本号：每次写入都会变。 */
    fun version(): Long = snapshot.version()

    /** 整表替换（回源成功后调用）；`expectedVersion` 不符时不写并回 `false`。 */
    fun update(
        list: List<Notification>,
        nowMs: Long = System.currentTimeMillis(),
        expectedVersion: Long? = null,
    ): Boolean = snapshot.update(list, nowMs, expectedVersion)

    /** 页面本地改动（标记已读 / 完成 / 恢复未读）后同步快照。 */
    fun mutate(transform: (List<Notification>) -> List<Notification>) = snapshot.mutate(transform)

    /** 记一条内容预览（按插入序封顶）。 */
    fun putPreview(preview: NotificationPreview) = snapshot.putPreview(preview)

    /** 使快照失效（下拉强制刷新、全部已读后需要重新回源时调用）。 */
    fun invalidate() = snapshot.invalidate()

    /** 退出登录 / 切换账号时清空，避免串号。 */
    fun clear() = snapshot.clear()
}
