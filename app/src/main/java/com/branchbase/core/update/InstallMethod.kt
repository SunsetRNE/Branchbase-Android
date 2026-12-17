package com.branchbase.core.update

/**
 * 静默安装的通道（2026-12-17 用户裁决，规格 `docs/specs/update-feed-design.md` §6.1）。
 *
 * 优先级 **root > adb（Shizuku / Stellar）> 系统安装器**。
 * 「安装方式」那个卡片槽让用户调默认选哪一档：没手动调过就是 [AUTO]（自动落在当前可用的最高一档），
 * 手动调过就以用户选的为准。
 */
enum class InstallMethod { AUTO, ROOT, ADB, INSTALLER }

/**
 * 这一刻按什么顺序试（**纯函数**）。
 *
 * - [InstallMethod.AUTO]：从链头开始，取可用的最高一档；
 * - 手动档：从用户选的那一档开始，那一档不可用时**顺延**到下一档，不失败；
 * - 结果永远以 [InstallMethod.INSTALLER] 收尾（系统安装器一定能用）。
 */
fun installOrder(preferred: InstallMethod, rootUsable: Boolean, adbReady: Boolean): List<InstallMethod> {
    val chain = listOf(InstallMethod.ROOT, InstallMethod.ADB, InstallMethod.INSTALLER)
    val start = if (preferred == InstallMethod.AUTO) InstallMethod.ROOT else preferred
    return chain.dropWhile { it != start }.filter { method ->
        when (method) {
            InstallMethod.ROOT -> rootUsable
            InstallMethod.ADB -> adbReady
            InstallMethod.INSTALLER -> true
            InstallMethod.AUTO -> false
        }
    }
}
