package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预测性返回的钉子。
 *
 * 手势本身在 JVM 里跑不了（没有 Compose 运行时、也没有系统手势），所以这里钉两件事：
 * 1. **映射**（纯函数）：拖到 1 也不能超过半屏 —— 映射写错只有真机滑一下才知道；少钉一条就会
 *    出现「手指刚过阈值页面就整个消失」；
 * 2. **接线**（源码级）：`PageSwitcher` 必须注册预测性处理器、只平移不缩放、低版本/关闭动效
 *    必须退回普通 `BackHandler`、取消要走 `NonCancellable` 复位 —— 少一条都是「手势拖完回不去」。
 */
class PredictiveBackTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 只留代码行（去掉整行注释与 import）：KDoc 里到处是这些词，不滤掉计数会被文档打爆。 */
    private fun code(path: String): String = source(path).lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    private val switcherPath = "src/main/java/com/branchbase/ui/navigation/PageTransitions.kt"
    private val predictivePath = "src/main/java/com/branchbase/ui/navigation/PredictiveBack.kt"

    // ── 映射（纯函数） ──

    @Test
    fun `拖到一半只走一小段_不是半屏`() {
        assertEquals(0f, predictiveOffset(0f), 0.0001f)
        assertEquals(PREDICTIVE_DRAG_FRACTION * 0.5f, predictiveOffset(0.5f), 0.0001f)
        assertEquals(PREDICTIVE_DRAG_FRACTION, predictiveOffset(1f), 0.0001f)
    }

    @Test
    fun `越界与负数被夹住`() {
        assertEquals(PREDICTIVE_DRAG_FRACTION, predictiveOffset(2f), 0.0001f)
        assertEquals(PREDICTIVE_DRAG_FRACTION, predictiveOffset(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0f, predictiveOffset(-1f), 0.0001f)
    }

    @Test
    fun `拖满也留一半在屏上_否则像页面凭空消失`() {
        assertTrue(
            "progress=1 时页面位移必须明显小于一屏（当前 ${predictiveOffset(1f)}）",
            predictiveOffset(1f) <= 0.5f,
        )
        assertTrue("但也不能小到看不出在跟手", predictiveOffset(1f) >= 0.3f)
    }

    // ── 接线（源码级） ──

    @Test
    fun `PageSwitcher 注册预测性返回而不是裸 BackHandler`() {
        val text = code(switcherPath)
        assertTrue(
            "子页那一格必须注册 PredictivePageBackHandler（手势进度驱动位移）",
            text.contains("PredictivePageBackHandler("),
        )
        assertTrue(
            "预览状态每格一份（提交后旧页带着手势位移退场，不能影响别的格）",
            text.contains("predictive: PredictiveBackPreview = remember { PredictiveBackPreview() }"),
        )
        assertTrue(
            "位移必须在 graphicsLayer 里读（只失效绘制，不触发每帧重组）",
            text.contains("if (p != 0f) translationX = p * size.width"),
        )
        assertEquals(
            "位移只许两处：手势位移一处 + 两格模式的进场 / 退场位移一处（与覆盖过渡同一条：任何一帧只有一页在动）",
            2,
            Regex("translationX").findAll(text).count(),
        )
        assertTrue(
            "两格的进场 / 退场位移必须走 graphicsLayer（只失效绘制），而且只给 Cover 档",
            text.contains("CellMotion.Cover -> if (s != 1f) translationX += (1f - s) * size.width"),
        )
        assertTrue(
            "左缘阴影跟着手势位移画（提交后旧页带着位移在屏上退场，不能只在当前页时画）",
            Regex("""drawContent\(\)\s+val p = predictive\.offset\.value\s+if \(p > 0f\) \{""").containsMatchIn(text),
        )
    }

    @Test
    fun `手势只平移不缩放_全屏缩放会让文字重采样`() {
        val text = code(switcherPath)
        assertTrue(
            "预测性返回的位移里不许叠 scale（2026-09 的缩放+视差已经因为发虚退回过一次）",
            !Regex("scale[XY]? =").containsMatchIn(text.substringAfter("val p = predictive.offset.value")),
        )
    }

    @Test
    fun `低版本与关闭动效必须退回普通 BackHandler`() {
        val text = code(predictivePath)
        assertTrue("必须按 API 34 判是否支持手势进度", text.contains("predictiveBackSupported"))
        assertTrue("关闭动效档不做预览", text.contains("!MotionRuntime.animates"))
        assertTrue(
            "退回时仍然是当帧返回（BackHandler），不能白白等一段收尾动画",
            text.contains("BackHandler(enabled = handle, onBack = onBack)"),
        )
        assertTrue(
            "是否该抢返回键必须走 shouldHandleBack（退场中的旧页永远放手）",
            text.contains("shouldHandleBack(enabled, LocalPageActive.current)"),
        )
    }

    @Test
    fun `取消要能复位_提交直接返回不补位移`() {
        val text = code(predictivePath)
        assertTrue(
            "取消时在已取消的协程里复位，必须 NonCancellable 包住",
            text.contains("withContext(NonCancellable)"),
        )
        assertTrue(
            "取消后必须把异常原样抛出（不能吞掉协程取消语义）",
            text.contains("throw cancel"),
        )
        assertTrue(
            "提交不许先把位移补到 1：旧页补到出屏后、新页下一帧才组合，中间整屏只剩底色" +
                "（2026-12-18 真机确认的侧滑返回空白）",
            !text.contains("animateTo(1f"),
        )
        val collectAt = text.indexOf("events.collect")
        val backAt = text.indexOf("onBack()", collectAt)
        assertTrue("手势 flow 结束后必须直接执行返回（新页当帧在旧页底下就位）", collectAt in 0..<backAt)
        val catchAt = text.indexOf("} catch (cancel", backAt)
        assertTrue(
            "onBack() 之后不能再挂起：这一格随即变成退场页、处理器被取消，取消分支会把位移弹回 0",
            catchAt > backAt && text.substring(backAt, catchAt).trim() == "onBack()",
        )
    }

    @Test
    fun `清单开启 OnBackInvoked 回调`() {
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue(
            "不开 enableOnBackInvokedCallback 系统不会发手势进度，侧滑永远不会跟手",
            manifest.contains("android:enableOnBackInvokedCallback=\"true\""),
        )
    }

    @Test
    fun `activity-compose 必须是带 PredictiveBackHandler 的版本`() {
        val toml = source("../gradle/libs.versions.toml")
        val version = Regex("""activityCompose\s*=\s*"([0-9.]+)"""").find(toml)?.groupValues?.get(1)
        assertTrue("libs.versions.toml 里找不到 activityCompose", version != null)
        val (major, minor) = version!!.split(".").map { it.toInt() }
        assertTrue(
            "PredictiveBackHandler 是 activity 1.9.0 起才有的（当前 $version）",
            major > 1 || (major == 1 && minor >= 9),
        )
    }

    @Test
    fun `四种返回操作各留一条日志`() {
        val text = code(predictivePath)
        val collectAt = text.indexOf("events.collect")
        val catchAt = text.indexOf("} catch (cancel", collectAt)
        assertTrue("手势第一次跟手时记「开始」", text.contains("Logger.ui(backPhaseLabel(BackPhase.START)"))
        val commitAt = text.indexOf("Logger.ui(backPhaseLabel(if (followed) BackPhase.COMMIT else BackPhase.NO_GESTURE)")
        assertTrue("提交 / 无手势按有没有跟手走过二选一", commitAt > collectAt)
        assertTrue("这条日志必须在 onBack() 之前", commitAt < text.indexOf("onBack()", collectAt))
        val cancelAt = text.indexOf("Logger.ui(backPhaseLabel(BackPhase.CANCEL)")
        assertTrue("取消那条必须在 catch 里", cancelAt > catchAt)
    }

    @Test
    fun `日志名字是纯函数`() {
        val labels = BackPhase.entries.map { backPhaseLabel(it) }
        assertEquals("四个名字互不相同", 4, labels.toSet().size)
        listOf(BackPhase.START, BackPhase.COMMIT, BackPhase.CANCEL).forEach {
            assertTrue("手势的三个阶段都以「侧滑返回」开头：$it", backPhaseLabel(it).startsWith("侧滑返回"))
        }
        assertTrue(backPhaseLabel(BackPhase.NO_GESTURE).startsWith("返回 · 无手势"))
    }
}
