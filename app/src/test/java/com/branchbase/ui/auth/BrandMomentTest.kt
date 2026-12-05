package com.branchbase.ui.auth

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 品牌时刻（`BrandMoment.kt` / `WelcomeScreen.kt`）的源码级钉子。
 *
 * Compose 运行时在 JVM 单测里没有，所以按仓库既有套路钉源码。四条：
 *
 * 1. **只在首次安装完整播放**：首启键 `brand_moment_played` 的声明与读写都在 `SettingsKeys.kt`；
 *    欢迎页读它，播完才写它（写之前要判 `firstLaunch`）。
 * 2. **关闭档直接终态**：`MotionLevel.OFF` 落到 `BrandMode.STATIC`，而 `STATIC` 直接返回终态帧。
 * 3. **交接帧尺寸是常量**：160dp 图标圆 + 112dp 字形（按 Android 12+ 启动画面规范推出来的，
 *    真机量到不同值时只改这两行）。
 * 4. **字形不在欢迎页内容里画**：字形由 `BrandLaunch` 画，欢迎页只放名称、标语与入口卡。
 */
class BrandMomentTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 去掉注释后的源码（查「代码里有没有某个符号」时，文档里提到它不算）。 */
    private fun code(path: String): String = source(path)
        .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        .replace(Regex("//.*"), "")

    private val brand = "src/main/java/com/branchbase/ui/auth/BrandMoment.kt"
    private val welcome = "src/main/java/com/branchbase/ui/auth/WelcomeScreen.kt"
    private val keys = "src/main/java/com/branchbase/ui/settings/SettingsKeys.kt"

    @Test
    fun `品牌时刻只在首次安装完整播放`() {
        val keysSrc = source(keys)
        assertTrue(
            "首启键必须声明在 SettingsKeys.kt（唯一声明处）",
            keysSrc.contains("const val BRAND_MOMENT_PLAYED = \"brand_moment_played\""),
        )
        assertTrue("缺读取函数 brandMomentPlayed(context)", keysSrc.contains("fun brandMomentPlayed(context: Context)"))
        assertTrue("缺写入函数 setBrandMomentPlayed(context)", keysSrc.contains("fun setBrandMomentPlayed(context: Context)"))

        val welcomeSrc = source(welcome)
        assertTrue(
            "欢迎页必须读首启键决定要不要完整播放（brandMoment && !brandMomentPlayed(context)）",
            welcomeSrc.contains("brandMomentPlayed(context)"),
        )
        val brandSrc = source(brand)
        assertTrue("播完必须落盘首启键", brandSrc.contains("setBrandMomentPlayed(context)"))
        assertTrue(
            "落盘前必须判首启 —— 否则每次冷启动都会把它写成「已播」",
            brandSrc.contains("if (firstLaunch && handoff && !settled) setBrandMomentPlayed(context)"),
        )
    }

    @Test
    fun `关闭档直接终态`() {
        val src = source(brand)
        assertTrue(
            "关闭档（与「新增账号」的不播）必须落到 STATIC",
            src.contains("motion == MotionLevel.OFF || !handoff || settled -> BrandMode.STATIC"),
        )
        assertTrue(
            "STATIC 必须直接返回终态帧（不经过交接帧、不等时钟）",
            src.contains("BrandMode.STATIC -> brandFinalFrame("),
        )
        assertTrue(
            "时钟必须用 withFrameMillis 推进（所有量是 t 的纯函数）",
            src.contains("withFrameMillis"),
        )
        assertFalse(
            "品牌时刻不许用 Animatable —— 被打断时会跳回起点重播",
            code(brand).contains("Animatable"),
        )
    }

    @Test
    fun `交接帧尺寸是常量`() {
        val src = source(brand)
        assertTrue("交接帧图标圆必须是 160dp 常量", src.contains("val HandoffIconSize = 160.dp"))
        assertTrue("交接帧字形必须是 112dp 常量", src.contains("val HandoffGlyphSize = 112.dp"))
        assertTrue("品牌位字形必须是 168dp 常量", src.contains("val HeroGlyphSize = 168.dp"))
    }

    @Test
    fun `字形不在欢迎页内容里画`() {
        val src = source(welcome)
        assertFalse(
            "字形由 BrandLaunch 画（暗场白、亮场 TextPrimary）—— 欢迎页内容里再画一次会出现两枚字形",
            src.contains("BranchGlyph("),
        )
        assertTrue("欢迎页内容由 BrandLaunch 的 content lambda 给出", src.contains("BrandLaunch("))
    }

    @Test
    fun `文字不做 opacity 淡入`() {
        val welcomeSrc = source(welcome)
        assertTrue(
            "名称 / 标语 / 入口卡的出现必须是同色遮罩淡出（RevealCover），文字本身恒为不透明",
            welcomeSrc.contains("RevealCover("),
        )
        assertFalse("欢迎页不再用 AnimatedVisibility 的淡入", welcomeSrc.contains("AnimatedVisibility"))

        val components = source("src/main/java/com/branchbase/ui/auth/LoginComponents.kt")
        assertTrue(
            "入口卡的阴影必须能单独淡入（shadowAlpha），卡面与内容恒为不透明",
            components.contains("shadowAlpha: Float = 1f"),
        )
    }

    @Test
    fun `遮罩的 alpha 必须包住底色`() {
        // 真机上踩过：graphicsLayer 写在 background 之后，alpha 只作用在遮罩自己的（空）内容上，
        // 底色永远不透明 —— 名称、标语与入口卡的内容全被盖没。修饰符链里靠前的先画、靠后的包住它。
        val src = code(welcome)
        val body = src.substringAfter("private fun BoxScope.RevealCover(").substringBefore("\n}")
        val layer = body.indexOf("graphicsLayer")
        val background = body.indexOf("background(")
        assertTrue("RevealCover 里必须有 graphicsLayer 与 background", layer >= 0 && background >= 0)
        assertTrue(
            "graphicsLayer 必须写在 background 之前（否则 alpha 管不到底色，遮罩永远不透明）",
            layer < background,
        )
        assertFalse(
            "遮罩自己不许再写 opacity（那才是真正的半透明内容）",
            body.contains(".alpha("),
        )
    }

    @Test
    fun `只有本进程第一次组合才播交接帧`() {
        val brandSrc = source(brand)
        assertTrue(
            "必须有进程级的冷启动判定（BrandSession.claimColdStart）",
            brandSrc.contains("object BrandSession") && brandSrc.contains("fun claimColdStart()"),
        )
        val welcomeSrc = source(welcome)
        assertTrue(
            "欢迎页必须用「brandMoment && coldStart」决定要不要从交接帧起播 —— " +
                "从子页返回、主题切换时重新组合不该再闪一下启动图标",
            welcomeSrc.contains("handoff = brandMoment && coldStart"),
        )
    }

    @Test
    fun `入口卡的宽度上限在 fillMaxWidth 之前`() {
        // fillMaxWidth 会先把 min = max 钉成父宽，写在它后面的 widthIn 会被夹回父宽（宽屏上铺满整屏）。
        val src = code(welcome)
        val body = src.substringAfter("private fun BoxScope.EntrySlot(").substringBefore("\n}")
        val limit = body.indexOf("widthIn(max = 360.dp)")
        val fill = body.indexOf("fillMaxWidth()")
        assertTrue("EntrySlot 里必须有 widthIn(max = 360.dp) 与 fillMaxWidth()", limit >= 0 && fill >= 0)
        assertTrue("widthIn 必须写在 fillMaxWidth 之前", limit < fill)
    }

    @Test
    fun `终态帧在 App 浅色时不能画暗场层`() {
        // 真机上踩过（从介绍页返回 / 主题切换后）：终态的亮场层是**透明**的，底由画布给；
        // 暗场层一旦铺满就露出深色画布，而内容仍按浅色调色 —— 黑底 + 白卡 + 黑字形。
        val src = code(brand)
        val body = src.substringAfter("private fun brandFinalFrame(").substringBefore("\n)")
        assertTrue(
            "终态帧的 darkAlpha 必须按主题分档（App 浅色 = 0f）：" +
                "浅色下亮场层透明，暗场层铺满会露出深色画布",
            body.contains("darkAlpha = if (appDark) 1f else 0f"),
        )
    }

    @Test
    fun `主题揭示在已落定时不许起动画`() {
        // 真机 2026-12-05（冷启动）：欢迎页的 DisposableEffect 在 apply 阶段就同步认领了揭示，
        // 早于 `LaunchedEffect` 下一帧才跑 —— 所以首次运行时 `claimed` 已经是 1，
        // `currentDark == outsideDark` + `r = 1` 直接落进「往回收」的动画，
        // 而那一刻被圆裁剪的是**反面主题**那份：浅色冷启动 = 整屏变暗再缩回开关，深色 = 整屏白闪。
        val src = code(brand)
        assertTrue(
            "已落定（target == 0 且 r 为 0 或 1）必须直接返回，别把反面主题整屏铺出来",
            src.contains("if (target == 0f && (r == 0f || r == 1f)) return@LaunchedEffect"),
        )
    }

    @Test
    fun `主题已变而揭示还没起跑时按 r 为 0 画`() {
        // 真机 2026-12-05（点主题开关）：效果晚一帧才跑，头一两帧新主题已经整屏画出来
        // （0.12–0.17s 的整屏闪），随后 r ≈ 0 时又因为 `r > 0f` 的条件闪回旧主题，然后才从开关扩散。
        val src = code(brand)
        assertTrue("要有 pending 判定（主题已变、揭示还没落定）", src.contains("val pending = currentDark != outsideDark"))
        assertTrue(
            "效果还没起跑的那一帧按 r = 0 画（旧主题铺底）",
            src.contains("val rEff = if (pending && r == 1f) 0f else r"),
        )
        assertTrue(
            "r == 0 也要算「揭示中」—— 那一刻圆内什么都没有，画面必须是圆外的旧主题",
            src.contains("val revealing = state.claimed > 0 && rEff < 1f && (pending || r > 0f)"),
        )
        assertTrue("圆的半径必须用 rEff", src.contains("circleShape(o, far * rEff)"))
        assertTrue("圆内是不是当前主题 = pending", src.contains("val insideIsCurrent = pending"))
    }

    @Test
    fun `交接帧图标与系统启动图标同形且圆心取屏幕中心`() {
        // 真机 2026-12-05（OnePlus PJD110 / Android 16）：系统启动图标是 160dp 的**圆角方形**（圆角≈69dp），
        // 按圆画会在交接处看到「方 → 圆」；且头几帧内容区比屏幕高约 12dp，跟着内容区取中会比系统图标低 6–18px。
        val src = code(brand)
        assertTrue("圆角半径必须是按厂商分档的常量", src.contains("internal val HandoffIconCorner"))
        assertTrue(
            "暗场层必须用圆角方形裁剪（交接帧与系统图标同形）",
            src.contains("iconShape(frame.darkCenter, frame.darkRadius, frame.darkCorner)"),
        )
        assertTrue("圆心必须按屏幕高度取中", src.contains("handoffCenterY(maxHeight, screenHeight)"))
        assertTrue(
            "屏幕高度走 LayoutPlan（窗口尺寸只由 AdaptiveLayout 读 LocalConfiguration）",
            src.contains("LocalLayoutPlan.current.window.heightDp"),
        )
    }
}
