package com.branchbase.ui.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新提示接线的钉子（规格 `docs/specs/update-feed-design.md` §10）。
 *
 * 这一串（设置入口 → 二级页 → 引导页 → 宿主 → 公告条）全是「忘了接也照样编译」的环节：
 * 少接一处，界面不报错，只是更新页进不去 / 引导页不出现 / 公告条不显示。所以按源码钉住。
 * 周期任务随批次 5 往这里加。
 */
class UpdateWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    private val gate = "src/main/java/com/branchbase/ui/auth/CommitModeGuide.kt"
    private val host = "src/main/java/com/branchbase/ui/update/UpdateHost.kt"

    @Test
    fun `更新宿主挂在门的整层且按是否进主界面分流`() {
        val text = source(gate)
        assertTrue(
            "UpdateHost 在 PageSwitcher 之后（同一层），不挂在某一格里",
            Regex("""PageSwitcher\([\s\S]*?\n        UpdateHost\(""").containsMatchIn(text),
        )
        assertTrue("普通更新与公告条要等进了主界面", text.contains("mainActive = route == GateRoute.Main"))
        assertTrue("宿主按当前该不该画分流", source(host).contains("visibleSurfaces(surfaces, mainActive)"))
    }

    @Test
    fun `追更引导夹在提交模式引导与主界面之间`() {
        val text = source(gate)
        assertTrue(
            "路由顺序：提交模式没配 → 追更没问 → 主界面",
            Regex("""!configured -> GateRoute\.Guide[\s\S]{0,80}?!followAsked -> GateRoute\.UpdateGuide[\s\S]{0,80}?else -> GateRoute\.Main""")
                .containsMatchIn(text),
        )
        assertTrue("三格各有深度", text.contains("data object UpdateGuide : GateRoute"))
        assertTrue(
            "引导页也有「再按一次退出」",
            Regex("""GateRoute\.UpdateGuide -> \{[\s\S]{0,160}?PageBackHandler\(enabled = true\)""").containsMatchIn(text),
        )
    }

    @Test
    fun `引导页两张卡都把追更与已问过落盘`() {
        val text = source(gate)
        // 只看引导页那一格：O1 的补记也写「已问过」，但不在这一格里。
        val guide = text.substringAfter("GateRoute.UpdateGuide -> {").substringBefore("GateRoute.Main ->")
        assertTrue(guide.contains("setUpdateFollow(context, true)"))
        assertTrue(guide.contains("setUpdateFollow(context, false)"))
        assertEquals("两张卡各写一次「已问过」", 2, Regex("""setUpdateFollowAsked\(context\)""").findAll(guide).count())
    }

    @Test
    fun `老用户不补问且判据不是品牌时刻`() {
        val text = source(gate)
        assertTrue(text.contains("installedBeforeUpdateGuide(context)"))
        assertTrue(
            "品牌时刻在首次安装的第一次启动就播完，不能当老用户的判据",
            !text.contains("brandMomentPlayed"),
        )
    }

    @Test
    fun `公告条在切换器之上占位`() {
        val text = source(gate)
        val banner = text.indexOf("AnnouncementBanner(banner.item")
        val switcher = text.indexOf("PageSwitcher(")
        assertTrue("公告条要放在切换器上面", banner in 0 until switcher)
        assertTrue("公告条垫掉状态栏后，下面不再重复让位", text.contains("consumeWindowInsets(WindowInsets.statusBars)"))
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
    fun `立即更新走应用内下载_强制更新留去下载页`() {
        val text = source(host)
        assertTrue(
            "「立即更新」应发起应用内下载",
            text.contains("UpdateInstall.download(context, prompt.build.applicationId, prompt.track, downloadTitle)"),
        )
        assertTrue(
            "强制更新要留「去下载页」",
            Regex("""if \(prompt\.forced\) \{[\s\S]{0,200}?action_open_download_page""").containsMatchIn(text),
        )
        assertTrue("正文末尾给「查看完整说明」", text.contains("R.string.action_view_release_notes"))
    }

    @Test
    fun `安装前再查一遍包名与签名`() {
        val install = source("src/main/java/com/branchbase/core/update/UpdateInstall.kt")
        assertTrue(install.contains("archiveIdentity(app, file)"))
        assertTrue(install.contains("identity.packageName != applicationId"))
        assertTrue("同包更新比本机指纹", install.contains("signatureFingerprint(app)"))
        assertTrue("跨通道比目标通道的钥匙", install.contains("channelFingerprint(applicationId)"))
        assertTrue("校验不过就删包", Regex("""if \(!ok\) \{[\s\S]{0,120}?file\.delete\(\)""").containsMatchIn(install))
        assertTrue("只在下载完成那一刻拉起安装器", install.contains("DownloadStatus.COMPLETED"))
    }

    @Test
    fun `设置页有自动更新与通道两行`() {
        val screen = source("src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt")
        assertTrue(screen.contains("R.string.label_update_auto"))
        assertTrue(screen.contains("R.string.label_update_channel"))
        assertTrue("通道面板两行由纯函数给", screen.contains("channelOptions(feed, context.packageName)"))
        assertTrue("另一个通道走并排安装的同一条下载链路", screen.contains("UpdateInstall.download("))
    }

    @Test
    fun `五个键集中声明`() {
        val keys = source("src/main/java/com/branchbase/ui/settings/SettingsKeys.kt")
        listOf("UPDATE_FOLLOW", "UPDATE_TRACK", "UPDATE_CHECK_INTERVAL", "UPDATE_FOLLOW_ASKED", "UPDATE_AUTO").forEach {
            assertTrue("缺键：$it", keys.contains("const val $it"))
        }
    }

    @Test
    fun `手动检查与进主界面的检查走同一份真源`() {
        val screen = source("src/main/java/com/branchbase/ui/update/UpdateSettingsScreen.kt")
        assertTrue("「检查更新」交给 UpdateRuntime", screen.contains("UpdateRuntime.checkNow(context)"))
        assertTrue("结果贴着那一行显示", screen.contains("UpdateRuntime.manual.collectAsState()"))
        assertTrue("9 档间隔逐个列出", screen.contains("UpdateInterval.entries.forEach"))
        assertTrue("进主界面按间隔节流拉一次", source(host).contains("UpdateRuntime.refreshIfDue(context)"))
    }
}
