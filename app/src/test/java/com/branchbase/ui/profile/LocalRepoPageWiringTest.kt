package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「本地仓库」的**仓库操作页**（2026-12-24：原贴底弹窗拆成独立页面）的接线钉子（源码级）。
 *
 * 为什么钉在源码上：这些都只表现成真机行为 —— JVM 单测里既没有 Compose 运行时，也跑不起 libgit2。
 * 四条裁决（2026-12-24）：
 *
 * 1. 抽屉 → 独立页面（`LocalPage.Repo`），按分支管理页的版式重绘；
 * 2. 「进入 Git 工作台」砍掉（工作台在混合侧边轨道里）；
 * 3. 子页做完回**调用它的那个页面**（栈顶弹出，不写死回列表）；
 * 4. 头像刷新进顶栏 ⋮；推荐卡固定在操作区下面；状态不用「·」拼成一句。
 */
class LocalRepoPageWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val screen = source("src/main/java/com/branchbase/ui/profile/SubPageScreens.kt")
    private val ui = source("src/main/java/com/branchbase/ui/profile/LocalRepoUi.kt")

    /** 操作页组件的正文（从签名到状态卡之前）。 */
    private val page: String
        get() {
            val start = ui.indexOf("internal fun LocalRepoPage(")
            assertTrue("找不到 LocalRepoPage（签名改了就同步这条钉子）", start >= 0)
            return ui.substring(start, ui.indexOf("\n/** 状态卡", start))
        }

    @Test
    fun `列表行打开的是仓库操作页`() {
        assertTrue("列表行要点开 LocalPage.Repo", screen.contains("onClick = { openPage(LocalPage.Repo(name)) }"))
        assertTrue("操作页要挂在列表那一层（删除确认 / 知识卡 / Snackbar 才叠得上）", screen.contains("LocalRepoPage("))
        assertFalse("贴底弹窗不许再回来", ui.contains("LocalRepoActionSheet") || screen.contains("sheetRepo"))
    }

    @Test
    fun `子页做完回调用它的那个页面`() {
        assertFalse("不许写死跳页（page = LocalPage.X）", screen.contains("page = LocalPage."))
        assertTrue("子页的左上角返回只弹栈顶", screen.contains("onBack = { goBack() }"))
        assertTrue("系统返回键也只弹栈顶", screen.contains("else -> goBack()"))
        assertTrue("提交流程的两步（暂存 + 身份）做完一起退", screen.contains("pages.last() is LocalPage.Stage"))
        assertTrue("删掉仓库后回列表", screen.contains("while (pages.size > 1) pages.removeAt(pages.lastIndex)"))
    }

    @Test
    fun `页内动作做完后重读状态`() {
        assertTrue("拉取 / 推送完成后都要重读", Regex("""repoReloadKey\+\+""").findAll(screen).count() >= 2)
        assertTrue("状态读取要跟着页面与重读键", screen.contains("LaunchedEffect(page, repoReloadKey)"))
        assertTrue("换仓库时旧状态一帧都不许露出来", screen.contains("repoStatusName == name"))
    }

    @Test
    fun `操作页自己的口径`() {
        val p = page
        assertFalse("页面里不许用「·」把事实连成一行", p.contains(" · "))
        assertFalse("工作台入口已砍", p.contains("action_open_workbench") || p.contains("Terminal"))
        assertTrue("头像刷新在顶栏菜单里", p.contains("DropdownMenu(") && p.contains("R.string.action_refresh_avatar"))
        assertTrue("撤销在第一个提交时置灰并说明", p.contains("status?.hasParent") && p.contains("enabled = canUndo"))
        assertTrue("推荐卡固定在操作区下面", p.indexOf("label_team_dev_recommend") > p.indexOf("label_branch_section"))
        assertTrue("删除在最后的危险区", p.indexOf("action_delete_local_copy") > p.indexOf("label_team_dev_recommend"))
    }
}
