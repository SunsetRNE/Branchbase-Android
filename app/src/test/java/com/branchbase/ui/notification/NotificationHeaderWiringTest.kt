package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息页顶栏「**标题行 + 右侧三枚图标**」结构的源码级钉子。
 *
 * ## 为什么钉源码
 *
 * 这一版的三个改动全都在「肉眼才看得见、编译照过」的那一类：
 * 三枚动作从标题行下面的一整行卡片压成图标并进标题行、徽标从胶囊改成圆、
 * 图标靠长按气泡解释自己。JVM 单测里没有 Compose 运行时也没有像素，
 * 所以按仓库里已有的套路（`FloatingLayeringTest` / `GlassBackdropTest`）钉**结构**：
 * 谁和谁在同一行、谁走哪个原语、哪些写法不许回来。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class NotificationHeaderWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去注释后的源码：钉的是「代码里有没有这件事」，注释里写着同样的词不算。 */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .lines()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    private val screenPath = "src/main/java/com/branchbase/ui/notification/NotificationScreen.kt"
    private val panelPath = "src/main/java/com/branchbase/ui/notification/NotificationPanel.kt"
    private val navBadgePath = "src/main/java/com/branchbase/ui/navigation/CountBadge.kt"
    private val hintPath = "../ui-kit/src/main/java/com/branchbase/uikit/HintTooltip.kt"

    private val topBar: String by lazy {
        val body = code(screenPath).substringAfter("private fun TopBar(").substringBefore("\n}\n")
        assertTrue("找不到 TopBar 的函数体（锚点写歪了）", body.contains("NotifActionRow("))
        body
    }

    private val actionRow: String by lazy {
        val body = code(panelPath).substringAfter("fun NotifActionRow(")
            .substringBefore("private fun NotifIconAction(")
        assertTrue("找不到 NotifActionRow 的函数体（锚点写歪了）", body.contains("NotifIconAction("))
        body
    }

    private val iconAction: String by lazy {
        val body = code(panelPath).substringAfter("private fun NotifIconAction(")
            .substringBefore("\n}\n")
        assertTrue("找不到 NotifIconAction 的函数体（锚点写歪了）", body.contains("HintTooltip("))
        body
    }

    private val iconBadge: String by lazy {
        val body = code(panelPath).substringAfter("private fun BoxScope.NotifIconBadge(")
            .substringBefore("\n}\n")
        assertTrue("找不到 NotifIconBadge 的函数体（锚点写歪了）", body.contains("RoundCountBadge("))
        body
    }

    // ── ① 顶栏只有一行：三枚动作在标题行右侧 ──────────────────────────────────

    @Test
    fun `顶栏只有一行_动作钉在右缘`() {
        // 顶栏改走统一组件后，「把动作推到右侧」由 PageHeaderCards 的 actions 槽负责（不再手写 weight）。
        val slotAt = topBar.indexOf("actions = {")
        val actionsAt = topBar.indexOf("NotifActionRow(")
        assertTrue("三枚动作必须交给统一顶栏的 actions 槽（由它钉在右缘）", slotAt > 0)
        assertTrue("三枚动作必须在 actions 槽里（否则会被标题挤在左边）", actionsAt > slotAt)
        assertFalse(
            "顶栏不许再套一层 Column：那正是「标题行下面还有一整行」的形状",
            topBar.contains("Column("),
        )
    }

    @Test
    fun `标题徽标走圆形原语_旧胶囊写法不许回来`() {
        assertTrue("标题未读徽标必须走 RoundCountBadge（1~2 位正圆 / 99+ 胶囊）", topBar.contains("RoundCountBadge("))
        assertFalse(
            "标题徽标又写回了「CircleShape + 横向 padding」的胶囊（单数字也会被撑成椭圆）",
            topBar.contains("padding(horizontal = 7.dp, vertical = 1.dp)"),
        )
    }

    // ── ② 三枚动作：纯图标 + 角标 + 长按提示 ─────────────────────────────────

    @Test
    fun `三枚动作都是图标按钮_不再有文字卡`() {
        assertEquals("筛选 / 刷新 / 已读各一枚 NotifIconAction", 3, Regex("NotifIconAction\\(").findAll(actionRow).count())
        assertFalse("动作条又退回成 FloatingCardButton 文字卡", actionRow.contains("FloatingCardButton("))
        assertFalse("动作条又退回成 34dp 定高卡片", actionRow.contains(".height(34.dp)"))
        assertEquals(
            "三枚动作的提示文案都必须走资源（不在 Kotlin 里写死中文）",
            3,
            Regex("hint = stringResource\\(").findAll(actionRow).count(),
        )
    }

    @Test
    fun `筛选图标保留抽屉打开时的关闭变体`() {
        assertTrue(
            "抽屉打开时筛选图标要换成 ✕（与列表的「关掉我」呼应）",
            actionRow.contains("BranchbaseIcons.Filled.Close") && actionRow.contains("BranchbaseIcons.Filled.Tune"),
        )
    }

    @Test
    fun `图标按钮点击做动作_长按出提示气泡`() {
        assertTrue("图标按钮必须包在 HintTooltip 里（长按 = 提示）", iconAction.contains("HintTooltip("))
        assertTrue("提示气泡必须接上点击动作", iconAction.contains("onClick = onClick"))
        assertTrue("图标牌回到全 App 的标准尺寸 22dp", iconAction.contains("size = 22.dp"))
    }

    @Test
    fun `角标画在被裁剪的锚点之外`() {
        assertTrue("角标由 NotifIconAction 在锚点之外挂上去", iconAction.contains("NotifIconBadge("))
        assertTrue("计数走右上角角标", iconBadge.contains("RoundCountBadge(") && iconBadge.contains("Alignment.TopEnd"))
        assertFalse(
            "角标又回到 HintTooltip 的 content 里：那个锚点被 clip(CircleShape) 裁成圆，" +
                "压在牌角上的角标会被削成水滴形（真机截图确认过）",
            iconBadge.contains("HintTooltip("),
        )
    }

    @Test
    fun `角标计数为 0 时不画`() {
        assertTrue("筛选角标：生效维度数为 0 时不显示", actionRow.contains("count = activeDims.takeIf { it > 0 }"))
        assertTrue("已读角标：未读为 0 时不显示（角标写「0」是噪声）", actionRow.contains("count = unread.takeIf { it > 0 }"))
    }

    // ── ③ 提示气泡与圆形徽标只有一份实现 ─────────────────────────────────────

    @Test
    fun `提示气泡画在本组合里_以被长按的那颗图标为锚`() {
        val hint = code(hintPath)
        assertTrue(
            "气泡必须相对锚点摆放（读锚点尺寸 + offset），不跨窗口、不换坐标系",
            hint.contains("onSizeChanged") && hint.contains(".offset {"),
        )
        assertFalse(
            "不许再开 Popup 窗口：它的锚点是「调用所在的布局节点」，且 params.y 与 boundsInWindow() 不在同一坐标系（真机偏低约 24dp）",
            hint.contains("Popup("),
        )
        assertTrue(
            "气泡尺寸必须自己量（盒子与偏移用同一个值）",
            hint.contains("rememberTextMeasurer()"),
        )
        assertFalse(
            "不许改用 M3 的 TooltipBox：它的进出场不受 MotionRuntime 管、底色走 M3 默认容器色",
            hint.contains("TooltipBox("),
        )
        assertTrue("进场必须走 bubbleEnter（受动效三档管）", hint.contains("bubbleEnter("))
        assertTrue("气泡底色与文字必须成对取高强调角色", hint.contains("Primer.Gray900") && hint.contains("Primer.OnEmphasis"))
    }

    @Test
    fun `底栏角标与消息页共用同一个圆形徽标`() {
        assertTrue(
            "底栏角标必须走 RoundCountBadge（与消息页标题徽标 / 图标角标同一份形状规则）",
            code(navBadgePath).contains("RoundCountBadge("),
        )
    }
}
