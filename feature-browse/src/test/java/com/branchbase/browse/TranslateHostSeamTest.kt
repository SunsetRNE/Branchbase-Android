package com.branchbase.browse

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宿主缝 `TranslateHost.bubble` / `TranslateBubbleSession` 的钉子（481 / 侧边工作栏）。
 *
 * ## 为什么钉
 *
 * 侧栏换掉了「悬浮球 + 工具面板」，但**宿主缝一个字不动** —— `:feature-browse` 的公开接口改了
 * 就要牵动所有调用点（`docs/specs/side-rail-design.md` §4.10 / §6.2）。这条缝上没有任何编译期
 * 约束能挡住「顺手改签名」：改了照样编译过，代价是 lite 壳（翻译传 `null`）与未来的 `:appLite`
 * 一起跟着改。所以按源码钉三件事：
 *
 * 1. `bind` / `unbind` / `update` 三个方法的签名与 `bubble` 的类型**原样**；
 * 2. 新增的页面身份方法**带默认值**（没实现它的宿主照旧编译、照旧跑）；
 * 3. lite 传 `null` 仍然编译（下面用两个不实现 `pageKey` 的匿名对象当场实例化）。
 *
 * 工作目录是模块目录（`feature-browse/`），与同目录其它源码钉子一致。
 */
class TranslateHostSeamTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private val seam = source("src/main/java/com/branchbase/browse/BrowseEnhancements.kt")

    @Test
    fun `既有三个方法与 bubble 的类型一个字不动`() {
        listOf(
            "fun bind(owner: Any, send: (command: String, arg: String) -> Unit)",
            "fun unbind(owner: Any)",
            "fun update(owner: Any, snapshotJson: String)",
            "val bubble: TranslateBubbleSession?",
        ).forEach { signature ->
            assertTrue("宿主缝的签名被改了（必须原样）：$signature", seam.contains(signature))
        }
    }

    @Test
    fun `页面身份方法带默认值`() {
        assertTrue(
            "页面身份方法必须带默认值 `= null`（没实现它的宿主照旧编译）",
            seam.contains("fun pageKey(owner: Any): String? = null"),
        )
    }

    @Test
    fun `KDoc 不再说悬浮球与工具面板`() {
        assertFalse(
            "宿主缝的 KDoc 还写着「悬浮球」：载体已经换成侧栏，文档要跟着改口",
            seam.contains("悬浮球"),
        )
        assertFalse(
            "宿主缝的 KDoc 还写着「工具面板」：载体已经换成侧栏，文档要跟着改口",
            seam.contains("工具面板"),
        )
    }

    @Test
    fun `没实现页面身份方法的宿主照旧编译且拿到 null`() {
        // 只实现既有三个方法 —— 编译通过即证明「带默认值」这条成立（Java / Kotlin 都没被强制要求实现）。
        val session = object : TranslateBubbleSession {
            override fun bind(owner: Any, send: (command: String, arg: String) -> Unit) = Unit
            override fun unbind(owner: Any) = Unit
            override fun update(owner: Any, snapshotJson: String) = Unit
        }
        assertNull("没实现 pageKey 的宿主必须拿到 null（未知页面）", session.pageKey(Any()))

        // lite 壳：翻译整体传 null，页面状态只留在页面里 —— 这个形态也照旧编译。
        val lite: BrowseEnhancements = object : BrowseEnhancements {
            override val translate: TranslateHost? = null
            override val images: ImageHost? = null
        }
        assertNull("lite 壳的 translate 必须是 null", lite.translate)
        assertNull("lite 壳的 images 必须是 null", lite.images)
    }
}
