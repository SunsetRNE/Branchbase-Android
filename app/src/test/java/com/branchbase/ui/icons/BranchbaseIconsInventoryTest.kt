package com.branchbase.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import com.branchbase.uikit.icons.BranchbaseIcons
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图标裁剪的钉子（issue #4 P0-1 的 (b)：`material-icons-extended` 给两个 APK 各塞了
 * **10,660 个 icon 类**，而 App 只用到 118 个）。
 *
 * ## 钉什么
 *
 * 1. **依赖真的没了**：`:app` 的构建脚本不许再声明 `material-icons-extended`
 *    （`:imageviewer` 仍用它家的 `material-icons-core` —— 那是另一个模块的图标，与本单无关）；
 * 2. **源码里没有残留的上游引用**：`app/src/main` 0 处 `androidx.compose.material.icons`；
 * 3. **本地清单是封闭的**：[inventory] 冻结 118 个 `(档位, 名字)`；源码里出现的每一次
 *    `BranchbaseIcons.*` 都必须在名单里，名单里的每一项都必须真的能构建出 24×24 的向量；
 * 4. **几何没被手改**：每个图标的路径节点数钉死（几何逐字取自 AndroidX 1.7.8 的同一份源码，
 *    搬迁时做过逐字段对照；名单里加图标必须同步这里的数字）。
 *
 * 生成 / 更新方式见 `tools/icons/generate.py` 的文件头。
 */
class BranchbaseIconsInventoryTest {

    /** 冻结名单：`档位名 to ImageVector`。新增图标 = 重新生成 + 同步这里。 */
    private val inventory: List<Pair<String, ImageVector>> = listOf(
        "AutoMirrored.Filled.ArrowBack" to BranchbaseIcons.AutoMirrored.Filled.ArrowBack,
        "AutoMirrored.Filled.ArrowForward" to BranchbaseIcons.AutoMirrored.Filled.ArrowForward,
        "AutoMirrored.Filled.Article" to BranchbaseIcons.AutoMirrored.Filled.Article,
        "AutoMirrored.Filled.CallMerge" to BranchbaseIcons.AutoMirrored.Filled.CallMerge,
        "AutoMirrored.Filled.CallSplit" to BranchbaseIcons.AutoMirrored.Filled.CallSplit,
        "AutoMirrored.Filled.Comment" to BranchbaseIcons.AutoMirrored.Filled.Comment,
        "AutoMirrored.Filled.CompareArrows" to BranchbaseIcons.AutoMirrored.Filled.CompareArrows,
        "AutoMirrored.Filled.InsertDriveFile" to BranchbaseIcons.AutoMirrored.Filled.InsertDriveFile,
        "AutoMirrored.Filled.KeyboardArrowRight" to BranchbaseIcons.AutoMirrored.Filled.KeyboardArrowRight,
        "AutoMirrored.Filled.Logout" to BranchbaseIcons.AutoMirrored.Filled.Logout,
        "AutoMirrored.Filled.OpenInNew" to BranchbaseIcons.AutoMirrored.Filled.OpenInNew,
        "AutoMirrored.Filled.Redo" to BranchbaseIcons.AutoMirrored.Filled.Redo,
        "AutoMirrored.Filled.Sort" to BranchbaseIcons.AutoMirrored.Filled.Sort,
        "AutoMirrored.Filled.Undo" to BranchbaseIcons.AutoMirrored.Filled.Undo,
        "Filled.AccountTree" to BranchbaseIcons.Filled.AccountTree,
        "Filled.Add" to BranchbaseIcons.Filled.Add,
        "Filled.Adjust" to BranchbaseIcons.Filled.Adjust,
        "Filled.Android" to BranchbaseIcons.Filled.Android,
        "Filled.Archive" to BranchbaseIcons.Filled.Archive,
        "Filled.ArrowDownward" to BranchbaseIcons.Filled.ArrowDownward,
        "Filled.ArrowUpward" to BranchbaseIcons.Filled.ArrowUpward,
        "Filled.Article" to BranchbaseIcons.Filled.Article,
        "Filled.AutoAwesome" to BranchbaseIcons.Filled.AutoAwesome,
        "Filled.Book" to BranchbaseIcons.Filled.Book,
        "Filled.Bookmark" to BranchbaseIcons.Filled.Bookmark,
        "Filled.BrightnessAuto" to BranchbaseIcons.Filled.BrightnessAuto,
        "Filled.BugReport" to BranchbaseIcons.Filled.BugReport,
        "Filled.CallSplit" to BranchbaseIcons.Filled.CallSplit,
        "Filled.Check" to BranchbaseIcons.Filled.Check,
        "Filled.CheckCircle" to BranchbaseIcons.Filled.CheckCircle,
        "Filled.Checklist" to BranchbaseIcons.Filled.Checklist,
        "Filled.ChevronRight" to BranchbaseIcons.Filled.ChevronRight,
        "Filled.Circle" to BranchbaseIcons.Filled.Circle,
        "Filled.Clear" to BranchbaseIcons.Filled.Clear,
        "Filled.Close" to BranchbaseIcons.Filled.Close,
        "Filled.CloudDone" to BranchbaseIcons.Filled.CloudDone,
        "Filled.Code" to BranchbaseIcons.Filled.Code,
        "Filled.Commit" to BranchbaseIcons.Filled.Commit,
        "Filled.CompareArrows" to BranchbaseIcons.Filled.CompareArrows,
        "Filled.ConfirmationNumber" to BranchbaseIcons.Filled.ConfirmationNumber,
        "Filled.ContentCopy" to BranchbaseIcons.Filled.ContentCopy,
        "Filled.DarkMode" to BranchbaseIcons.Filled.DarkMode,
        "Filled.Dashboard" to BranchbaseIcons.Filled.Dashboard,
        "Filled.DataObject" to BranchbaseIcons.Filled.DataObject,
        "Filled.Delete" to BranchbaseIcons.Filled.Delete,
        "Filled.Description" to BranchbaseIcons.Filled.Description,
        "Filled.Deselect" to BranchbaseIcons.Filled.Deselect,
        "Filled.Done" to BranchbaseIcons.Filled.Done,
        "Filled.DoneAll" to BranchbaseIcons.Filled.DoneAll,
        "Filled.Download" to BranchbaseIcons.Filled.Download,
        "Filled.Edit" to BranchbaseIcons.Filled.Edit,
        "Filled.ErrorOutline" to BranchbaseIcons.Filled.ErrorOutline,
        "Filled.ExpandMore" to BranchbaseIcons.Filled.ExpandMore,
        "Filled.FilterList" to BranchbaseIcons.Filled.FilterList,
        "Filled.Fingerprint" to BranchbaseIcons.Filled.Fingerprint,
        "Filled.Folder" to BranchbaseIcons.Filled.Folder,
        "Filled.Groups" to BranchbaseIcons.Filled.Groups,
        "Filled.History" to BranchbaseIcons.Filled.History,
        "Filled.Home" to BranchbaseIcons.Filled.Home,
        "Filled.Info" to BranchbaseIcons.Filled.Info,
        "Filled.Key" to BranchbaseIcons.Filled.Key,
        "Filled.KeyboardArrowDown" to BranchbaseIcons.Filled.KeyboardArrowDown,
        "Filled.KeyboardArrowRight" to BranchbaseIcons.Filled.KeyboardArrowRight,
        "Filled.KeyboardArrowUp" to BranchbaseIcons.Filled.KeyboardArrowUp,
        "Filled.Language" to BranchbaseIcons.Filled.Language,
        "Filled.LightMode" to BranchbaseIcons.Filled.LightMode,
        "Filled.Link" to BranchbaseIcons.Filled.Link,
        "Filled.LocalOffer" to BranchbaseIcons.Filled.LocalOffer,
        "Filled.Lock" to BranchbaseIcons.Filled.Lock,
        "Filled.MarkEmailRead" to BranchbaseIcons.Filled.MarkEmailRead,
        "Filled.MarkEmailUnread" to BranchbaseIcons.Filled.MarkEmailUnread,
        "Filled.Memory" to BranchbaseIcons.Filled.Memory,
        "Filled.Menu" to BranchbaseIcons.Filled.Menu,
        "Filled.Merge" to BranchbaseIcons.Filled.Merge,
        "Filled.MoreHoriz" to BranchbaseIcons.Filled.MoreHoriz,
        "Filled.MoreVert" to BranchbaseIcons.Filled.MoreVert,
        "Filled.NewReleases" to BranchbaseIcons.Filled.NewReleases,
        "Filled.Notifications" to BranchbaseIcons.Filled.Notifications,
        "Filled.OpenInNew" to BranchbaseIcons.Filled.OpenInNew,
        "Filled.Palette" to BranchbaseIcons.Filled.Palette,
        "Filled.Person" to BranchbaseIcons.Filled.Person,
        "Filled.PersonAdd" to BranchbaseIcons.Filled.PersonAdd,
        "Filled.PlayArrow" to BranchbaseIcons.Filled.PlayArrow,
        "Filled.PlayCircle" to BranchbaseIcons.Filled.PlayCircle,
        "Filled.PriorityHigh" to BranchbaseIcons.Filled.PriorityHigh,
        "Filled.Public" to BranchbaseIcons.Filled.Public,
        "Filled.PushPin" to BranchbaseIcons.Filled.PushPin,
        "Filled.RateReview" to BranchbaseIcons.Filled.RateReview,
        "Filled.Refresh" to BranchbaseIcons.Filled.Refresh,
        "Filled.Remove" to BranchbaseIcons.Filled.Remove,
        "Filled.Schedule" to BranchbaseIcons.Filled.Schedule,
        "Filled.Search" to BranchbaseIcons.Filled.Search,
        "Filled.SelectAll" to BranchbaseIcons.Filled.SelectAll,
        "Filled.Sell" to BranchbaseIcons.Filled.Sell,
        "Filled.Send" to BranchbaseIcons.Filled.Send,
        "Filled.Settings" to BranchbaseIcons.Filled.Settings,
        "Filled.Share" to BranchbaseIcons.Filled.Share,
        "Filled.Speed" to BranchbaseIcons.Filled.Speed,
        "Filled.Star" to BranchbaseIcons.Filled.Star,
        "Filled.StarBorder" to BranchbaseIcons.Filled.StarBorder,
        "Filled.SwapHoriz" to BranchbaseIcons.Filled.SwapHoriz,
        "Filled.Sync" to BranchbaseIcons.Filled.Sync,
        "Filled.Tag" to BranchbaseIcons.Filled.Tag,
        "Filled.Terminal" to BranchbaseIcons.Filled.Terminal,
        "Filled.Timeline" to BranchbaseIcons.Filled.Timeline,
        "Filled.Tune" to BranchbaseIcons.Filled.Tune,
        "Filled.Upload" to BranchbaseIcons.Filled.Upload,
        "Filled.VerifiedUser" to BranchbaseIcons.Filled.VerifiedUser,
        "Filled.Visibility" to BranchbaseIcons.Filled.Visibility,
        "Filled.VisibilityOff" to BranchbaseIcons.Filled.VisibilityOff,
        "Filled.VolumeOff" to BranchbaseIcons.Filled.VolumeOff,
        "Filled.Warning" to BranchbaseIcons.Filled.Warning,
        "Outlined.Balance" to BranchbaseIcons.Outlined.Balance,
        "Outlined.Code" to BranchbaseIcons.Outlined.Code,
        "Outlined.Link" to BranchbaseIcons.Outlined.Link,
        "Outlined.People" to BranchbaseIcons.Outlined.People,
        "Outlined.Person" to BranchbaseIcons.Outlined.Person,
        "Outlined.Work" to BranchbaseIcons.Outlined.Work,
    )

    private val expectedNodes: Map<String, Int> = mapOf(
        "AutoMirrored.Filled.ArrowBack" to 11,
        "AutoMirrored.Filled.ArrowForward" to 10,
        "AutoMirrored.Filled.Article" to 28,
        "AutoMirrored.Filled.CallMerge" to 17,
        "AutoMirrored.Filled.CallSplit" to 18,
        "AutoMirrored.Filled.Comment" to 28,
        "AutoMirrored.Filled.CompareArrows" to 18,
        "AutoMirrored.Filled.InsertDriveFile" to 15,
        "AutoMirrored.Filled.KeyboardArrowRight" to 8,
        "AutoMirrored.Filled.Logout" to 22,
        "AutoMirrored.Filled.OpenInNew" to 26,
        "AutoMirrored.Filled.Redo" to 11,
        "AutoMirrored.Filled.Sort" to 18,
        "AutoMirrored.Filled.Undo" to 11,
        "Filled.AccountTree" to 23,
        "Filled.Add" to 14,
        "Filled.Adjust" to 18,
        "Filled.Android" to 26,
        "Filled.Archive" to 29,
        "Filled.ArrowDownward" to 11,
        "Filled.ArrowUpward" to 11,
        "Filled.Article" to 28,
        "Filled.AutoAwesome" to 30,
        "Filled.Book" to 17,
        "Filled.Bookmark" to 9,
        "Filled.BrightnessAuto" to 33,
        "Filled.BugReport" to 52,
        "Filled.CallSplit" to 18,
        "Filled.Check" to 7,
        "Filled.CheckCircle" to 14,
        "Filled.Checklist" to 28,
        "Filled.ChevronRight" to 7,
        "Filled.Circle" to 6,
        "Filled.Clear" to 13,
        "Filled.Close" to 13,
        "Filled.CloudDone" to 17,
        "Filled.Code" to 16,
        "Filled.Commit" to 22,
        "Filled.CompareArrows" to 18,
        "Filled.ConfirmationNumber" to 34,
        "Filled.ContentCopy" to 25,
        "Filled.DarkMode" to 11,
        "Filled.Dashboard" to 24,
        "Filled.DataObject" to 48,
        "Filled.Delete" to 18,
        "Filled.Description" to 27,
        "Filled.Deselect" to 104,
        "Filled.Done" to 8,
        "Filled.DoneAll" to 20,
        "Filled.Download" to 15,
        "Filled.Edit" to 15,
        "Filled.ErrorOutline" to 22,
        "Filled.ExpandMore" to 7,
        "Filled.FilterList" to 18,
        "Filled.Fingerprint" to 78,
        "Filled.Folder" to 12,
        "Filled.Groups" to 45,
        "Filled.History" to 24,
        "Filled.Home" to 12,
        "Filled.Info" to 18,
        "Filled.Key" to 19,
        "Filled.KeyboardArrowDown" to 8,
        "Filled.KeyboardArrowRight" to 8,
        "Filled.KeyboardArrowUp" to 7,
        "Filled.Language" to 60,
        "Filled.LightMode" to 71,
        "Filled.Link" to 30,
        "Filled.LocalOffer" to 20,
        "Filled.Lock" to 28,
        "Filled.MarkEmailRead" to 28,
        "Filled.MarkEmailUnread" to 24,
        "Filled.Memory" to 60,
        "Filled.Menu" to 18,
        "Filled.Merge" to 18,
        "Filled.MoreHoriz" to 18,
        "Filled.MoreVert" to 18,
        "Filled.NewReleases" to 34,
        "Filled.Notifications" to 20,
        "Filled.OpenInNew" to 26,
        "Filled.Palette" to 35,
        "Filled.Person" to 13,
        "Filled.PersonAdd" to 27,
        "Filled.PlayArrow" to 4,
        "Filled.PlayCircle" to 11,
        "Filled.PriorityHigh" to 9,
        "Filled.Public" to 30,
        "Filled.PushPin" to 25,
        "Filled.RateReview" to 25,
        "Filled.Refresh" to 15,
        "Filled.Remove" to 6,
        "Filled.Schedule" to 19,
        "Filled.Search" to 20,
        "Filled.SelectAll" to 104,
        "Filled.Sell" to 18,
        "Filled.Send" to 7,
        "Filled.Settings" to 46,
        "Filled.Share" to 22,
        "Filled.Speed" to 18,
        "Filled.Star" to 11,
        "Filled.StarBorder" to 24,
        "Filled.SwapHoriz" to 18,
        "Filled.Sync" to 22,
        "Filled.Tag" to 36,
        "Filled.Terminal" to 30,
        "Filled.Timeline" to 30,
        "Filled.Tune" to 48,
        "Filled.Upload" to 15,
        "Filled.VerifiedUser" to 16,
        "Filled.Visibility" to 18,
        "Filled.VisibilityOff" to 38,
        "Filled.VolumeOff" to 36,
        "Filled.Warning" to 17,
        "Outlined.Balance" to 45,
        "Outlined.Code" to 16,
        "Outlined.Link" to 29,
        "Outlined.People" to 39,
        "Outlined.Person" to 22,
        "Outlined.Work" to 22,
    )

    @Test
    fun `inventory is frozen at 118 icons`() {
        assertEquals(118, inventory.size)
        assertEquals(inventory.size, inventory.map { it.first }.toSet().size)
        assertEquals(inventory.size, expectedNodes.size)
        assertEquals(inventory.map { it.first }.toSet(), expectedNodes.keys)
    }

    @Test
    fun `every icon builds a 24dp square vector with the frozen node count`() {
        inventory.forEach { (name, icon) ->
            assertEquals("$name 的名字必须与档位路径一致", name, icon.name)
            assertEquals("$name viewport 宽度", 24f, icon.viewportWidth, 0f)
            assertEquals("$name viewport 高度", 24f, icon.viewportHeight, 0f)
            assertEquals("$name 默认宽度", 24f, icon.defaultWidth.value, 0f)
            assertEquals("$name 默认高度", 24f, icon.defaultHeight.value, 0f)
            val paths = paths(icon)
            assertTrue("$name 必须至少有一条路径", paths.isNotEmpty())
            val nodes = paths.sumOf { it.pathData.size }
            assertEquals(
                "$name 的 PathNode 数变了（几何被手改，或重新生成后忘了更新 expectedNodes）",
                expectedNodes.getValue(name),
                nodes,
            )
        }
    }

    @Test
    fun `AutoMirrored icons keep autoMirror for RTL`() {
        inventory.filter { it.first.startsWith("AutoMirrored.") }.forEach { (name, icon) ->
            assertTrue("$name 必须 autoMirror = true，否则 RTL 下箭头 / 返回不会翻转", icon.autoMirror)
        }
        inventory.filterNot { it.first.startsWith("AutoMirrored.") }.forEach { (name, icon) ->
            assertFalse("$name 不在 AutoMirrored 档位，不应 autoMirror", icon.autoMirror)
        }
    }

    // ── 依赖与源码扫描 ───────────────────────────────────────────────────────

    @Test
    fun `app no longer declares material-icons-extended`() {
        val build = source("build.gradle.kts")
        assertFalse(
            "`:app` 的构建脚本又声明了 material-icons-extended —— 它是 10,660 个 icon 类的来源，" +
                "会在 debug 包里原样进 dex。要新图标请走 BranchbaseIcons（tools/icons/generate.py）。",
            Regex("material[.-]icons[.-]extended", RegexOption.IGNORE_CASE).containsMatchIn(build),
        )
    }

    @Test
    fun `no upstream icons imports remain in app sources`() {
        val offenders = mainSources().filter { (_, text) -> "androidx.compose.material.icons" in text }
        assertTrue(
            "app / 模块源码里仍有上游图标引用（应改用 BranchbaseIcons）：${offenders.map { it.first }}",
            offenders.isEmpty(),
        )
    }

    @Test
    fun `every icon reference in sources is declared in the inventory`() {
        val known = inventory.map { it.first }.toSet()
        val pattern = Regex("""BranchbaseIcons\.((?:AutoMirrored\.)?(?:Filled|Outlined))\.([A-Za-z0-9_]+)""")
        val used = LinkedHashMap<String, MutableList<String>>()
        mainSources().forEach { (path, text) ->
            pattern.findAll(text).forEach { match ->
                val name = match.groupValues[1] + "." + match.groupValues[2]
                used.getOrPut(name) { mutableListOf() }.add(path)
            }
        }
        val undeclared = used.keys - known
        assertTrue(
            "源码用了名单外的图标（先跑 tools/icons/generate.py 并同步 inventory）：" +
                undeclared.joinToString { "$it @ ${used[it]?.first()}" },
            undeclared.isEmpty(),
        )
        val unused = known - used.keys
        assertTrue("名单里的图标没有任何引用（删掉它，或确认是否漏了接线）：$unused", unused.isEmpty())
    }

    // ── 工具 ────────────────────────────────────────────────────────────────

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.isFile)
        return file.readText()
    }

    /**
     * 扫描根：`app/src/main` + 三个已经搬走页面 / 组件的模块（`:ui-kit` / `:feature-browse` / `:messages`）。
     *
     * B6a（versionCode 457）起概览页的 5 个图标（空心星 / 眼睛划掉 / 许可证 / 代码 / 贡献者）
     * 只在模块源码里被引用 —— 只扫 `app/` 的话它们会被误判成「名单里的图标没有任何引用」。
     */
    private fun mainSources(): List<Pair<String, String>> =
        listOf("src/main", "../ui-kit/src/main", "../feature-browse/src/main", "../messages/src/main")
            .flatMap { root -> File(root).walkTopDown().filter { it.isFile && it.extension == "kt" } }
            .map { it.path.replace('\\', '/') to it.readText() }
            .toList()

    /** 深度优先收集所有 [VectorPath]（Material 图标是单层 group，这里仍按通用结构走）。 */
    private fun paths(v: ImageVector): List<VectorPath> {
        val out = mutableListOf<VectorPath>()
        fun visit(g: VectorGroup) {
            for (node in g) {
                when (node) {
                    is VectorPath -> out += node
                    is VectorGroup -> visit(node)
                }
            }
        }
        visit(v.root)
        return out
    }
}
