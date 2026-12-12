package com.branchbase.messages.ui

import com.branchbase.messages.model.NotifList

/**
 * 「从外面跳进消息页并应用轨道上的某个列表」的请求（首页「我的工作」那几行用）。
 *
 * [seq] 每次都不同：消息页是 Tab 保活的，用户可能已经把列表换掉 / 取消了，
 * 所以「同一个列表连点两次」也必须重新应用 —— 页面按 `seq` 而不是按 `list` 判断要不要动。
 */
data class NotifListRequest(val list: NotifList, val seq: Long)
