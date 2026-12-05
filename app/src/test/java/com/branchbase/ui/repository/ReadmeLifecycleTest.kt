package com.branchbase.ui.repository

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 420（M2 415）的源码钉子：README WebView 的**暂停 / 恢复**与**释放**。
 *
 * 现场（review #4 P1-10）：全仓没有一处 `webView.onPause()`，正文里的 JS（高度上报的 1s 轮询、
 * 翻译脚本、图片 load 事件）在退后台、滚出视口之后仍按自己的节奏跑；`ReadmeViewHolder.release()`
 * 只有一句 `destroy()` —— 三个 `@JavascriptInterface` 桥仍挂在上面，视图也可能还在父容器里。
 *
 * 这些都是「不报错、只是耗电 / 泄漏」的问题，JVM 上造不出 WebView，所以按源码钉住：
 * 1. 运行开关必须同时看「在窗口上」与「Activity ≥ STARTED」；
 * 2. 释放顺序必须是 停加载 → 摘桥 → 摘视图 → destroy；
 * 3. 不许再出现「只在 holder=null 时摘桥」的半套释放。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class ReadmeLifecycleTest {

    // B4b：渲染器搬进 :feature-browse；`RepositoryOverviewScreen`（页面级 release 的调用方）仍在 :app
    private val source = File("../feature-browse/src/main/java/com/branchbase/ui/repository/ReadmeWebView.kt").readText()

    @Test
    fun `WebView 有两把钥匙的暂停开关`() {
        assertTrue("要有运行开关", source.contains("private class WebViewRunGate"))
        assertTrue(
            "恢复条件必须是「在窗口上 且 Activity ≥ STARTED」",
            source.contains("val run = attached && started"),
        )
        assertTrue("要真的调 WebView.onPause()", source.contains("webView.onPause()"))
        assertTrue("要真的调 WebView.onResume()", source.contains("webView.onResume()"))
        // 生命周期
        assertTrue("生命周期观察者", source.contains("LifecycleEventObserver"))
        assertTrue("退后台要暂停", source.contains("Lifecycle.Event.ON_STOP"))
        assertTrue("回前台要恢复", source.contains("Lifecycle.Event.ON_START"))
        // 视图在窗口上
        assertTrue(
            "detach 时要暂停（LazyColumn 回收后不再跑 JS）",
            source.contains("override fun onViewDetachedFromWindow(v: View) {\n                runGate.setAttached(webView, false)"),
        )
        assertTrue("首帧同步挂载态", source.contains("runGate.setAttached(webView, webView.isAttachedToWindow)"))
    }

    @Test
    fun `release 先摘桥摘视图再 destroy`() {
        val start = source.indexOf("fun release() {")
        assertTrue("找不到 release()", start >= 0)
        val body = source.substring(start, source.indexOf("\n    }", start))
        val stopLoading = body.indexOf("stopLoading()")
        val removeTranslate = body.indexOf("removeJavascriptInterface(\"BBTranslate\")")
        val removeImage = body.indexOf("removeJavascriptInterface(\"BBImage\")")
        val removeReadme = body.indexOf("removeJavascriptInterface(\"BBReadme\")")
        val removeView = body.indexOf("removeView(view)")
        val destroy = body.indexOf("destroy()")
        assertTrue("三个桥都要摘掉", removeTranslate >= 0 && removeImage >= 0 && removeReadme >= 0)
        assertTrue("必须先停加载", stopLoading in 0 until removeTranslate)
        assertTrue("必须把视图从父容器摘下来", removeView > removeReadme)
        assertTrue("最后才 destroy", destroy > removeView)
        assertTrue("释放后引用要清空", body.contains("webView = null") && body.contains("loadedKey = null"))
    }

    @Test
    fun `页面离开时一定调用 release`() {
        val overview = File("src/main/java/com/branchbase/ui/repository/RepositoryOverviewScreen.kt").readText()
        assertTrue(
            "仓库页离开组合时必须 release 持有者（否则 WebView 与三个桥一起泄漏）",
            overview.contains("DisposableEffect(readmeHolder)") && overview.contains("readmeHolder.release()"),
        )
        // holder 复用路径不销毁 WebView，但页面级 release 必须做全套清理
        assertTrue("release 是页面级唯一销毁入口", source.contains("fun release() {"))
    }
}
