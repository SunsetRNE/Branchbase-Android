package com.branchbase.core

import android.content.Context
import android.content.SharedPreferences

/**
 * App 级设置的**唯一落盘文件**：`ui_settings.xml`。
 *
 * ## 为什么从 `branchbase` 拆出来（M2 412 / versionCode 417）
 *
 * 2026-12-03 真机 416 perfBeta 的 `shared_prefs`：
 *
 * | 文件 | 体积 |
 * |---|---|
 * | `branchbase.xml` | **283,492 B** |
 * | 其中 `starred_repos` 一项 | **282,914 B** |
 * | 其余 6 个键合计 | < 600 B |
 *
 * `starred_repos` 是首页「常用仓库」的网络缓存（`/user/starred?per_page=100` 的原始 JSON），
 * 却和主题 / 字体 / 开关混在同一个 SharedPreferences 里 —— 每次冷启动第一次访问设置
 * 都要把 283 KB XML 整份解析一遍；备份白名单也因此只能把整个文件排除
 * （`res/xml/backup_rules.xml` 早就在等 `ui_settings.xml` 这个纯设置文件）。
 *
 * 现在：
 * - **纯设置 / 小标量** → `ui_settings.xml`（正常用户 < 4 KB）；
 * - **大 JSON 网络缓存** → `cache/PrefsJsonCache`（异步文件 + 5 分钟 TTL，按账号隔离）；
 * - **通知归档 / 已读表** → `notif_state.xml`（本地覆盖层，见 `NotifPrefs`）；
 * - **头像地址 / 我的反应** → `local_cache.xml` / `local_state.xml`（网络缓存与本地登记，不进设置备份）；
 * - **凭据** → 继续走 `CredentialVault`；旧明文仍在 `branchbase` 里由它懒迁移。
 *
 * ## 迁移（一次性、可降级）
 *
 * 第一次取设置时把 `branchbase` 里的**非凭据、非大对象**键复制到 `ui_settings`
 * （已存在的键不覆盖），并写 `prefs_split_v1` 标记。复制完**不在这里删旧键** ——
 * 旧文件此刻可能还有 283 KB，删一个键会触发整份重写；清理交给
 * `StartupWork.migrateLegacyPrefs()` 在首帧后的 IO 协程里一次 commit 完成。
 *
 * 失败降级的边界：
 * - 复制写盘失败（`commit()` false）→ 不写标记，下次启动重试；旧值仍在 `branchbase`，
 *   本进程读到的设置可能回到默认值，但**不丢数据**；
 * - 清理失败 → 旧键仍在，后续启动重试；读路径已经只用 `ui_settings`，不影响首帧；
 * - `branchbase` 里的凭据键（`accounts` / `session` / `git_proxy` / `web_cookie:*` …）
 *   **永不复制、永不清理**，只由 `CredentialVault` 迁移与删除。
 */
object AppPrefs {

    /** 纯设置文件；备份白名单（`backup_rules.xml` / `data_extraction_rules.xml`）只放行它。 */
    const val FILE = "ui_settings"

    /** 旧文件：设置、凭据、网络缓存混在一起。只作为迁移源与 `CredentialVault` 的旧明文来源。 */
    const val LEGACY_FILE = "branchbase"

    /** 迁移标记：缺它才做一次复制；有了以后每次取设置只是一次内存读。 */
    internal const val MIGRATED_KEY = "prefs_split_v1"

    @Volatile
    private var migrated = false

    private val lock = Any()

    /** 统一句柄（永远用 `applicationContext`，避免 Activity 重建时泄漏）。 */
    fun get(context: Context): SharedPreferences {
        val app = context.applicationContext
        val target = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (migrated) return target
        // 先读一次标记：正常路径（已迁移）不会进锁，也不会碰 legacy 文件。
        if (target.getBoolean(MIGRATED_KEY, false)) {
            migrated = true
            return target
        }
        synchronized(lock) {
            if (!migrated) {
                if (!target.getBoolean(MIGRATED_KEY, false)) migrate(app, target)
                migrated = true
            }
        }
        return target
    }

    /**
     * 只做「复制 + 标记」，**不删旧键**（见类注释）。
     *
     * 旧文件里的 283 KB 只在这一刻被解析一次：升级后的第一次冷启动。
     * 之后 `branchbase` 只在 `CredentialVault` 的后台预热里被打开一次，直到它被清空。
     */
    private fun migrate(app: Context, target: SharedPreferences) {
        val legacy = app.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
        val editor = target.edit()
        legacy.all.forEach { (key, value) ->
            if (shouldMigrateKey(key) && !target.contains(key)) {
                putValue(editor, key, value)
            }
        }
        // commit：标记与值必须一起落盘，否则下次启动可能「标记在、值不在」。
        editor.putBoolean(MIGRATED_KEY, true).commit()
    }

    private fun putValue(editor: SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> {
                @Suppress("UNCHECKED_CAST")
                editor.putStringSet(key, value as? Set<String> ?: return)
            }
            // 未知类型不复制：读不到会回默认值，但不会把错误类型写进去。
            else -> Unit
        }
    }

    /**
     * 哪个键可以进 `ui_settings`（纯函数，单测钉住）。
     *
     * 排除四类：
     * 1. **凭据**（交给 `CredentialVault`，`branchbase` 里的旧明文由它迁移后删除）；
     * 2. **大 JSON 网络缓存**（首页星标 / 我的仓库 / 最近活动 → `PrefsJsonCache`）；
     * 3. **通知本地状态**（归档 / 已读 / 已丢弃 → `NotifPrefs`）；
     * 4. **账号维度的本地登记**（头像地址、我的反应 → 各自的 local prefs）。
     *
     * 其余一律复制 —— 包括散落各处的设置键、`current_account`（账号 id 不是凭据）、
     * `commit.author.*`、以及将来新增但忘了在这里登记的标量。宁可多带一个非敏感键，
     * 也不要漏掉一个用户设置。
     */
    internal fun shouldMigrateKey(key: String): Boolean = when {
        key == "accounts" -> false
        key == "session" -> false
        key == "translate.deepseek.key" -> false
        key == "git_proxy" -> false
        key.startsWith("web_cookie:") -> false
        key == "starred_repos" -> false
        key == "my_repos" -> false
        key == "recent_events" -> false
        key == "notif_archive" -> false
        key == "notif_read_order" -> false
        key == "notif_read_ids" -> false
        key == "notif_discarded" -> false
        key.startsWith("avatar.repo.") -> false
        key == "issue_my_reactions" -> false
        else -> true
    }

    /** 旧文件里哪些键在清理阶段值得**尝试删除**（凭据键永远不删）。 */
    internal fun shouldCleanLegacyKey(key: String): Boolean =
        key != "accounts" &&
            key != "session" &&
            key != "translate.deepseek.key" &&
            key != "git_proxy" &&
            !key.startsWith("web_cookie:")
}
