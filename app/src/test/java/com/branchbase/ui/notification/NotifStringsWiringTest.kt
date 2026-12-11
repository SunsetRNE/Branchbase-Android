package com.branchbase.ui.notification

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消息页搬进 `:messages` 之后的**接线钉子**（versionCode 513 / M6；形状照 `browse/BrowseStringsWiringTest`）。
 *
 * 这条链路**没有任何编译期约束**：忘了 provide 不会编译失败（运行期进页面当场崩），
 * 壳薄封装少接一个参数也只会在真机上才看出来。所以按源码钉四件事：
 *
 * 1. `:app` 的根组合必须 provide `LocalNotifStrings`（漏了 = 共享键当场崩）；
 * 2. 壳实现必须把共享键映射到自己的资源；
 * 3. 壳的页面薄封装 `NotificationScreenShell.kt` 必须把模块要的壳能力都接上
 *    （`MessageShell.sources` / `MessageShell.filterPrefs` / `NotifLayoutRuntime` /
 *    `LocalFloatingBarReservedHeight` / `PageBackHandler` / `PageResumeEffect` / 系统通知横幅）；
 * 4. 模块的页面文件不许 import 壳的 `R`。
 *
 * 工作目录是模块目录（`app/`），与同目录其它源码钉子一致。
 */
class NotifStringsWiringTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源码：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `根组合提供模块的文案入口`() {
        val main = source("src/main/java/com/branchbase/MainActivity.kt")
        assertTrue(
            "MainActivity 的根组合必须 provide LocalNotifStrings（模块的组合函数靠它拿共享键的文案）",
            main.contains("LocalNotifStrings provides AppNotifStrings"),
        )
        val shell = source("src/main/java/com/branchbase/ui/notification/NotifTextShell.kt")
        assertTrue(
            "壳实现必须把共享键映射到自己的资源",
            shell.contains("stringResource(key.res(), *args)") &&
                shell.contains("pluralStringResource(key.res(), quantity, *args)") &&
                shell.contains("context.getString(key.res(), *args)"),
        )
    }

    @Test
    fun `页面薄封装把壳能力都接上`() {
        val wrapper = source("src/main/java/com/branchbase/ui/notification/NotificationScreenShell.kt")
        listOf(
            "sources = MessageShell.sources(context)",
            "filterPrefs = MessageShell.filterPrefs(context)",
            "onLayout = { NotifLayoutRuntime.set(context, it) }",
            "barReserved = LocalFloatingBarReservedHeight.current",
            "PageBackHandler(enabled = enabled, onBack = onBack)",
            "PageResumeEffect { onResume() }",
            "rememberSystemNotificationState()",
            "NotificationPermissionBanner(",
        ).forEach { expected ->
            assertTrue("页面薄封装漏接了：$expected", wrapper.contains(expected))
        }
        // 壳自己不许再留一份页面本体
        assertFalse(
            "壳的 ui/notification/ 下不该再有 NotificationScreen.kt 本体（已搬进模块）",
            File("src/main/java/com/branchbase/ui/notification/NotificationScreen.kt").exists(),
        )
    }

    @Test
    fun `模块的页面文件不碰壳的 R`() {
        val root = File("../messages/src/main/java/com/branchbase/messages/ui")
        assertTrue("找不到模块的 UI 源码目录：${root.absolutePath}", root.isDirectory)
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("import com.branchbase.R") }
            .map { it.path }
            .toList()
        assertTrue("模块的页面不许 import 壳的 R：$hits", hits.isEmpty())
    }

    @Test
    fun `筛选任务走设置偏好那份端口实例`() {
        val shell = source("src/main/java/com/branchbase/messages/MessageShell.kt")
        assertTrue(
            "筛选任务要落在 SettingsKeys.prefs（与 notif_state 不是同一个文件）",
            shell.contains("SettingsKeys.prefs(app)"),
        )
        assertTrue("壳要提供第二份实例", shell.contains("fun filterPrefs(context: Context): MessagePrefs"))
    }
}
