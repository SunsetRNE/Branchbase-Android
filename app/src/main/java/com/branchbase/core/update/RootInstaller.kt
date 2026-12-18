package com.branchbase.core.update

import com.branchbase.core.root.RootAccess
import com.branchbase.core.root.rootInstallCommand
import java.io.File

/**
 * 经 root 静默安装（2026-12-17 用户裁决，规格 `docs/specs/update-feed-design.md` §6.1）。
 *
 * 与 [ShizukuInstaller] 同一个形状：可用才装，装不上就退回下一档（adb → 系统安装器）。
 * 命令固定 `--user 0`：只装到 0 号用户，不装到 999 / 998 / 997 等分身用户目录。
 * 包名与签名的校验在调用方（[UpdateInstall.verify]），root 不绕过它。
 */
object RootInstaller {

    private const val TAG = "RootInstall"
    private const val INSTALL_TIMEOUT_MS = 60_000L

    sealed interface Result {
        /** `pm install` 成功。 */
        data object Installed : Result

        /** 调用失败，或 `pm install` 报失败；[output] 是原话。 */
        data class Failed(val output: String) : Result

        /** 这一刻用不了（总开关没开 / 没授权）。 */
        data object Unavailable : Result
    }

    suspend fun install(file: File): Result {
        if (!RootAccess.isUsable()) return Result.Unavailable
        val result = RootAccess.exec(rootInstallCommand(file.absolutePath, file.length()), INSTALL_TIMEOUT_MS)
        return when {
            result.timedOut -> Result.Failed("超时")
            pmInstallSucceeded(result.output) -> Result.Installed
            else -> Result.Failed(result.output)
        }
    }
}
