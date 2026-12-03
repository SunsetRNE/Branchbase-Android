package com.branchbase.core

import android.content.Context
import android.content.SharedPreferences

/**
 * 不进设置、不进备份的**本地缓存 / 登记**文件。
 *
 * `ui_settings.xml` 只放设置与标量；`branchbase` 里的这几类数据按用途拆开：
 *
 * | 数据 | 文件 | 为什么不进设置 |
 * |---|---|---|
 * | owner 头像地址（`avatar.repo.*`，TTL 6h） | `local_cache` | 纯网络派生缓存，按仓库数无上界 |
 * | 我的 reaction 登记（`issue_my_reactions`） | `local_state` | 本地恢复撤销用，不是设置 |
 *
 * 两者都**不参与云备份**（备份白名单只放行 `ui_settings.xml`）：换机后缓存可以重取，
 * reaction id 重取不到时按钮退化为「添加」而不是「撤销」，属于可接受降级。
 * 旧 `branchbase` 里的同名键由 `StartupWork` 在首帧后一次性搬过来并清理。
 */
object LocalPrefs {

    const val CACHE_FILE = "local_cache"
    const val STATE_FILE = "local_state"

    fun cache(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(CACHE_FILE, Context.MODE_PRIVATE)

    fun state(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(STATE_FILE, Context.MODE_PRIVATE)
}
