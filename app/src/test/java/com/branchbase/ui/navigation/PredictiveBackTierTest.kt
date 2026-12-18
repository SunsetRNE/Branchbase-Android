package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 按拖动距离分档的预测性返回（`PredictiveBackTier.kt`）的钉子。
 *
 * 手势本身在 JVM 里跑不了（没有 Compose 运行时、也没有系统手势），所以这里钉两件事：
 * 1. **分档**（纯函数）：拖过门槛才算「远」—— 门槛写错只有真机滑一下才知道；
 * 2. **接线**（源码级）：页面体驱动的是这一格自己的位移；近处松手页面弹回原位、远处松手位移留给
 *    切换器带走、取消要复位、非手势返回走近档 —— 少一条都是「滑完回不去」或「退错一层」。
 */
class PredictiveBackTierTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /** 只留代码行（去掉整行注释与 import）：KDoc 里到处是这些词，不滤掉会被文档打爆。 */
    private fun code(path: String): String = source(path).lines()
        .filterNot { line ->
            val t = line.trimStart()
            t.startsWith("import") || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }
        .joinToString("\n")

    private val switcherPath = "src/main/java/com/branchbase/ui/navigation/PageTransitions.kt"
    private val tierPath = "src/main/java/com/branchbase/ui/navigation/PredictiveBackTier.kt"

    // ── 分档（纯函数） ──

    @Test
    fun `拖过门槛才算远`() {
        assertFalse("没拖也算远就退不出子目录了", isFarDrag(0f))
        assertFalse(isFarDrag(FAR_DRAG_PROGRESS - 0.01f))
        assertTrue(isFarDrag(FAR_DRAG_PROGRESS))
        assertTrue(isFarDrag(1f))
    }

    @Test
    fun `门槛落在够得着但不碍事的区间`() {
        // 系统的 progress 通常刚过半个屏幕就饱和到 1：门槛太高，日常侧滑永远够不着「远」；
        // 太低，短促的侧滑就退出整页，「近」档形同虚设。
        assertTrue("门槛不该高过 0.8（当前 $FAR_DRAG_PROGRESS）", FAR_DRAG_PROGRESS <= 0.8f)
        assertTrue("门槛不该低于 0.4（当前 $FAR_DRAG_PROGRESS）", FAR_DRAG_PROGRESS >= 0.4f)
    }

    // ── 接线（源码级） ──

    @Test
    fun `页面体拿得到这一格的位移`() {
        val text = code(switcherPath)
        assertTrue(
            "分档返回必须驱动切换器这一格自己的位移，页面才会跟手",
            text.contains("LocalPredictiveBackPreview provides predictive"),
        )
    }

    @Test
    fun `按松手那一刻的距离判档`() {
        val text = code(tierPath)
        assertTrue("进度要记下来（提交时系统不再补发事件）", text.contains("last = event.progress"))
        assertTrue("提交时按最后一个进度判档", text.contains("val farDrag = followed && isFarDrag(last)"))
        assertTrue("非手势返回没有距离可谈，一律走近档", text.contains("BackHandler(enabled = handle, onBack = near)"))
        assertTrue(
            "是否该抢返回键必须走 shouldHandleBack（退场中的旧页永远放手）",
            text.contains("shouldHandleBack(enabled, LocalPageActive.current)"),
        )
    }

    @Test
    fun `近处弹回原位_远处位移留给切换器_取消复位`() {
        val text = code(tierPath)
        assertTrue(
            "近处松手：页面留在原地，位移弹回 0（要 NonCancellable：近档之后这一格可能立刻不再注册）",
            text.contains("withContext(NonCancellable) {") && text.contains("preview.offset.animateTo(0f, CoverMotion.spec())"),
        )
        assertFalse("不许把位移补到 1（那一段屏幕只剩底色）", text.contains("animateTo(1f"))
        assertTrue("取消后必须把异常原样抛出", text.contains("throw cancel"))
        val nearAt = text.indexOf("near()")
        val farAt = text.indexOf("far()")
        assertTrue("两档各有一个落点", nearAt > 0 && farAt > 0)
        assertTrue(
            "远处松手之后不能再动位移（切换器要带着手势位移退场）",
            text.substring(farAt, text.indexOf("} else {", farAt)).let { !it.contains("animateTo") },
        )
    }
}
