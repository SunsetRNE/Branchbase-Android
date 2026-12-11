package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏轨道「溢出渐隐」的源码级钉子（507 真机复验时整条轨道被擦成空白的那一处）。
 *
 * ## 为什么钉源码
 *
 * 渐隐是**画出来才看得见**的东西：JVM 单测里没有 Compose 运行时、没有像素，编译照过、
 * 读屏树里五枚槽位也都在（布局是对的），只有真机截图才发现轨道一片空白。写反任何一处，
 * 表现都是「图标闪一下就没了」，而 505 那版只有三枚图标、360dp 上正好放得下，
 * 渐隐一次都没被触发 —— 这条钉子是为了让**下一次有人重排这条链时立刻红**，而不是等到
 * 真机上又攒够五枚图标才发现。
 *
 * 两条规矩（与 `SideRail` 的竖向渐隐同一套写法）：
 * 1. **渐隐在滚动外面**（写在 `horizontalScroll` 之前）：它按自己的 `size` 画，
 *    写在里面量到的是**内容**宽度，渐隐会贴在内容两端而不是可见区两端；
 * 2. **渐变两端都从边缘起算**：`DstIn` 把整层乘上源 alpha，矩形之外取渐变的**端点色**，
 *    所以「该保留」的那一侧端点必须是不透明的 `background` —— 端点色写反，整层都被擦掉。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 *
 * M6（versionCode 513）：轨道搬进了 `:messages` 的 `ui/NotifListRail.kt`，路径跟着改。
 */
class NotifListRailFadeTest {

    private fun code(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
    }

    private val rail: String by lazy { code("../messages/src/main/java/com/branchbase/messages/ui/NotifListRail.kt") }
    private val sideRail: String by lazy { code("../ui-kit/src/main/java/com/branchbase/uikit/rail/SideRail.kt") }

    /** 轨道渐隐函数的函数体（去掉注释）。 */
    private val fade: String by lazy {
        val body = rail.substringAfter("private fun Modifier.railScrollFadeX(").substringBefore("\n}\n")
        assertTrue("找不到 railScrollFadeX 的函数体（锚点写歪了）", body.contains("BlendMode.DstIn"))
        body
    }

    @Test
    fun `渐隐在滚动外面_量到的是可见区宽度`() {
        val fadeAt = rail.indexOf(".railScrollFadeX(")
        val scrollAt = rail.indexOf(".horizontalScroll(", fadeAt)
        assertTrue("轨道必须接上渐隐（放不下时两端渐隐）", fadeAt > 0)
        assertTrue(
            "渐隐必须写在 horizontalScroll **之前**（外面）：写在里面时它量到的是内容宽度，" +
                "渐隐会贴在内容两端 —— 滚到最右时可见区里一枚图标都不剩（真机：整条轨道空白）",
            scrollAt > fadeAt,
        )
    }

    @Test
    fun `渐隐两端都从边缘起算_保留侧的端点必须不透明`() {
        assertTrue("渐隐必须在离屏层上做（DstIn 只作用于当前层）", fade.contains("CompositingStrategy.Offscreen"))
        val forward = fade.substringAfter("canScrollForward) {").substringBefore("canScrollBackward")
        val backward = fade.substringAfter("canScrollBackward) {")
        assertTrue(
            "右端还有内容时：右缘擦掉、往左一个渐隐宽度处保留 —— 起点是不透明的 background、终点透明",
            forward.contains("colors = listOf(background, Color.Transparent)") &&
                forward.contains("startX = size.width - fade") && forward.contains("endX = size.width"),
        )
        assertTrue(
            "左端还有内容时：左缘擦掉、往右一个渐隐宽度处保留 —— 起点透明、终点是不透明的 background",
            backward.contains("colors = listOf(Color.Transparent, background)") &&
                backward.contains("startX = 0f") && backward.contains("endX = fade"),
        )
    }

    @Test
    fun `与侧轨的竖向渐隐是同一套写法`() {
        // 侧轨那份在真机上验过（滚到头的那端不渐隐）；两条链各自漂移过一次（横轨两端都写反了），
        // 所以这里把「渐隐在滚动外面」也钉在侧轨上，两边一起对。
        val fadeAt = sideRail.indexOf(".railScrollFade(")
        val scrollAt = sideRail.indexOf(".verticalScroll(", fadeAt)
        assertTrue("侧轨必须接上渐隐", fadeAt > 0)
        assertTrue("侧轨的渐隐同样必须写在 verticalScroll 之前", scrollAt > fadeAt)
        val body = sideRail.substringAfter("private fun Modifier.railScrollFade(").substringBefore("\n}\n")
        assertTrue("找不到 railScrollFade 的函数体（锚点写歪了）", body.contains("BlendMode.DstIn"))
        assertTrue(
            "侧轨：下方还有内容时底缘擦掉、顶部保留",
            body.substringAfter("canScrollForward) {").substringBefore("canScrollBackward")
                .contains("colors = listOf(background, Color.Transparent)"),
        )
        assertTrue(
            "侧轨：上方还有内容时顶缘擦掉、底部保留",
            body.substringAfter("canScrollBackward) {").contains("colors = listOf(Color.Transparent, background)"),
        )
    }
}
