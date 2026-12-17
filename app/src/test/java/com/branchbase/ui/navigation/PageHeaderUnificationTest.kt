package com.branchbase.ui.navigation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏**只有一种写法**的源码级钉子。
 *
 * ## 为什么钉在源码上
 *
 * 顶栏此前是每个页面各抄一份「裸 `Row` + 24dp 箭头 + 8dp + 16sp 标题」：字号在 15 / 16 / 17sp 之间漂、
 * 内边距在 12 / 16dp 之间漂、有的还带一条 1dp 通栏分隔线 —— 这些只表现成真机上的版式，
 * JVM 单测里没有 Compose 运行时，所以按源码钉住。
 *
 * 现在全 App（含 `:feature-browse` / `:imageviewer`）的页面顶栏都走 `:ui-kit` 的
 * `PageHeaderCards`（返回小卡 + 标题小卡；搜索页中间不是标题，只借 `PageHeaderBackCard`）。
 * 任何页面再手抄一次返回箭头，这里先红。
 *
 * 唯一登记的例外是主界面「仓库」Tab：顶栏是「一明一阴影」的两枚来源卡（`RepoSourceHeader`），
 * 见 [无返回的页面顶栏也走统一组件]。
 */
class PageHeaderUnificationTest {

    private val roots = listOf(
        "src/main/java",
        "../feature-browse/src/main/java",
        "../imageviewer/src/main/java",
        "../ui-kit/src/main/java",
    )

    private fun ktFiles(): List<File> = roots.flatMap { root ->
        val dir = File(root)
        assertTrue("找不到源码根：${dir.absolutePath}（单测工作目录应为 app 模块根）", dir.isDirectory)
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}", file.exists())
        return file.readText()
    }

    private val headerPath = "../ui-kit/src/main/java/com/branchbase/uikit/PageHeader.kt"

    @Test
    fun `返回箭头只许出现在统一顶栏组件里`() {
        val allowed = setOf("uikit/PageHeader.kt", "uikit/icons/BranchbaseIcons.kt")
        val offenders = ktFiles()
            .filter { f ->
                val text = f.readText()
                text.contains("AutoMirrored.Filled.ArrowBack") && allowed.none { f.path.replace('\\', '/').endsWith(it) }
            }
            .map { it.path }
        assertEquals(
            "页面里又手抄了返回箭头：顶栏只许走 :ui-kit 的 PageHeaderCards / PageHeaderBackCard",
            emptyList<String>(),
            offenders,
        )
    }

    @Test
    fun `统一顶栏组件的卡面参数不许被改回去`() {
        val header = source(headerPath)
        assertTrue("返回卡走 FloatingCardButton（卡面 + 全 App 唯一的按压缩放原语）", header.contains("FloatingCardButton("))
        assertTrue("小卡圆角 9dp", header.contains("shape = FloatCardShape"))
        assertTrue("小卡阴影档位 Subtle", header.contains("level = CardShadowLevel.Subtle"))
        assertTrue("标题卡与返回卡同一套卡面", header.contains("cardSurface(shape = FloatCardShape, level = CardShadowLevel.Subtle)"))
        assertTrue("一行高度 32dp", header.contains("FloatCardRowHeight"))
        assertTrue("返回图标 18dp", header.contains("Modifier.size(18.dp)"))
        assertTrue("标题 16sp SemiBold", header.contains("fontSize = 16.sp") && header.contains("FontWeight.SemiBold"))
        assertTrue("默认外边距左右 12dp / 上下 8dp", header.contains("PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)"))
    }

    @Test
    fun `详情页顶栏不再画通栏分隔线`() {
        val scaffold = source("../feature-browse/src/main/java/com/branchbase/ui/repository/DetailScaffold.kt")
        assertFalse("顶栏又画回了 1dp 通栏分隔线（那是「通栏白底顶栏」的残留）", scaffold.contains("height(1.dp)"))
    }

    @Test
    fun `图片查看器接上统一顶栏`() {
        val viewer = source("../imageviewer/src/main/java/com/branchbase/imageviewer/ImageViewerDialog.kt")
        assertTrue("查看器顶栏要走统一顶栏（关闭小卡 + 标题小卡）", viewer.contains("PageHeaderCards("))
        val gradle = source("../imageviewer/build.gradle.kts")
        assertTrue(":imageviewer 要依赖 :ui-kit 才能用统一顶栏（方向仍是单向）", gradle.contains("project(\":ui-kit\")"))
    }

    /**
     * 没有返回箭头的页面顶栏（主界面三格：首页 / 仓库 / 消息）也必须走同一份，
     * 不许再各自留一个 28sp 大标题 —— 上一版就漏了「仓库」Tab。
     *
     * **「仓库」Tab 是有意登记的例外**（2026-12-15 用户裁决）：它的顶栏是「一明一阴影」的两枚来源卡
     * （`RepoSourceHeader`），两枚卡要翻转着互换位置与大小 —— 统一顶栏的标题槽与中间槽各量各的，
     * 跨不过去。钉子相应改成「必须走那一份来源卡顶栏、且没有退回统一顶栏」。
     */
    @Test
    fun `无返回的页面顶栏也走统一组件`() {
        val reposTab = source("src/main/java/com/branchbase/ui/profile/MyReposTab.kt")
        assertTrue("「仓库」Tab 的顶栏要走「一明一阴影」的来源卡顶栏", reposTab.contains("RepoSourceHeader("))
        assertFalse("「仓库」Tab 的顶栏又退回了统一顶栏（来源卡要跨槽互换，统一顶栏做不到）", reposTab.contains("PageHeaderCards("))
        assertFalse("「仓库」Tab 又写回了 28sp 大标题", reposTab.contains("fontSize = 28.sp"))

        val home = source("src/main/java/com/branchbase/ui/home/HomeScreen.kt")
        val titleBar = home.substringAfter("private fun HomeScaffold(").substringBefore("\n}\n")
        assertTrue("首页顶栏要走统一顶栏（标题小卡）", titleBar.contains("PageHeaderScaffold("))
        assertFalse("首页又写回了 28sp 大标题", home.contains("fontSize = 28.sp"))

        val notif = source("../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt")
        val topBar = notif.substringAfter("private fun NotifScaffold(").substringBefore("\n}\n")
        assertTrue("消息页顶栏要走统一顶栏（标题小卡）", topBar.contains("PageHeaderScaffold("))

        // 全仓兜底：页面级大标题口径已收口（内容区的大字号数字 / 统计不算顶栏）
        val strays = ktFiles().filter { f ->
            f.path.replace('\\', '/').let { p ->
                p.startsWith("src/main/java/com/branchbase/ui/") && f.readText().contains("fontSize = 28.sp")
            }
        }.map { it.path }
        assertEquals("页面顶栏又出现 28sp 大标题", emptyList<String>(), strays)
    }
}
