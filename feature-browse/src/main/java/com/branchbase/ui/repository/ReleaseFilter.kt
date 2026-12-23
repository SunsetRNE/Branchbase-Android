package com.branchbase.ui.repository

/**
 * 发布页顶栏数量卡浮窗里的**视图**（2026-12-23 用户裁决：单列清单，全部 / 发行版 / 预发行版 / 标签）。
 *
 * 前三档是同一份发布列表的三种口径（纯客户端筛选，不重新取数）；`TAGS` 是另一份数据
 * （`GET /repos/{o}/{r}/tags`），画的是标签列表。
 *
 * 口径说明：GitHub 网页端的发布页并没有「发行版 / 预发行版」筛选（侧栏只有 Releases 与 Tags 两项），
 * 这两档按用户描述做，不照抄网页端。
 */
enum class ReleaseView {
    /** 全部：发布列表原样（草稿只在这里出现 —— 列表接口只对有写权限的人返回草稿）。 */
    ALL,

    /** 发行版：已正式发布的（既不是草稿、也不是预发行版）。 */
    RELEASES,

    /** 预发行版：标了预发布、且已发出去的。 */
    PRERELEASES,

    /** 标签：标签列表（标签名 + 提交 + 日期）。 */
    TAGS,
    ;

    /** 是不是默认那一档（数量卡只有在这一档不是默认时，才标出「有筛选在生效」）。 */
    val isDefault: Boolean get() = this == ALL
}

/**
 * 这一条发布算不算 [view] 那一档。
 *
 * 草稿两边都不算：它还没发出去，「发行版 / 预发行版」说的是发出去的东西。
 * `TAGS` 画的不是发布，统一返回 false（调用方在那一档走标签列表）。
 */
fun ReleaseItem.matches(view: ReleaseView): Boolean = when (view) {
    ReleaseView.ALL -> true
    ReleaseView.RELEASES -> !draft && !prerelease
    ReleaseView.PRERELEASES -> !draft && prerelease
    ReleaseView.TAGS -> false
}
