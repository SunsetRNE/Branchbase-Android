package com.branchbase.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 权限判定（[checkLoginScopes]）的钉子。
 *
 * 判定是登录流程里「缺必需项就拦一下」的唯一依据，所以四条必须钉死：
 * 1. **拿不到 ≠ 没权限**：`null` / 空串 / 纯空白一律是「无法核对」，绝不判成缺失；
 * 2. **必需 4 项**：`repo` / `read:user` / `read:org` / `notifications`；其余 4 项可选，缺了不拦；
 * 3. **逐项精确匹配**：`public_repo` 不算 `repo`（`"public_repo".contains("repo")` 为真）；
 * 4. **覆盖关系**：`user` 覆盖 `read:user`、`admin:org` / `write:org` 覆盖 `read:org`、`project` 覆盖
 *    `read:project`、`repo` 覆盖 `notifications` —— GitHub 发令牌时会把被覆盖的 scope 归一掉，
 *    按字面逐项比会把「八项都申请了」的令牌误判成缺权限（真机上踩过）。
 */
class ScopeCheckTest {

    private val all = KEY_LOGIN_SCOPES.joinToString(",")

    @Test
    fun `八项全齐时不拦`() {
        val check = checkLoginScopes(all)
        assertFalse(check.unknown)
        assertFalse(check.needsGate)
        assertEquals(emptyList<String>(), check.missingRequired)
        assertEquals(emptyList<String>(), check.missingOptional)
        assertEquals(8, check.grantedCount)
        assertTrue(check.states.all { it == ScopeRowState.GRANTED })
    }

    @Test
    fun `缺必需项要拦`() {
        // 缺 read:org（也没有能覆盖它的 admin:org / write:org）
        val check = checkLoginScopes("repo,read:user,notifications,user,read:project,delete_repo,workflow")
        assertFalse(check.unknown)
        assertTrue(check.needsGate)
        assertEquals(listOf("read:org"), check.missingRequired)
        assertEquals(emptyList<String>(), check.missingOptional)
        assertEquals(7, check.grantedCount)
        assertEquals(
            ScopeRowState.MISSING_REQUIRED,
            check.states[KEY_LOGIN_SCOPES.indexOf("read:org")],
        )
    }

    @Test
    fun `被覆盖的 scope 算已授予`() {
        // GitHub 归一化：同时申请 read:user 与 user，拿回来的列表里只有 user
        val check = checkLoginScopes("repo,user,read:org,notifications,read:project,delete_repo,workflow")
        assertFalse(check.unknown)
        assertFalse(check.needsGate)
        assertEquals(emptyList<String>(), check.missingRequired)
        assertEquals(8, check.grantedCount)
        assertEquals(
            ScopeRowState.GRANTED,
            check.states[KEY_LOGIN_SCOPES.indexOf("read:user")],
        )
    }

    @Test
    fun `组织与项目的覆盖关系`() {
        // admin:org 覆盖 read:org；project 覆盖 read:project（user 不在覆盖关系里，要自己给）
        val check = checkLoginScopes("repo,read:user,admin:org,notifications,user,project,delete_repo,workflow")
        assertFalse(check.needsGate)
        assertEquals(emptyList<String>(), check.missingRequired)
        assertEquals(emptyList<String>(), check.missingOptional)
        assertEquals(8, check.grantedCount)
    }

    @Test
    fun `write_org 覆盖 read_org`() {
        val check = checkLoginScopes("repo,read:user,write:org,notifications,read:project,delete_repo,workflow")
        assertFalse(check.needsGate)
        assertEquals(ScopeRowState.GRANTED, check.states[KEY_LOGIN_SCOPES.indexOf("read:org")])
    }

    @Test
    fun `repo 覆盖 notifications`() {
        // 通知接口接受 notifications 或 repo：只有 repo 也够用
        val check = checkLoginScopes("repo,read:user,read:org,user,read:project,delete_repo,workflow")
        assertFalse(check.needsGate)
        assertEquals(ScopeRowState.GRANTED, check.states[KEY_LOGIN_SCOPES.indexOf("notifications")])
    }

    @Test
    fun `只缺可选项不拦`() {
        val check = checkLoginScopes("repo,read:user,read:org,notifications,user,read:project")
        assertFalse(check.needsGate)
        assertEquals(emptyList<String>(), check.missingRequired)
        assertEquals(listOf("delete_repo", "workflow"), check.missingOptional)
        assertEquals(
            ScopeRowState.MISSING_OPTIONAL,
            check.states[KEY_LOGIN_SCOPES.indexOf("workflow")],
        )
    }

    @Test
    fun `null 是无法核对而不是没权限`() {
        // 细粒度密钥不报 x-oauth-scopes 头 / 探测失败：只能说「不知道」，不能拦人
        val check = checkLoginScopes(null)
        assertTrue(check.unknown)
        assertFalse(check.needsGate)
        assertEquals(emptyList<String>(), check.missingRequired)
        assertEquals(emptyList<String>(), check.missingOptional)
        assertEquals(0, check.grantedCount)
        assertTrue(check.states.all { it == ScopeRowState.UNKNOWN })
        assertNull(check.granted)
    }

    @Test
    fun `空串与纯空白同样是无法核对`() {
        listOf("", "   ", "\t", "\n").forEach { raw ->
            val check = checkLoginScopes(raw)
            assertTrue("「$raw」应判成无法核对", check.unknown)
            assertFalse(check.needsGate)
            assertTrue(check.states.all { it == ScopeRowState.UNKNOWN })
        }
    }

    @Test
    fun `一个权限都没给时八项全缺`() {
        // 原文非空 = 「拿到了信息」且里面一项都没有 —— 这才是真的没权限
        val check = checkLoginScopes("gist")
        assertFalse(check.unknown)
        assertTrue(check.needsGate)
        assertEquals(listOf("repo", "read:user", "read:org", "notifications"), check.missingRequired)
        assertEquals(listOf("user", "read:project", "delete_repo", "workflow"), check.missingOptional)
        assertEquals(0, check.grantedCount)
    }

    @Test
    fun `大小写与空格不影响判定`() {
        val check = checkLoginScopes(
            " Repo , READ:USER ,read:org,Notifications, user , read:project, delete_repo, workflow ",
        )
        assertFalse(check.unknown)
        assertFalse(check.needsGate)
        assertEquals(8, check.grantedCount)
    }

    @Test
    fun `空格分隔的原文也认`() {
        // x-oauth-scopes 头用逗号；换令牌响应里的 scope 可能用空格 —— 两种都要认
        val check = checkLoginScopes(KEY_LOGIN_SCOPES.joinToString(" "))
        assertFalse(check.unknown)
        assertFalse(check.needsGate)
        assertEquals(8, check.grantedCount)
    }

    @Test
    fun `public_repo 不算 repo`() {
        val check = checkLoginScopes("public_repo,read:user,read:org,notifications")
        assertTrue(check.needsGate)
        assertEquals(listOf("repo"), check.missingRequired)
        assertEquals(
            ScopeRowState.MISSING_REQUIRED,
            check.states[KEY_LOGIN_SCOPES.indexOf("repo")],
        )
    }

    @Test
    fun `状态列表与展示清单同序`() {
        val check = checkLoginScopes("repo")
        assertEquals(KEY_LOGIN_SCOPES.size, check.states.size)
        // 界面按 states 的下标画清单：顺序必须与展示清单（介绍页 / 权限页共用）一致
        assertEquals(KEY_LOGIN_SCOPES, LOGIN_SCOPE_ITEMS.map { it.scope })
        assertEquals(ScopeRowState.GRANTED, check.states.first())
        // repo 还覆盖 notifications，所以是 2 项
        assertEquals(2, check.grantedCount)
        assertEquals(ScopeRowState.GRANTED, check.states[KEY_LOGIN_SCOPES.indexOf("notifications")])
    }

    @Test
    fun `必需与可选的划分钉住`() {
        val check = checkLoginScopes("gist")
        val required = KEY_LOGIN_SCOPES.filterIndexed { i, _ -> check.states[i] == ScopeRowState.MISSING_REQUIRED }
        val optional = KEY_LOGIN_SCOPES.filterIndexed { i, _ -> check.states[i] == ScopeRowState.MISSING_OPTIONAL }
        assertEquals(listOf("repo", "read:user", "read:org", "notifications"), required)
        assertEquals(listOf("user", "read:project", "delete_repo", "workflow"), optional)
    }
}
