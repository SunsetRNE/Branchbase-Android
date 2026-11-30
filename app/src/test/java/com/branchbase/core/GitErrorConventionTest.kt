package com.branchbase.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 桥接层**错误约定**的钉子：`null` = 成功，非空 = 失败原因。
 *
 * 背景（真机上看得见的那种坏）：`gitResetSoft` / `gitResetHardRemote` / `gitAmend` 曾经返回
 * `Boolean`，把 native 的 `ERROR:…` 文本就地丢掉。决策页只能显示
 * 「XXX 失败（原因见日志）」—— 而**日志里根本没有那条原因**（谁都没记）。
 * 用户拿到的是「失败了，但不知道为什么」，也没法自己处理。
 *
 * 第二次踩坑（issue #2）：协作与仓库管理那一节另起了一份私有归一化副本，把「空串」当成
 * 成功的唯一形状。而 POST/PATCH 成功返回的是 **JSON 响应体**，于是建分支、开 PR、合并、
 * 评论、关 issue、改默认分支、改资料这些写操作在服务端已成功、界面却弹被截断的原始 JSON
 * （评论重试还会重复发送）。所以本文件同时钉住两件事：
 *
 * 1. 归一化的**行为**：成功（空串**或 JSON 正文**）→ null、失败去前缀、超长截断；
 * 2. 归一化的**唯一性**：`RustBridge` 里不得再有第二份按「是否为空」判失败的副本。
 */
class GitErrorConventionTest {

    @Test
    fun `成功返回 null`() {
        assertNull("native 成功时返回空串，包装必须折成 null", engineErrorOrNull(""))
    }

    @Test
    fun `成功的 JSON 响应体不是错误`() {
        // 真机形状：POST /repos/{o}/{r}/issues/{n}/comments 201 返回整条评论。
        // 旧副本把这段正文当成失败原因，弹窗里就是 `{"url":"https://api.github.com/...`
        assertNull(
            "200/201 的响应体是正文，不是错误",
            engineErrorOrNull("""{"id":1,"url":"https://api.github.com/repos/o/r/issues/comments/1"}"""),
        )
        assertNull(
            engineErrorOrNull("""{"sha":"abc123","merged":true,"message":"Pull Request successfully merged"}"""),
        )
        // 列表端点（如 PATCH /repos/{o}/{r} 后回读）也可能回数组
        assertNull(engineErrorOrNull("[]"))
    }

    @Test
    fun `源码里不得再有按空串判失败的副本`() {
        // 执法者：归一化只能走 engineErrorOrNull 这一份实现。
        // 出现第二份副本时，它的判断口径迟早与这一份分叉——上一次分叉就代价了 11 个写操作。
        val source = java.io.File("src/main/java/com/branchbase/core/RustBridge.kt").readText()
        assertFalse(
            "不得再按「是否为空」判失败：成功的写操作会返回 JSON 体",
            source.contains("isBlank()) null"),
        )
        assertFalse("不得再定义私有归一化副本", source.contains("private fun err("))
        assertFalse("不得用旧的 160 字符截断口径", source.contains("take(160)"))
    }

    @Test
    fun `失败去掉 ERROR 前缀后透传原因`() {
        assertEquals("nff: 推送被拒（远端领先）", engineErrorOrNull("ERROR:nff: 推送被拒（远端领先）"))
        assertEquals("找不到 refs/remotes/origin/main", engineErrorOrNull("ERROR:找不到 refs/remotes/origin/main"))
    }

    @Test
    fun `超长原因截断到 300 字符`() {
        val long = "ERROR:" + "x".repeat(500)
        assertEquals(300, engineErrorOrNull(long)?.length)
    }

    @Test
    fun `分叉三态必须能被决策页认出来_码与旧写法都认`() {
        // 生产形状：`ERROR:NFF:<旧文案>`（见 core/src/git/mod.rs 的 map_push_error）
        assertEquals("nff", gitTriState("ERROR:NFF:nff: 推送被拒（远端领先）: non-fast-forward"))
        assertEquals("nff", gitTriState("ERROR:NFF:nff: 本地与远端分叉（non-fast-forward）"))
        // 兼容还没重编的 .so（旧版吐的是小写前缀，虽然它被 `未知错误: ` 挡着从来没生效过）
        assertEquals("nff", gitTriState("ERROR:nff: 推送被拒（远端领先）"))
        // 成功与普通失败
        assertNull("成功返回空串", gitTriState(""))
        assertEquals("push 失败: boom", gitTriState("ERROR:push 失败: boom"))
    }

    @Test
    fun `不是 ERROR 开头的返回按成功处理`() {
        // native 的写操作成功返回空串；非空且不以 ERROR: 开头的返回属于「非预期但不算失败」，
        // 与旧 Boolean 实现的判定保持一致（!startsWith("ERROR:")），避免行为漂移
        assertNull(engineErrorOrNull("unexpected-but-not-an-error"))
    }
}
