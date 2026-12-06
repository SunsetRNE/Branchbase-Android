package com.branchbase.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `nativeGitInitSsl` 状态串解析的钉子（纯函数，不依赖 Android / native）。
 *
 * 形状契约见 [GitSslInit] 与 `core/src/bridge/jni.rs` 的 `nativeGitInitSsl`：
 * `""` / `callback-only:<原文>` / `ERROR:...`。这里钉住三件事：
 *
 * 1. callback-only **不是失败**（Android `no-stdio` 下的正常形状，原文要留住）；
 * 2. `ERROR:` 才是真失败；
 * 3. 没见过的形状**按失败处理**，不猜成成功（猜成成功 = 静默把「CA 没准备好」带进运行时）。
 */
class GitSslInitTest {

    @Test
    fun `空串表示 CA 已装进 store（旧 so 的成功形状）`() {
        assertEquals(GitSslInit.StoreApplied, GitSslInit.parse(""))
        assertEquals(GitSslInit.StoreApplied, GitSslInit.parse(null))
    }

    @Test
    fun `callback-only 带出 libgit2 原文且不算失败`() {
        val detail = "OpenSSL error: failed to load certificates: BIO_new_file failed"
        val parsed = GitSslInit.parse("${GitSslInit.CALLBACK_ONLY_PREFIX}$detail")
        assertEquals(GitSslInit.CallbackOnly(detail), parsed)
    }

    @Test
    fun `callback-only 没有原文时给可读占位`() {
        val parsed = GitSslInit.parse(GitSslInit.CALLBACK_ONLY_PREFIX)
        assertTrue("占位不能为空", (parsed as GitSslInit.CallbackOnly).detail.isNotBlank())
    }

    @Test
    fun `ERROR 前缀按真失败处理并去掉前缀`() {
        assertEquals(
            GitSslInit.Failed("写证书文件失败: Permission denied"),
            GitSslInit.parse("ERROR:写证书文件失败: Permission denied"),
        )
        // 带稳定码的形状原样保留（码进日志，界面不解析这一层）
        assertEquals(
            GitSslInit.Failed("REPO_WRITE_FAILED:写证书失败"),
            GitSslInit.parse("ERROR:REPO_WRITE_FAILED:写证书失败"),
        )
    }

    @Test
    fun `未知形状不猜成成功`() {
        val parsed = GitSslInit.parse("something else")
        assertTrue("未知形状必须落到 Failed，实际 $parsed", parsed is GitSslInit.Failed)
    }
}
