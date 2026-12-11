package com.branchbase.ui.notification

import android.content.Context
import com.branchbase.cache.PageCache
import com.branchbase.messages.MessageShell
import com.branchbase.messages.source.Fetched
import com.branchbase.messages.source.MessageSources

/**
 * 消息守护的**壳薄封装**（M3）：实现搬进 `:messages` 的 `source/MessageSources.kt`，
 * 这里只转手，让页面与首页的调用点一个字都不用改。
 *
 * ## 为什么文件名不叫 `MessageGuardian.kt`
 *
 * 壳薄封装必须换文件名（同包同名会生成重复 facade 类 —— B2b / 445 踩过，见 `branchbase-modules` skill）。
 *
 * ## 签名里的 `host` / `token` / `type` 为什么留着
 *
 * 调用点原来就把这三个传进来；搬进模块后凭据由 `MessageSession` 端口按**调用时刻**提供
 * （401 续期后的新令牌立刻生效，比页面手里那份快照更准），缓存类型固定由实例决定
 * （消息 `PageCache.TYPE_NOTIFICATION` / 首页搜索 `PageCache.TYPE_HOME`）。参数保留只是为了调用点零改动。
 *
 * `Source` / `Fetched` / `Gate` 三种类型在模块里是顶层声明（`FetchSource` / `Fetched` / `Gate`）——
 * 嵌套类型没法在薄封装里原名转出，调用点按 `FetchSource.X` 引用。
 */
object MessageGuardian {

    /** 日志锚点（登记在 `LOG_ANCHORS`）：收到日志的人 grep 这一个词就能看到消息取数的全部结局。 */
    const val LOG_TAG = MessageSources.LOG_TAG

    /** 清掉去重 / 退避窗口（网络跃迁时由 `NetworkWatch` 调）。 */
    fun forgetDedupe() = MessageShell.sources().forgetDedupe()

    /**
     * 限流退避还要多少秒（不在退避中 = `null`）。
     *
     * M5：用户手动触发（消息页下拉 / 首页「重试」）撞上退避窗口时**一个请求都不发**，
     * 调用方据此告知「被限流，约 N 秒后再试」。
     */
    fun backoffRemainingSec(): Int? = MessageShell.sources().policy.backoffRemainingSec()

    /** 通用取数（消息页首屏 / 分页 / 「我参与的」共用）。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun fetch(
        context: Context,
        host: String,
        token: String,
        path: String,
        key: String,
        type: String = PageCache.TYPE_NOTIFICATION,
        force: Boolean = false,
        staleOnFailure: Boolean = !force,
    ): Fetched = MessageShell.sources(context).fetch(path, key, force, staleOnFailure)

    /** 首页「待处理」另两路（待我审查的 PR / 分配给我的议题）。走 `TYPE_HOME` 那份缓存端口。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun fetchSearch(
        context: Context,
        host: String,
        token: String,
        query: String,
        key: String,
        type: String = PageCache.TYPE_HOME,
        force: Boolean = false,
        staleOnFailure: Boolean = true,
    ): Fetched = MessageShell.homeSearch(context).fetchSearch(query, key, force, staleOnFailure)

    /**
     * 首页那一路：策略 → 窗口 / 单飞 → 取数 → 写快照（+ 网络成功时预取预览）→ 一行日志。
     *
     * `notif_state` 的一次性迁移仍是调用方的事：进模块之前先调一次 [NotifPrefs.ensureMigrated]
     * （417 起已读 / 归档 / 丢弃在这个独立文件里，首屏的「已读 / 已完成」不能被漏掉）。
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun refreshFirstScreen(
        context: Context,
        host: String,
        token: String,
        force: Boolean = false,
    ): Fetched {
        NotifPrefs.ensureMigrated(context)
        return MessageShell.sources(context).refreshFirstScreen(force)
    }
}
