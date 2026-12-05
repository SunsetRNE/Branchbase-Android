package com.branchbase.ui.repository

/**
 * 「这份仓库是以什么身份到我手上的」——比 [RepoRelation] 更细一层，只用于本地仓库页的
 * 选择/分组，不参与写权限判定（那是 [RepoRelation.canWrite] 的职责）。
 *
 * GitHub 的 `/user/repos?affiliation=owner,collaborator,organization_member` 会把三种来源混在一起：
 * - **账号持有**：`owner.login == 我`；
 * - **协助者**：`owner` 是个人账号，我被邀请协作（或对个人仓库有 push）；
 * - **团队**：`owner` 是组织，我通过组织成员/团队授权拿到权限；
 * - **只读**：能看见但没有写权限（公开仓库，或只给了 read 的私有仓库）。
 *
 * ## 已知边界（不要在界面上说死）
 *
 * 仅凭仓库 JSON **分不清**「组织成员/团队授权」和「组织仓库的外部协作者」：两者都表现为
 * `owner.type = Organization` + `permissions.push = true`。要精确区分需要 `/user/orgs`
 * （或 `read:org`）再查团队；在拿到那份数据之前，组织仓库统一归入「团队」（更接近用户的
 * 心理分类：我在这个组织里能推它），而不是单独造一个“不确定”档。
 *
 * ## 归属（versionCode 458 / B6b）
 *
 * 纯类型 + 纯函数、零依赖，随列表页的行卡一起搬进 `:feature-browse`；可见性本来就是 public，
 * 壳里个人页 / 本地仓库页的调用点一行未改，`RepoAccessKindTest` 随代码搬进模块的 `src/test`。
 */
enum class RepoAccessKind {
    OWNER,
    COLLABORATOR,
    TEAM,
    READ_ONLY,
}

/**
 * 由仓库 JSON 的字段推导访问身份（纯函数，便于单测）。
 *
 * 不猜：`owner.type` 缺失（老缓存 / 非 GitHub 响应）时按「个人协助者」处理；
 * `me` 为空（未登录）时不做 owner 判定。
 */
fun repoAccessKindOf(
    ownerLogin: String?,
    ownerType: String?,
    me: String,
    canPush: Boolean,
): RepoAccessKind {
    if (!ownerLogin.isNullOrBlank() && me.isNotBlank() && ownerLogin.equals(me, ignoreCase = true)) {
        return RepoAccessKind.OWNER
    }
    if (canPush) {
        return if (ownerType.equals("Organization", ignoreCase = true)) {
            RepoAccessKind.TEAM
        } else {
            RepoAccessKind.COLLABORATOR
        }
    }
    return RepoAccessKind.READ_ONLY
}
