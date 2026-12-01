package com.branchbase.core

import android.content.Context
import android.util.Log
import org.json.JSONObject

/**
 * 本地仓库的 owner 头像地址缓存（按 owner + 仓库 落 SharedPreferences）。
 *
 * 为什么单独存地址：本地仓库目录里只有 origin URL（`repos/{login}/{name}`），没有 owner 的
 * `avatar_url`。地址只能从仓库接口拿；拿到之后按 login 落盘（`AvatarCache` / `AvatarMemory`）
 * 与地址缓存各存一份 —— 下次进列表先用旧地址直出，过一段时间再校验一次。
 *
 * TTL 6 小时：列表刷新不逐仓打接口，过期后第一次渲染会重取一次仓库信息（`owner.avatar_url`）。
 * 与原型承诺的 ETag 条件请求相比这是更粗的策略，但不会在每次进页面时产生 N 个请求。
 */
object OwnerAvatarCache {

    private const val PREFS = "branchbase"
    private const val TTL_MS = 6 * 60 * 60 * 1000L

    private fun key(owner: String, fullName: String) = "avatar.repo.$owner/$fullName"

    fun cached(context: Context, owner: String, fullName: String): String? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(owner, fullName), null) ?: return null
        return runCatching { JSONObject(raw).optNonNullString("url").takeIf { it.isNotBlank() } }.getOrNull()
    }

    /** 上次校验时间（毫秒）；没有记录返回 0。 */
    fun checkedAt(context: Context, owner: String, fullName: String): Long {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(owner, fullName), null) ?: return 0L
        return runCatching { JSONObject(raw).optLong("at", 0L) }.getOrDefault(0L)
    }

    private fun fresh(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return runCatching {
            val at = JSONObject(raw).optLong("at", 0L)
            at > 0 && System.currentTimeMillis() - at < TTL_MS
        }.getOrDefault(false)
    }

    /**
     * 取 owner 的头像地址：命中且未过期直接返回；否则取一次仓库信息。
     * 失败时回落到旧地址（有就用），不抛错。
     */
    suspend fun resolve(
        context: Context,
        host: String,
        token: String,
        owner: String,
        fullName: String,
        force: Boolean = false,
    ): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val k = key(owner, fullName)
        val raw = prefs.getString(k, null)
        val old = cached(context, owner, fullName)
        if (!force && fresh(raw)) return old

        val repo = fullName.substringAfter('/', fullName)
        val json = runCatching { RustBridge.getRepoInfo(host, token, owner, repo) }.getOrNull()
        val next = json?.let {
            runCatching { JSONObject(it).optJSONObject("owner")?.optNonNullString("avatar_url") }.getOrNull()
        }
        if (!next.isNullOrBlank()) {
            prefs.edit().putString(
                k,
                JSONObject().put("url", next).put("at", System.currentTimeMillis()).toString(),
            ).apply()
            return next
        }
        Log.w("OwnerAvatar", "owner avatar 取不到：$fullName")
        return old
    }

    /** 手动刷新头像：清地址缓存 + 让内存里的旧图失效（下次组合重读文件）。 */
    fun invalidate(context: Context, owner: String, fullName: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(key(owner, fullName)).apply()
        AvatarMemory.invalidate(owner)
    }
}
