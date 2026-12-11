package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.messages.MessageShell
import com.branchbase.messages.model.SecurityDetail

/**
 * 安全告警取数的**壳薄封装**（M4）：实现搬进 `:messages` 的 `security/SecurityAlertSource.kt`，这里只转手。
 *
 * 文件名不叫 `SecurityAlertSource.kt`：壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过）。
 *
 * 键仍由页面给（`PageCache.profileKey(login, "security:<path>")`，带账号维度），落库类型仍是通知那一档
 * （`PageCache.TYPE_NOTIFICATION`，2 分钟 TTL）—— 两者一个字没改。页面保留的只有状态机：
 * 「先直出缓存再回源」的 `detail` / `loading` 两个状态与失败时的骨架回退。
 */
object SecurityAlerts {

    /** ① 直出缓存（含过期）：零请求；没有缓存时 `null`。 */
    suspend fun cached(context: Context, key: String): SecurityDetail? =
        MessageShell.sources(context).security.cached(key)

    /** ② 回源：未过期零请求；过期才发请求（401 单飞续期后重试一次），成功写回缓存；失败 `null` 且不覆盖旧缓存。 */
    suspend fun refresh(context: Context, path: String, key: String): SecurityDetail? =
        MessageShell.sources(context).security.refresh(path, key)
}
