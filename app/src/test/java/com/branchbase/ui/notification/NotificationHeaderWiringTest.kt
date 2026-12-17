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
 *
 * M6（versionCode 513）：顶栏与三枚动作搬进了 `:messages` 的 `ui/`，两个路径跟着改；
 * 提示文案由 `stringResource(R.string…)` 变成 `notifText(Notif…Key…)`。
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

    private val screenPath = "../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt"
    private val panelPath = "../messages/src/main/java/com/branchbase/messages/ui/NotificationPanel.kt"
    private val navBadgePath = "src/main/java/com/branchbase/ui/navigation/CountBadge.kt"
    private val hintPath = "../ui-kit/src/main/java/com/branchbase/uikit/HintTooltip.kt"
    private val hostPath = "../ui-kit/src/main/java/com/branchbase/uikit/BubbleHost.kt"
    private val mainActivityPath = "src/main/java/com/branchbase/MainActivity.kt"

    private val topBar: String by lazy {
        val body = code(screenPath).substringAfter("private fun NotifScaffold(").substringBefore("\n}\n")
        assertTrue("找不到 NotifScaffold 的函数体（锚点写歪了）", body.contains("NotifActionRow("))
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
            "三枚动作的提示文案都必须走文案 key（不在 Kotlin 里写死中文）",
            3,
            Regex("hint = notifText\\(").findAll(actionRow).count(),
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
    fun `角标中心压在牌的角上_不许往牌里缩`() {
        // 角标中心落在牌的角上 = TopEnd 对齐后往外挪「角标自己的半径」。
        assertTrue(
            "角标要按自己的半径往外挪（中心才落在牌的角上）",
            Regex("""offset\(x = badgeSize / 2, y = -badgeSize / 2\)""").containsMatchIn(iconBadge),
        )
        assertFalse(
            "角标又写死成 (22 − 14) / 2 = 4dp：角标往牌里缩 3dp，压住图标右上角的滑块，" +
                "同色的滑块从角标左下露一截，与角标连成一枚「对话气泡」（真机截图）",
            iconBadge.contains("offset(x = 4.dp"),
        )
    }

    @Test
    fun `筛选角标报结果条数_没有筛选生效时不画`() {
        assertTrue(
            "筛选角标：报当前筛选下的结果条数（含 0），没有筛选生效时不显示",
            actionRow.contains("count = resultCount.takeIf { filterActive }"),
        )
        assertFalse(
            "筛选角标又退回「生效维度数」：那个数与列表里看到的条数对不上（真机反馈）",
            actionRow.contains("activeDims"),
        )
        assertTrue(
            "结果条数必须与列表同一个口径（屏幕上这几行，含搜索词）；主列表换成另一套数据源（归档 / 搜索）时报它的行数",
            code(screenPath).contains("resultCount = if (altList != null) altRows?.size ?: 0 else listRows.size"),
        )
        assertTrue("已读角标：未读为 0 时不显示（角标写「0」是噪声）", actionRow.contains("count = unread.takeIf { it > 0 }"))
    }

    // ── ③ 提示气泡与圆形徽标只有一份实现 ─────────────────────────────────────

    @Test
    fun `提示气泡由根层宿主绘制_锚点只上报坐标`() {
        val hint = code(hintPath)
        val host = code(hostPath)
        // ── 锚点侧：只管手势与上报 ──
        assertTrue("气泡必须交给根层宿主（画在锚点自己的组合里会被列表盖住 / 落进状态栏 / 被 34dp 夹住）", hint.contains("LocalBubbleHost.current"))
        assertTrue("宿主缺失必须当场报错，不许静默不画", hint.contains("?: error("))
        assertTrue("锚点必须上报自己在窗口里的包围盒", hint.contains("boundsInWindow()"))
        assertTrue("点击与离开组合都要收起气泡", hint.contains("host.dismiss(") && hint.contains("DisposableEffect("))
        // ── 宿主侧：落位 / 尺寸 / 动效 ──
        assertTrue("气泡必须相对宿主层摆放（offset 的 lambda 版本：布局阶段读）", host.contains(".offset {"))
        assertTrue("落位必须走纯函数（可 JVM 单测，见 BubblePlacementTest）", host.contains("bubbleSide(") && host.contains("bubbleX(") && host.contains("bubbleY("))
        assertTrue("气泡尺寸必须自己量（盒子与偏移用同一个值）", host.contains("rememberTextMeasurer()"))
        assertTrue("跨窗口必须 fail-fast（Dialog / Popup / 另一个 Activity 各自是独立窗口）", host.contains("require("))
        assertTrue("进场必须走 bubbleEnter（受动效三档管）", host.contains("bubbleEnter("))
        assertTrue("气泡底色与文字必须成对取高强调角色", host.contains("Primer.Gray900") && host.contains("Primer.OnEmphasis"))
        // ── 两边都不许再开窗口 ──
        assertFalse(
            "不许再开 Popup 窗口：它的锚点是「调用所在的布局节点」，且 params.y 与 boundsInWindow() 不在同一坐标系（真机偏低约 24dp）",
            hint.contains("Popup(") || host.contains("Popup("),
        )
        assertFalse(
            "不许改用 M3 的 TooltipBox：它的进出场不受 MotionRuntime 管、底色走 M3 默认容器色",
            hint.contains("TooltipBox(") || host.contains("TooltipBox("),
        )
    }

    @Test
    fun `根层宿主包在侧轨外面`() {
        val main = code(mainActivityPath)
        val hostAt = main.indexOf("BubbleHost(")
        val railAt = main.indexOf("SideRailHost(")
        assertTrue("MainActivity 必须提供根层气泡宿主（HintTooltip 拿不到宿主会当场报错）", hostAt > 0)
        assertTrue(
            "气泡层要画在侧轨之上：宿主必须包在 SideRailHost 外面，否则侧轨按钮自己的长按提示会被侧轨盖住",
            hostAt < railAt,
        )
    }

    @Test
    fun `底栏角标与消息页共用同一个圆形徽标`() {
        assertTrue(
            "底栏角标必须走 RoundCountBadge（与消息页标题徽标 / 图标角标同一份形状规则）",
            code(navBadgePath).contains("RoundCountBadge("),
        )
    }
}
