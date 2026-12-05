package com.branchbase.ui.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「仓库是以什么身份到我手上的」分类（2026-11-28 本地仓库选择列表细化）。 */
class RepoAccessKindTest {

    @Test
    fun `owner 优先于组织与权限`() {
        assertEquals(
            RepoAccessKind.OWNER,
            repoAccessKindOf(ownerLogin = "me", ownerType = "Organization", me = "me", canPush = false),
        )
    }

    @Test
    fun `个人仓库有推送权限是协助者`() {
        assertEquals(
            RepoAccessKind.COLLABORATOR,
            repoAccessKindOf(ownerLogin = "someone", ownerType = "User", me = "me", canPush = true),
        )
    }

    @Test
    fun `组织仓库有推送权限归团队`() {
        assertEquals(
            RepoAccessKind.TEAM,
            repoAccessKindOf(ownerLogin = "org", ownerType = "Organization", me = "me", canPush = true),
        )
    }

    @Test
    fun `没有推送权限一律只读`() {
        assertEquals(
            RepoAccessKind.READ_ONLY,
            repoAccessKindOf(ownerLogin = "someone", ownerType = "User", me = "me", canPush = false),
        )
        assertEquals(
            RepoAccessKind.READ_ONLY,
            repoAccessKindOf(ownerLogin = "org", ownerType = "Organization", me = "me", canPush = false),
        )
    }

    @Test
    fun `owner type 缺失时按个人协助者退化`() {
        assertEquals(
            RepoAccessKind.COLLABORATOR,
            repoAccessKindOf(ownerLogin = "someone", ownerType = null, me = "me", canPush = true),
        )
    }

    @Test
    fun `同一 login 大小写不敏感`() {
        assertEquals(
            RepoAccessKind.OWNER,
            repoAccessKindOf(ownerLogin = "Me", ownerType = "User", me = "me", canPush = true),
        )
    }
}
