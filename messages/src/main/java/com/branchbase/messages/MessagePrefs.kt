package com.branchbase.messages

/**
 * 本地偏好端口（规格 `docs/specs/messages-module-design.md` §2）。
 *
 * 模块不碰 `SharedPreferences`（那是 Android API），只按**键名**读写；键名由模块持有
 * （`notif_read_order` / `notif_read_ids` / `notif_archive` / `notif_views:<账号>` 等），
 * 搬动时一个都不能改 —— 改了就是丢用户数据（规格 §8 风险 3）。
 */
interface MessagePrefs {
    fun getString(key: String): String?

    /** 只给旧键 `notif_read_ids` 的兼容读。 */
    fun getStringSet(key: String): Set<String>?

    fun putString(key: String, value: String?)
}
