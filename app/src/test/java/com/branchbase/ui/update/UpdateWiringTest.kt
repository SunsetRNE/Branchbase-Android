package com.branchbase.ui.update

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新提示接线的钉子（规格 `docs/specs/update-feed-design.md` §10）。
 *
 * 这一串（设置入口 → 二级页 → 主界面宿主）全是「忘了接也照样编译」的环节：
 * 少接一处，界面不报错，只是更新页进不去 / 检查了不弹。所以按源码钉住。
 * 引导页与周期任务随批次 3 / 5 往这里加。
 */
class UpdateWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    @Test
    fun `更新宿主挂在主界面格里且在主界面之后`() {
        val text = source("src/main/java/com/branchbase/ui/auth/CommitModeGuide.kt")
        assertTrue(
            "UpdateHost 只挂在 GateRoute.Main，且在 MainScreen 之后（不打断登录与引导）",
            Regex("""GateRoute\.Main -> \{[\s\S]{0,600}?MainScreen\([\s\S]{0,400}?UpdateHost\(\)""")
                .containsMatchIn(text),
        )
    }

    @Test
    fun `设置页的入口与二级页都接上了`() {
        val sub = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
        assertTrue(
            "设置页应有「更新」入口",
            sub.contains("onOpenUpdate: () -> Unit") && sub.contains("onClick = onOpenUpdate"),
        )
        val profile = source("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue(
            "二级页要能打开",
            profile.contains("SubPage.Update -> com.branchbase.ui.update.UpdateSettingsScreen(onBack = { backSubPage() })"),
        )
        assertTrue("入口要能跳过去", profile.contains("onOpenUpdate = { openSubPage(SubPage.Update) }"))
        assertTrue(
            "「设置」下面的页要在 subPageDepth 里登记",
            Regex("""SubPage\.Monitor,\s*SubPage\.Update,""").containsMatchIn(profile),
        )
    }

    @Test
    fun `三个键集中声明`() {
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        listOf("UPDATE_FOLLOW", "UPDATE_TRACK", "UPDATE_CHECK_INTERVAL").forEach {
            assertTrue("缺键：$it", keys.contains("const val $it"))
        }
    }

    @Test
    fun `手动检查与进主界面的检查走同一份真源`() {
        val screen = source("src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt")
        assertTrue("「检查更新」交给 UpdateRuntime", screen.contains("UpdateRuntime.checkNow(context)"))
        assertTrue("结果贴着那一行显示", screen.contains("UpdateRuntime.manual.collectAsState()"))
        assertTrue("9 档间隔逐个列出", screen.contains("UpdateInterval.entries.forEach"))
        val host = source("src/main/java/com/branchbase/ui/update/UpdateHost.kt")
        assertTrue("进主界面按间隔节流拉一次", host.contains("UpdateRuntime.refreshIfDue(context)"))
    }
}
