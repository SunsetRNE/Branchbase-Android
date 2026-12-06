package com.branchbase.ui.theme

import com.branchbase.uikit.theme.ProvideShimmer
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨架微光的**懒启动**接线钉子（工单 413 / review #4 P0-6）。
 *
 * `rememberInfiniteTransition` 只要还在组合里，就会一直向 choreographer 要回调 ——
 * 与「屏幕上还有没有骨架块」无关。个人页动态 Tab 曾经用 `ProvideShimmer` 把**整页**包起来：
 * 数据到齐、骨架消失之后，动画时钟仍在空转（review 的实测项）。
 *
 * 现在 `ProvideShimmer` 要调用方说明「此刻有骨架在场吗」，`active = false` 时不创建动画。
 * 这类回退**功能完全正常**，所以钉在源码形状上。
 */
class ShimmerLazyStartTest {

    private fun src(path: String): String {
        val file = File(path)
        assertTrue("源文件不在这里（单测工作目录应为 app 模块根）：$path", file.isFile)
        return file.readText()
    }

    @Test
    fun `ProvideShimmer 支持 active 且关闭时不创建无限动画`() {
        val src = src("../ui-kit/src/main/java/com/branchbase/uikit/theme/Motion.kt")
        assertTrue("ProvideShimmer 必须带 active 参数", src.contains("fun ProvideShimmer(active: Boolean = true"))
        assertTrue(
            "active 为 false 时不能调 shimmerAlpha()，否则无限动画照样挂着",
            src.contains("if (active) shimmerAlpha() else remember"),
        )
    }

    @Test
    fun `动态页整页 shimmer 由加载态驱动`() {
        val src = src("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        assertTrue(
            "动态页的整页 ProvideShimmer 必须把 loading / calLoading 传进去：" +
                "骨架都消失后不能再留着一条空转的动画时钟",
            src.contains("ProvideShimmer(active = loading || calLoading)"),
        )
    }

    @Test
    fun `骨架本来就只在加载分支里的调用点保持默认`() {
        // 搜索页 / 通知页 / 个人页的仓库骨架：Provider 本身就在 `if (loading)` / LoadState.Loading
        // 分支里，分支消失动画一起离开组合 —— 不需要（也不该）再传 active。
        val profile = src("src/main/java/com/branchbase/ui/profile/ProfileScreen.kt")
        val bareProviders = Regex("""ProvideShimmer\s*\{""").findAll(profile).count()
        assertTrue(
            "除动态页那一处外，其余 ProvideShimmer 应保持无参（它们已按 loading 分支组合）：找到 $bareProviders 处",
            bareProviders >= 2,
        )
        assertFalse(
            "不要给静态骨架位置的调用点加上永远为 true 的 active，读起来像有门控其实没有",
            profile.contains("ProvideShimmer(active = true)"),
        )
    }
}
