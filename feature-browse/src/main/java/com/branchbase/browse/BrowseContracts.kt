package com.branchbase.browse

/**
 * `:feature-browse` 对外契约（规格 §4.1 的依赖倒置）。
 *
 * ## 为什么接口放在模块侧、实现放在壳
 *
 * `:feature-browse` 不能反向依赖 `:app`，而 `:appLite`（只读精简壳）要能实现同一组接口 ——
 * 所以模块只认「能力」，实现由壳注入。这与 `:joblogs`（日志来源与缓存由 `:app` 注入）、
 * `:imageviewer`（只认 URL + 请求头 + 关闭回调）现有做法一致。
 *
 * ## 本批（B3）的状态
 *
 * **只有接口，没有实现，也没有调用方** —— 页面 B4–B6 才搬。签名按 §4.1 草案落地，
 * B4 起按真实调用收敛（规格 §6：接口先按草案落地，之后再收敛；**不预先加没有调用方的能力**）。
 *
 * 因此本文件**不含** `BrowseEnhancements` / `TranslateHost` / `ImageHost`：
 * 草案里这两个类型没有定义，它们属于 B4（README 渲染器，能力注入）；
 * 现在落它等于凭空发明没有调用方的 API，而 B4 一定会改它们的签名 ——
 * 提前公开只会让依赖链多一次重编（§4.3：公开签名一变，依赖方全部重编）。
 */

/**
 * 引擎：模块只拿到 JSON 原文，**解析留在 `:feature-browse`**（便于单测，不依赖 JNI）。
 *
 * 返回 `null` = 网络 / 引擎错误，由调用方展示（模块不自己决定错误文案）。
 */
interface BrowseEngine {
    suspend fun get(path: String): String?

    suspend fun getWithHeaders(path: String, headers: Map<String, String>): String?
}

/** 缓存的一条：原文 + 是否新鲜（TTL 与账号命名空间仍由壳的缓存层负责）。 */
data class CachedJson(val data: String, val fresh: Boolean)

/**
 * 缓存：键由模块给，TTL / 账号命名空间 / 落盘仍由壳（`:app` 的缓存层）负责。
 */
interface BrowseCache {
    suspend fun read(key: String): CachedJson?

    suspend fun write(key: String, json: String)
}

/**
 * 偏好：主题 / 翻译开关 / README 高度缓存等**只读快照**。
 *
 * 读设置的实现留在壳（`:app` 的 `ThemeRuntime` 等），模块不 import 任何设置类型。
 */
interface BrowsePrefs {
    val darkTheme: Boolean
    val translateEnabled: Boolean
    val readmeHeight: Int?
}

/**
 * 导航：模块只描述「想去哪」，真正怎么跳由壳决定（lite 与标准版可以不同）。
 *
 * `openUrl` 的安全判定仍在模块里（`com.branchbase.ui.repository.isSafeExternalUrl`，
 * B3 搬进本模块），壳只负责真正把链接交给系统。
 */
interface BrowseNavigator {
    fun openRepo(owner: String, repo: String)

    fun openFile(owner: String, repo: String, path: String, ref: String?)

    fun openIssue(owner: String, repo: String, number: Long)

    fun openPull(owner: String, repo: String, number: Long)

    fun openUrl(url: String)
}
