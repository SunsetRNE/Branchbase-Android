package com.branchbase.messages

/**
 * 首页「待处理」另两路（待我审查的 PR / 分配给我的议题）的**搜索取数端口**。
 *
 * ## 为什么单独一个端口
 *
 * 这两路发的是 `GET /search/issues`，与消息的 `GET /notifications` 不是同一个端点；
 * 但它们**共用**守护的 401 自愈 / 过期兜底 / 每轮一行日志（479 起同口径）。
 * 所以模块里只多一个「怎么发搜索」的注入点，策略只有一份实现；缓存键（`home:<name>`）
 * 与落库类型由壳按这一路另给一份缓存端口。
 *
 * 规格 `docs/specs/messages-module-design.md` §3 注明「首页另两路是否并入 `:messages` 留给
 * `:core-api` 那一单决定」—— 本端口只是取数注入，**不构成 L1 能力**。
 */
interface MessageSearch {
    /** 一次搜索；只有 2xx 才带 body，失败时 `status` 里有状态码（`null` = 没发出去 / 没回来）。 */
    suspend fun search(query: String): HttpResult
}
