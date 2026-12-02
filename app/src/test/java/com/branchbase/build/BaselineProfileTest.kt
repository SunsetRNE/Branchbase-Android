package com.branchbase.build

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自建 baseline profile 的源码级钉子（2026-12-02 / 工单 407）。
 *
 * 背景：仓库此前**没有**自建 profile，`assets/dexopt/baseline.prof` 一直存在是因为
 * `profileinstaller` 的传递依赖把依赖自带的规则合并进来（review #4 P0-1(c) 的更正）。
 * 本单加的 `app/src/main/baseline-prof.txt` 才是「我们自己的冷启/热路径」。
 *
 * 这里钉的是**内容不会悄悄消失**：文件路径、启动入口规则、app 规则数量、以及
 * `apk-stats.py` 的产物断言仍在。AGP 是否真的把它编进 APK 由构建任务
 * `compile<Variant>ArtProfile` 与 CI 的 `apk-stats --require-baseline-profile` 负责。
 */
class BaselineProfileTest {

    private val profile = File("src/main/baseline-prof.txt")
    private val apkStats = File("../tools/build/apk-stats.py")

    @Test
    fun `profile 文件存在且不是空文件`() {
        assertTrue("缺少 app/src/main/baseline-prof.txt（AGP 9.0.0 实测认这个路径）", profile.isFile)
        assertTrue("profile 不能是空文件", profile.length() > 0)
    }

    @Test
    fun `冷启动入口必须有规则`() {
        val text = profile.readText()
        // 这两个类是冷启链路的头：Application.onCreate → MainActivity.onCreate → 根组合。
        // 类名被 R8 改了也不影响：规则在 R8 之前消费，两者都是 manifest 里保名的类。
        assertTrue("缺少 BranchbaseApp 的启动规则", text.contains("Lcom/branchbase/BranchbaseApp;->"))
        assertTrue("缺少 MainActivity 的启动规则", text.contains("Lcom/branchbase/MainActivity;->"))
    }

    @Test
    fun `app 侧规则数量足够覆盖核心页面`() {
        val appRules = profile.readLines()
            .map { it.trim() }
            .filter { it.startsWith("HSPLcom/branchbase/") }
        assertTrue("app 规则只有 ${appRules.size} 条，至少应有 30 条", appRules.size >= 30)
        // 顶层三个列表 + 仓库/搜索/设置 + 缓存层，各抽一个。
        listOf(
            "com/branchbase/ui/home/HomeScreenKt",
            "com/branchbase/ui/notification/NotificationScreenKt",
            "com/branchbase/ui/profile/ProfileScreenKt",
            "com/branchbase/ui/repository/RepositoryScreenKt",
            "com/branchbase/ui/search/SearchScreenKt",
            "com/branchbase/cache/PageCache",
            "com/branchbase/core/RustBridge",
        ).forEach { cls ->
            assertTrue("缺少核心类 $cls 的规则", appRules.any { it.contains(cls) })
        }
    }

    @Test
    fun `规则使用 HSPL 标记而不是裸方法名`() {
        val rules = profile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue("profile 里没有规则", rules.isNotEmpty())
        assertTrue(
            "每条规则都应以 HSPL 标记开头（与依赖自带 profile 的写法一致）",
            rules.all { it.startsWith("HSPL") },
        )
        assertTrue("至少有一条 `**(**)` 类级规则", rules.any { it.contains("->**(**)") })
    }

    @Test
    fun `apk-stats 脚本仍会断言 baseline profile 存在`() {
        assertTrue("缺少 tools/build/apk-stats.py", apkStats.isFile)
        val text = apkStats.readText()
        assertTrue(
            "apk-stats 必须检查 assets/dexopt/baseline.prof（CI 靠它把「有 profile」变成门禁）",
            text.contains("assets/dexopt/baseline.prof"),
        )
        assertTrue(
            "apk-stats 必须能断言 icons 类数上限",
            text.contains("--max-icons-classes"),
        )
    }
}
