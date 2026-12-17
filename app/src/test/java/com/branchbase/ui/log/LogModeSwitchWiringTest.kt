package com.branchbase.ui.log

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日志页双档切换（时间流 / 原始日志）的**结构性钉子**（源码级，套路同 `ProfileTopCardsWiringTest`）。
 *
 * 595 起这两档住在顶栏右上角的轨道卡里，正文里的通栏分段控件已经砍掉。位置、样式、落点任何一环
 * 被改掉，表现都是「切换不见了」或「样式退回旧的那一套」，所以把机械可判定的几条钉住：
 *
 * | # | 钉子 | 为什么 |
 * |---|---|---|
 * | 1 | 轨道卡接在顶栏中间槽并钉右缘，两档文案仍是时间流 / 原始日志 | 位置是用户要求的一部分（右上角，不是正文里） |
 * | 2 | 正文里不再有 `CardSegments`，全文件只剩抽屉那一处 | 同一个切换不许有两个入口；抽屉的三档是另一回事 |
 * | 3 | 轨道卡是灰底轨道 + 滑动白胶囊 + 图标牌 | 用户裁决的样式（「整块灰底轨道 + 滑动白胶囊」，带图标） |
 * | 4 | 段高度只定下限、命中区 48dp | 大字体下不切字；32dp 的卡面不能把触控目标也缩到 32dp |
 */
class LogModeSwitchWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    private val logPath = "src/main/java/com/branchbase/ui/log/LogScreen.kt"
    private val trackPath = "../ui-kit/src/main/java/com/branchbase/uikit/TrackSwitchCard.kt"

    /** `anchor`（以 `(` 结尾）之后到**配平**的右圆括号为止的那一段 —— 取一次调用的实参区。 */
    private fun callAfter(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
        var depth = 1
        var i = start + anchor.length
        while (i < src.length) {
            when (src[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
            i++
        }
        throw AssertionError("$anchor 没有配平的右圆括号")
    }

    /** `anchor` 之后到**配平**的右花括号为止的那一段 —— 取一个函数体。 */
    private fun blockAfter(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
        var depth = 0
        var i = start + anchor.length - 1
        while (i < src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
            i++
        }
        throw AssertionError("$anchor 没有配平的右花括号")
    }

    // ── ① 位置：顶栏右上角 ────────────────────────────────────────────────

    @Test
    fun `双档切换在顶栏中间槽且钉右缘`() {
        val header = callAfter(source(logPath), "PageHeaderScaffold(")
        assertTrue("轨道卡必须接在顶栏的 center 槽里", header.contains("center = {"))
        assertTrue("轨道卡必须钉在右缘（CenterEnd）", header.contains("contentAlignment = Alignment.CenterEnd"))
        val card = callAfter(header, "TrackSwitchCard(")
        assertTrue("第一段必须是时间流", card.contains("R.string.label_timeline"))
        assertTrue("第二段必须是原始日志", card.contains("R.string.label_raw_log"))
        assertTrue("切换必须写回 mode", card.contains("mode = LogMode.entries[it]"))
    }

    // ── ② 正文里不再有通栏分段控件 ────────────────────────────────────────

    @Test
    fun `正文不再有分段控件_抽屉那一处保留`() {
        val src = source(logPath)
        assertEquals(
            "LogScreen 里只该剩抽屉那一处 CardSegments（正文那处已挪到顶栏）",
            1,
            Regex("""CardSegments\(""").findAll(src).count(),
        )
        assertTrue(
            "剩下的 CardSegments 必须在筛选抽屉里",
            blockAfter(src, "private fun LogFilterDrawer(").contains("CardSegments("),
        )
        assertFalse("正文里不许再出现「双档」分段控件的旧注释", src.contains("// 双档：弹簧动画分段控件"))
    }

    // ── ③ 样式：灰底轨道 + 滑动白胶囊 + 图标 ──────────────────────────────

    @Test
    fun `轨道卡是灰底轨道加滑动白胶囊且带图标`() {
        val track = source(trackPath)
        assertTrue("轨道必须是整块灰底（Primer.Gray150）", track.contains("background(Primer.Gray150, TrackShape)"))
        assertTrue("选中胶囊必须是白胶囊（Primer.BackgroundPrimary）", track.contains("capsuleColor = Primer.BackgroundPrimary"))
        assertTrue("胶囊必须画成圆角矩形", track.contains("drawRoundRect("))
        assertTrue("胶囊必须滑动（animateFloatAsState）", track.contains("animateFloatAsState("))
        assertTrue("胶囊位置必须在绘制阶段读（滑动时不重排）", track.contains("slide.value"))
        assertTrue("水波纹必须裁在胶囊形状里", track.contains(".clip(CapsuleShape)"))
        assertTrue("每一段必须带图标牌（TintChip）", track.contains("TintChip("))
        assertTrue("选中段的图标牌走主色", track.contains("if (selected) TintRole.ACCENT else TintRole.NEUTRAL"))
    }

    // ── ④ 高度下限与命中区 ────────────────────────────────────────────────

    @Test
    fun `段高度只定下限且命中区不小于_48dp`() {
        val track = source(trackPath)
        assertTrue("段内容必须 heightIn(min = SegmentMinHeight)", track.contains("heightIn(min = SegmentMinHeight)"))
        assertTrue("段下限高度必须是 28dp（+ 上下内衬 = 顶栏小卡的 32dp）", track.contains("SegmentMinHeight = 28.dp"))
        assertTrue("命中区下限必须是 48dp", track.contains("SegmentMinHit = 48.dp"))
        assertFalse("轨道卡里不许出现定高（大字体下会切字）", Regex("""\.height\(\d+\.dp\)""").containsMatchIn(track))
    }
}
