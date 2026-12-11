package com.branchbase.messages.source

import com.branchbase.messages.MessageCache
import com.branchbase.messages.MessageEnv
import com.branchbase.messages.MessageHttp
import com.branchbase.messages.MessagePrefs
import com.branchbase.messages.MessageRemoteWrites
import com.branchbase.messages.MessageSession

/**
 * 消息逻辑层的装配点（规格 `docs/specs/messages-module-design.md` §2「装配」）。
 *
 * 壳建**一个**实例，把六个端口的实现交给它；换账号时由壳决定清什么（规格 §2 / §8 风险 4）。
 *
 * ## M2 只有端口与空实现
 *
 * 业务方法（首屏 / 分页 / 预览 / 富化 / 安全告警 / run 解析 / 写操作 / 快照 / 能力字段）
 * 随 M3 搬代码时一起长出来 —— **不预先发明没有调用方的 API**（434 造了 5 个接口、466 整组删的教训）。
 * 进程级状态（单飞 / 窗口 / 快照）将来是这一份的实例字段，而不是 `object` 的静态字段（规格 §1）。
 */
class MessageSources(
    val http: MessageHttp,
    val writes: MessageRemoteWrites,
    val cache: MessageCache,
    val session: MessageSession,
    val prefs: MessagePrefs,
    val env: MessageEnv,
)
