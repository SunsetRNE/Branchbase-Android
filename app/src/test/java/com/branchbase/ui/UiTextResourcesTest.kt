package com.branchbase.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 417：用户可见文案从代码里抽出来的钉子（issue #3 P1-10 的「硬编码中文」部分）。
 *
 * ## 判定标准（开工前逐条扫过 `i18n-audit/scan_hardcoded_cjk.py` 的 843 条 ui 命中）
 *
 * 不是所有中文都该抽：
 * - **日志 / 诊断**（`Logger.*`、`logLabel`、`ExitReport`、`DeviceProfile`、`LogExporter`、
 *   `MergeState.logLabel`、`ProfileTab.logLabel`、`RepoPage.logLabel`、`SubPage.label`）
 *   按约定固定中文 —— `tools/perf` 的段落分类直接匹配这些词，翻译会让报表失配；
 * - **缓存键 / 正则 / 断言消息**同理（`ListCache.TYPE`、`CardShadow.violations`…）；
 * - **用户可见的界面文案**必须走 `stringResource` 或 `context.getString`，否则英文界面里
 *   整块还是中文。
 *
 * 本文件只钉**已经修掉的那批**用户可见文案，防止有人把它们写回去。新增文案仍由
 * `tools/i18n/check-i18n.py`（键集合 / 占位符 / 覆盖率）兜底。
 */
class UiTextResourcesTest {

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    @Test
    fun `登录错误不再写死中文`() {
        val src = source("src/main/java/com/branchbase/ui/auth/LoginViewModel.kt")
        listOf(
            "请先粘贴访问密钥",
            "密钥无效或权限不足",
            "会话写入失败，请重试",
        ).forEach { literal ->
            assertFalse("LoginViewModel 里还有用户可见中文：$literal", src.contains(literal))
        }
        listOf("error_pat_required", "error_key_invalid", "error_session_write_failed").forEach { id ->
            assertTrue("LoginViewModel 必须引用 R.string.$id", src.contains("R.string.$id"))
        }
    }

    @Test
    fun `Issue 状态标签走资源`() {
        // B5a（versionCode 454）起状态徽章搬进 :feature-browse 的 IssueDetailContent.kt；
        // B5c（versionCode 456）起这四个键是独占键 —— 字符串在模块自己的 res 里，模块读自己的 R，
        // 壳不再映射、:app 的 res 里也不再留一份。
        val src = source("../feature-browse/src/main/java/com/branchbase/ui/repository/IssueDetailContent.kt")
        assertFalse("Issue 状态 pill 不许再写死中文", src.contains("StatePill(\"开启\""))
        listOf(
            "BrowseOwnedKey.ISSUE_STATE_OPEN",
            "BrowseOwnedKey.ISSUE_STATE_CLOSED_NOT_PLANNED",
            "BrowseOwnedKey.ISSUE_STATE_CLOSED_COMPLETED",
            "BrowseOwnedKey.ISSUE_STATE_CLOSED",
        ).forEach { key ->
            assertTrue("IssueDetailContent 必须引用 $key", src.contains(key))
        }
        val moduleZh = source("../feature-browse/src/main/res/values/strings.xml")
        val moduleEn = source("../feature-browse/src/main/res/values-en/strings.xml")
        val shell = source("src/main/java/com/branchbase/browse/BrowseTextShell.kt")
        listOf(
            "issue_state_open",
            "issue_state_closed_not_planned",
            "issue_state_closed_completed",
            "issue_state_closed",
        ).forEach { id ->
            assertTrue("模块的 values/ 必须有 $id", moduleZh.contains("name=\"$id\""))
            assertTrue("模块的 values-en/ 必须有 $id", moduleEn.contains("name=\"$id\""))
            assertFalse("壳映射里不许再有 R.string.$id", shell.contains("R.string.$id"))
        }
    }

    @Test
    fun `翻译样式_任务默认详情_安装提示走资源`() {
        // 481：悬浮球 + 工具面板整块换成了侧边工作栏，宿主文件改名（TranslateBubble.kt →
        // TranslateRailHost.kt / TranslateRailStrings.kt）。样式标签现在由 :translate 的侧栏段内容
        // 经 `TranslateRailText` 出 key、壳侧穷尽 when 映射到 R.string —— 判据从「源码里不许写死
        // 中文」改成「映射表里不许把 key 映到别的东西」，文件也指向新的映射表。
        val strings = source("src/main/java/com/branchbase/ui/translate/TranslateRailStrings.kt")
        assertFalse("翻译样式标签不许写死中文", strings.contains("-> \"下划线\""))
        listOf(
            "TranslateRailText.LABEL_STYLE_UNDERLINE -> stringResource(R.string.translate_style_underline)",
            "TranslateRailText.LABEL_STYLE_CARD -> stringResource(R.string.translate_style_card)",
            "TranslateRailText.LABEL_STYLE_PLAIN -> stringResource(R.string.translate_style_plain)",
        ).forEach { mapping ->
            assertTrue("样式标签必须映射到既有资源：$mapping", strings.contains(mapping))
        }

        val taskStore = source("src/main/java/com/branchbase/ui/task/TaskStore.kt")
        listOf(
            "detail = \"已开始\"",
            "detail: String = \"已完成\"",
            "detail: String = \"已取消（用户中断）\"",
        ).forEach { code ->
            assertFalse("TaskStore 默认详情里还有中文：$code", taskStore.contains(code))
        }
        assertTrue("TaskStore 的默认详情必须走资源", taskStore.contains("R.string.task_detail_started"))

        assertTrue(
            "ReleaseScreens 的安装提示必须走资源",
            source("src/main/java/com/branchbase/ui/repository/ReleaseScreens.kt")
                .contains("R.string.install_unknown_sources_hint"),
        )
        assertTrue(
            "ArtifactInstall 的安装提示必须走资源",
            source("src/main/java/com/branchbase/ui/repository/ArtifactInstall.kt")
                .contains("R.string.install_artifact_not_single_apk"),
        )
        val engine = source("src/main/java/com/branchbase/core/RustTranslateEngine.kt")
        listOf("R.string.translate_error_no_api_key", "R.string.translate_error_no_model", "R.string.translate_error_no_response")
            .forEach { id -> assertTrue("RustTranslateEngine 必须引用 $id", engine.contains(id)) }
    }

    @Test
    fun `贡献墙月份跟随界面语言`() {
        val src = source("src/main/java/com/branchbase/ui/profile/ContributionWall.kt")
        assertFalse("月份标签不许写死「N月」", src.contains("\"${'$'}{month}月\""))
        assertTrue("月份短名应来自 DateFormatSymbols（跟随 per-app locale）", src.contains("DateFormatSymbols"))
    }

    @Test
    fun `通知标题与 Git 代理校验走资源`() {
        val notify = source("../messages/src/main/java/com/branchbase/messages/ui/NotificationScreen.kt")
        assertTrue("折叠行汇总必须走 notification_ci_folded_title", notify.contains("NotifOwnedKey.NOTIFICATION_CI_FOLDED_TITLE"))
        assertTrue("无标题兜底必须走 notification_untitled", notify.contains("NotifOwnedKey.NOTIFICATION_UNTITLED"))

        val proxy = source("src/main/java/com/branchbase/ui/settings/GitProxy.kt")
        assertFalse("Git 代理校验是纯函数，不许返回 UI 文案", proxy.contains("ProxyValidation(true, \""))
        assertFalse("Git 代理校验是纯函数，不许返回 UI 文案", proxy.contains("ProxyValidation(false, \""))
        val proxyScreen = source("src/main/java/com/branchbase/ui/settings/GitProxyScreen.kt")
        assertTrue("Git 代理提示必须按 ProxyCheck 取资源", proxyScreen.contains("ProxyCheck.BAD_SCHEME"))
        assertTrue("Git 代理提示必须按 ProxyCheck 取资源", proxyScreen.contains("git_proxy_hint_missing_port"))
    }

    @Test
    fun `新增的中英条目都在`() {
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")
        // M6（versionCode 513）：消息页独占的三条搬进了 `:messages` 的 res（`:app` 的两份里已经没有）
        val modZh = source("../messages/src/main/res/values/strings.xml")
        val modEn = source("../messages/src/main/res/values-en/strings.xml")
        newKeys.forEach { key ->
            val inModule = key in movedToMessages
            val (z, e) = if (inModule) modZh to modEn else zh to en
            val where = if (inModule) ":messages" else ":app"
            assertTrue("$where 的 values/strings.xml 缺 $key", z.contains("name=\"$key\""))
            assertTrue("$where 的 values-en/strings.xml 缺 $key", e.contains("name=\"$key\""))
        }
    }

    /** M6 起住在 `:messages` 的 `res` 里的键（独占字符串）。 */
    private val movedToMessages = setOf("notification_untitled", "notification_ci_folded_title", "notification_ci_title")

    private val newKeys = listOf(
        "error_key_invalid",
        "error_session_write_failed",
        "translate_style_underline",
        "translate_style_plain",
        "translate_style_card",
        "task_detail_started",
        "task_detail_done",
        "task_detail_canceled",
        "notification_untitled",
        "notification_ci_folded_title",
        "notification_ci_title",
        "git_proxy_hint_empty",
        "git_proxy_hint_bad_scheme",
        "git_proxy_hint_missing_port",
        "git_proxy_hint_ok",
        "translate_error_no_api_key",
        "translate_error_no_model",
        "translate_error_no_response",
        "install_unknown_sources_hint",
        "install_handed_to_installer",
        "install_artifact_not_single_apk",
    )
}
