package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `GitPanelStage` 的钉子 —— **它已降级为兼容映射**（`docs/specs/side-rail-design.md` §6.1 单 2）。
 *
 * 侧栏换载体后，档位由根层宿主的 `RailStage`（收起 / 展开 / 组件页 / 子页）持有；
 * `GitPanelStage` 保留给「四档内容宿主 `GitPanelContent(kind)`」这一层语义：
 * `Expanded(kind)` ↔ 组件页开在某一档、`Collapsed` ↔ 收起。`panelDepth` / `panelBack` /
 * `panelDirection` / `initialGitPanelStage` 在生产代码里**已无调用点**（最后一条断言钉的就是这个）。
 *
 * 纯函数本身留着并继续钉：它们写错的表现是「在浮层里按返回，整个仓库页一下子没了」——
 * 只有真机连按才试得出来；`available` 那条同理（「待接入」标在已落地的档上）。
 */
class GitPanelStageTest {

    @Test
    fun `层级：收起 0 展开 1`() {
        assertEquals(0, panelDepth(GitPanelStage.Collapsed))
        assertEquals(1, panelDepth(GitPanelStage.Expanded(GitPanelKind.Workspace)))
        // 段与段之间是同级：深度只由「展开没展开」决定
        assertEquals(
            panelDepth(GitPanelStage.Expanded(GitPanelKind.Workspace)),
            panelDepth(GitPanelStage.Expanded(GitPanelKind.Graph)),
        )
    }

    @Test
    fun `返回：展开退回收起，收起时不动`() {
        assertEquals(
            GitPanelStage.Collapsed,
            panelBack(GitPanelStage.Expanded(GitPanelKind.Workspace)),
        )
        assertEquals(
            GitPanelStage.Collapsed,
            panelBack(GitPanelStage.Expanded(GitPanelKind.Graph)),
        )
        // 否则「收起状态下按返回」会把浮层重新弹开，比没反应更糟
        assertEquals(GitPanelStage.Collapsed, panelBack(GitPanelStage.Collapsed))
    }

    @Test
    fun `方向：展开 +1 收起 -1 同级 0`() {
        assertEquals(
            1,
            panelDirection(GitPanelStage.Collapsed, GitPanelStage.Expanded(GitPanelKind.Workspace)),
        )
        assertEquals(
            -1,
            panelDirection(GitPanelStage.Expanded(GitPanelKind.Workspace), GitPanelStage.Collapsed),
        )
        assertEquals(0, panelDirection(GitPanelStage.Collapsed, GitPanelStage.Collapsed))
    }

    @Test
    fun `同级切换（两段之间）不位移`() {
        assertEquals(
            0,
            panelDirection(
                GitPanelStage.Expanded(GitPanelKind.Workspace),
                GitPanelStage.Expanded(GitPanelKind.Graph),
            ),
        )
    }

    @Test
    fun `已落地的档才标可用：四个档全部落地`() {
        // 这条钉子的前身写的是「阶段 0 只有工作区档可用」—— 阶段 1 把「提交图」接上之后
        // 没人来改它，于是它一直替那个**错的**状态站岗。现在改成按「真的接上了没有」表态。
        assertTrue("工作区：阶段 0", GitPanelKind.Workspace.available)
        assertTrue("提交图：阶段 1", GitPanelKind.Graph.available)
        assertTrue("引用树：阶段 2", GitPanelKind.Refs.available)
        assertTrue("文件历史：阶段 4（1.0.100）", GitPanelKind.FileHistory.available)
        // 「待接入」这条通路现在没有用户了（四个档都落地），但机制留着：
        // 下一个档（提交详情 / 管理页之类）照样靠它标「待接入」而不是装死
        assertEquals(
            "没有任何档是待接入了 —— 标签条上那句「待接入」目前在界面上不会出现",
            0,
            GitPanelKind.entries.count { !it.available },
        )
    }

    @Test
    fun `宿主真的渲染的档不许标成待接入`() {
        // 源码级钉子：`available` 与「宿主里有没有那个分支」是同一件事的两处写法，
        // 分开维护过一次就漏了（阶段 1 的提交图）。对着四档内容宿主查一遍。
        val host = functionBody(
            source("src/main/java/com/branchbase/ui/repository/GitWorkspacePanel.kt"),
            "fun GitPanelContent(",
        )
        val rendered = Regex("""GitPanelKind\.(\w+)\s*->""").findAll(host)
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("没在内容宿主里找到任何已渲染的档，正则或函数签名变了", rendered.isNotEmpty())
        val stale = GitPanelKind.entries.filter { it.name in rendered && !it.available }
        assertEquals(
            "宿主已经渲染这些档，available 却还是 false —— 组件页会一直标「待接入」：$stale",
            emptyList<GitPanelKind>(),
            stale,
        )
    }

    @Test
    fun `深链接带 openGitPanel 时直接展开在工作区`() {
        // 设置 → 本地仓库 的「进入」：落点是工作台，不是收起态（少点一次）。
        // 换载体后由根层宿主消费 `GitRailHost.deepLink` 打开「工作区」组件页，
        // 这条纯函数保留为兼容映射（`Expanded(Workspace)` ↔ 组件页 `git.workspace`）。
        assertEquals(
            GitPanelStage.Expanded(GitPanelKind.Workspace),
            initialGitPanelStage(openGitPanel = true),
        )
        assertEquals(GitPanelStage.Collapsed, initialGitPanelStage(openGitPanel = false))
    }

    @Test
    fun `已降级为兼容映射：抽屉删了，生产代码里没有调用点`() {
        // 贴底抽屉整块删除（`GitWorkbenchSheet.kt`）；档位与返回退档改由根层的 `RailStage` 持有。
        // 这条钉子防「有人以为旧函数还在用、于是又接回一个半截的抽屉」。
        assertFalse(
            "贴底抽屉已删除：src/main/java/com/branchbase/ui/repository/GitWorkbenchSheet.kt",
            File("src/main/java/com/branchbase/ui/repository/GitWorkbenchSheet.kt").exists(),
        )
        val stageFile = File("src/main/java/com/branchbase/ui/repository/GitPanelStage.kt")
        val mainSources = File("src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.canonicalPath != stageFile.canonicalPath }
            .toList()
        val callers = listOf("panelBack(", "panelDepth(", "panelDirection(", "initialGitPanelStage(")
            .flatMap { token -> mainSources.filter { it.readText().contains(token) } }
            .map { it.name }
            .distinct()
        assertEquals(
            "这些函数已降级为兼容映射，生产代码里不该再有调用点（注释里也别提）：$callers",
            emptyList<String>(),
            callers,
        )
    }

    private fun source(relative: String): String {
        val f = File(relative)
        assertTrue("找不到源文件：${f.absolutePath}", f.exists())
        return f.readText()
    }

    /**
     * 顶层函数的正文（从签名到下一个行首 `}`）。
     *
     * 源码级钉子必须**限定在目标函数里**：同一个文件里 `gitPanelKindLabel` 的 `when` 穷尽了
     * 四个档（那是取名字，不代表已经渲染），整文件扫会把「文件历史」也算成已渲染。
     */
    private fun functionBody(src: String, signature: String): String {
        val start = src.indexOf(signature)
        assertTrue("找不到函数：$signature", start >= 0)
        val end = src.indexOf("\n}\n", start)
        return if (end > start) src.substring(start, end) else src.substring(start)
    }
}
